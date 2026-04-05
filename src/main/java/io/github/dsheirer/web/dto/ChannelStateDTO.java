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

/**
 * Snapshot of a channel processing state change, published to STOMP {@code /topic/channels/state}.
 */
public class ChannelStateDTO
{
    private String uuid;
    private String name;
    private boolean processing;
    /** The {@link io.github.dsheirer.controller.channel.ChannelEvent.Event} enum name. */
    private String event;

    public ChannelStateDTO() {}

    public String getUuid() { return uuid; }
    public void setUuid(String uuid) { this.uuid = uuid; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public boolean isProcessing() { return processing; }
    public void setProcessing(boolean processing) { this.processing = processing; }

    public String getEvent() { return event; }
    public void setEvent(String event) { this.event = event; }

    @Override
    public boolean equals(Object o)
    {
        if(this == o)
        {
            return true;
        }
        if(o == null || getClass() != o.getClass())
        {
            return false;
        }
        ChannelStateDTO that = (ChannelStateDTO)o;
        return processing == that.processing
                && Objects.equals(uuid, that.uuid)
                && Objects.equals(name, that.name)
                && Objects.equals(event, that.event);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(uuid, name, processing, event);
    }

    @Override
    public String toString()
    {
        return "ChannelStateDTO{" +
                "uuid='" + uuid + '\'' +
                ", name='" + name + '\'' +
                ", processing=" + processing +
                ", event='" + event + '\'' +
                '}';
    }
}
