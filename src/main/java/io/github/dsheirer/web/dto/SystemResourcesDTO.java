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
 * Snapshot of current system resource metrics.
 */
public class SystemResourcesDTO
{
    private double cpuPercent;
    private long heapUsedMb;
    private long heapTotalMb;
    private int threadCount;

    public SystemResourcesDTO()
    {
    }

    public SystemResourcesDTO(double cpuPercent, long heapUsedMb, long heapTotalMb, int threadCount)
    {
        this.cpuPercent = cpuPercent;
        this.heapUsedMb = heapUsedMb;
        this.heapTotalMb = heapTotalMb;
        this.threadCount = threadCount;
    }

    public double getCpuPercent()
    {
        return cpuPercent;
    }

    public void setCpuPercent(double cpuPercent)
    {
        this.cpuPercent = cpuPercent;
    }

    public long getHeapUsedMb()
    {
        return heapUsedMb;
    }

    public void setHeapUsedMb(long heapUsedMb)
    {
        this.heapUsedMb = heapUsedMb;
    }

    public long getHeapTotalMb()
    {
        return heapTotalMb;
    }

    public void setHeapTotalMb(long heapTotalMb)
    {
        this.heapTotalMb = heapTotalMb;
    }

    public int getThreadCount()
    {
        return threadCount;
    }

    public void setThreadCount(int threadCount)
    {
        this.threadCount = threadCount;
    }

    @Override
    public String toString()
    {
        return "SystemResourcesDTO{" +
                "cpuPercent=" + cpuPercent +
                ", heapUsedMb=" + heapUsedMb +
                ", heapTotalMb=" + heapTotalMb +
                ", threadCount=" + threadCount +
                '}';
    }
}
