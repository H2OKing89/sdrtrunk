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

/**
 * Server-side directory paths returned by {@code GET /api/v1/system/paths}.
 */
public record SystemPathsDTO(String applicationLogs,
                             String recordings,
                             String eventLogs,
                             String screenCaptures,
                             String playlists,
                             String streaming)
{
    public SystemPathsDTO
    {
        java.util.Objects.requireNonNull(applicationLogs, "applicationLogs");
        java.util.Objects.requireNonNull(recordings, "recordings");
        java.util.Objects.requireNonNull(eventLogs, "eventLogs");
        java.util.Objects.requireNonNull(screenCaptures, "screenCaptures");
        java.util.Objects.requireNonNull(playlists, "playlists");
        java.util.Objects.requireNonNull(streaming, "streaming");
    }
}
