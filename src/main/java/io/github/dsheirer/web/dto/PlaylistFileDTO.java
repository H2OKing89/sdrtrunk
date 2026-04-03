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
 * Represents a playlist XML file on disk.
 */
public class PlaylistFileDTO
{
    private String name;
    private String path;
    private boolean active;

    public PlaylistFileDTO() {}

    public PlaylistFileDTO(String name, String path, boolean active)
    {
        this.name = name;
        this.path = path;
        this.active = active;
    }

    public String getName() { return name; }
    public String getPath() { return path; }
    public boolean isActive() { return active; }
    public void setName(String name) { this.name = name; }
    public void setPath(String path) { this.path = path; }
    public void setActive(boolean active) { this.active = active; }
}
