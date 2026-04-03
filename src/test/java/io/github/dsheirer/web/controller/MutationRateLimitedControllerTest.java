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

import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.JmbeService;
import io.github.dsheirer.web.service.PreferenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MutationRateLimitedControllerTest
{
    private PreferenceService mMockPreferenceService;
    private JmbeService mMockJmbeService;
    private SimpMessagingTemplate mMockMessaging;
    private MutationRateLimiter mMockMutationRateLimiter;

    private MockMvc mPreferenceMvc;
    private MockMvc mJmbeMvc;

    @BeforeEach
    void setUp()
    {
        mMockPreferenceService = mock(PreferenceService.class);
        mMockJmbeService = mock(JmbeService.class);
        mMockMessaging = mock(SimpMessagingTemplate.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

        mPreferenceMvc = MockMvcBuilders
                .standaloneSetup(new PreferenceController(mMockPreferenceService, mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();

        mJmbeMvc = MockMvcBuilders
                .standaloneSetup(new JmbeController(mMockJmbeService, mMockMessaging, mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();
    }

    @Test
    void updatePreferences_returns429_whenRateLimited() throws Exception
    {
        mPreferenceMvc.perform(put("/api/v1/preferences/web")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"updates":{"enabled":true}}
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockPreferenceService);
    }

    @Test
    void setPath_returns429_whenRateLimited() throws Exception
    {
        mJmbeMvc.perform(put("/api/v1/jmbe/path")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"path":"/tmp/jmbe.jar"}
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockJmbeService);
    }

    @Test
    void startDownload_returns429_whenRateLimited() throws Exception
    {
        mJmbeMvc.perform(post("/api/v1/jmbe/download"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockJmbeService);
    }
}