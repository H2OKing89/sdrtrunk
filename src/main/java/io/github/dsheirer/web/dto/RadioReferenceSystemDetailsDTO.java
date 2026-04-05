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

import java.util.List;

/**
 * Detailed RadioReference system view.
 */
public record RadioReferenceSystemDetailsDTO(
        int systemId,
        String name,
        String type,
        String flavor,
        String voice,
        boolean supported,
        boolean hybridMotorolaP25,
        boolean ltr,
        List<RadioReferenceSiteDTO> sites,
        List<RadioReferenceTalkgroupCategoryDTO> talkgroupCategories,
        List<RadioReferenceTalkgroupDTO> talkgroups)
{
        public RadioReferenceSystemDetailsDTO
        {
                sites = sites == null ? List.of() : List.copyOf(sites);
                talkgroupCategories = talkgroupCategories == null ? List.of() : List.copyOf(talkgroupCategories);
                talkgroups = talkgroups == null ? List.of() : List.copyOf(talkgroups);
        }
}