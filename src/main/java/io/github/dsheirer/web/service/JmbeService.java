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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.messaging.simp.SimpMessagingTemplate;

/**
 * Service facade for JMBE library status, path configuration, and async download.
 */
public class JmbeService
{
    private static final Logger mLog = LoggerFactory.getLogger(JmbeService.class);
    private static final String JMBE_STATUS_TOPIC = "/topic/jmbe/status";

    private final UserPreferences mUserPreferences;
    private final AtomicBoolean mBuilding = new AtomicBoolean(false);
    private volatile String mBuildLog = null;
    private volatile int mBuildProgress = 0;

    public JmbeService(UserPreferences userPreferences)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
    }

    /** Returns current JMBE installation status. */
    public JmbeStatusDTO getStatus()
    {
        JmbeLibraryPreference prefs = mUserPreferences.getJmbeLibraryPreference();
        Path path = prefs.getPathJmbeLibrary();
        boolean installed = path != null && Files.exists(path);
        String pathStr = path != null ? path.toAbsolutePath().toString() : null;

        JmbeStatusDTO dto = new JmbeStatusDTO(installed, pathStr);
        dto.setBuilding(mBuilding.get());
        dto.setBuildProgress(mBuildProgress);
        dto.setBuildLog(mBuildLog);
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
            throw new IllegalArgumentException("path must not be blank");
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
        mLog.info("JMBE library path updated to '{}'", jmbePath);
        return getStatus();
    }

    /**
     * Fetches the latest JMBE release metadata from GitHub.
     *
     * @return the release, or {@code null} if unreachable
     */
    public Release getLatestRelease()
    {
        return GitHub.getLatestRelease(JmbeCreator.GITHUB_JMBE_RELEASES_URL);
    }

    /**
     * Starts an async JMBE download-and-build task.  Only one build may run at a time.
     * Progress is sent as STOMP messages to {@code /topic/jmbe/status}.
     *
     * @param messaging STOMP template for real-time progress updates
     * @throws IllegalStateException if a build is already in progress
     */
    public void startDownload(SimpMessagingTemplate messaging)
    {
        if(!mBuilding.compareAndSet(false, true))
        {
            throw new IllegalStateException("A JMBE build is already in progress");
        }

        Release release = getLatestRelease();
        if(release == null)
        {
            mBuilding.set(false);
            throw new IllegalStateException("Could not fetch latest JMBE release from GitHub");
        }

        Path libraryDir = mUserPreferences.getDirectoryPreference().getDirectoryJmbe();
        String rawName = release.getVersion().toString().replace(" ", "-") + ".jar";
        // Guard against path traversal characters injected via the remote version string.
        String jarName = rawName.replaceAll("[/\\\\]", "-");
        if(!jarName.equals(rawName))
        {
            mLog.warn("JMBE release version string contained path-separator characters; sanitised: '{}'", rawName);
        }
        Path libraryPath = libraryDir.resolve(jarName);

        mBuildLog = null;
        mBuildProgress = 0;
        StringBuilder log = new StringBuilder();
        AtomicBoolean successCalled = new AtomicBoolean(false);

        JmbeDownloadTask task = new JmbeDownloadTask(release, libraryPath, line -> {
            log.append(line).append("\n");
            mBuildLog = log.toString();
            mBuildProgress = computeProgress(log.toString());
            if(messaging != null)
            {
                JmbeStatusDTO update = getStatus();
                messaging.convertAndSend(JMBE_STATUS_TOPIC, nonNullPayload(update));
            }
        }, () -> {
            // Success callback — save path in preferences
            successCalled.set(true);
            if(Files.exists(libraryPath))
            {
                mUserPreferences.getJmbeLibraryPreference().setPathJmbeLibrary(libraryPath);
                mLog.info("JMBE library installed at '{}'", libraryPath);
            }
            mBuildProgress = 100;
            if(messaging != null)
            {
                JmbeStatusDTO update = getStatus();
                messaging.convertAndSend(JMBE_STATUS_TOPIC, nonNullPayload(update));
            }
        });

        ThreadPool.CACHED.execute(() -> {
            try
            {
                task.run();
            }
            finally
            {
                // Ensure building flag is cleared if task ends without calling onSuccess
                mBuilding.set(false);
                if(!successCalled.get() && messaging != null)
                {
                    JmbeStatusDTO update = getStatus();
                    messaging.convertAndSend(JMBE_STATUS_TOPIC, nonNullPayload(update));
                }
            }
        });
    }

    /** Rough progress estimate based on key milestone strings in the build log. */
    private static int computeProgress(String log)
    {
        String lower = log.toLowerCase(Locale.ROOT);
        if(lower.contains(JmbeDownloadTask.STATUS_SUCCESS.toLowerCase(Locale.ROOT))) return 95;
        if(lower.contains(JmbeDownloadTask.STATUS_EXTRACTED.toLowerCase(Locale.ROOT))) return 60;
        if(lower.contains(JmbeDownloadTask.STATUS_DOWNLOADED.toLowerCase(Locale.ROOT))) return 40;
        if(lower.contains(JmbeDownloadTask.STATUS_DOWNLOADING.toLowerCase(Locale.ROOT))) return 10;
        return 5;
    }

    private static @NonNull Object nonNullPayload(JmbeStatusDTO update)
    {
        return Objects.requireNonNull(update);
    }
}
