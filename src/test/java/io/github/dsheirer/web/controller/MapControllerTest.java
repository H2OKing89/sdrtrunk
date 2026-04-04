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

import io.github.dsheirer.web.bridge.WebMapBridgeService;
import io.github.dsheirer.web.dto.MapEntityDTO;
import io.github.dsheirer.web.dto.MapTrackPointDTO;
import io.github.dsheirer.web.dto.MapViewSettingsDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.MapEntityService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MapControllerTest
{
    private MapEntityService mMockMapEntityService;
    private MutationRateLimiter mMockMutationRateLimiter;
    private WebMapBridgeService mMockWebMapBridgeService;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockMapEntityService = mock(MapEntityService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        mMockWebMapBridgeService = mock(WebMapBridgeService.class);

        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        mMvc = MockMvcBuilders
                .standaloneSetup(new MapController(mMockMapEntityService,
                        mMockMutationRateLimiter,
                        mMockWebMapBridgeService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void getEntities_returnsTrackedMapEntities() throws Exception
    {
        MapEntityDTO dto = new MapEntityDTO();
        dto.setId("entity-1");
        dto.setLabel("Dispatch 12");
        dto.setLatitude(43.12345);
        dto.setLongitude(-76.54321);
        dto.setLastSeen(1_732_000_000_000L);
        dto.setProtocol("APCO25");
        dto.setAliasColor("#FF5500");
        dto.setAliasIcon("fire-truck");
        dto.setTrackHistory(List.of(new MapTrackPointDTO(43.10001, -76.50001, 1_731_999_000_000L)));

        when(mMockMapEntityService.getEntities()).thenReturn(List.of(dto));

        mMvc.perform(get("/api/v1/map/entities").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON_VALUE))
                .andExpect(jsonPath("$[0].id").value("entity-1"))
                .andExpect(jsonPath("$[0].label").value("Dispatch 12"))
                .andExpect(jsonPath("$[0].latitude").value(43.12345))
                .andExpect(jsonPath("$[0].longitude").value(-76.54321))
                .andExpect(jsonPath("$[0].lastSeen").value(1_732_000_000_000L))
                .andExpect(jsonPath("$[0].protocol").value("APCO25"))
                .andExpect(jsonPath("$[0].aliasColor").value("#FF5500"))
                .andExpect(jsonPath("$[0].aliasIcon").value("fire-truck"))
                .andExpect(jsonPath("$[0].trackHistory[0].latitude").value(43.10001))
                .andExpect(jsonPath("$[0].trackHistory[0].longitude").value(-76.50001))
                .andExpect(jsonPath("$[0].trackHistory[0].timestampMs").value(1_731_999_000_000L));
    }

    @Test
    void deleteAllEntities_returns204AndPublishesSnapshot() throws Exception
    {
        mMvc.perform(delete("/api/v1/map/entities"))
                .andExpect(status().isNoContent());

        verify(mMockMapEntityService).deleteAllEntities();
        verify(mMockWebMapBridgeService).publishSnapshotAsync();
    }

    @Test
    void deleteEntity_decodesPathAndPublishesSnapshot() throws Exception
    {
        when(mMockMapEntityService.deleteEntity("entity 1")).thenReturn(true);

        mMvc.perform(delete("/api/v1/map/entities/entity%201"))
                .andExpect(status().isNoContent());

        verify(mMockMapEntityService).deleteEntity("entity 1");
        verify(mMockWebMapBridgeService).publishSnapshotAsync();
    }

    @Test
    void deleteEntity_missingEntity_returns404() throws Exception
    {
        when(mMockMapEntityService.deleteEntity("missing-entity")).thenReturn(false);

        mMvc.perform(delete("/api/v1/map/entities/missing-entity").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Map entity not found: missing-entity"))
                .andExpect(jsonPath("$.type").value("urn:sdrtrunk:error:not-found"));

        verify(mMockWebMapBridgeService, never()).publishSnapshotAsync();
    }

    @Test
    void deleteEntity_rateLimited_returns429() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(delete("/api/v1/map/entities/entity-1"))
                .andExpect(status().isTooManyRequests());

        verify(mMockMapEntityService, never()).deleteEntity(any());
        verify(mMockWebMapBridgeService, never()).publishSnapshotAsync();
    }

    @Test
    void getView_returnsPersistedDefaultCenterAndZoom() throws Exception
    {
        MapViewSettingsDTO dto = new MapViewSettingsDTO();
        dto.setLatitude(43.048);
        dto.setLongitude(-76.147);
        dto.setZoom(8);

        when(mMockMapEntityService.getMapView()).thenReturn(dto);

        mMvc.perform(get("/api/v1/map/view").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(43.048))
                .andExpect(jsonPath("$.longitude").value(-76.147))
                .andExpect(jsonPath("$.zoom").value(8));
    }

    @Test
    void updateView_persistsDefaultCenterAndZoom() throws Exception
    {
        MapViewSettingsDTO dto = new MapViewSettingsDTO();
        dto.setLatitude(40.123456);
        dto.setLongitude(-75.654321);
        dto.setZoom(11);
                ArgumentCaptor<MapViewSettingsDTO> requestCaptor = ArgumentCaptor.forClass(MapViewSettingsDTO.class);

        when(mMockMapEntityService.updateMapView(any(MapViewSettingsDTO.class))).thenReturn(dto);

        mMvc.perform(put("/api/v1/map/view")
                .accept(MediaType.APPLICATION_JSON_VALUE)
                .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {
                                  "latitude": 40.123456,
                                  "longitude": -75.654321,
                                  "zoom": 11
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(40.123456))
                .andExpect(jsonPath("$.longitude").value(-75.654321))
                .andExpect(jsonPath("$.zoom").value(11));

        verify(mMockMapEntityService).updateMapView(requestCaptor.capture());
        assertEquals(40.123456, requestCaptor.getValue().getLatitude());
        assertEquals(-75.654321, requestCaptor.getValue().getLongitude());
        assertEquals(11, requestCaptor.getValue().getZoom());
    }

    @Test
    void updateView_rateLimited_returns429() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(put("/api/v1/map/view")
                .accept(MediaType.APPLICATION_JSON_VALUE)
                .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {
                                  "latitude": 40.123456,
                                  "longitude": -75.654321,
                                  "zoom": 11
                                }
                                """))
                .andExpect(status().isTooManyRequests());

        verify(mMockMapEntityService, never()).updateMapView(any(MapViewSettingsDTO.class));
    }

                @Test
                void updateView_invalidLatitude_returns422() throws Exception
                {
                                mMvc.perform(put("/api/v1/map/view")
                                                                                                .accept(MediaType.APPLICATION_JSON_VALUE)
                                                                                                .contentType(MediaType.APPLICATION_JSON_VALUE)
                                                                                                .content("""
                                                                                                                                {
                                                                                                                                        "latitude": 95.0,
                                                                                                                                        "longitude": -75.654321,
                                                                                                                                        "zoom": 11
                                                                                                                                }
                                                                                                                                """))
                                                                .andExpect(status().isUnprocessableEntity());

                                verify(mMockMapEntityService, never()).updateMapView(any(MapViewSettingsDTO.class));
                }

                @Test
                void updateView_invalidZoom_returns422() throws Exception
                {
                                mMvc.perform(put("/api/v1/map/view")
                                                                                                .accept(MediaType.APPLICATION_JSON_VALUE)
                                                                                                .contentType(MediaType.APPLICATION_JSON_VALUE)
                                                                                                .content("""
                                                                                                                                {
                                                                                                                                        "latitude": 40.123456,
                                                                                                                                        "longitude": -75.654321,
                                                                                                                                        "zoom": 31
                                                                                                                                }
                                                                                                                                """))
                                                                .andExpect(status().isUnprocessableEntity());

                                verify(mMockMapEntityService, never()).updateMapView(any(MapViewSettingsDTO.class));
                }
}