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

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Objects;

/**
 * Generic playlist name request payload.
 *
 * <p>{@code name} is required for create/switch/clone operations.
 * <p>{@code sourceName} is optional and used only for clone operations to identify
 * the source playlist to copy; when omitted or blank it defaults to the active playlist.
 */
public class NameRequest
{
    @NotBlank(message = "Name is required")
    private String name;

    @Size(min = 1, message = "sourceName must not be empty when provided")
    private String sourceName;

    public NameRequest()
    {
    }

    public NameRequest(String name, String sourceName)
    {
        this.name = name;
        this.sourceName = sourceName;
    }

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public String getSourceName()
    {
        return sourceName;
    }

    public void setSourceName(String sourceName)
    {
        this.sourceName = sourceName;
    }

    @Override
    public String toString()
    {
        return "NameRequest{" +
                "name='" + name + '\'' +
                ", sourceName='" + sourceName + '\'' +
                '}';
    }

    @Override
    public boolean equals(Object o)
    {
        if(this == o)
        {
            return true;
        }
        if(o == null || getClass() != o.getClass())
        {
            return false;
        }
        NameRequest that = (NameRequest)o;
        return Objects.equals(name, that.name) && Objects.equals(sourceName, that.sourceName);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(name, sourceName);
    }
}