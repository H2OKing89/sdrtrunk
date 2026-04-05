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
 * Composite RadioReference browser payload for the web UI.
 */
public record RadioReferenceBrowserDTO(
        RadioReferenceLoginStatusDTO status,
        String systemScope,
        Integer selectedCountryId,
        Integer selectedStateId,
        Integer selectedCountyId,
        Integer selectedSystemId,
        List<RadioReferenceLocationDTO> countries,
        List<RadioReferenceLocationDTO> states,
        List<RadioReferenceLocationDTO> counties,
        List<RadioReferenceSystemSummaryDTO> systems,
        RadioReferenceSystemDetailsDTO selectedSystem)
{
        public RadioReferenceBrowserDTO
        {
                countries = countries == null ? List.of() : List.copyOf(countries);
                states = states == null ? List.of() : List.copyOf(states);
                counties = counties == null ? List.of() : List.copyOf(counties);
                systems = systems == null ? List.of() : List.copyOf(systems);
        }
}