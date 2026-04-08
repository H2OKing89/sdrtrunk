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
import io.github.dsheirer.web.dto.ChannelTypeOptionsDTO;
import io.github.dsheirer.web.dto.SystemInfoDTO;
import io.github.dsheirer.web.dto.SystemResourcesDTO;
import io.github.dsheirer.web.dto.SystemStatusDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.ChannelService;
import io.github.dsheirer.web.service.SystemService;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Standalone MockMvc tests for Phase 1 REST endpoints: system status, system info, and channel list.
 *
 * These tests use Spring's standalone MockMvc to verify controller routing, HTTP status codes, and
 * JSON response shapes without starting a full Spring context or JavaFX environment.
 */
class WebControllerTest
{
    private SystemService mMockSystemService;
    private ChannelService mMockChannelService;
    private MutationRateLimiter mMockMutationRateLimiter;
    private MockMvc mSystemMvc;
    private MockMvc mChannelMvc;

    @BeforeEach
    void setUp()
    {
        mMockSystemService = mock(SystemService.class);
        mMockChannelService = mock(ChannelService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

        mSystemMvc = MockMvcBuilders
                .standaloneSetup(new SystemController(mMockSystemService, mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();

        mChannelMvc = MockMvcBuilders
                .standaloneSetup(new ChannelController(mMockChannelService, mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();
    }

    // ── GET /api/v1/system/status ─────────────────────────────────────────────

    @Test
    void getSystemStatus_returns200WithExpectedFields() throws Exception
    {
        SystemStatusDTO dto = new SystemStatusDTO(3600L, 12.5, 512L, 1024L, 20, 3, 2);
        when(mMockSystemService.getStatus()).thenReturn(dto);

        mSystemMvc.perform(get("/api/v1/system/status")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON_VALUE))
                .andExpect(jsonPath("$.uptimeSeconds").value(3600))
                .andExpect(jsonPath("$.cpuPercent").value(12.5))
                .andExpect(jsonPath("$.heapUsedMb").value(512))
                .andExpect(jsonPath("$.heapTotalMb").value(1024))
                .andExpect(jsonPath("$.threadCount").value(20))
                .andExpect(jsonPath("$.activeChannels").value(3))
                .andExpect(jsonPath("$.activeTuners").value(2));
    }

    // ── GET /api/v1/system/info ───────────────────────────────────────────────

    @Test
    void getSystemInfo_returns200WithVersionField() throws Exception
    {
        SystemInfoDTO dto = new SystemInfoDTO("sdrtrunk-test", "Linux 6.1", "25.0", "Eclipse", 1700000000000L);
        when(mMockSystemService.getInfo()).thenReturn(dto);

        mSystemMvc.perform(get("/api/v1/system/info")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("sdrtrunk-test"))
                .andExpect(jsonPath("$.os").value("Linux 6.1"))
                .andExpect(jsonPath("$.jvm").value("25.0"))
                .andExpect(jsonPath("$.jvmVendor").value("Eclipse"))
                .andExpect(jsonPath("$.startTimeEpochMs").value(1700000000000L));
    }

    @Test
    void getSystemResources_returns200WithExpectedFields() throws Exception
    {
        SystemResourcesDTO dto = new SystemResourcesDTO(18.75, 640L, 2048L, 24);
        when(mMockSystemService.getResources()).thenReturn(dto);

        mSystemMvc.perform(get("/api/v1/system/resources")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON_VALUE))
                .andExpect(jsonPath("$.cpuPercent").value(18.75))
                .andExpect(jsonPath("$.heapUsedMb").value(640))
                .andExpect(jsonPath("$.heapTotalMb").value(2048))
                .andExpect(jsonPath("$.threadCount").value(24));
    }

    // ── POST /api/v1/system/playlist/save ────────────────────────────────────

    @Test
    void savePlaylist_returns204() throws Exception
    {
        mSystemMvc.perform(post("/api/v1/system/playlist/save"))
                .andExpect(status().isNoContent());
        verify(mMockSystemService, times(1)).savePlaylist();
    }

    @Test
    void savePlaylist_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mSystemMvc.perform(post("/api/v1/system/playlist/save"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockSystemService);
    }

    @Test
    void reloadPlaylist_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mSystemMvc.perform(post("/api/v1/system/playlist/reload"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockSystemService);
    }

    @Test
    void reloadPlaylist_returns204_onSuccess() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);
        when(mMockSystemService.reloadPlaylist()).thenReturn(true);

        mSystemMvc.perform(post("/api/v1/system/playlist/reload"))
                .andExpect(status().isNoContent());

        verify(mMockSystemService, times(1)).reloadPlaylist();
    }

    @Test
    void reloadPlaylist_returns409_whenReloadAlreadyInProgress() throws Exception
    {
        when(mMockSystemService.reloadPlaylist()).thenReturn(false);

        mSystemMvc.perform(post("/api/v1/system/playlist/reload"))
                .andExpect(status().isConflict());
    }

    // ── GET /api/v1/channels ─────────────────────────────────────────────────

    @Test
    void getAllChannels_returnsEmptyList() throws Exception
    {
        when(mMockChannelService.getAllChannels()).thenReturn(Collections.emptyList());

        mChannelMvc.perform(get("/api/v1/channels")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON_VALUE))
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getAllChannels_returnsChannelList() throws Exception
    {
        ChannelDTO ch = new ChannelDTO(1, "uuid-abc", "Test Channel",
                "TestSys", "TestSite", "AliasList1", "P25 Phase 1",
                List.of(851_025_000L), true, false);
        when(mMockChannelService.getAllChannels()).thenReturn(List.of(ch));

        mChannelMvc.perform(get("/api/v1/channels")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].uuid").value("uuid-abc"))
                .andExpect(jsonPath("$[0].name").value("Test Channel"))
                .andExpect(jsonPath("$[0].system").value("TestSys"))
                .andExpect(jsonPath("$[0].decoderType").value("P25 Phase 1"))
                .andExpect(jsonPath("$[0].enabled").value(true))
                .andExpect(jsonPath("$[0].processing").value(false));
    }

    // ── GET /api/v1/channels/active ───────────────────────────────────────────

    @Test
    void getActiveChannels_returns200() throws Exception
    {
        when(mMockChannelService.getActiveChannels()).thenReturn(Collections.emptyList());

        mChannelMvc.perform(get("/api/v1/channels/active")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    // ── GET /api/v1/channels/{id} not found ───────────────────────────────────

    @Test
    void getChannelById_notFound_returns404() throws Exception
    {
        when(mMockChannelService.getChannel(999)).thenReturn(Optional.empty());

        mChannelMvc.perform(get("/api/v1/channels/999")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    void getChannelById_found_returns200() throws Exception
    {
        ChannelDTO ch = new ChannelDTO(1, "uuid-abc", "Test Channel",
                "TestSys", "TestSite", "AliasList1", "P25 Phase 1",
                List.of(851_025_000L), true, false);
        when(mMockChannelService.getChannel(1)).thenReturn(Optional.of(ch));

        mChannelMvc.perform(get("/api/v1/channels/1")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.uuid").value("uuid-abc"))
                .andExpect(jsonPath("$.name").value("Test Channel"))
                .andExpect(jsonPath("$.decoderType").value("P25 Phase 1"));
    }

    @Test
    void getDecoderDefaults_returns200WithConfigMap() throws Exception
    {
        when(mMockChannelService.getDecoderConfigDefaults("P25_PHASE1")).thenReturn(Map.of(
                "trafficChannelPoolSize", 20,
                "ignoreDataCalls", false,
                "modulation", "C4FM"));

        mChannelMvc.perform(get("/api/v1/channels/decoder-defaults/P25_PHASE1")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trafficChannelPoolSize").value(20))
                .andExpect(jsonPath("$.ignoreDataCalls").value(false))
                .andExpect(jsonPath("$.modulation").value("C4FM"));
    }

    @Test
    void getChannelTypeOptions_returns200WithSupportedLists() throws Exception
    {
        when(mMockChannelService.getChannelTypeOptions()).thenReturn(new ChannelTypeOptionsDTO(
                List.of("AM", "DMR", "LTR"),
                List.of("DCS", "MDC1200"),
                List.of("AUDIO", "BASEBAND"),
                List.of("DECODED_MESSAGE", "CALL_EVENT")));

        mChannelMvc.perform(get("/api/v1/channels/type-options")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decoderTypes[0]").value("AM"))
                .andExpect(jsonPath("$.decoderTypes[2]").value("LTR"))
                .andExpect(jsonPath("$.auxiliaryDecoders[1]").value("MDC1200"))
                .andExpect(jsonPath("$.recordingTypes[1]").value("BASEBAND"))
                .andExpect(jsonPath("$.eventLogTypes[1]").value("CALL_EVENT"));
    }

    // ── Negative-path tests ────────────────────────────────────────────────────

    @Test
    void savePlaylist_returns500WhenServiceThrows() throws Exception
    {
        doThrow(new RuntimeException("system failure")).when(mMockSystemService).savePlaylist();

        mSystemMvc.perform(post("/api/v1/system/playlist/save"))
                .andExpect(status().isInternalServerError());

                verify(mMockSystemService, times(1)).savePlaylist();
    }

    @Test
    void getChannelById_invalidIdString_returns400() throws Exception
    {
        mChannelMvc.perform(get("/api/v1/channels/abc")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
    }

}
