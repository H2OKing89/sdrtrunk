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

package io.github.dsheirer.web.service;

import io.github.dsheirer.jmbe.JmbeDownloadTask;
import io.github.dsheirer.jmbe.JmbeCreator;
import io.github.dsheirer.jmbe.github.GitHub;
import io.github.dsheirer.jmbe.github.Release;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.decoder.JmbeLibraryPreference;
import io.github.dsheirer.util.ThreadPool;
import io.github.dsheirer.web.dto.JmbeStatusDTO;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;

/**
 * Service facade for JMBE library status, path configuration, and async download.
 */
public class JmbeService
{
    private static final Logger mLog = LoggerFactory.getLogger(JmbeService.class);
    private static final String JMBE_STATUS_TOPIC = "/topic/jmbe/status";
    private static final long RELEASE_CACHE_TTL_MS = 15L * 60 * 1_000; // 15 minutes

    private volatile Release mCachedRelease = null;
    private volatile long mReleaseCacheExpiryMs = 0;

    private final UserPreferences mUserPreferences;
    private final SimpMessagingTemplate mMessaging;
    private final AtomicBoolean mBuilding = new AtomicBoolean(false);
    private volatile BuildProgressState mBuildState = new BuildProgressState(null, 0, null);

    public JmbeService(UserPreferences userPreferences, SimpMessagingTemplate messaging)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
        mMessaging = Objects.requireNonNull(messaging, "messaging must not be null");
    }

    /** Returns current JMBE installation status. */
    public JmbeStatusDTO getStatus()
    {
        JmbeLibraryPreference prefs = mUserPreferences.getJmbeLibraryPreference();
        Path path = prefs.getPathJmbeLibrary();
        boolean installed = path != null && Files.exists(path);
        String pathStr = path != null ? path.toAbsolutePath().toString() : null;
        BuildProgressState buildState = mBuildState;
        Release cachedRelease = mCachedRelease;

        JmbeStatusDTO dto = new JmbeStatusDTO(installed, pathStr);
        dto.setVersion(prefs.getCurrentVersion() != null ? prefs.getCurrentVersion().toString() : null);
        dto.setBuilding(mBuilding.get());
        dto.setBuildProgress(buildState.buildProgress());
        dto.setBuildLog(buildState.buildLog());
        dto.setBuildError(buildState.buildError());
        if(cachedRelease != null && cachedRelease.getVersion() != null)
        {
            dto.setLatestVersion(cachedRelease.getVersion().toString());
        }
        return dto;
    }

    /**
     * Sets the JMBE library path.
     *
     * @param path absolute path string to the JMBE jar
     * @throws IllegalArgumentException if the file does not exist
     */
    public JmbeStatusDTO setLibraryPath(String path)
    {
        if(path == null || path.isBlank())
        {
            mUserPreferences.getJmbeLibraryPreference().resetPathJmbeLibrary();
            BuildProgressState buildState = mBuildState;
            mBuildState = new BuildProgressState(buildState.buildLog(), buildState.buildProgress(), null);
            return getStatus();
        }
        Path jmbePath;
        try
        {
            jmbePath = Paths.get(path);
        }
        catch(InvalidPathException e)
        {
            throw new IllegalArgumentException("Invalid path: " + path, e);
        }
        if(!Files.exists(jmbePath))
        {
            throw new IllegalArgumentException("JMBE file not found: " + path);
        }
        mUserPreferences.getJmbeLibraryPreference().setPathJmbeLibrary(jmbePath);
        BuildProgressState buildState = mBuildState;
        mBuildState = new BuildProgressState(buildState.buildLog(), buildState.buildProgress(), null);
        mLog.info("JMBE library path updated to '{}'", jmbePath);
        return getStatus();
    }

    /**
     * Fetches the latest JMBE release metadata from GitHub.
     * Results are cached for {@value RELEASE_CACHE_TTL_MS} ms to avoid blocking
     * request threads on slow or unreachable GitHub responses.
     *
     * @return the release, or {@code null} if unreachable
     */
    public Release getLatestRelease()
    {
        long now = System.currentTimeMillis();

        synchronized(this)
        {
            if(now < mReleaseCacheExpiryMs)
            {
                return mCachedRelease;
            }
        }

        Release release = GitHub.getLatestRelease(JmbeCreator.GITHUB_JMBE_RELEASES_URL);

        synchronized(this)
        {
            long refreshTime = System.currentTimeMillis();
            if(refreshTime >= mReleaseCacheExpiryMs)
            {
                mCachedRelease = release;
                mReleaseCacheExpiryMs = refreshTime + RELEASE_CACHE_TTL_MS;
            }

            return mCachedRelease;
        }
    }

    /**
     * Starts an async JMBE download-and-build task.  Only one build may run at a time.
     * Progress is sent as STOMP messages to {@code /topic/jmbe/status}.
     *
     * @throws IllegalStateException if a build is already in progress
     */
    public void startDownload()
    {
        if(!mBuilding.compareAndSet(false, true))
        {
            throw new IllegalStateException("A JMBE build is already in progress");
        }

        mBuildState = new BuildProgressState(null, 0, null);
        StringBuilder log = new StringBuilder();

        try
        {
            executeBuildTask(() -> {
                try
                {
                    Release release = getLatestRelease();
                    if(release == null)
                    {
                        throw new IllegalStateException("Could not fetch latest JMBE release from GitHub");
                    }

                    Path libraryDir = mUserPreferences.getDirectoryPreference().getDirectoryJmbe();
                    String rawName = Objects.toString(release.getVersion(), "unknown").replace(" ", "-") + ".jar";
                    // Guard against path traversal characters injected via the remote version string.
                    String jarName = rawName.replaceAll("[/\\\\]", "-");
                    if(!jarName.equals(rawName))
                    {
                        mLog.warn("JMBE release version string contained path-separator characters; sanitised: '{}'",
                                rawName);
                    }

                    Path libraryPath = libraryDir.resolve(jarName);
                    Path normalizedLibraryPath = libraryPath.toAbsolutePath().normalize();
                    Path normalizedLibraryDir = libraryDir.toAbsolutePath().normalize();
                    if(!normalizedLibraryPath.startsWith(normalizedLibraryDir))
                    {
                        mLog.error("JMBE library path escapes library directory: '{}'", libraryPath);
                        throw new IllegalStateException("Invalid JMBE library path: " + jarName);
                    }

                    Runnable task = createBuildTask(release, libraryPath, line -> {
                        recordBuildProgress(line, log);
                        publishStatus();
                    }, () -> {
                        // Success callback — save path in preferences
                        if(Files.exists(libraryPath))
                        {
                            mUserPreferences.getJmbeLibraryPreference().setPathJmbeLibrary(libraryPath);
                            mLog.info("JMBE library installed at '{}'", libraryPath);
                        }
                        mBuildState = new BuildProgressState(log.toString(), 100, null);
                        publishStatus();
                    });

                    task.run();
                }
                catch(Throwable t)
                {
                    String buildError = formatBuildError(t);
                    log.append(buildError).append("\n");
                    BuildProgressState buildState = mBuildState;
                    mBuildState = new BuildProgressState(log.toString(), buildState.buildProgress(), buildError);
                    mLog.error("JMBE build task failed", t);
                }
                finally
                {
                    // Publish a terminal status after clearing the building flag so the UI sees
                    // completion for both success and failure paths.
                    mBuilding.set(false);
                    publishStatus();
                }
            });
        }
        catch(Throwable t)
        {
            String buildError = formatBuildError(t);
            log.append(buildError).append("\n");
            BuildProgressState buildState = mBuildState;
            mBuildState = new BuildProgressState(log.toString(), buildState.buildProgress(), buildError);
            mBuilding.set(false);
            publishStatus();
            mLog.error("Failed to schedule JMBE build task", t);

            if(t instanceof RuntimeException runtimeException)
            {
                throw runtimeException;
            }

            throw new RuntimeException(t);
        }
    }

    protected Runnable createBuildTask(Release release, Path libraryPath, Consumer<String> progressCallback,
                                       Runnable onSuccess)
    {
        return new JmbeDownloadTask(release, libraryPath, progressCallback, onSuccess);
    }

    protected void executeBuildTask(Runnable task)
    {
        ThreadPool.CACHED.execute(task);
    }

    /**
     * Records progress emitted by the currently active JMBE build task.
     * Callers must only invoke this method while {@link #mBuilding} is {@code true}.
     */
    private void recordBuildProgress(String line, StringBuilder log)
    {
        if(!mBuilding.get())
        {
            mLog.warn("Ignoring JMBE build progress update while no build is active: {}", line);
            return;
        }

        if(line != null)
        {
            log.append(line).append("\n");
        }

        String buildLog = log.toString();
        String buildError = mBuildState.buildError();

        if(line != null)
        {
            String trimmed = line.trim();
            if(trimmed.regionMatches(true, 0, "Failed:", 0, "Failed:".length()))
            {
                buildError = trimmed;
            }
        }

        // Safe without extra synchronization: startDownload() gates the build flow with
        // mBuilding.compareAndSet(false, true), so only one build thread updates mBuildState
        // via recordBuildProgress at a time.
        mBuildState = new BuildProgressState(buildLog, computeProgress(buildLog), buildError);
    }

    private void publishStatus()
    {
        JmbeStatusDTO update = getStatus();
        mMessaging.convertAndSend(JMBE_STATUS_TOPIC, nonNullPayload(update));
    }

    private static String formatBuildError(Throwable throwable)
    {
        String message = throwable == null ? null : throwable.getMessage();
        if(message == null || message.isBlank())
        {
            message = throwable == null ? "Unexpected JMBE build failure" : throwable.getClass().getSimpleName();
        }
        return "Failed: " + message.trim();
    }

    /** Rough progress estimate based on key milestone strings in the build log. */
    static int computeProgress(String log)
    {
        String lower = log.toLowerCase(Locale.ROOT);
        if(lower.contains(JmbeDownloadTask.STATUS_SUCCESS.toLowerCase(Locale.ROOT))) return 95;
        if(lower.contains(JmbeDownloadTask.STATUS_EXTRACTED.toLowerCase(Locale.ROOT))) return 60;
        if(lower.contains(JmbeDownloadTask.STATUS_DOWNLOADED.toLowerCase(Locale.ROOT))) return 40;
        if(lower.contains(JmbeDownloadTask.STATUS_DOWNLOADING.toLowerCase(Locale.ROOT))) return 10;
        return 5;
    }

    private static Object nonNullPayload(JmbeStatusDTO update)
    {
        return Objects.requireNonNull(update);
    }

    private record BuildProgressState(String buildLog, int buildProgress, String buildError)
    {
    }
}
