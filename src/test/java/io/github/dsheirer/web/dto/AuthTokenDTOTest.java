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

class AuthTokenDTOTest
{
    @Test
    void constructor_rejectsNullAccessToken()
    {
        assertThrows(NullPointerException.class, () -> new AuthTokenDTO(null, 60));
    }

    @Test
    void constructor_rejectsBlankAccessToken()
    {
        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> new AuthTokenDTO("   ", 60));

        assertEquals("accessToken must not be blank", exception.getMessage());
    }

    @Test
    void constructor_rejectsNonPositiveExpiresIn()
    {
        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> new AuthTokenDTO("token", 0));

        assertEquals("expiresIn must be > 0", exception.getMessage());
    }

    @Test
    void constructor_rejectsNegativeExpiresIn()
    {
        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> new AuthTokenDTO("token", -1));

        assertEquals("expiresIn must be > 0", exception.getMessage());
    }

    @Test
    void constructor_acceptsValidValues()
    {
        AuthTokenDTO dto = new AuthTokenDTO("abc.def", 900);

        assertEquals("abc.def", dto.accessToken());
        assertEquals(900L, dto.expiresIn());
    }
}
