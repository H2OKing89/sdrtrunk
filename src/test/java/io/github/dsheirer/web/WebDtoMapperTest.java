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
 * *****************************************************************************
 */

package io.github.dsheirer.web;

import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.module.decode.event.DecodeEventType;
import io.github.dsheirer.module.decode.event.IDecodeEvent;
import io.github.dsheirer.web.dto.CallDTO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WebDtoMapperTest
{
    @Test
    void toBroadcastStateDto_rejectsNullConfiguredBroadcast()
    {
        assertThrows(NullPointerException.class, () -> WebDtoMapper.toBroadcastStateDTO(null));
    }

    @Test
    void callDto_defaultsNullableTimeFieldsToNull()
    {
        CallDTO dto = new CallDTO();

        assertNull(dto.getTimeStart());
        assertNull(dto.getTimeEnd());
        assertNull(dto.getDuration());
        assertNull(dto.getTimeslot());
    }

    @Test
    void toCallDto_boxesPrimitiveTimeFields()
    {
        Channel channel = mock(Channel.class);
        when(channel.getUuid()).thenReturn("channel-1");
        when(channel.getName()).thenReturn("Channel 1");

        IDecodeEvent event = mock(IDecodeEvent.class);
        when(event.getTimeStart()).thenReturn(100L);
        when(event.getTimeEnd()).thenReturn(160L);
        when(event.getDuration()).thenReturn(60L);
        when(event.getEventType()).thenReturn(DecodeEventType.CALL_IN_PROGRESS);
        when(event.getDetails()).thenReturn("voice call");
        when(event.getTimeslot()).thenReturn(2);

        CallDTO dto = WebDtoMapper.toCallDTO(channel, event);

        assertEquals(Long.valueOf(100L), dto.getTimeStart());
        assertEquals(Long.valueOf(160L), dto.getTimeEnd());
        assertEquals(Long.valueOf(60L), dto.getDuration());
        assertEquals(Integer.valueOf(2), dto.getTimeslot());
        // The expected lifecycle event value comes from WebDtoMapper.callLifecycleEvent().
        assertEquals("call.updated", dto.getEvent());
        assertEquals("channel-1", dto.getChannelUuid());
        assertEquals("Channel 1", dto.getChannelName());
    }

    @Test
    void toCallDto_usesPrefixedChannelIdWhenUuidMissing()
    {
        Channel channel = mock(Channel.class);
        when(channel.getUuid()).thenReturn(null);
        when(channel.getChannelID()).thenReturn(42);

        IDecodeEvent event = mock(IDecodeEvent.class);
        when(event.getEventType()).thenReturn(DecodeEventType.CALL_IN_PROGRESS);

        CallDTO dto = WebDtoMapper.toCallDTO(channel, event);

        assertEquals("id:42", dto.getChannelUuid());
    }

    @Test
    void toCallDto_mapsCallStartTypeToStarted()
    {
        IDecodeEvent event = mock(IDecodeEvent.class);
        when(event.getEventType()).thenReturn(DecodeEventType.CALL);

        CallDTO dto = WebDtoMapper.toCallDTO(null, event);

        assertEquals("call.started", dto.getEvent());
    }

    @Test
    void toCallDto_mapsCallEndTypeToEnded()
    {
        IDecodeEvent event = mock(IDecodeEvent.class);
        when(event.getEventType()).thenReturn(DecodeEventType.CALL_END);

        CallDTO dto = WebDtoMapper.toCallDTO(null, event);

        assertEquals("call.ended", dto.getEvent());
    }
}