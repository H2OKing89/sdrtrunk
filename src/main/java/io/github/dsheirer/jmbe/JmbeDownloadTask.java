/*
 * *****************************************************************************
 * Copyright (C) 2014-2026 Dennis Sheirer
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 * ****************************************************************************
 */

package io.github.dsheirer.jmbe;

import io.github.dsheirer.jmbe.github.Asset;
import io.github.dsheirer.jmbe.github.GitHub;
import io.github.dsheirer.jmbe.github.Release;
import io.github.dsheirer.util.FileUtil;
import io.github.dsheirer.util.OSType;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.Objects;
import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Headless JMBE download-and-build task that does NOT use JavaFX thread dispatch.
 * <p>
 * Progress is reported via a {@link Consumer}&lt;String&gt; callback instead of a
 * {@code StringProperty}, making this safe to run from web-layer service threads.
 */
public class JmbeDownloadTask implements Runnable
{
    private static final Logger mLog = LoggerFactory.getLogger(JmbeDownloadTask.class);
    private static final long PROCESS_TIMEOUT_MINUTES = 10L;
    private static final long PROCESS_SHUTDOWN_TIMEOUT_SECONDS = 10L;

    public static final String STATUS_CREATED_TEMP_DIRECTORY = "Created temporary directory:";
    public static final String STATUS_DOWNLOADING = "Downloading:";
    public static final String STATUS_DOWNLOADED = "Downloaded:";
    public static final String STATUS_EXTRACTED = "Extracted archive to:";
    public static final String STATUS_SUCCESS = "JMBE library created successfully at:";

    private final Release mRelease;
    private final Path mLibraryPath;
    private final Consumer<String> mProgressCallback;
    private final Runnable mOnSuccess;

    /**
     * Creates the task.
     *
     * @param release          GitHub release to download
     * @param libraryPath      destination path for the built JMBE jar
     * @param progressCallback receives human-readable progress/status lines. This callback can be
     *                         invoked from both the caller thread (status messages emitted in
     *                         {@link #run()}) and a daemon thread that streams external process
     *                         output, so implementations must be thread-safe or marshal updates to
     *                         a single thread.
     * @param onSuccess        called on the same thread as {@link #run()} when the build exits
     *                         successfully
     */
    public JmbeDownloadTask(Release release, Path libraryPath,
                             Consumer<String> progressCallback, Runnable onSuccess)
    {
        mRelease = Objects.requireNonNull(release, "release must not be null");
        mLibraryPath = Objects.requireNonNull(libraryPath, "libraryPath must not be null");
        mProgressCallback = Objects.requireNonNull(progressCallback, "progressCallback must not be null");
        mOnSuccess = onSuccess;
    }

    @Override
    public void run()
    {
        Asset asset = JmbeCreator.getJMBECreatorAsset(mRelease);

        if(asset == null)
        {
            progress("Failed: Unable to identify the correct JMBE creator for this OS / architecture");
            return;
        }

        Path tempDirectory = null;
        Process process = null;
        try
        {
            tempDirectory = Files.createTempDirectory("sdrtrunk-jmbe-creator");
            progress(STATUS_CREATED_TEMP_DIRECTORY + " " + tempDirectory);
            progress(STATUS_DOWNLOADING + " " + asset);
            Path creator = GitHub.downloadArtifact(asset.getDownloadUrl(), tempDirectory);

            if(creator == null)
            {
                progress("Failed: Could not download JMBE creator asset");
                return;
            }

            progress(STATUS_DOWNLOADED + " " + creator);
            Path unzipped = creator.getParent();
            extractZipSafely(creator, unzipped);
            progress(STATUS_EXTRACTED + " " + unzipped);

            OSType osType = OSType.getCurrentOSType();
            Path script = null;
            if(osType.isLinux() || osType.isOsx())
            {
                script = FileUtil.findFile(unzipped, JmbeCreator.CREATOR_SCRIPT_LINUX);
            }
            else if(osType.isWindows())
            {
                script = FileUtil.findFile(unzipped, JmbeCreator.CREATOR_SCRIPT_WINDOWS);
            }
            else
            {
                progress("Failed: Unsupported OS: " + osType.name());
                return;
            }

            if(script == null)
            {
                progress("Failed: Unable to find JMBE creator launch script for OS: " + osType.name());
                return;
            }

            if(osType.isLinux() || osType.isOsx())
            {
                try
                {
                    Set<PosixFilePermission> perms = PosixFilePermissions.fromString("rwx------");
                    Files.setPosixFilePermissions(script, perms);
                }
                catch(UnsupportedOperationException ignored)
                {
                    // Not a POSIX filesystem — proceed without setting permissions.
                }
            }

            ProcessBuilder pb = new ProcessBuilder(script.toString(), mLibraryPath.toString());
            pb.redirectErrorStream(true);
            process = pb.start();
            Process runningProcess = process;
            Thread outputReader = new Thread(() -> streamProcessOutput(runningProcess), "jmbe-creator-output");
            outputReader.setDaemon(true);
            outputReader.start();

            if(!process.waitFor(PROCESS_TIMEOUT_MINUTES, TimeUnit.MINUTES))
            {
                progress("Failed: JMBE creator script timed out after " + PROCESS_TIMEOUT_MINUTES + " minutes");
                mLog.error("JMBE creator script timed out after {} minutes", PROCESS_TIMEOUT_MINUTES);
                process.destroy();

                // Close the process input stream so the outputReader thread unblocks from readLine().
                try { process.getInputStream().close(); } catch(IOException ignored) {}

                if(!process.waitFor(PROCESS_SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                {
                    process.destroyForcibly();
                    process.waitFor(PROCESS_SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                }

                awaitOutputReaderTermination(outputReader);
                return;
            }

            awaitOutputReaderTermination(outputReader);

            int exitCode = process.exitValue();
            if(exitCode == 0)
            {
                progress(STATUS_SUCCESS + " " + mLibraryPath);
                if(mOnSuccess != null)
                {
                    try
                    {
                        mOnSuccess.run();
                    }
                    catch(Exception e)
                    {
                        mLog.warn("JMBE download success callback threw an exception", e);
                    }
                }
            }
            else
            {
                progress("Failed: JMBE creator script exited with code " + exitCode);
                mLog.error("JMBE creator script exited with code {}", exitCode);
            }
        }
        catch(InterruptedException ie)
        {
            Thread.currentThread().interrupt();
            progress("Failed: Build process was interrupted");
            mLog.error("JMBE download task was interrupted", ie);
        }
        catch(Throwable t)
        {
            progress("Failed: " + t.getLocalizedMessage());
            mLog.error("JMBE download task failed", t);
        }
        finally
        {
            if(process != null && process.isAlive())
            {
                process.destroy();

                try
                {
                    if(!process.waitFor(PROCESS_SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    {
                        process.destroyForcibly();
                    }
                }
                catch(InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                    mLog.warn("Interrupted while waiting for JMBE creator process to terminate", e);
                }
            }

            if(tempDirectory != null)
            {
                try
                {
                    FileUtils.deleteDirectory(tempDirectory.toFile());
                }
                catch(IOException ioe)
                {
                    mLog.warn("Could not delete temporary directory: {}", tempDirectory, ioe);
                }
            }
        }
    }

    private void progress(String message)
    {
        mProgressCallback.accept(message);
    }

    private void awaitOutputReaderTermination(Thread outputReader) throws InterruptedException
    {
        outputReader.join(TimeUnit.SECONDS.toMillis(PROCESS_SHUTDOWN_TIMEOUT_SECONDS));

        if(outputReader.isAlive())
        {
            outputReader.interrupt();
            outputReader.join(250L);
        }
    }

    private void streamProcessOutput(Process process)
    {
        try(BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)))
        {
            String line;
            while((line = reader.readLine()) != null)
            {
                progress(line);
            }
        }
        catch(IOException e)
        {
            mLog.warn("Error reading JMBE creator process output", e);
        }
    }

    /**
     * Extracts a ZIP archive into {@code outputDirectory} with Zip Slip protection.
     */
    private void extractZipSafely(Path archiveFile, Path outputDirectory) throws IOException
    {
        Path outputRoot = outputDirectory.toRealPath();

        try(ZipInputStream zipInputStream = new ZipInputStream(Files.newInputStream(archiveFile)))
        {
            ZipEntry entry;

            while((entry = zipInputStream.getNextEntry()) != null)
            {
                Path targetPath = outputRoot.resolve(entry.getName()).normalize();

                if(!targetPath.startsWith(outputRoot))
                {
                    throw new IOException("Unsafe zip entry path: " + entry.getName());
                }

                if(entry.isDirectory())
                {
                    Files.createDirectories(targetPath);
                }
                else
                {
                    Path parent = targetPath.getParent();
                    if(parent != null)
                    {
                        Files.createDirectories(parent);
                    }

                    Files.copy(zipInputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
                }

                zipInputStream.closeEntry();
            }
        }
    }
}
