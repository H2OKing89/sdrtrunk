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

import jakarta.annotation.Nullable;

/**
 * RadioReference system summary for the browser list.
 *
 * <p>The {@code name}, {@code type}, {@code flavor}, and {@code voice} fields may be {@code null}
 * when the RadioReference API does not return a value for that field.  Callers should treat
 * {@code null} as "unknown" and avoid NPE-prone operations on these fields without guarding.
 * Jackson serializes {@code null} String components as JSON {@code null}.
 */
public record RadioReferenceSystemSummaryDTO(
        int systemId,
        @Nullable String name,
        @Nullable String type,
        @Nullable String flavor,
        @Nullable String voice,
        boolean supported)
{
}
