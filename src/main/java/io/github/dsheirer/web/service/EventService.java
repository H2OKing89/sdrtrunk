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

package io.github.dsheirer.web.service;

import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.module.ProcessingChain;
import io.github.dsheirer.module.decode.event.IDecodeEvent;
import io.github.dsheirer.web.WebDtoMapper;
import io.github.dsheirer.web.dto.DecodeEventDTO;
import jakarta.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Aggregates retained decode-event history across all active processing chains.
 */
public class EventService
{
    private static final Comparator<DecodeEventDTO> EVENT_ORDER =
            Comparator.comparingLong(EventService::sortTime).reversed()
                    .thenComparing(DecodeEventDTO::getChannelName,
                            Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                    .thenComparing(DecodeEventDTO::getEventType,
                            Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));

    private final ChannelProcessingManager mChannelProcessingManager;

    public EventService(ChannelProcessingManager channelProcessingManager)
    {
        mChannelProcessingManager = channelProcessingManager;
    }

    /**
     * Returns retained decode events across all active processing chains.
     *
     * @param channel optional channel UUID/name filter
     * @param protocol optional protocol enum-name filter
     * @param type optional decode-event enum-name filter
     * @param since optional inclusive epoch-millis lower bound for event start time
     */
    public List<DecodeEventDTO> getEvents(@Nullable String channel,
                                          @Nullable String protocol,
                                          @Nullable String type,
                                          @Nullable Long since)
    {
        String channelFilter = normalize(channel);
        String protocolFilter = normalize(protocol);
        String typeFilter = normalize(type);

        return mChannelProcessingManager.getProcessingChainsSnapshot().entrySet().stream()
                .flatMap(entry -> streamRetainedEvents(entry.getKey(), entry.getValue()))
                .filter(dto -> matchesChannel(dto, channelFilter))
                .filter(dto -> matchesExact(dto.getProtocol(), protocolFilter))
                .filter(dto -> matchesExact(dto.getEventType(), typeFilter))
                .filter(dto -> matchesSince(dto, since))
                .sorted(EVENT_ORDER)
                .toList();
    }

    private static Stream<DecodeEventDTO> streamRetainedEvents(Channel channel, @Nullable ProcessingChain processingChain)
    {
        if(processingChain == null || processingChain.getDecodeEventHistory() == null)
        {
            return Stream.empty();
        }

        List<IDecodeEvent> retainedEvents = processingChain.getDecodeEventHistory().getItems();

        if(retainedEvents.isEmpty())
        {
            return Stream.empty();
        }

        return retainedEvents.stream().map(event -> WebDtoMapper.toDecodeEventDTO(channel, event));
    }

    private static boolean matchesChannel(DecodeEventDTO dto, @Nullable String channelFilter)
    {
        if(channelFilter == null)
        {
            return true;
        }

        return containsIgnoreCase(dto.getChannelUuid(), channelFilter)
                || containsIgnoreCase(dto.getChannelName(), channelFilter);
    }

    private static boolean matchesExact(@Nullable String value, @Nullable String filter)
    {
        return filter == null || (value != null && value.equalsIgnoreCase(filter));
    }

    private static boolean matchesSince(DecodeEventDTO dto, @Nullable Long since)
    {
        return since == null || (dto.getTimeStart() != null && dto.getTimeStart() >= since);
    }

    private static boolean containsIgnoreCase(@Nullable String value, String filter)
    {
        return value != null && value.toLowerCase(Locale.ROOT).contains(filter);
    }

    private static @Nullable String normalize(@Nullable String value)
    {
        if(value == null)
        {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    private static long sortTime(DecodeEventDTO dto)
    {
        return Objects.requireNonNullElse(dto.getTimeStart(), Long.MIN_VALUE);
    }
}