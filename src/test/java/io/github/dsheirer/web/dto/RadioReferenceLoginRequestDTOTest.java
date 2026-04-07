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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadioReferenceLoginRequestDTOTest
{
    @Test
    void toString_redactsPassword()
    {
        RadioReferenceLoginRequestDTO dto = new RadioReferenceLoginRequestDTO();
        dto.setUsername("demo");
        dto.setPassword("super-secret");
        dto.setStoreCredentials(Boolean.TRUE);

        String rendered = dto.toString();

        assertFalse(rendered.contains("demo"), "full username must not appear in toString output");
        assertTrue(rendered.contains("[REDACTED]"), "password must be redacted");
        assertFalse(rendered.contains("super-secret"), "raw password must not appear in toString output");
    }
}
