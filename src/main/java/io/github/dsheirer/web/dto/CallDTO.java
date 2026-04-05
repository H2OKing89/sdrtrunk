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
 * Live call lifecycle event published to STOMP {@code /topic/calls}.
 */
public class CallDTO
{
    private String channelUuid;
    private String channelName;
    private String event;
    private String eventType;
    private String protocol;
    private String from;
    private String to;
    private String details;
    private Long frequencyHz;
    private Long timeStart;
    private Long timeEnd;
    private Long duration;
    private Integer timeslot;

    public CallDTO() {}

    public String getChannelUuid() { return channelUuid; }
    public void setChannelUuid(String channelUuid) { this.channelUuid = channelUuid; }

    public String getChannelName() { return channelName; }
    public void setChannelName(String channelName) { this.channelName = channelName; }

    public String getEvent() { return event; }
    public void setEvent(String event) { this.event = event; }

    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }

    public String getProtocol() { return protocol; }
    public void setProtocol(String protocol) { this.protocol = protocol; }

    public String getFrom() { return from; }
    public void setFrom(String from) { this.from = from; }

    public String getTo() { return to; }
    public void setTo(String to) { this.to = to; }

    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }

    public Long getFrequencyHz() { return frequencyHz; }
    public void setFrequencyHz(Long frequencyHz) { this.frequencyHz = frequencyHz; }

    public Long getTimeStart() { return timeStart; }
    public void setTimeStart(Long timeStart) { this.timeStart = timeStart; }

    public Long getTimeEnd() { return timeEnd; }
    public void setTimeEnd(Long timeEnd) { this.timeEnd = timeEnd; }

    public Long getDuration() { return duration; }
    public void setDuration(Long duration) { this.duration = duration; }

    public Integer getTimeslot() { return timeslot; }
    public void setTimeslot(Integer timeslot) { this.timeslot = timeslot; }

    @Override
    public String toString()
    {
        return "CallDTO{" +
                "channelUuid='" + channelUuid + '\'' +
                ", channelName='" + channelName + '\'' +
                ", event='" + event + '\'' +
                ", eventType='" + eventType + '\'' +
                ", protocol='" + protocol + '\'' +
                ", from='" + from + '\'' +
                ", to='" + to + '\'' +
                ", details='" + details + '\'' +
                ", frequencyHz=" + frequencyHz +
                ", timeslot=" + timeslot +
                ", timeStart=" + timeStart +
                ", timeEnd=" + timeEnd +
                ", duration=" + duration +
                '}';
    }
}
