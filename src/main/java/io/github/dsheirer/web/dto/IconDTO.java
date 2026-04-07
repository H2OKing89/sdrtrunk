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

import java.util.Objects;
import org.springframework.lang.NonNull;

/**
 * Icon entry returned by the icon management endpoints.
 */
public record IconDTO(@NonNull String name, @NonNull String path, boolean defaultIcon, boolean standardIcon)
{
	public IconDTO
	{
		name = Objects.requireNonNull(name, "name");
		if(name.isBlank())
		{
			throw new IllegalArgumentException("name must not be blank");
		}
		path = Objects.requireNonNull(path, "path");
		if(path.isBlank())
		{
			throw new IllegalArgumentException("path must not be blank");
		}
	}
}
