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

import java.util.Arrays;

/**
 * Shared parser for comma-delimited CORS origin lists.
 */
public final class CorsOriginParser
{
    private CorsOriginParser()
    {
    }

    public static String[] parseAllowedOrigins(String rawOrigins)
    {
        if(rawOrigins == null || rawOrigins.isBlank())
        {
            return new String[0];
        }

        return Arrays.stream(rawOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isBlank())
            .filter(origin -> origin.equals("*") || origin.matches("^https?://[^/]+$"))
                .distinct()
                .toArray(String[]::new);
    }

    public static String normalizeAllowedOrigins(String rawOrigins)
    {
        return String.join(",", parseAllowedOrigins(rawOrigins));
    }
}
