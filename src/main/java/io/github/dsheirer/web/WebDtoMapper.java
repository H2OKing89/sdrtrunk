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

package io.github.dsheirer.web;

import io.github.dsheirer.audio.broadcast.ConfiguredBroadcast;
import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.controller.channel.ChannelEvent;
import io.github.dsheirer.identifier.Role;
import io.github.dsheirer.message.IMessage;
import io.github.dsheirer.module.decode.event.DecodeEventType;
import io.github.dsheirer.module.decode.event.IDecodeEvent;
import io.github.dsheirer.web.dto.BroadcastStateDTO;
import io.github.dsheirer.web.dto.CallDTO;
import io.github.dsheirer.web.dto.ChannelStateDTO;
import io.github.dsheirer.web.dto.DecodeEventDTO;
import io.github.dsheirer.web.dto.MessageHistoryDTO;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared domain-to-web DTO mapping helpers for the web platform.
 */
public final class WebDtoMapper
{
    private static final Logger LOGGER = LoggerFactory.getLogger(WebDtoMapper.class);

    private WebDtoMapper()
    {
    }

    public static String channelKey(Channel channel)
    {
        if(channel == null)
        {
            return null;
        }

        return channel.getUuid() != null ? channel.getUuid() : "id:" + channel.getChannelID();
    }

    /**
     * Maps a {@link ChannelEvent} to a {@link ChannelStateDTO}.
     *
     * @return the mapped DTO, or {@code null} if {@code event} or its channel is {@code null}.
     */
    @jakarta.annotation.Nullable
    public static ChannelStateDTO toChannelStateDTO(ChannelEvent event)
    {
        if(event == null || event.getChannel() == null)
        {
            return null;
        }
        Channel channel = event.getChannel();
        ChannelStateDTO dto = new ChannelStateDTO();
        dto.setUuid(channelKey(channel));
        dto.setName(channel.getName());
        dto.setProcessing(channel.isProcessing());
        dto.setEvent(event.getEvent().name());
        return dto;
    }

    /**
     * Maps an {@link IDecodeEvent} to a {@link DecodeEventDTO}.
     *
     * @param channel optional channel associated with the event; when {@code null},
     * {@link #channelKey(Channel)} returns {@code null} and {@link DecodeEventDTO#getChannelUuid()}
     * is left {@code null}
     * @param event decode event to map; must not be {@code null}
     */
    public static DecodeEventDTO toDecodeEventDTO(@jakarta.annotation.Nullable Channel channel, IDecodeEvent event)
    {
        Objects.requireNonNull(event, "event must not be null");

        DecodeEventDTO dto = new DecodeEventDTO();
        dto.setChannelUuid(channelKey(channel));
        dto.setChannelName(channel != null ? channel.getName() : null);
        dto.setTimeStart(event.getTimeStart());
        dto.setTimeEnd(event.getTimeEnd());
        dto.setDuration(event.getDuration());
        dto.setEventType(event.getEventType() != null ? event.getEventType().name() : null);
        dto.setProtocol(event.getProtocol() != null ? event.getProtocol().name() : null);
        dto.setDetails(event.getDetails());
        dto.setTimeslot(event.getTimeslot());

        if(event.getChannelDescriptor() != null)
        {
            dto.setFrequencyHz(event.getChannelDescriptor().getDownlinkFrequency());
        }

        var ids = event.getIdentifierCollection();
        if(ids != null)
        {
            var fromList = ids.getIdentifiers(Role.FROM);
            if(!fromList.isEmpty())
            {
                dto.setFrom(fromList.stream().map(Object::toString).collect(Collectors.joining(", ")));
            }

            var toList = ids.getIdentifiers(Role.TO);
            if(!toList.isEmpty())
            {
                dto.setTo(toList.stream().map(Object::toString).collect(Collectors.joining(", ")));
            }
        }

        return dto;
    }

    public static boolean isCallEvent(IDecodeEvent event)
    {
        if(event == null)
        {
            return false;
        }

        DecodeEventType eventType = event.getEventType();
        return eventType != null && (DecodeEventType.VOICE_CALLS.contains(eventType)
                || DecodeEventType.VOICE_CALLS_ENCRYPTED.contains(eventType)
                || eventType == DecodeEventType.CALL_IN_PROGRESS);
    }

    public static CallDTO toCallDTO(Channel channel, IDecodeEvent event)
    {
        if(event == null)
        {
            return null;
        }

        DecodeEventDTO source = toDecodeEventDTO(channel, event);
        CallDTO dto = new CallDTO();
        dto.setChannelUuid(source.getChannelUuid());
        dto.setChannelName(source.getChannelName());
        dto.setEvent(callLifecycleEvent(event.getEventType()));
        dto.setEventType(source.getEventType());
        dto.setProtocol(source.getProtocol());
        dto.setFrom(source.getFrom());
        dto.setTo(source.getTo());
        dto.setDetails(source.getDetails());
        dto.setFrequencyHz(source.getFrequencyHz());
        dto.setTimeStart(source.getTimeStart());
        dto.setTimeEnd(source.getTimeEnd());
        dto.setDuration(source.getDuration());
        dto.setTimeslot(source.getTimeslot());
        return dto;
    }

    private static String callLifecycleEvent(DecodeEventType type)
    {
        if(type == null)
        {
            LOGGER.debug("Null DecodeEventType encountered while mapping call lifecycle event");
            return "call.unknown";
        }

        return switch(type)
        {
            case CALL_END, CALL_TIMEOUT -> "call.ended";
            case CALL_IN_PROGRESS -> "call.updated";
            case CALL,
                 CALL_ENCRYPTED,
                 CALL_GROUP,
                 CALL_GROUP_ENCRYPTED,
                 CALL_PATCH_GROUP,
                 CALL_PATCH_GROUP_ENCRYPTED,
                 CALL_ALERT,
                 CALL_DETECT,
                 CALL_DO_NOT_MONITOR,
                 CALL_INTERCONNECT,
                 CALL_INTERCONNECT_ENCRYPTED,
                 CALL_UNIQUE_ID,
                 CALL_UNIT_TO_UNIT,
                 CALL_UNIT_TO_UNIT_ENCRYPTED,
                 CALL_NO_TUNER -> "call.started";
            default -> {
                LOGGER.debug("Unexpected DecodeEventType '{}' while mapping call lifecycle event", type);
                yield "call.unknown";
            }
        };
    }

    public static MessageHistoryDTO toMessageHistoryDTO(IMessage message)
    {
        Objects.requireNonNull(message, "message must not be null");
        MessageHistoryDTO dto = new MessageHistoryDTO();
        dto.setTimestamp(message.getTimestamp());
        dto.setProtocol(message.getProtocol() != null ? message.getProtocol().name() : null);
        dto.setValid(message.isValid());
        dto.setTimeslot(message.getTimeslot());
        dto.setSummary(String.valueOf(message));
        List<?> ids = message.getIdentifiers();
        dto.setIdentifiers(ids != null ? ids.stream().filter(Objects::nonNull).map(String::valueOf).toList() : Collections.emptyList());
        return dto;
    }

    public static BroadcastStateDTO toBroadcastStateDTO(ConfiguredBroadcast configuredBroadcast)
    {
        Objects.requireNonNull(configuredBroadcast, "configuredBroadcast must not be null");
        BroadcastStateDTO dto = new BroadcastStateDTO();
        var configuration = configuredBroadcast.getBroadcastConfiguration();
        var currentState = configuredBroadcast.broadcastStateProperty().get();
        var lastBadState = configuredBroadcast.lastBadBroadcastStateProperty().get();
        dto.setId(configuration.getUuid());
        dto.setName(configuration.getName());
        dto.setType(configuration.getBroadcastServerType().name());
        dto.setEnabled(configuration.isEnabled());
        dto.setState(currentState != null ? currentState.name() : null);
        dto.setLastBadState(lastBadState != null ? lastBadState.name() : null);

        if(configuredBroadcast.hasAudioBroadcaster())
        {
            var broadcaster = configuredBroadcast.getAudioBroadcaster();
            dto.setQueueSize(broadcaster.getAudioQueueSize());
            dto.setStreamedCount(broadcaster.getStreamedAudioCount());
            dto.setAgedOffCount(broadcaster.getAgedOffAudioCount());
            dto.setErrorCount(broadcaster.getAudioErrorCount());
        }

        return dto;
    }
}
