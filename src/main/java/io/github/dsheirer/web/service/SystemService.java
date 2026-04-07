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

import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.directory.DirectoryPreference;
import io.github.dsheirer.properties.SystemProperties;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.web.dto.SystemInfoDTO;
import io.github.dsheirer.web.dto.SystemPathsDTO;
import io.github.dsheirer.web.dto.SystemResourcesDTO;
import io.github.dsheirer.web.dto.SystemStatusDTO;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Service facade for system-level information.  Aggregates data from {@link PlaylistManager},
 * JVM runtime, and JVM system properties.
 */
public class SystemService
{
    private final PlaylistManager mPlaylistManager;
    private final TunerManager mTunerManager;
    private final UserPreferences mUserPreferences;
    private final ReentrantLock mReloadLock = new ReentrantLock();
    private volatile long mStartTimeMs = System.currentTimeMillis();

    public SystemService(PlaylistManager playlistManager,
                         TunerManager tunerManager,
                         UserPreferences userPreferences)
    {
        mPlaylistManager = Objects.requireNonNull(playlistManager, "playlistManager must not be null");
        mTunerManager = Objects.requireNonNull(tunerManager, "tunerManager must not be null");
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
    }

    @PostConstruct
    void initializeStartTime()
    {
        mStartTimeMs = System.currentTimeMillis();
    }

    public SystemStatusDTO getStatus()
    {
        ensureStartTimeInitialized();
        long uptimeSeconds = (System.currentTimeMillis() - mStartTimeMs) / 1000L;
        ResourceMetrics metrics = computeResourceMetrics();

        int activeChannels = (int) List.copyOf(mPlaylistManager.getChannelModel().channelList())
                .stream()
                .filter(Channel::isProcessing)
                .count();

        int activeTuners = mTunerManager.getDiscoveredTunerModel().getAvailableTuners().size();

        return new SystemStatusDTO(uptimeSeconds, metrics.cpuPercent(), metrics.heapUsedMb(), metrics.heapTotalMb(),
            metrics.threadCount(), activeChannels, activeTuners);
    }

    public SystemInfoDTO getInfo()
    {
        ensureStartTimeInitialized();
        String appName = SystemProperties.getInstance().getApplicationName();
        String os = System.getProperty("os.name") + " " + System.getProperty("os.version");
        String jvm = System.getProperty("java.version");
        String jvmVendor = System.getProperty("java.vendor");
        return new SystemInfoDTO(appName, os, jvm, jvmVendor, mStartTimeMs);
    }

    /** Returns current CPU, heap, and thread usage metrics. */
    public SystemResourcesDTO getResources()
    {
        ResourceMetrics metrics = computeResourceMetrics();
        return new SystemResourcesDTO(metrics.cpuPercent(), metrics.heapUsedMb(), metrics.heapTotalMb(),
                metrics.threadCount());
    }

    private void ensureStartTimeInitialized()
    {
        if(mStartTimeMs == 0)
        {
            mStartTimeMs = System.currentTimeMillis();
        }
    }

    private ResourceMetrics computeResourceMetrics()
    {
        double rawLoad = java.lang.management.ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();
        double cpuPercent = rawLoad >= 0
                ? Math.max(0.0, Math.min(1.0, rawLoad / Runtime.getRuntime().availableProcessors()))
                : 0.0;
        long heapTotalMb = Runtime.getRuntime().totalMemory() / (1024L * 1024L);
        long heapUsedMb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024L * 1024L);
        int threadCount = java.lang.management.ManagementFactory.getThreadMXBean().getThreadCount();
        return new ResourceMetrics(cpuPercent, heapUsedMb, heapTotalMb, threadCount);
    }

    private record ResourceMetrics(double cpuPercent, long heapUsedMb, long heapTotalMb, int threadCount)
    {
    }

    /** Schedules a playlist save to disk (debounced, fires within ~2 seconds). */
    public void savePlaylist()
    {
        mPlaylistManager.schedulePlaylistSave();
    }

    /**
     * Reloads the full playlist from disk.  Clears all in-memory models and re-initialises
     * them from the saved JSON/XML file.  This is a disruptive operation — any active
     * channel processing is stopped by the underlying infrastructure.
     *
     * <p>Concurrent invocations are serialized by an internal lock so multiple REST requests
     * cannot call {@code init()} simultaneously.  If the lock cannot be acquired within
     * 5 seconds (another reload is already in progress), the method returns {@code false}.
     *
     * @return {@code true} if the reload completed, {@code false} if a reload is already running
     */
    public boolean reloadPlaylist()
    {
        try
        {
            if(!mReloadLock.tryLock(5, TimeUnit.SECONDS))
            {
                return false;
            }
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            return false;
        }
        try
        {
            mPlaylistManager.init();
            return true;
        }
        finally
        {
            mReloadLock.unlock();
        }
    }

    /** Returns the configured server-side directory paths. */
    public SystemPathsDTO getPaths()
    {
        DirectoryPreference dirs = mUserPreferences.getDirectoryPreference();
        return new SystemPathsDTO(
                dirs.getDirectoryApplicationLog().toAbsolutePath().toString(),
                dirs.getDirectoryRecording().toAbsolutePath().toString(),
                dirs.getDirectoryEventLog().toAbsolutePath().toString(),
                dirs.getDirectoryScreenCapture().toAbsolutePath().toString(),
                dirs.getDirectoryPlaylist().toAbsolutePath().toString(),
                dirs.getDirectoryStreaming().toAbsolutePath().toString()
        );
    }
}
