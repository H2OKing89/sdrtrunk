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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TunerDTOTest
{
    @Test
    void toString_includesUsefulDiagnosticFields()
    {
        TunerDTO dto = new TunerDTO();
        dto.setId("rtl-001");
        dto.setType("RTL_2832");
        dto.setName("RTL-SDR Blog V3");
        dto.setEnabled(true);
        dto.setStatus("RUNNING");
        dto.setCenterFrequencyHz(162_550_000L);

        String value = dto.toString();

        assertAll(
            () -> assertTrue(value.contains("rtl-001")),
            () -> assertTrue(value.contains("RTL_2832")),
            () -> assertTrue(value.contains("RTL-SDR Blog V3")),
            () -> assertTrue(value.contains("true") || value.contains("enabled")),
            () -> assertTrue(value.contains("RUNNING")),
            () -> assertTrue(value.contains("162550000"))
        );
    }
}