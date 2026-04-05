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

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Objects;

/**
 * Represents a playlist XML file on disk.
 */
public record PlaylistFileDTO(@JsonProperty("name") String name,
                              @JsonProperty("path") String path,
                              @JsonProperty("active") boolean active)
{
    public PlaylistFileDTO
    {
        name = Objects.requireNonNull(name, "name must not be null");
        path = Objects.requireNonNull(path, "path must not be null");

        if(name.isBlank())
        {
            throw new IllegalArgumentException("name must not be blank");
        }
        if(path.isBlank())
        {
            throw new IllegalArgumentException("path must not be blank");
        }
    }
}
