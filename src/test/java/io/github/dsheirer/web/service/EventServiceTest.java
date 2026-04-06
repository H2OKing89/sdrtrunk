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
import io.github.dsheirer.module.decode.event.DecodeEventHistory;
import io.github.dsheirer.module.decode.event.DecodeEventType;
import io.github.dsheirer.module.decode.event.IDecodeEvent;
import io.github.dsheirer.protocol.Protocol;
import io.github.dsheirer.web.dto.DecodeEventDTO;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EventServiceTest
{
    @Test
    void getEvents_aggregatesSortsAndFiltersRetainedHistory()
    {
        ChannelProcessingManager processingManager = mock(ChannelProcessingManager.class);
        ProcessingChain dispatchChain = mock(ProcessingChain.class);
        ProcessingChain emsChain = mock(ProcessingChain.class);
        DecodeEventHistory dispatchHistory = mock(DecodeEventHistory.class);
        DecodeEventHistory emsHistory = mock(DecodeEventHistory.class);

        Channel dispatch = new Channel("Fire Dispatch");
        dispatch.setUuid("00000000-0000-0000-0000-000000000301");

        Channel ems = new Channel("EMS Ops");
        ems.setUuid("00000000-0000-0000-0000-000000000302");

        IDecodeEvent earlyCall = decodeEvent(1_000L, DecodeEventType.CALL_GROUP, Protocol.APCO25, "Dispatch voice");
        IDecodeEvent laterData = decodeEvent(2_000L, DecodeEventType.DATA_PACKET, Protocol.DMR, "Telemetry burst");

        when(dispatchChain.getDecodeEventHistory()).thenReturn(dispatchHistory);
        when(emsChain.getDecodeEventHistory()).thenReturn(emsHistory);
        when(dispatchHistory.getItems()).thenReturn(List.of(earlyCall));
        when(emsHistory.getItems()).thenReturn(List.of(laterData));
        when(processingManager.getProcessingChainsSnapshot()).thenReturn(Map.of(dispatch, dispatchChain, ems, emsChain));

        EventService service = new EventService(processingManager);

        List<DecodeEventDTO> aggregated = service.getEvents(null, null, null, null);

        assertEquals(List.of("00000000-0000-0000-0000-000000000302", "00000000-0000-0000-0000-000000000301"),
                aggregated.stream().map(DecodeEventDTO::getChannelUuid).toList());

        List<DecodeEventDTO> filtered = service.getEvents("dispatch", "apco25", "call_group", 500L);

        assertEquals(1, filtered.size());
        assertEquals("00000000-0000-0000-0000-000000000301", filtered.get(0).getChannelUuid());
        assertEquals("CALL_GROUP", filtered.get(0).getEventType());
        assertEquals("APCO25", filtered.get(0).getProtocol());
    }

    private static IDecodeEvent decodeEvent(long timeStart,
                                            DecodeEventType eventType,
                                            Protocol protocol,
                                            String details)
    {
        IDecodeEvent decodeEvent = mock(IDecodeEvent.class);
        when(decodeEvent.getTimeStart()).thenReturn(timeStart);
        when(decodeEvent.getTimeEnd()).thenReturn(timeStart + 100L);
        when(decodeEvent.getDuration()).thenReturn(100L);
        when(decodeEvent.getEventType()).thenReturn(eventType);
        when(decodeEvent.getProtocol()).thenReturn(protocol);
        when(decodeEvent.getDetails()).thenReturn(details);
        when(decodeEvent.getTimeslot()).thenReturn(1);
        return decodeEvent;
    }
}