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

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MapEntityDTOTest
{
    @Test
    void setTrackHistory_filtersNullEntries()
    {
        MapEntityDTO dto = new MapEntityDTO();
        MapTrackPointDTO point = new MapTrackPointDTO(43.0, -76.0, 1234L);

        dto.setTrackHistory(Arrays.asList(point, null));

        assertEquals(List.of(point), dto.getTrackHistory());
        assertThrows(UnsupportedOperationException.class, () -> dto.getTrackHistory().add(point));
    }

    @Test
    void setTrackHistory_emptyList_remainsEmptyAndImmutable()
    {
        MapEntityDTO dto = new MapEntityDTO();

        dto.setTrackHistory(List.of());

        assertEquals(List.of(), dto.getTrackHistory());
        assertThrows(UnsupportedOperationException.class,
                () -> dto.getTrackHistory().add(new MapTrackPointDTO(43.0, -76.0, 1234L)));
    }

    @Test
    void setTrackHistory_allNullEntries_remainsEmptyAndImmutable()
    {
        MapEntityDTO dto = new MapEntityDTO();

        dto.setTrackHistory(Arrays.asList((MapTrackPointDTO)null, null));

        assertEquals(List.of(), dto.getTrackHistory());
        assertThrows(UnsupportedOperationException.class,
                () -> dto.getTrackHistory().add(new MapTrackPointDTO(43.0, -76.0, 1234L)));
    }

    @Test
    void setTrackHistory_nullInput_remainsEmptyAndImmutable()
    {
        MapEntityDTO dto = new MapEntityDTO();

        dto.setTrackHistory(null);

        assertEquals(List.of(), dto.getTrackHistory());
        assertThrows(UnsupportedOperationException.class,
                () -> dto.getTrackHistory().add(new MapTrackPointDTO(43.0, -76.0, 1234L)));
    }
}