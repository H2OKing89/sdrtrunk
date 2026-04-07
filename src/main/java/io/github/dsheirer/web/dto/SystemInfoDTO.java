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
 * Static build/version information returned by {@code GET /api/v1/system/info}.
 */
public record SystemInfoDTO(@NonNull String version,
							@NonNull String os,
							@NonNull String jvm,
							@NonNull String jvmVendor,
							long startTimeEpochMs)
{
	public SystemInfoDTO
	{
		Objects.requireNonNull(version, "version must not be null");
		Objects.requireNonNull(os, "os must not be null");
		Objects.requireNonNull(jvm, "jvm must not be null");
		Objects.requireNonNull(jvmVendor, "jvmVendor must not be null");
	}
}
