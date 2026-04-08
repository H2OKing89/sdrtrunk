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
 * *****************************************************************************
 */

package io.github.dsheirer.web.dto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SystemStatusDTOTest
{
    @Test
    void constructor_acceptsValidInput()
    {
        SystemStatusDTO dto = new SystemStatusDTO(10L, 55.5, 100L, 200L, 8, 2, 1);

        assertEquals(10L, dto.uptimeSeconds());
        assertEquals(55.5, dto.cpuPercent());
        assertEquals(100L, dto.heapUsedMb());
        assertEquals(200L, dto.heapTotalMb());
        assertEquals(8, dto.threadCount());
        assertEquals(2, dto.activeChannels());
        assertEquals(1, dto.activeTuners());
    }

    @Test
    void constructor_acceptsBoundaryValues()
    {
        SystemStatusDTO zeroUptime = new SystemStatusDTO(0L, 1.0, 10L, 10L, 1, 0, 0);
        SystemStatusDTO minCpu = new SystemStatusDTO(1L, 0.0, 10L, 10L, 1, 0, 0);
        SystemStatusDTO maxCpu = new SystemStatusDTO(1L, 100.0, 10L, 10L, 1, 0, 0);
        SystemStatusDTO zeroThreads = new SystemStatusDTO(1L, 50.0, 10L, 10L, 0, 0, 0);

        assertEquals(0L, zeroUptime.uptimeSeconds());
        assertEquals(1L, minCpu.uptimeSeconds());
        assertEquals(0.0, minCpu.cpuPercent());
        assertEquals(10L, minCpu.heapUsedMb());
        assertEquals(10L, minCpu.heapTotalMb());
        assertEquals(1, minCpu.threadCount());
        assertEquals(0, minCpu.activeChannels());
        assertEquals(0, minCpu.activeTuners());

        assertEquals(1L, maxCpu.uptimeSeconds());
        assertEquals(100.0, maxCpu.cpuPercent());
        assertEquals(10L, maxCpu.heapUsedMb());
        assertEquals(10L, maxCpu.heapTotalMb());
        assertEquals(1, maxCpu.threadCount());
        assertEquals(0, maxCpu.activeChannels());
        assertEquals(0, maxCpu.activeTuners());

        assertEquals(0, zeroThreads.threadCount());
    }

    @Test
    void constructor_rejectsInvalidRanges()
    {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new SystemStatusDTO(-1L, 1.0, 1L, 2L, 1, 1, 1)),
            () -> assertThrows(IllegalArgumentException.class, () -> new SystemStatusDTO(1L, -0.1, 1L, 2L, 1, 1, 1)),
            () -> assertThrows(IllegalArgumentException.class, () -> new SystemStatusDTO(1L, 100.1, 1L, 2L, 1, 1, 1)),
            () -> assertThrows(IllegalArgumentException.class, () -> new SystemStatusDTO(1L, 1.0, -1L, 2L, 1, 1, 1)),
            () -> assertThrows(IllegalArgumentException.class, () -> new SystemStatusDTO(1L, 1.0, 1L, -1L, 1, 1, 1)),
            () -> assertThrows(IllegalArgumentException.class, () -> new SystemStatusDTO(1L, 1.0, 3L, 2L, 1, 1, 1)),
            () -> assertThrows(IllegalArgumentException.class, () -> new SystemStatusDTO(1L, 1.0, 1L, 2L, -1, 1, 1)),
            () -> assertThrows(IllegalArgumentException.class, () -> new SystemStatusDTO(1L, 1.0, 1L, 2L, 1, -1, 1)),
            () -> assertThrows(IllegalArgumentException.class, () -> new SystemStatusDTO(1L, 1.0, 1L, 2L, 1, 1, -1))
        );
    }
}
