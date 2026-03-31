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

package io.github.dsheirer.web.dto;

/**
 * System status snapshot returned by {@code GET /api/v1/system/status}.
 */
public class SystemStatusDTO
{
    private long uptimeSeconds;
    private double cpuPercent;
    private long heapUsedMb;
    private long heapTotalMb;
    private int threadCount;
    private int activeChannels;
    private int activeTuners;

    public SystemStatusDTO() {}

    public SystemStatusDTO(long uptimeSeconds, double cpuPercent, long heapUsedMb,
                            long heapTotalMb, int threadCount, int activeChannels, int activeTuners)
    {
        this.uptimeSeconds = uptimeSeconds;
        this.cpuPercent = cpuPercent;
        this.heapUsedMb = heapUsedMb;
        this.heapTotalMb = heapTotalMb;
        this.threadCount = threadCount;
        this.activeChannels = activeChannels;
        this.activeTuners = activeTuners;
    }

    public long getUptimeSeconds() { return uptimeSeconds; }
    public double getCpuPercent() { return cpuPercent; }
    public long getHeapUsedMb() { return heapUsedMb; }
    public long getHeapTotalMb() { return heapTotalMb; }
    public int getThreadCount() { return threadCount; }
    public int getActiveChannels() { return activeChannels; }
    public int getActiveTuners() { return activeTuners; }
}
