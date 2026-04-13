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

import io.github.dsheirer.source.SourceException;
import io.github.dsheirer.web.dto.AliasActionDTO;
import io.github.dsheirer.web.dto.AliasDTO;
import io.github.dsheirer.web.dto.AliasIdentifierDTO;
import io.github.dsheirer.web.dto.AliasRequestDTO;
import io.github.dsheirer.web.dto.BroadcastConfigDTO;
import io.github.dsheirer.web.dto.TunerDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.AliasService;
import io.github.dsheirer.web.service.BroadcastService;
import io.github.dsheirer.web.service.TunerService;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Standalone MockMvc tests for Phase 2 REST endpoints: aliases (with identifier/action union
 * types), broadcasts (per-type fields and alias-list assignment), and tuner hardware controls.
 */
class Phase2ControllerTest
{
    private AliasService mMockAliasService;
    private BroadcastService mMockBroadcastService;
    private TunerService mMockTunerService;
    private MutationRateLimiter mMockMutationRateLimiter;

    private MockMvc mAliasMvc;
    private MockMvc mBroadcastMvc;
    private MockMvc mTunerMvc;

    @BeforeEach
    void setUp()
    {
        mMockAliasService = mock(AliasService.class);
        mMockBroadcastService = mock(BroadcastService.class);
        mMockTunerService = mock(TunerService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

        mAliasMvc = MockMvcBuilders
                .standaloneSetup(new AliasController(mMockAliasService, mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();

        mBroadcastMvc = MockMvcBuilders
                .standaloneSetup(new BroadcastController(mMockBroadcastService, mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();

        mTunerMvc = MockMvcBuilders
                .standaloneSetup(new TunerController(mMockTunerService, mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();
    }

    // =========================================================================
    // Alias — identifier/action union types
    // =========================================================================

    @Test
    void getAllAliases_emptyList_returns200() throws Exception
    {
        when(mMockAliasService.getAllAliases()).thenReturn(Collections.emptyList());

        mAliasMvc.perform(get("/api/v1/aliases").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getAllAliases_returnsTalkgroupIdentifier() throws Exception
    {
        AliasIdentifierDTO id = new AliasIdentifierDTO();
        id.setType("TALKGROUP");
        id.setProtocol("APCO25");
        id.setValue(12345);

        AliasDTO alias = new AliasDTO("uuid-1", "Fire Dispatch", "Public Safety", "Fire",
                "#FF0000", null, true, false, 100, List.of(id), Collections.emptyList());

        when(mMockAliasService.getAllAliases()).thenReturn(List.of(alias));

        mAliasMvc.perform(get("/api/v1/aliases").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].uuid").value("uuid-1"))
                .andExpect(jsonPath("$[0].name").value("Fire Dispatch"))
                .andExpect(jsonPath("$[0].aliasListName").value("Public Safety"))
                .andExpect(jsonPath("$[0].recordable").value(true))
                .andExpect(jsonPath("$[0].streamable").value(false))
                .andExpect(jsonPath("$[0].identifiers").isArray())
                .andExpect(jsonPath("$[0].identifiers[0].type").value("TALKGROUP"))
                .andExpect(jsonPath("$[0].identifiers[0].protocol").value("APCO25"))
                .andExpect(jsonPath("$[0].identifiers[0].value").value(12345))
                .andExpect(jsonPath("$[0].actions").isArray())
                .andExpect(jsonPath("$[0].actions").isEmpty());
    }

    @Test
    void getAllAliases_returnsTalkgroupRangeIdentifier() throws Exception
    {
        AliasIdentifierDTO id = new AliasIdentifierDTO();
        id.setType("TALKGROUP_RANGE");
        id.setProtocol("APCO25");
        id.setMinValue(1000);
        id.setMaxValue(1999);

        AliasDTO alias = new AliasDTO("uuid-2", "Dispatch Group", "Public Safety", "",
                "#00FF00", null, false, true, 50, List.of(id), Collections.emptyList());

        when(mMockAliasService.getAllAliases()).thenReturn(List.of(alias));

        mAliasMvc.perform(get("/api/v1/aliases").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].identifiers[0].type").value("TALKGROUP_RANGE"))
                .andExpect(jsonPath("$[0].identifiers[0].protocol").value("APCO25"))
                .andExpect(jsonPath("$[0].identifiers[0].minValue").value(1000))
                .andExpect(jsonPath("$[0].identifiers[0].maxValue").value(1999))
                .andExpect(jsonPath("$[0].identifiers[0].value").doesNotExist());
    }

    @Test
    void getAllAliases_returnsClipAction() throws Exception
    {
        AliasActionDTO action = new AliasActionDTO();
        action.setType("CLIP");
        action.setPath("/sounds/alert.wav");

        AliasDTO alias = new AliasDTO("uuid-3", "Fire Alert", "Public Safety", "",
                "#FF0000", null, false, false, 100, Collections.emptyList(), List.of(action));

        when(mMockAliasService.getAllAliases()).thenReturn(List.of(alias));

        mAliasMvc.perform(get("/api/v1/aliases").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].actions[0].type").value("CLIP"))
                .andExpect(jsonPath("$[0].actions[0].path").value("/sounds/alert.wav"))
                .andExpect(jsonPath("$[0].actions[0].script").doesNotExist());
    }

    @Test
    void getAllAliases_returnsScriptAction() throws Exception
    {
        AliasActionDTO action = new AliasActionDTO();
        action.setType("SCRIPT");
        action.setScript("/scripts/notify.sh");

        AliasDTO alias = new AliasDTO("uuid-4", "EMS Unit", "EMS", "",
                "#0000FF", null, false, false, 100, Collections.emptyList(), List.of(action));

        when(mMockAliasService.getAllAliases()).thenReturn(List.of(alias));

        mAliasMvc.perform(get("/api/v1/aliases").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].actions[0].type").value("SCRIPT"))
                .andExpect(jsonPath("$[0].actions[0].script").value("/scripts/notify.sh"))
                .andExpect(jsonPath("$[0].actions[0].path").doesNotExist());
    }

    @Test
    void getAliasListNames_returnsList() throws Exception
    {
        when(mMockAliasService.getAliasListNames())
                .thenReturn(List.of("Public Safety", "EMS", "Fire"));

        mAliasMvc.perform(get("/api/v1/aliases/lists").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0]").value("Public Safety"))
                .andExpect(jsonPath("$[1]").value("EMS"))
                .andExpect(jsonPath("$[2]").value("Fire"));
    }

    @Test
    void getAliasesByList_returnsFilteredList() throws Exception
    {
        AliasDTO alias = new AliasDTO("uuid-5", "Unit 1", "EMS", "",
                "#FFFFFF", null, false, false, 100, Collections.emptyList(), Collections.emptyList());

        when(mMockAliasService.getAliasesByList("EMS")).thenReturn(Optional.of(List.of(alias)));

        mAliasMvc.perform(get("/api/v1/aliases/lists/EMS").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].aliasListName").value("EMS"));
    }

    @Test
    void getAliasesByList_returns404_whenListMissing() throws Exception
    {
        when(mMockAliasService.getAliasesByList("Utilities")).thenReturn(Optional.empty());

        mAliasMvc.perform(get("/api/v1/aliases/lists/Utilities").accept(MediaType.APPLICATION_JSON))
                        .andExpect(status().isNotFound());
    }

    @Test
    void createAlias_returns429_whenMutationRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mAliasMvc.perform(post("/api/v1/aliases")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                        {"name":"Ops"}
                                                        """))
                        .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockAliasService);
    }

    @Test
    void createAlias_bindsExtendedFields() throws Exception
    {
        AliasIdentifierDTO identifier = new AliasIdentifierDTO();
        identifier.setType("BROADCAST_CHANNEL");
        identifier.setChannelName("Metro Ops");

        AliasActionDTO action = new AliasActionDTO();
        action.setType("CLIP");
        action.setPath("/opt/sounds/dispatch.wav");

        AliasDTO created = new AliasDTO("uuid-6", "Dispatch", "Metro", "Ops",
                "#FFAA00", "DispatchIcon", true, true, 5, List.of(identifier), List.of(action));
        when(mMockAliasService.createAlias(any())).thenReturn(created);

        mAliasMvc.perform(post("/api/v1/aliases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Dispatch",
                                  "aliasListName": "Metro",
                                  "group": "Ops",
                                  "colorHex": "#FFAA00",
                                  "iconName": "DispatchIcon",
                                  "recordable": true,
                                  "priority": 5,
                                  "identifiers": [
                                    {
                                      "type": "BROADCAST_CHANNEL",
                                      "channelName": "Metro Ops"
                                    }
                                  ],
                                  "actions": [
                                    {
                                      "type": "CLIP",
                                      "path": "/opt/sounds/dispatch.wav"
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iconName").value("DispatchIcon"))
                .andExpect(jsonPath("$.priority").value(5))
                .andExpect(jsonPath("$.recordable").value(true));

        ArgumentCaptor<AliasRequestDTO> requestCaptor = ArgumentCaptor.forClass(AliasRequestDTO.class);
        verify(mMockAliasService).createAlias(requestCaptor.capture());
        Assertions.assertEquals("DispatchIcon", requestCaptor.getValue().getIconName());
        Assertions.assertEquals(5, requestCaptor.getValue().getPriority());
        Assertions.assertTrue(Boolean.TRUE.equals(requestCaptor.getValue().getRecordable()));
        Assertions.assertEquals(1, requestCaptor.getValue().getActions().size());
        Assertions.assertEquals("CLIP", requestCaptor.getValue().getActions().get(0).getType());
    }

    @Test
    void updateAlias_bindsExtendedFields() throws Exception
    {
        AliasDTO updated = new AliasDTO("uuid-7", "Dispatch", "Metro", "Ops",
                "#FFAA00", "DispatchIcon", false, false, -1, Collections.emptyList(), Collections.emptyList());
        when(mMockAliasService.updateAlias(eq("uuid-7"), any())).thenReturn(Optional.of(updated));

        mAliasMvc.perform(put("/api/v1/aliases/uuid-7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Dispatch",
                                  "aliasListName": "Metro",
                                  "group": "Ops",
                                  "colorHex": "#FFAA00",
                                  "iconName": "DispatchIcon",
                                  "recordable": false,
                                  "priority": -1,
                                  "identifiers": [],
                                  "actions": []
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value(-1))
                .andExpect(jsonPath("$.recordable").value(false));

        ArgumentCaptor<AliasRequestDTO> requestCaptor = ArgumentCaptor.forClass(AliasRequestDTO.class);
        verify(mMockAliasService).updateAlias(eq("uuid-7"), requestCaptor.capture());
        Assertions.assertEquals("DispatchIcon", requestCaptor.getValue().getIconName());
        Assertions.assertEquals(-1, requestCaptor.getValue().getPriority());
        Assertions.assertTrue(Boolean.FALSE.equals(requestCaptor.getValue().getRecordable()));
        Assertions.assertEquals(Collections.emptyList(), requestCaptor.getValue().getActions());
    }

    @Test
    void createAlias_returns422_whenActionPayloadIsInvalid() throws Exception
    {
        mAliasMvc.perform(post("/api/v1/aliases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Dispatch",
                                  "actions": [
                                    {
                                      "type": "CLIP"
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().is(422));

        verifyNoInteractions(mMockAliasService);
    }

    // =========================================================================
    // Broadcast — per-type fields
    // =========================================================================

    @Test
    void getAllBroadcasts_empty_returns200() throws Exception
    {
        when(mMockBroadcastService.getAllBroadcastConfigs()).thenReturn(Collections.emptyList());

        mBroadcastMvc.perform(get("/api/v1/broadcasts").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void getAllBroadcasts_returnsBroadcastifyCallFields() throws Exception
    {
        BroadcastConfigDTO dto = new BroadcastConfigDTO();
        dto.setId("bc-001");
        dto.setName("My Broadcastify");
        dto.setType("BROADCASTIFY_CALL");
        dto.setEnabled(true);
        dto.setApiKey("secret-key-abc");
        dto.setSystemId(12345);

        when(mMockBroadcastService.getAllBroadcastConfigs()).thenReturn(List.of(dto));

        mBroadcastMvc.perform(get("/api/v1/broadcasts").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("bc-001"))
                .andExpect(jsonPath("$[0].type").value("BROADCASTIFY_CALL"))
                .andExpect(jsonPath("$[0].apiKey").doesNotExist())
                .andExpect(jsonPath("$[0].systemId").value(12345));
    }

    @Test
    void getAllBroadcasts_returnsIcecastFields() throws Exception
    {
        BroadcastConfigDTO dto = new BroadcastConfigDTO();
        dto.setId("bc-002");
        dto.setName("My Icecast");
        dto.setType("ICECAST_HTTP");
        dto.setHost("icecast.example.com");
        dto.setPort(8000);
        dto.setEnabled(true);
        dto.setMountPoint("/radio");
        dto.setPassword("stream-pw");
        dto.setGenre("Scanner");
        dto.setBitRate(128);

        when(mMockBroadcastService.getAllBroadcastConfigs()).thenReturn(List.of(dto));

        mBroadcastMvc.perform(get("/api/v1/broadcasts").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("ICECAST_HTTP"))
                .andExpect(jsonPath("$[0].mountPoint").value("/radio"))
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[0].genre").value("Scanner"))
                .andExpect(jsonPath("$[0].bitRate").value(128));
    }

    @Test
    void getBroadcast_notFound_returns404() throws Exception
    {
        when(mMockBroadcastService.getBroadcastConfig("no-such-id")).thenReturn(Optional.empty());

        mBroadcastMvc.perform(get("/api/v1/broadcasts/no-such-id").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    // =========================================================================
    // Broadcast — alias-list assignment endpoints
    // =========================================================================

    @Test
    void getBroadcastAliasLists_returnsListNames() throws Exception
    {
        when(mMockBroadcastService.getAliasListsForBroadcast("bc-001"))
                .thenReturn(List.of("Public Safety", "EMS"));

        mBroadcastMvc.perform(get("/api/v1/broadcasts/bc-001/alias-lists")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0]").value("Public Safety"))
                .andExpect(jsonPath("$[1]").value("EMS"));
    }

    @Test
    void getBroadcastAliasLists_notFound_returns404() throws Exception
    {
        when(mMockBroadcastService.getAliasListsForBroadcast("missing"))
                .thenThrow(new java.util.NoSuchElementException("Broadcast not found: missing"));

        mBroadcastMvc.perform(get("/api/v1/broadcasts/missing/alias-lists")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    void putBroadcastAliasLists_updatesAndReturnsNewList() throws Exception
    {
        when(mMockBroadcastService.setAliasListsForBroadcast(eq("bc-001"), any()))
                .thenReturn(List.of("EMS"));

        mBroadcastMvc.perform(put("/api/v1/broadcasts/bc-001/alias-lists")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"aliasListNames":["EMS"]}
                        """)
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("EMS"));
    }

    @Test
    void putBroadcastAliasLists_notFound_returns404() throws Exception
    {
        when(mMockBroadcastService.setAliasListsForBroadcast(eq("bc-001"), any()))
                .thenThrow(new java.util.NoSuchElementException("No broadcast config with id: bc-001"));

        mBroadcastMvc.perform(put("/api/v1/broadcasts/bc-001/alias-lists")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"aliasListNames":["EMS"]}
                        """)
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    void putBroadcastAliasLists_nullBody_returns400() throws Exception
    {
        mBroadcastMvc.perform(put("/api/v1/broadcasts/bc-001/alias-lists")
                .contentType(MediaType.APPLICATION_JSON)
                .content("null")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
    }

    @Test
    void putBroadcastAliasLists_blankStringInArray_returns422() throws Exception
    {
        mBroadcastMvc.perform(put("/api/v1/broadcasts/bc-001/alias-lists")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"aliasListNames":["", "EMS"]}
                        """)
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().is(422));
    }

    @Test
    void putBroadcastAliasLists_nullElementInArray_returns422() throws Exception
    {
        mBroadcastMvc.perform(put("/api/v1/broadcasts/bc-001/alias-lists")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"aliasListNames":[null, "EMS"]}
                        """)
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().is(422));
    }

    @Test
    void putBroadcastAliasLists_emptyArray_returns200() throws Exception
    {
        when(mMockBroadcastService.setAliasListsForBroadcast(eq("bc-001"), any()))
                .thenReturn(Collections.emptyList());

        mBroadcastMvc.perform(put("/api/v1/broadcasts/bc-001/alias-lists")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"aliasListNames":[]}
                        """)
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    // =========================================================================
    // Tuner — hardware controls
    // =========================================================================

    @Test
    void getAllTuners_returnsHardwareFields() throws Exception
    {
        TunerDTO dto = new TunerDTO();
        dto.setId("rtl-001");
        dto.setType("RTL_2832");
        dto.setName("RTL-SDR Blog V3");
        dto.setCenterFrequencyHz(162_550_000L);
        dto.setSampleRate(2_048_000.0);
        dto.setEnabled(true);
        dto.setStatus("ENABLED");
        dto.setFrequencyCorrection(2.5);
        dto.setBiasTEnabled(true);

        when(mMockTunerService.getAllTuners()).thenReturn(List.of(dto));

        mTunerMvc.perform(get("/api/v1/tuners").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("rtl-001"))
                .andExpect(jsonPath("$[0].frequencyCorrection").value(2.5))
                .andExpect(jsonPath("$[0].biasTEnabled").value(true));
    }

    @Test
    void getAllTuners_returnsAirspyHardwareFields() throws Exception
    {
        TunerDTO dto = new TunerDTO();
        dto.setId("airspy-001");
        dto.setType("AIRSPY");
        dto.setName("Airspy Mini");
        dto.setCenterFrequencyHz(100_000_000L);
        dto.setSampleRate(6_000_000.0);
        dto.setEnabled(true);
        dto.setStatus("ENABLED");
        dto.setFrequencyCorrection(0.0);
        dto.setLnaGain(8);
        dto.setIfGain(6);
        dto.setMixerGain(5);
        dto.setLnaAgc(false);
        dto.setMixerAgc(false);

        when(mMockTunerService.getAllTuners()).thenReturn(List.of(dto));

        mTunerMvc.perform(get("/api/v1/tuners").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lnaGain").value(8))
                .andExpect(jsonPath("$[0].ifGain").value(6))
                .andExpect(jsonPath("$[0].mixerGain").value(5))
                .andExpect(jsonPath("$[0].lnaAgc").value(false))
                .andExpect(jsonPath("$[0].mixerAgc").value(false))
                .andExpect(jsonPath("$[0].biasTEnabled").doesNotExist());
    }

    @Test
    void getAllTuners_returnsRspHardwareFields() throws Exception
    {
        TunerDTO dto = new TunerDTO();
        dto.setId("rsp-001");
        dto.setType("RSP_1A");
        dto.setName("RSPdx");
        dto.setCenterFrequencyHz(145_000_000L);
        dto.setSampleRate(2_000_000.0);
        dto.setEnabled(true);
        dto.setStatus("ENABLED");
        dto.setFrequencyCorrection(0.0);
        dto.setLnaGain(3);
        dto.setBasebandGainReduction(20);
        dto.setAgcMode("ENABLE");

        when(mMockTunerService.getAllTuners()).thenReturn(List.of(dto));

        mTunerMvc.perform(get("/api/v1/tuners").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lnaGain").value(3))
                .andExpect(jsonPath("$[0].basebandGainReduction").value(20))
                .andExpect(jsonPath("$[0].agcMode").value("ENABLE"));
    }

    @Test
    void updateTuner_frequencyCorrectionOnly_returns200() throws Exception
    {
        TunerDTO updated = new TunerDTO();
        updated.setId("rtl-001");
        updated.setFrequencyCorrection(3.0);

        when(mMockTunerService.updateTuner(eq("rtl-001"), any())).thenReturn(Optional.of(updated));

        mTunerMvc.perform(put("/api/v1/tuners/rtl-001")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"frequencyCorrection\":3.0}")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.frequencyCorrection").value(3.0));
    }

    @Test
    void updateTuner_missingEnabledFieldLeavesEnabledNull() throws Exception
    {
        TunerDTO updated = new TunerDTO();
        updated.setId("rtl-001");

        when(mMockTunerService.updateTuner(eq("rtl-001"), any())).thenReturn(Optional.of(updated));

        mTunerMvc.perform(put("/api/v1/tuners/rtl-001")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"frequencyCorrection\":3.0}")
                                        .accept(MediaType.APPLICATION_JSON))
                        .andExpect(status().isOk());

        ArgumentCaptor<TunerDTO> requestCaptor = ArgumentCaptor.forClass(TunerDTO.class);
        verify(mMockTunerService).updateTuner(eq("rtl-001"), requestCaptor.capture());
        Assertions.assertNull(requestCaptor.getValue().getEnabled());
    }

    @Test
    void updateTuner_unsupportedField_returns422() throws Exception
    {
        when(mMockTunerService.updateTuner(eq("rtl-001"), any()))
                .thenThrow(new IllegalArgumentException("lnaGain is not supported by this tuner type"));

        mTunerMvc.perform(put("/api/v1/tuners/rtl-001")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lnaGain\":10}")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().is(422));
    }

    @Test
    void updateTuner_notFound_returns404() throws Exception
    {
        when(mMockTunerService.updateTuner(eq("no-such-id"), any()))
                .thenReturn(Optional.empty());

        mTunerMvc.perform(put("/api/v1/tuners/no-such-id")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"frequencyCorrection\":1.0}")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateTuner_sourceException_returns422() throws Exception
    {
        when(mMockTunerService.updateTuner(eq("rtl-001"), any()))
                .thenThrow(new SourceException("Hardware rejected: frequency out of range"));

        mTunerMvc.perform(put("/api/v1/tuners/rtl-001")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"frequencyCorrection\":999.0}")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().is(422));
    }

    // =========================================================================
    // Tuner — RSP2 antenna selection
    // =========================================================================

    @Test
    void getAllTuners_returnsRsp2AntennaSelectionField() throws Exception
    {
        TunerDTO dto = new TunerDTO();
        dto.setId("rsp2-001");
        dto.setType("RSP_2");
        dto.setName("RSP2");
        dto.setCenterFrequencyHz(145_000_000L);
        dto.setSampleRate(2_000_000.0);
        dto.setEnabled(true);
        dto.setStatus("ENABLED");
        dto.setFrequencyCorrection(0.0);
        dto.setLnaGain(3);
        dto.setBasebandGainReduction(20);
        dto.setAgcMode("ENABLE");
        dto.setBiasTEnabled(false);
        dto.setAntennaSelection("ANT_A");

        when(mMockTunerService.getAllTuners()).thenReturn(List.of(dto));

        mTunerMvc.perform(get("/api/v1/tuners").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].antennaSelection").value("ANT_A"))
                .andExpect(jsonPath("$[0].biasTEnabled").value(false));
    }

    @Test
    void updateTuner_antennaSelection_returns200() throws Exception
    {
        TunerDTO updated = new TunerDTO();
        updated.setId("rsp2-001");
        updated.setAntennaSelection("ANT_B");

        when(mMockTunerService.updateTuner(eq("rsp2-001"), any())).thenReturn(Optional.of(updated));

        mTunerMvc.perform(put("/api/v1/tuners/rsp2-001")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"antennaSelection\":\"ANT_B\"}")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.antennaSelection").value("ANT_B"));
    }

    @Test
    void updateTuner_antennaSelectionOnNonRsp2_returns422() throws Exception
    {
        when(mMockTunerService.updateTuner(eq("rtl-001"), any()))
                .thenThrow(new IllegalArgumentException("antennaSelection is only supported by RSP2"));

        mTunerMvc.perform(put("/api/v1/tuners/rtl-001")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"antennaSelection\":\"ANT_A\"}")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().is(422));
    }

    // =========================================================================
    // Tuner — recording tuner add/remove
    // =========================================================================

    @Test
    void getAllTuners_returnsRecordingTuner() throws Exception
    {
        TunerDTO dto = new TunerDTO();
        dto.setId("Recording 1234567890");
        dto.setType("RECORDING_TUNER");
        dto.setName("/home/user/recordings/recording_162550000_baseband_20250101_120000.wav");
        dto.setEnabled(false);
        dto.setStatus("DISABLED");
        dto.setRecordingPath("/home/user/recordings/recording_162550000_baseband_20250101_120000.wav");

        when(mMockTunerService.getAllTuners()).thenReturn(List.of(dto));

        mTunerMvc.perform(get("/api/v1/tuners").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("Recording 1234567890"))
                .andExpect(jsonPath("$[0].type").value("RECORDING_TUNER"))
                .andExpect(jsonPath("$[0].recordingPath").value(
                        "/home/user/recordings/recording_162550000_baseband_20250101_120000.wav"))
                .andExpect(jsonPath("$[0].enabled").value(false));
    }

    @Test
    void addRecordingTuner_validRequest_returns201() throws Exception
    {
        TunerDTO created = new TunerDTO();
        created.setId("Recording 1234567890");
        created.setType("RECORDING_TUNER");
        created.setRecordingPath("/recordings/test.wav");
        created.setEnabled(false);
        created.setStatus("DISABLED");

        when(mMockTunerService.addRecordingTuner(eq("/recordings/test.wav"), eq(162_550_000L)))
                .thenReturn(created);

        mTunerMvc.perform(post("/api/v1/tuners/recordings")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"recordingPath\":\"/recordings/test.wav\",\"centerFrequencyHz\":162550000}")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("Recording 1234567890"))
                .andExpect(jsonPath("$.recordingPath").value("/recordings/test.wav"));
    }

    @Test
    void addRecordingTuner_missingPath_returns422() throws Exception
    {
                mTunerMvc.perform(post("/api/v1/tuners/recordings")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"centerFrequencyHz\":162550000}")
                .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().is(422));
    }

    @Test
        void addRecordingTuner_missingFrequency_usesDefaultCenterFrequency() throws Exception
    {
                TunerDTO created = new TunerDTO();
                created.setId("Recording 0987654321");
                created.setType("RECORDING_TUNER");
                created.setRecordingPath("/recordings/test.wav");
                created.setEnabled(false);
                created.setStatus("DISABLED");

                when(mMockTunerService.addRecordingTuner(eq("/recordings/test.wav"), isNull()))
                                .thenReturn(created);

                                mTunerMvc.perform(post("/api/v1/tuners/recordings")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"recordingPath\":\"/recordings/test.wav\"}")
                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.id").value("Recording 0987654321"));

                verify(mMockTunerService).addRecordingTuner("/recordings/test.wav", null);
    }

    @Test
    void setFrequency_missingFrequency_returns422() throws Exception
    {
        mTunerMvc.perform(put("/api/v1/tuners/rtl-001/frequency")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().is(422));
    }

    @Test
    void setFrequencyByName_blankTunerId_returns422() throws Exception
    {
        mTunerMvc.perform(put("/api/v1/tuners/frequency")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tunerId\":\"   \",\"frequencyHz\":162550000}")
                        .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().is(422));
    }

    @Test
    void setEnabled_missingEnabled_returns422() throws Exception
    {
        mTunerMvc.perform(put("/api/v1/tuners/rtl-001/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().is(422));
    }

    @Test
    void removeRecordingTuner_found_returns204() throws Exception
    {
        when(mMockTunerService.removeRecordingTuner("Recording 1234567890")).thenReturn(true);

                mTunerMvc.perform(delete("/api/v1/tuners/recordings/Recording 1234567890"))
                .andExpect(status().isNoContent());
    }

    @Test
    void removeRecordingTuner_withEncodedSpaces_returns204() throws Exception
    {
        String tunerId = "Recording 2025-01-15 14:30:00";
        when(mMockTunerService.removeRecordingTuner(tunerId)).thenReturn(true);

                mTunerMvc.perform(delete("/api/v1/tuners/recordings/{id}", tunerId))
                .andExpect(status().isNoContent());
    }

    @Test
    void removeRecordingTuner_notFound_returns404() throws Exception
    {
        when(mMockTunerService.removeRecordingTuner("no-such-id")).thenReturn(false);

                                mTunerMvc.perform(delete("/api/v1/tuners/recordings/no-such-id"))
                .andExpect(status().isNotFound());
    }
}
