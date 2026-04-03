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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import org.apache.commons.io.FileUtils;
import org.rauschig.jarchivelib.ArchiveFormat;
import org.rauschig.jarchivelib.Archiver;
import org.rauschig.jarchivelib.ArchiverFactory;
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

    private final Release mRelease;
    private final Path mLibraryPath;
    private final Consumer<String> mProgressCallback;
    private final Runnable mOnSuccess;

    /**
     * Creates the task.
     *
     * @param release          GitHub release to download
     * @param libraryPath      destination path for the built JMBE jar
     * @param progressCallback receives human-readable progress/status lines
     * @param onSuccess        called (on the same thread) when the build exits successfully
     */
    public JmbeDownloadTask(Release release, Path libraryPath,
                             Consumer<String> progressCallback, Runnable onSuccess)
    {
        mRelease = release;
        mLibraryPath = libraryPath;
        mProgressCallback = progressCallback;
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
        try
        {
            tempDirectory = Files.createTempDirectory("sdrtrunk-jmbe-creator");
            progress("Created temporary directory: " + tempDirectory);
            progress("Downloading: " + asset);
            Path creator = GitHub.downloadArtifact(asset.getDownloadUrl(), tempDirectory);

            if(creator == null)
            {
                progress("Failed: Could not download JMBE creator asset");
                return;
            }

            progress("Downloaded: " + creator);
            Path unzipped = creator.getParent();
            Archiver archiver = ArchiverFactory.createArchiver(ArchiveFormat.ZIP);
            archiver.extract(creator.toFile(), unzipped.toFile());
            progress("Extracted archive to: " + unzipped);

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

            ProcessBuilder pb = new ProcessBuilder(script.toString(), mLibraryPath.toString());
            pb.redirectErrorStream(true);
            Process process = pb.start();

            try(BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream())))
            {
                String line;
                while((line = reader.readLine()) != null)
                {
                    progress(line);
                }
            }

            int exitCode = process.waitFor();
            if(exitCode == 0)
            {
                progress("JMBE library created successfully at: " + mLibraryPath);
                if(mOnSuccess != null)
                {
                    mOnSuccess.run();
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
        if(mProgressCallback != null)
        {
            mProgressCallback.accept(message);
        }
    }
}
