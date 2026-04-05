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

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RadioReferenceImportRequestDTOTest
{
    @Test
    void setSiteIds_storesDefensiveCopy()
    {
        RadioReferenceImportRequestDTO dto = new RadioReferenceImportRequestDTO();
        List<Integer> source = new ArrayList<>(List.of(101, 102));

        dto.setSiteIds(source);
        source.add(103);

        assertEquals(List.of(101, 102), dto.getSiteIds());
    }

    @Test
    void setTalkgroupIds_storesDefensiveCopy()
    {
        RadioReferenceImportRequestDTO dto = new RadioReferenceImportRequestDTO();
        List<Integer> source = new ArrayList<>(List.of(2001, 2002));

        dto.setTalkgroupIds(source);
        source.add(2003);

        assertEquals(List.of(2001, 2002), dto.getTalkgroupIds());
    }

    @Test
    void getSiteIds_returnsUnmodifiableSnapshot()
    {
        RadioReferenceImportRequestDTO dto = new RadioReferenceImportRequestDTO();
        dto.setSiteIds(List.of(101, 102));

        List<Integer> returned = dto.getSiteIds();
        assertThrows(UnsupportedOperationException.class, () -> returned.add(103));
        assertEquals(List.of(101, 102), dto.getSiteIds());
    }

    @Test
    void setSiteIds_nullYieldsEmptyList()
    {
        RadioReferenceImportRequestDTO dto = new RadioReferenceImportRequestDTO();
        dto.setSiteIds(null);

        assertEquals(List.of(), dto.getSiteIds());
    }

    @Test
    void getTalkgroupIds_returnsUnmodifiableSnapshot()
    {
        RadioReferenceImportRequestDTO dto = new RadioReferenceImportRequestDTO();
        dto.setTalkgroupIds(List.of(2001, 2002));

        List<Integer> returned = dto.getTalkgroupIds();
        assertThrows(UnsupportedOperationException.class, () -> returned.add(2003));
        assertEquals(List.of(2001, 2002), dto.getTalkgroupIds());
    }

    @Test
    void setTalkgroupIds_nullYieldsEmptyList()
    {
        RadioReferenceImportRequestDTO dto = new RadioReferenceImportRequestDTO();
        dto.setTalkgroupIds(null);

        assertEquals(List.of(), dto.getTalkgroupIds());
    }
}
