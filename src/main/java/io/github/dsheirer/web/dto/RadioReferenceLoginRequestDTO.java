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
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * RadioReference login request.
 */
@Schema(name = "RadioReferenceLoginRequestDTO", requiredProperties = {"username", "password"})
public class RadioReferenceLoginRequestDTO
{
    @NotBlank
    @JsonProperty("username")
    private String mUsername;
    @NotBlank
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.WRITE_ONLY,
            description = "RadioReference password")
        @JsonProperty(value = "password", access = JsonProperty.Access.WRITE_ONLY, required = true)
    private String mPassword;
    @JsonProperty("storeCredentials")
    private Boolean mStoreCredentials;

    public String getUsername()
    {
        return mUsername;
    }

    public void setUsername(String username)
    {
        mUsername = username;
    }

    public String getPassword()
    {
        return mPassword;
    }

    public void setPassword(String password)
    {
        mPassword = password;
    }

    public Boolean getStoreCredentials()
    {
        return mStoreCredentials;
    }

    public void setStoreCredentials(Boolean storeCredentials)
    {
        mStoreCredentials = storeCredentials;
    }

    @Override
    public String toString()
    {
        return "RadioReferenceLoginRequestDTO{" +
                "mUsername='" + maskUsername(mUsername) + '\'' +
                ", mPassword='[REDACTED]'" +
                ", mStoreCredentials=" + mStoreCredentials +
                '}';
    }

    private static String maskUsername(String username)
    {
        if(username == null || username.isEmpty())
        {
            return "[REDACTED]";
        }
        if(username.length() <= 2)
        {
            return "**";
        }
        return username.charAt(0) + "****" + username.charAt(username.length() - 1);
    }
}