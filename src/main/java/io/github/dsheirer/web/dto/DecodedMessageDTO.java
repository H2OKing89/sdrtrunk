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
 * A single decoded message returned by {@code POST /api/v1/recordings/decode}.
 */
public class DecodedMessageDTO
{
    private String protocol;
    private long timestampMs;
    private boolean valid;
    private String summary;

    public DecodedMessageDTO() {}

    public DecodedMessageDTO(String protocol, long timestampMs, boolean valid, String summary)
    {
        this.protocol = protocol;
        this.timestampMs = timestampMs;
        this.valid = valid;
        this.summary = summary;
    }

    public String getProtocol() { return protocol; }
    public long getTimestampMs() { return timestampMs; }
    public boolean isValid() { return valid; }
    public String getSummary() { return summary; }
}
