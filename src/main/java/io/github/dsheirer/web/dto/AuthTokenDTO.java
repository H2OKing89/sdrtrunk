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
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.lang.NonNull;

/**
 * Response body for {@code POST /api/v1/auth/token} and {@code POST /api/v1/auth/refresh}.
 *
 * @param accessToken  the short-lived JWT access token
 * @param expiresIn    seconds until the access token expires
 */
@Schema(name = "AuthTokenDTO", description = "Short-lived access or query token response")
public record AuthTokenDTO(
	@NonNull
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED,
		description = "JWT bearer or query token", example = "eyJhbGciOiJIUzI1NiJ9...")
	String accessToken,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED,
		description = "Seconds until the token expires", example = "900")
	long expiresIn)
{
	public AuthTokenDTO
	{
		accessToken = Objects.requireNonNull(accessToken, "accessToken");

		if(accessToken.isBlank())
		{
			throw new IllegalArgumentException("accessToken must not be blank");
		}

		if(expiresIn <= 0)
		{
			throw new IllegalArgumentException("expiresIn must be > 0");
		}
	}
}
