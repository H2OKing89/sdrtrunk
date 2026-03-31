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
 * REST representation of a {@link io.github.dsheirer.audio.broadcast.BroadcastConfiguration}.
 */
public class BroadcastConfigDTO
{
    private String id;
    private String name;
    private String type;
    private String host;
    private int port;
    private boolean enabled;

    public BroadcastConfigDTO() {}

    public BroadcastConfigDTO(String id, String name, String type,
                               String host, int port, boolean enabled)
    {
        this.id = id;
        this.name = name;
        this.type = type;
        this.host = host;
        this.port = port;
        this.enabled = enabled;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getType() { return type; }
    public String getHost() { return host; }
    public int getPort() { return port; }
    public boolean isEnabled() { return enabled; }
}
