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

import io.github.dsheirer.web.dto.RadioReferenceBrowserDTO;
import io.github.dsheirer.web.dto.RadioReferenceImportResultDTO;
import io.github.dsheirer.web.dto.RadioReferenceLocationDTO;
import io.github.dsheirer.web.dto.RadioReferenceLoginStatusDTO;
import io.github.dsheirer.web.dto.RadioReferenceSystemSummaryDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.IntegrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IntegrationControllerTest
{
    private IntegrationService mMockIntegrationService;
    private MutationRateLimiter mMockMutationRateLimiter;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockIntegrationService = mock(IntegrationService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        mMvc = MockMvcBuilders
                .standaloneSetup(new IntegrationController(mMockIntegrationService, mMockMutationRateLimiter))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void getSystems_returnsBrowserPayload() throws Exception
    {
        RadioReferenceLoginStatusDTO statusDto = new RadioReferenceLoginStatusDTO(
                "demo-user",
                "12-31-2026",
                "VALID_PREMIUM",
                true,
                true,
                true,
                true,
                true
        );
        RadioReferenceBrowserDTO browserDto = new RadioReferenceBrowserDTO(
                statusDto,
                "STATE",
                1,
                2,
                null,
                42,
                java.util.List.of(new RadioReferenceLocationDTO(1, "United States")),
                java.util.List.of(new RadioReferenceLocationDTO(2, "Virginia")),
                java.util.List.of(),
                java.util.List.of(new RadioReferenceSystemSummaryDTO(42, "Test System", "Project 25", "Phase I",
                        "APCO-25 Common Air Interface Exclusive", true)),
                null
        );
        when(mMockIntegrationService.getSystems(1, 2, null, 42)).thenReturn(browserDto);

        mMvc.perform(get("/api/v1/integrations/radioreference/systems")
                        .accept(MediaType.APPLICATION_JSON)
                        .param("countryId", "1")
                        .param("stateId", "2")
                        .param("systemId", "42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status.userName").value("demo-user"))
                .andExpect(jsonPath("$.systems[0].name").value("Test System"))
                .andExpect(jsonPath("$.selectedSystemId").value(42));
    }

    @Test
    void login_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/integrations/radioreference/login")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"username":"demo","password":"secret","storeCredentials":true}
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockIntegrationService);
    }

    @Test
    void login_success_returnsStatusPayload() throws Exception
    {
        when(mMockIntegrationService.login(any())).thenReturn(new RadioReferenceLoginStatusDTO(
                "demo-user",
                "12-31-2026",
                "VALID_PREMIUM",
                true,
                true,
                true,
                true,
                false
        ));

        mMvc.perform(post("/api/v1/integrations/radioreference/login")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"username":"demo-user","password":"secret","storeCredentials":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loginStatus").value("VALID_PREMIUM"))
                .andExpect(jsonPath("$.premiumAccount").value(true));

        verify(mMockIntegrationService).login(any());
    }

    @Test
    void importSystem_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/integrations/radioreference/import")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {
                                  "stateId": 2,
                                  "systemId": 42,
                                  "aliasListName": "Public Safety",
                                  "siteIds": [1001],
                                  "talkgroupIds": [2001]
                                }
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockIntegrationService);
    }

    @Test
    void importSystem_success_returnsCounts() throws Exception
    {
        when(mMockIntegrationService.importSystem(any())).thenReturn(new RadioReferenceImportResultDTO(
                2,
                1,
                5,
                0,
                java.util.List.of("Skipped duplicate channel")
        ));

        mMvc.perform(post("/api/v1/integrations/radioreference/import")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {
                                  "stateId": 2,
                                  "systemId": 42,
                                  "aliasListName": "Public Safety",
                                  "siteIds": [1001],
                                  "talkgroupIds": [2001, 2002],
                                  "importChannels": true,
                                  "importTalkgroups": true,
                                  "channelMode": "CONTROL_AND_ALTERNATES",
                                  "channelGrouping": "SINGLE"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channelsCreated").value(2))
                .andExpect(jsonPath("$.aliasesCreated").value(5))
                .andExpect(jsonPath("$.warnings[0]").value("Skipped duplicate channel"));

        verify(mMockIntegrationService).importSystem(any());
    }

    @Test
    void importSystem_validationFailure_returns422() throws Exception
    {
        mMvc.perform(post("/api/v1/integrations/radioreference/import")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {
                                  "stateId": 2,
                                  "aliasListName": "Public Safety",
                                  "siteIds": [1001],
                                  "talkgroupIds": [2001]
                                }
                                """))
                .andExpect(status().isUnprocessableEntity());

        verifyNoInteractions(mMockIntegrationService);
    }
}