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

import io.github.dsheirer.web.dto.ChannelDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.ChannelService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChannelControllerTest
{
    private ChannelService mMockChannelService;
    private MutationRateLimiter mMockMutationRateLimiter;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockChannelService = mock(ChannelService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        mMvc = MockMvcBuilders
                .standaloneSetup(new ChannelController(mMockChannelService, mMockMutationRateLimiter))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createChannel_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/channels")
                        .contentType("application/json")
                        .content("""
                                {
                                  "name": "Dispatch",
                                  "system": "Test System",
                                  "site": "Test Site",
                                  "aliasListName": "Aliases",
                                  "frequencyHz": 851012500,
                                  "decoderType": "P25_PHASE1",
                                  "decoderConfig": {},
                                  "auxiliaryDecoders": [],
                                  "recordingTypes": [],
                                  "eventLogTypes": [],
                                  "autoStart": false
                                }
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockChannelService);
    }

    @Test
    void updateChannel_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(put("/api/v1/channels/channel-1")
                        .contentType("application/json")
                        .content("""
                                {
                                  "name": "Dispatch",
                                  "system": "Test System",
                                  "site": "Test Site",
                                  "aliasListName": "Aliases",
                                  "frequencyHz": 851012500,
                                  "decoderType": "P25_PHASE1",
                                  "decoderConfig": {},
                                  "auxiliaryDecoders": [],
                                  "recordingTypes": [],
                                  "eventLogTypes": [],
                                  "autoStart": false
                                }
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockChannelService);
    }

    @Test
    void deleteChannel_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(delete("/api/v1/channels/channel-1"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockChannelService);
    }

    @Test
    void startChannel_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/channels/channel-1/start"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockChannelService);
    }

    @Test
    void stopChannel_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/channels/channel-1/stop"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockChannelService);
    }

        @Test
        void cloneChannel_returns429_whenRateLimited() throws Exception
        {
                when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

                mMvc.perform(post("/api/v1/channels/channel-1/clone"))
                                .andExpect(status().isTooManyRequests());

                verifyNoInteractions(mMockChannelService);
        }

    @Test
    void createChannel_returns201_whenAllowed() throws Exception
    {
        ChannelDTO channel = new ChannelDTO(1, "channel-1", "Dispatch",
                "Test System", "Test Site", "Aliases", "P25 Phase 1", List.of(851_012_500L), false, false);
        when(mMockChannelService.createChannel(any())).thenReturn(channel);

        mMvc.perform(post("/api/v1/channels")
                        .contentType("application/json")
                        .content("""
                                {
                                  "name": "Dispatch",
                                  "system": "Test System",
                                  "site": "Test Site",
                                  "aliasListName": "Aliases",
                                  "frequencyHz": 851012500,
                                  "decoderType": "P25_PHASE1",
                                  "decoderConfig": {},
                                  "auxiliaryDecoders": [],
                                  "recordingTypes": [],
                                  "eventLogTypes": [],
                                  "autoStart": false
                                }
                                """))
                .andExpect(status().isCreated());

        verify(mMockChannelService, times(1)).createChannel(any());
    }

    @Test
    void updateChannel_returns200_whenAllowed() throws Exception
    {
        ChannelDTO channel = new ChannelDTO(1, "channel-1", "Dispatch",
                "Test System", "Test Site", "Aliases", "P25 Phase 1", List.of(851_012_500L), false, false);
        when(mMockChannelService.updateChannel(eq("channel-1"), any())).thenReturn(Optional.of(channel));

        mMvc.perform(put("/api/v1/channels/channel-1")
                        .contentType("application/json")
                        .content("""
                                {
                                  "name": "Dispatch",
                                  "system": "Test System",
                                  "site": "Test Site",
                                  "aliasListName": "Aliases",
                                  "frequencyHz": 851012500,
                                  "decoderType": "P25_PHASE1",
                                  "decoderConfig": {},
                                  "auxiliaryDecoders": [],
                                  "recordingTypes": [],
                                  "eventLogTypes": [],
                                  "autoStart": false
                                }
                                """))
                .andExpect(status().isOk());

        verify(mMockChannelService, times(1)).updateChannel(eq("channel-1"), any());
    }

    @Test
    void deleteChannel_returns204_whenAllowed() throws Exception
    {
        when(mMockChannelService.deleteChannel("channel-1")).thenReturn(true);

        mMvc.perform(delete("/api/v1/channels/channel-1"))
                .andExpect(status().isNoContent());

                verify(mMockChannelService, times(1)).deleteChannel("channel-1");
    }

    @Test
    void stopChannel_returns200_whenAllowed() throws Exception
    {
        ChannelDTO channel = new ChannelDTO(1, "channel-1", "Dispatch",
                "Test System", "Test Site", "Aliases", "P25 Phase 1", List.of(851_012_500L), false, false);
        when(mMockChannelService.stopChannel("channel-1")).thenReturn(Optional.of(channel));

        mMvc.perform(post("/api/v1/channels/channel-1/stop"))
                .andExpect(status().isOk());

        verify(mMockChannelService, times(1)).stopChannel(eq("channel-1"));
    }

        @Test
        void stopChannel_returns404_whenNotFound() throws Exception
        {
                when(mMockChannelService.stopChannel("channel-1")).thenReturn(Optional.empty());

                mMvc.perform(post("/api/v1/channels/channel-1/stop"))
                                .andExpect(status().isNotFound());

                verify(mMockChannelService, times(1)).stopChannel(eq("channel-1"));
        }

    @Test
    void startChannel_returns200_whenAllowed() throws Exception
    {
        ChannelDTO channel = new ChannelDTO(1, "channel-1", "Dispatch",
                "Test System", "Test Site", "Aliases", "P25 Phase 1", List.of(851_012_500L), true, false);
        when(mMockChannelService.startChannel("channel-1")).thenReturn(Optional.of(channel));

        mMvc.perform(post("/api/v1/channels/channel-1/start"))
            .andExpect(status().isOk());

        verify(mMockChannelService, times(1)).startChannel(eq("channel-1"));
    }

    @Test
    void startChannel_returns404_whenNotFound() throws Exception
    {
        when(mMockChannelService.startChannel("channel-1")).thenReturn(Optional.empty());

        mMvc.perform(post("/api/v1/channels/channel-1/start"))
                .andExpect(status().isNotFound());

        verify(mMockChannelService, times(1)).startChannel(eq("channel-1"));
    }

        @Test
        void cloneChannel_returns201_whenAllowed() throws Exception
        {
                ChannelDTO channel = new ChannelDTO(2, "channel-2", "Dispatch Copy",
                                "Test System", "Test Site", "Aliases", "P25 Phase 1", List.of(851_012_500L), false, false);
                when(mMockChannelService.cloneChannel("channel-1")).thenReturn(Optional.of(channel));

                mMvc.perform(post("/api/v1/channels/channel-1/clone"))
                                .andExpect(status().isCreated());

                verify(mMockChannelService, times(1)).cloneChannel(eq("channel-1"));
        }

        @Test
        void cloneChannel_returns404_whenNotFound() throws Exception
        {
                when(mMockChannelService.cloneChannel("channel-1")).thenReturn(Optional.empty());

                mMvc.perform(post("/api/v1/channels/channel-1/clone"))
                                .andExpect(status().isNotFound());

                verify(mMockChannelService, times(1)).cloneChannel(eq("channel-1"));
        }
}