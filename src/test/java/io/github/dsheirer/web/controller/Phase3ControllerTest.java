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
import io.github.dsheirer.web.dto.MessageHistoryDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.ChannelService;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Standalone controller tests for Phase 3 history endpoints.
 */
class Phase3ControllerTest
{
    private ChannelService mMockChannelService;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockChannelService = mock(ChannelService.class);
        MutationRateLimiter mockRateLimiter = mock(MutationRateLimiter.class);
        when(mockRateLimiter.tryAcquire(any())).thenReturn(true);
        mMvc = MockMvcBuilders
                .standaloneSetup(new ChannelController(mMockChannelService, mockRateLimiter))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void getDecodeEventHistory_returnsChannelHistory() throws Exception
    {
        DecodeEventDTO dto = new DecodeEventDTO();
        dto.setChannelUuid("channel-1");
        dto.setChannelName("Dispatch");
        dto.setFrequencyHz(851_012_500L);
        dto.setTimeStart(1_234_567_890L);
        dto.setEventType("CALL_GROUP");
        dto.setFrom("1201");
        dto.setTo("Fire Dispatch");
        dto.setDetails("Unit voice grant");

        when(mMockChannelService.getDecodeEventHistory("channel-1")).thenReturn(List.of(dto));

        mMvc.perform(get("/api/v1/channels/uuid/channel-1/events").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].channelUuid").value("channel-1"))
                .andExpect(jsonPath("$[0].channelName").value("Dispatch"))
                .andExpect(jsonPath("$[0].frequencyHz").value(851012500L))
                .andExpect(jsonPath("$[0].timeStart").value(1_234_567_890L))
                .andExpect(jsonPath("$[0].eventType").value("CALL_GROUP"))
                .andExpect(jsonPath("$[0].from").value("1201"))
                .andExpect(jsonPath("$[0].to").value("Fire Dispatch"))
                .andExpect(jsonPath("$[0].details").value("Unit voice grant"));
    }

    @Test
    void getMessageHistory_returnsDecodedMessages() throws Exception
    {
        MessageHistoryDTO dto = new MessageHistoryDTO();
        dto.setTimestamp(1_234_567_890L);
        dto.setProtocol("APCO25");
        dto.setValid(true);
        dto.setTimeslot(1);
        dto.setSummary("TSBK OSP GROUP VOICE CHANNEL GRANT");
        dto.setIdentifiers(List.of("FROM:1201", "TO:Fire Dispatch"));

        when(mMockChannelService.getMessageHistory("channel-1")).thenReturn(List.of(dto));

        mMvc.perform(get("/api/v1/channels/uuid/channel-1/messages").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].timestamp").value(1_234_567_890L))
                .andExpect(jsonPath("$[0].protocol").value("APCO25"))
                .andExpect(jsonPath("$[0].valid").value(true))
                .andExpect(jsonPath("$[0].timeslot").value(1))
                .andExpect(jsonPath("$[0].summary").value("TSBK OSP GROUP VOICE CHANNEL GRANT"))
                .andExpect(jsonPath("$[0].identifiers[0]").value("FROM:1201"))
                .andExpect(jsonPath("$[0].identifiers[1]").value("TO:Fire Dispatch"));
    }

    @Test
    void getDecodeEventHistory_emptyList_returnsOkWithEmptyArray() throws Exception
    {
        when(mMockChannelService.getDecodeEventHistory("channel-1")).thenReturn(List.of());

        mMvc.perform(get("/api/v1/channels/uuid/channel-1/events").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getMessageHistory_emptyList_returnsOkWithEmptyArray() throws Exception
    {
        when(mMockChannelService.getMessageHistory("channel-1")).thenReturn(List.of());

        mMvc.perform(get("/api/v1/channels/uuid/channel-1/messages").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getDecodeEventHistory_channelNotFound_returns404() throws Exception
    {
        when(mMockChannelService.getDecodeEventHistory("missing-uuid"))
                .thenThrow(new NoSuchElementException("Channel not found: missing-uuid"));

        mMvc.perform(get("/api/v1/channels/uuid/missing-uuid/events").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Channel not found: missing-uuid"))
                .andExpect(jsonPath("$.type").value("urn:sdrtrunk:error:not-found"));
    }

    @Test
    void getMessageHistory_channelNotFound_returns404() throws Exception
    {
        when(mMockChannelService.getMessageHistory("missing-uuid"))
                .thenThrow(new NoSuchElementException("Channel not found: missing-uuid"));

        mMvc.perform(get("/api/v1/channels/uuid/missing-uuid/messages").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Channel not found: missing-uuid"))
                .andExpect(jsonPath("$.type").value("urn:sdrtrunk:error:not-found"));
    }
}
