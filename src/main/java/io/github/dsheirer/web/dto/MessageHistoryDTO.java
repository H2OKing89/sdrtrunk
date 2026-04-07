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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Snapshot of a decoded message retained in a channel's message history.
 */
public class MessageHistoryDTO
{
    private long timestamp;
    private String protocol;
    private boolean valid;
    private int timeslot;
    private String summary;
    private List<String> identifiers = new ArrayList<>();

    public MessageHistoryDTO() {}

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public String getProtocol() { return protocol; }
    public void setProtocol(String protocol) { this.protocol = protocol; }

    public boolean isValid() { return valid; }
    public void setValid(boolean valid) { this.valid = valid; }

    public int getTimeslot() { return timeslot; }
    public void setTimeslot(int timeslot) { this.timeslot = timeslot; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }

    public List<String> getIdentifiers()
    {
        return Collections.unmodifiableList(identifiers);
    }

    public void setIdentifiers(List<String> identifiers)
    {
        this.identifiers = identifiers != null ? new ArrayList<>(identifiers) : new ArrayList<>();
    }

    @Override
    public boolean equals(Object o)
    {
        if(this == o) return true;
        if(!(o instanceof MessageHistoryDTO other)) return false;
        return timestamp == other.timestamp
                && valid == other.valid
                && timeslot == other.timeslot
                && Objects.equals(protocol, other.protocol)
                && Objects.equals(summary, other.summary)
                && Objects.equals(identifiers, other.identifiers);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(timestamp, protocol, valid, timeslot, summary, identifiers);
    }
}
