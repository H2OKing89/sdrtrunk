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

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * System status snapshot returned by {@code GET /api/v1/system/status}.
 */
public record SystemStatusDTO(
        @JsonProperty("uptimeSeconds") long uptimeSeconds,
        @JsonProperty("cpuPercent") double cpuPercent,
        @JsonProperty("heapUsedMb") long heapUsedMb,
        @JsonProperty("heapTotalMb") long heapTotalMb,
        @JsonProperty("threadCount") int threadCount,
        @JsonProperty("activeChannels") int activeChannels,
        @JsonProperty("activeTuners") int activeTuners)
{
        public SystemStatusDTO
        {
                if(uptimeSeconds < 0)
                {
                        throw new IllegalArgumentException("uptimeSeconds must be >= 0");
                }
                if(heapUsedMb < 0)
                {
                        throw new IllegalArgumentException("heapUsedMb must be >= 0");
                }
                if(heapTotalMb < 0)
                {
                        throw new IllegalArgumentException("heapTotalMb must be >= 0");
                }
                if(heapUsedMb > heapTotalMb)
                {
                        throw new IllegalArgumentException("heapUsedMb must be <= heapTotalMb");
                }
                if(threadCount < 0)
                {
                        throw new IllegalArgumentException("threadCount must be >= 0");
                }
                if(activeChannels < 0)
                {
                        throw new IllegalArgumentException("activeChannels must be >= 0");
                }
                if(activeTuners < 0)
                {
                        throw new IllegalArgumentException("activeTuners must be >= 0");
                }
                if(cpuPercent < 0.0 || cpuPercent > 100.0)
                {
                        throw new IllegalArgumentException("cpuPercent must be in range [0.0, 100.0]");
                }
        }
}
