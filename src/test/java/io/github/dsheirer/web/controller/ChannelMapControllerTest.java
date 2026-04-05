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

package io.github.dsheirer.web.controller;

import io.github.dsheirer.web.dto.ChannelMapDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.ChannelMapService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChannelMapControllerTest
{
    private ChannelMapService mMockChannelMapService;
    private MutationRateLimiter mMockMutationRateLimiter;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockChannelMapService = mock(ChannelMapService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        mMvc = MockMvcBuilders
                .standaloneSetup(new ChannelMapController(mMockChannelMapService, mMockMutationRateLimiter))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createChannelMap_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);
        mMvc.perform(post("/api/v1/channel-maps")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Metro","ranges":[]}
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockChannelMapService);
    }

    @Test
    void updateChannelMap_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);
        mMvc.perform(put("/api/v1/channel-maps/map-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Metro","ranges":[]}
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockChannelMapService);
    }

    @Test
    void deleteChannelMap_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);
        mMvc.perform(delete("/api/v1/channel-maps/map-1"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockChannelMapService);
    }

    @Test
    void createChannelMap_returns201_whenSuccessful() throws Exception
    {
        ChannelMapDTO created = new ChannelMapDTO("map-uuid", "Metro", List.of());
        when(mMockChannelMapService.createChannelMap(any())).thenReturn(created);

        mMvc.perform(post("/api/v1/channel-maps")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Metro","ranges":[]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("map-uuid"))
                .andExpect(jsonPath("$.name").value("Metro"));

        verify(mMockChannelMapService).createChannelMap(any());
    }

    @Test
    void updateChannelMap_returns200_whenSuccessful() throws Exception
    {
        ChannelMapDTO updated = new ChannelMapDTO("map-1", "Metro Updated", List.of());
        when(mMockChannelMapService.updateChannelMap(eq("map-1"), any())).thenReturn(Optional.of(updated));

        mMvc.perform(put("/api/v1/channel-maps/map-1")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Metro Updated","ranges":[]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Metro Updated"));

        verify(mMockChannelMapService).updateChannelMap(eq("map-1"), any());
    }

    @Test
    void updateChannelMap_returns404_whenNotFound() throws Exception
    {
        when(mMockChannelMapService.updateChannelMap(eq("missing-map"), any()))
                .thenReturn(Optional.empty());

        mMvc.perform(put("/api/v1/channel-maps/missing-map")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Metro Updated","ranges":[]}
                                """))
                .andExpect(status().isNotFound());

        verify(mMockChannelMapService).updateChannelMap(eq("missing-map"), any());
    }

    @Test
    void deleteChannelMap_returns204_whenSuccessful() throws Exception
    {
        when(mMockChannelMapService.deleteChannelMap(eq("map-1"))).thenReturn(true);

        mMvc.perform(delete("/api/v1/channel-maps/map-1"))
                .andExpect(status().isNoContent());

        verify(mMockChannelMapService).deleteChannelMap(eq("map-1"));
    }

    @Test
    void deleteChannelMap_returns404_whenNotFound() throws Exception
    {
        when(mMockChannelMapService.deleteChannelMap("nonexistent")).thenReturn(false);

        mMvc.perform(delete("/api/v1/channel-maps/nonexistent"))
                .andExpect(status().isNotFound());

        verify(mMockChannelMapService).deleteChannelMap("nonexistent");
    }
}