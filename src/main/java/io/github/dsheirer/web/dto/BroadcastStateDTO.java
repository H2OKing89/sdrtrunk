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
 * Broadcast/stream state snapshot published to STOMP {@code /topic/streams}.
 */
public class BroadcastStateDTO
{
    private String id;
    private String name;
    private String type;
    private boolean enabled;
    private String state;
    private String lastBadState;
    private int queueSize;
    private int streamedCount;
    private int agedOffCount;
    private int errorCount;

    public BroadcastStateDTO() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public String getLastBadState() { return lastBadState; }
    public void setLastBadState(String lastBadState) { this.lastBadState = lastBadState; }

    public int getQueueSize() { return queueSize; }
    public void setQueueSize(int queueSize) { this.queueSize = queueSize; }

    public int getStreamedCount() { return streamedCount; }
    public void setStreamedCount(int streamedCount) { this.streamedCount = streamedCount; }

    public int getAgedOffCount() { return agedOffCount; }
    public void setAgedOffCount(int agedOffCount) { this.agedOffCount = agedOffCount; }

    public int getErrorCount() { return errorCount; }
    public void setErrorCount(int errorCount) { this.errorCount = errorCount; }

    @Override
    public String toString()
    {
        return "BroadcastStateDTO{" +
                "id='" + id + '\'' +
                ", name='" + name + '\'' +
                ", type='" + type + '\'' +
                ", enabled=" + enabled +
                ", state='" + state + '\'' +
                ", lastBadState='" + lastBadState + '\'' +
                ", queueSize=" + queueSize +
                ", streamedCount=" + streamedCount +
                ", agedOffCount=" + agedOffCount +
                ", errorCount=" + errorCount +
                '}';
    }
}
