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

package io.github.dsheirer.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CorsOriginParserTest
{
    @Test
    void parseAllowedOrigins_trimsFiltersAndDeduplicates()
    {
        String[] origins = CorsOriginParser.parseAllowedOrigins(
                " https://example.com , http://localhost:5173,https://example.com,  ");

        assertArrayEquals(new String[]{"https://example.com", "http://localhost:5173"}, origins);
    }

    @Test
    void parseAllowedOrigins_returnsEmptyForNullOrBlankInput()
    {
        assertArrayEquals(new String[0], CorsOriginParser.parseAllowedOrigins(null));
        assertArrayEquals(new String[0], CorsOriginParser.parseAllowedOrigins("   "));
    }

    @Test
    void normalizeAllowedOrigins_returnsStableCommaSeparatedList()
    {
        String normalized = CorsOriginParser.normalizeAllowedOrigins(
                " http://127.0.0.1:5173 , http://localhost:5173, http://127.0.0.1:5173 ");

        assertEquals("http://127.0.0.1:5173,http://localhost:5173", normalized);
    }
}
