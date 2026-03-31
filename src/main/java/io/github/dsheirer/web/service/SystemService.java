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

import io.github.dsheirer.monitor.ResourceMonitor;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.properties.SystemProperties;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.web.dto.SystemInfoDTO;
import io.github.dsheirer.web.dto.SystemStatusDTO;
import java.util.List;

/**
 * Service facade for system-level information.  Aggregates data from {@link ResourceMonitor},
 * {@link PlaylistManager}, and JVM system properties.
 */
public class SystemService
{
    private static final long START_TIME_MS = System.currentTimeMillis();

    private final ResourceMonitor mResourceMonitor;
    private final PlaylistManager mPlaylistManager;
    private final TunerManager mTunerManager;

    public SystemService(ResourceMonitor resourceMonitor,
                         PlaylistManager playlistManager,
                         TunerManager tunerManager)
    {
        mResourceMonitor = resourceMonitor;
        mPlaylistManager = playlistManager;
        mTunerManager = tunerManager;
    }

    public SystemStatusDTO getStatus()
    {
        long uptimeSeconds = (System.currentTimeMillis() - START_TIME_MS) / 1000L;

        double cpuPercent = mResourceMonitor.cpuPercentageProperty().get();
        long heapUsedMb   = mResourceMonitor.memoryUsedProperty().get() / (1024L * 1024L);
        long heapTotalMb  = mResourceMonitor.memoryAllocatedProperty().get() / (1024L * 1024L);
        int threadCount   = Thread.activeCount();

        int activeChannels = (int) List.copyOf(mPlaylistManager.getChannelModel().channelList())
                .stream()
                .filter(c -> c.isProcessing())
                .count();

        int activeTuners = mTunerManager.getDiscoveredTunerModel().getAvailableTuners().size();

        return new SystemStatusDTO(uptimeSeconds, cpuPercent, heapUsedMb, heapTotalMb,
                threadCount, activeChannels, activeTuners);
    }

    public SystemInfoDTO getInfo()
    {
        String version = SystemProperties.getInstance().getApplicationName();
        String os = System.getProperty("os.name") + " " + System.getProperty("os.version");
        String jvm = System.getProperty("java.version");
        String jvmVendor = System.getProperty("java.vendor");
        return new SystemInfoDTO(version, os, jvm, jvmVendor, START_TIME_MS);
    }
}
