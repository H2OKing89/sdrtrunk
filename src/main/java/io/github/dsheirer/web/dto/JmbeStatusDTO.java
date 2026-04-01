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
 * JMBE library status returned by {@code GET /api/v1/jmbe}.
 */
public class JmbeStatusDTO
{
    private boolean installed;
    private String libraryPath;

    public JmbeStatusDTO() {}

    public JmbeStatusDTO(boolean installed, String libraryPath)
    {
        this.installed = installed;
        this.libraryPath = libraryPath;
    }

    public boolean isInstalled() { return installed; }
    public String getLibraryPath() { return libraryPath; }
}
