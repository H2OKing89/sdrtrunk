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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RecordingDTOTest
{
    @Test
    void constructor_rejectsNullFileName()
    {
        assertThrows(NullPointerException.class, () -> new RecordingDTO(null, 10, 10));
    }

    @Test
    void constructor_rejectsNegativeSizeBytes()
    {
        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> new RecordingDTO("a.wav", -1, 10));

        assertEquals("sizeBytes must be >= 0", exception.getMessage());
    }

    @Test
    void constructor_rejectsNegativeLastModifiedMs()
    {
        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> new RecordingDTO("a.wav", 1, -10));

        assertEquals("lastModifiedMs must be >= 0", exception.getMessage());
    }

    @Test
    void constructor_acceptsValidValues()
    {
        RecordingDTO dto = new RecordingDTO("a.wav", 1024, 12345);

        assertEquals("a.wav", dto.fileName());
        assertEquals(1024L, dto.sizeBytes());
        assertEquals(12345L, dto.lastModifiedMs());
    }

    @Test
    void constructor_acceptsZeroBoundaryValues()
    {
        RecordingDTO dto = new RecordingDTO("empty.wav", 0, 0);

        assertEquals("empty.wav", dto.fileName());
        assertEquals(0L, dto.sizeBytes());
        assertEquals(0L, dto.lastModifiedMs());
    }
}
