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

package io.github.dsheirer.web.controller;

import io.github.dsheirer.web.dto.DecodeEventDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.service.EventService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EventControllerTest
{
    private EventService mMockEventService;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockEventService = mock(EventService.class);
        mMvc = MockMvcBuilders
                .standaloneSetup(new EventController(mMockEventService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void getEvents_returnsFilteredRetainedHistory() throws Exception
    {
        DecodeEventDTO dto = new DecodeEventDTO();
        dto.setChannelUuid("channel-1");
        dto.setChannelName("Dispatch");
        dto.setTimeStart(1_234_567_890L);
        dto.setEventType("CALL_GROUP");
        dto.setProtocol("APCO25");
        dto.setFrom("1201");
        dto.setTo("Fire Dispatch");
        dto.setDetails("Unit voice grant");

        when(mMockEventService.getEvents("dispatch", "APCO25", "CALL_GROUP", 1_234_000_000L))
                .thenReturn(List.of(dto));

        mMvc.perform(get("/api/v1/events")
                        .param("channel", "dispatch")
                        .param("protocol", "APCO25")
                        .param("type", "CALL_GROUP")
                        .param("since", "1234000000")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].channelUuid").value("channel-1"))
                .andExpect(jsonPath("$[0].channelName").value("Dispatch"))
                .andExpect(jsonPath("$[0].timeStart").value(1_234_567_890L))
                .andExpect(jsonPath("$[0].eventType").value("CALL_GROUP"))
                .andExpect(jsonPath("$[0].protocol").value("APCO25"));
    }

    @Test
    void getEvents_withoutFilters_returnsEmptyArray() throws Exception
    {
        when(mMockEventService.getEvents(null, null, null, null)).thenReturn(List.of());

        mMvc.perform(get("/api/v1/events").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getEvents_negativeOffset_returns422() throws Exception
    {
        mMvc.perform(get("/api/v1/events")
                        .param("offset", "-1")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail").value("offset must be non-negative"));
    }
}