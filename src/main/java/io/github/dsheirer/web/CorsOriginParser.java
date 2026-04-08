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
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared parser for comma-delimited CORS origin lists.
 */
public final class CorsOriginParser
{
    private static final Logger LOGGER = LoggerFactory.getLogger(CorsOriginParser.class);
    private static final String ALLOWED_ORIGIN_PATTERN = "^https?://[^/:]+(?::\\d+)?$";

    private CorsOriginParser()
    {
    }

    public static String[] parseAllowedOrigins(String rawOrigins)
    {
        if(rawOrigins == null || rawOrigins.isBlank())
        {
            return new String[0];
        }

        String[] all = Arrays.stream(rawOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isBlank())
            .map(CorsOriginParser::normalizeOrigin)
                .toArray(String[]::new);

        List<String> accepted = Arrays.stream(all)
            .filter(CorsOriginParser::isAllowedOrigin)
                .distinct()
                .toList();

        List<String> rejected = Arrays.stream(all)
            .filter(origin -> !isAllowedOrigin(origin))
                .distinct()
                .toList();

        if(!rejected.isEmpty())
        {
            LOGGER.warn("Ignoring invalid CORS origin(s) — must be '*' or 'http(s)://host[:port]': {}", rejected);
        }

        return accepted.toArray(String[]::new);
    }

    public static String normalizeAllowedOrigins(String rawOrigins)
    {
        return String.join(",", parseAllowedOrigins(rawOrigins));
    }

    private static String normalizeOrigin(String origin)
    {
        if(origin.equals("*"))
        {
            return origin;
        }

        String normalized = origin;
        while(normalized.endsWith("/"))
        {
            normalized = normalized.substring(0, normalized.length() - 1);
        }

        return normalized;
    }

    private static boolean isAllowedOrigin(String origin)
    {
        return origin.equals("*") || origin.matches(ALLOWED_ORIGIN_PATTERN);
    }
}
