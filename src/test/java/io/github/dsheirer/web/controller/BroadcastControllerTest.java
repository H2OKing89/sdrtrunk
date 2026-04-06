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

import io.github.dsheirer.web.dto.BroadcastConfigDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.BroadcastService;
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

class BroadcastControllerTest
{
    private BroadcastService mMockBroadcastService;
    private MutationRateLimiter mMockMutationRateLimiter;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockBroadcastService = mock(BroadcastService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        mMvc = MockMvcBuilders
                .standaloneSetup(new BroadcastController(mMockBroadcastService, mMockMutationRateLimiter))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createBroadcastConfig_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/broadcasts")
                        .contentType("application/json")
                        .content("""
                                {
                                  "name": "Icecast",
                                  "type": "ICECAST_HTTP",
                                  "host": "localhost",
                                  "port": 8000,
                                  "enabled": true
                                }
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockBroadcastService);
    }

    @Test
    void updateBroadcastConfig_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(put("/api/v1/broadcasts/bc-001")
                        .contentType("application/json")
                        .content("""
                                {
                                  "name": "Icecast",
                                  "type": "ICECAST_HTTP",
                                  "host": "localhost",
                                  "port": 8000,
                                  "enabled": true
                                }
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockBroadcastService);
    }

    @Test
    void deleteBroadcastConfig_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(delete("/api/v1/broadcasts/bc-001"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockBroadcastService);
    }

    @Test
    void setAliasLists_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(put("/api/v1/broadcasts/bc-001/alias-lists")
                        .contentType("application/json")
                        .content("""
                                {
                                  "aliasListNames": ["EMS"]
                                }
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockBroadcastService);
    }

    @Test
    void updateBroadcastConfig_returns200_whenAllowed() throws Exception
    {
        BroadcastConfigDTO config = new BroadcastConfigDTO();
        config.setId("bc-001");
        config.setName("Icecast");
        config.setType("ICECAST_HTTP");
        when(mMockBroadcastService.updateBroadcastConfig(eq("bc-001"), any()))
                .thenReturn(Optional.of(config));

        mMvc.perform(put("/api/v1/broadcasts/bc-001")
                        .contentType("application/json")
                        .content("""
                                {
                                  "name": "Icecast",
                                  "type": "ICECAST_HTTP",
                                  "host": "localhost",
                                  "port": 8000,
                                  "enabled": true
                                }
                                """))
                .andExpect(status().isOk());

        verify(mMockBroadcastService, times(1)).updateBroadcastConfig(eq("bc-001"), any());
    }

    @Test
    void createBroadcastConfig_returns201_whenAllowed() throws Exception
    {
        BroadcastConfigDTO created = new BroadcastConfigDTO();
        created.setId("bc-new");
        created.setName("Icecast");
        created.setType("ICECAST_HTTP");
        when(mMockBroadcastService.createBroadcastConfig(any())).thenReturn(created);

        mMvc.perform(post("/api/v1/broadcasts")
                        .contentType("application/json")
                        .content("""
                                {
                                  "name": "Icecast",
                                  "type": "ICECAST_HTTP",
                                  "host": "localhost",
                                  "port": 8000,
                                  "enabled": true
                                }
                                """))
                .andExpect(status().isCreated());

        verify(mMockBroadcastService, times(1)).createBroadcastConfig(any());
    }

    @Test
    void deleteBroadcastConfig_returns204_whenAllowed() throws Exception
    {
        when(mMockBroadcastService.deleteBroadcastConfig("bc-001")).thenReturn(true);

        mMvc.perform(delete("/api/v1/broadcasts/bc-001"))
                .andExpect(status().isNoContent());

        verify(mMockBroadcastService, times(1)).deleteBroadcastConfig(eq("bc-001"));
    }

    @Test
    void setAliasLists_returns200_whenAllowed() throws Exception
    {
        when(mMockBroadcastService.setAliasListsForBroadcast(eq("bc-001"), any()))
                .thenReturn(List.of("EMS"));

        mMvc.perform(put("/api/v1/broadcasts/bc-001/alias-lists")
                        .contentType("application/json")
                        .content("""
                                {
                                  "aliasListNames": ["EMS"]
                                }
                                """))
                .andExpect(status().isOk());

        verify(mMockBroadcastService, times(1)).setAliasListsForBroadcast(eq("bc-001"), any());
    }
}