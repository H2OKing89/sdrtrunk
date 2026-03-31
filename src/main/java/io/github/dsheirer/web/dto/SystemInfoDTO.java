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
 * Static build/version information returned by {@code GET /api/v1/system/info}.
 */
public class SystemInfoDTO
{
    private String version;
    private String os;
    private String jvm;
    private String jvmVendor;
    private long startTimeEpochMs;

    public SystemInfoDTO() {}

    public SystemInfoDTO(String version, String os, String jvm, String jvmVendor, long startTimeEpochMs)
    {
        this.version = version;
        this.os = os;
        this.jvm = jvm;
        this.jvmVendor = jvmVendor;
        this.startTimeEpochMs = startTimeEpochMs;
    }

    public String getVersion() { return version; }
    public String getOs() { return os; }
    public String getJvm() { return jvm; }
    public String getJvmVendor() { return jvmVendor; }
    public long getStartTimeEpochMs() { return startTimeEpochMs; }
}
