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
public class SystemPathsDTO
{
    private String applicationLogs;
    private String recordings;
    private String eventLogs;
    private String screenCaptures;
    private String playlists;
    private String streaming;

    public SystemPathsDTO() {}

    public SystemPathsDTO(String applicationLogs, String recordings, String eventLogs,
                          String screenCaptures, String playlists, String streaming)
    {
        this.applicationLogs = applicationLogs;
        this.recordings = recordings;
        this.eventLogs = eventLogs;
        this.screenCaptures = screenCaptures;
        this.playlists = playlists;
        this.streaming = streaming;
    }

    public String getApplicationLogs() { return applicationLogs; }
    public String getRecordings() { return recordings; }
    public String getEventLogs() { return eventLogs; }
    public String getScreenCaptures() { return screenCaptures; }
    public String getPlaylists() { return playlists; }
    public String getStreaming() { return streaming; }
}
