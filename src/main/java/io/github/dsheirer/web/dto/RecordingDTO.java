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
 * Metadata for a single audio recording file returned by {@code GET /api/v1/recordings}.
 */
public record RecordingDTO(@NonNull String fileName, long sizeBytes, long lastModifiedMs)
{
	public RecordingDTO
	{
		fileName = Objects.requireNonNull(fileName, "fileName");
		if(fileName.isBlank())
		{
			throw new IllegalArgumentException("fileName must not be blank");
		}

		if(sizeBytes < 0)
		{
			throw new IllegalArgumentException("sizeBytes must be >= 0");
		}

		if(lastModifiedMs < 0)
		{
			throw new IllegalArgumentException("lastModifiedMs must be >= 0");
		}
	}
}
