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
 * RadioReference site detail.
 */
public record RadioReferenceSiteDTO(
        int siteId,
        String description,
        String countyName,
        String systemFormatted,
        String rfssFormatted,
        String siteFormatted,
        String modulation,
        boolean simulcast,
        List<RadioReferenceSiteFrequencyDTO> frequencies)
{
    public RadioReferenceSiteDTO
    {
        frequencies = frequencies == null ? List.of() : List.copyOf(frequencies);
    }
}