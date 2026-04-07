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
import org.springframework.lang.Nullable;

/**
 * A single decoded message returned by {@code POST /api/v1/recordings/decode}.
 *
 * @param protocol non-null protocol name
 * @param timestampMs message timestamp in epoch milliseconds
 * @param valid indicates decoder validity
 * @param summary optional human-readable summary; may be null when unavailable
 */
public record DecodedMessageDTO(String protocol, long timestampMs, boolean valid, @Nullable String summary)
{
	public DecodedMessageDTO
	{
		Objects.requireNonNull(protocol, "protocol must not be null");
		if(timestampMs < 0)
		{
			throw new IllegalArgumentException("timestampMs must not be negative");
		}
	}
}
