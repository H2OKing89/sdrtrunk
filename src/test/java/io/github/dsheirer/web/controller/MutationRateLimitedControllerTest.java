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
import io.github.dsheirer.web.service.IconService;
import io.github.dsheirer.web.service.JmbeService;
import io.github.dsheirer.web.service.MessageRecordingService;
import io.github.dsheirer.web.service.PreferenceService;
import io.github.dsheirer.web.service.RecordingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MutationRateLimitedControllerTest
{
    private PreferenceService mMockPreferenceService;
    private JmbeService mMockJmbeService;
    private IconService mMockIconService;
    private RecordingService mMockRecordingService;
    private MessageRecordingService mMockMessageRecordingService;
    private MutationRateLimiter mMockMutationRateLimiter;

    private MockMvc mPreferenceMvc;
    private MockMvc mJmbeMvc;
    private MockMvc mIconMvc;
    private MockMvc mRecordingMvc;

    @BeforeEach
    void setUp()
    {
        mMockPreferenceService = mock(PreferenceService.class);
        mMockJmbeService = mock(JmbeService.class);
        mMockIconService = mock(IconService.class);
        mMockRecordingService = mock(RecordingService.class);
        mMockMessageRecordingService = mock(MessageRecordingService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

        mPreferenceMvc = MockMvcBuilders
                .standaloneSetup(new PreferenceController(mMockPreferenceService, mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();

        mJmbeMvc = MockMvcBuilders
                .standaloneSetup(new JmbeController(mMockJmbeService, mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();

        mIconMvc = MockMvcBuilders
                .standaloneSetup(new IconController(mMockIconService, mMockMutationRateLimiter))
                .setControllerAdvice(exceptionHandler)
                .build();

        mRecordingMvc = MockMvcBuilders
                .standaloneSetup(new RecordingController(mMockRecordingService, mMockMessageRecordingService,
                        mMockMutationRateLimiter))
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

    @Test
    void setPath_blankPath_returns422_whenValidationFails() throws Exception
    {
        // Intentionally overrides the class-level @BeforeEach stub (which returns false) so
        // the request passes the rate-limit check and reaches the validation layer.
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        mJmbeMvc.perform(put("/api/v1/jmbe/path")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"path":"   "}
                                """))
                .andExpect(status().isUnprocessableEntity());

        verifyNoInteractions(mMockJmbeService);
    }

    @Test
    void setDefaultIcon_returns429_whenRateLimited() throws Exception
    {
        mIconMvc.perform(put("/api/v1/icons/test/default"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockIconService);
    }

    @Test
    void deleteIcon_returns429_whenRateLimited() throws Exception
    {
        mIconMvc.perform(delete("/api/v1/icons/test"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockIconService);
    }

    @Test
    void createIcon_returns429_whenRateLimited() throws Exception
    {
        MockMultipartFile file = new MockMultipartFile("file", "test.png", "image/png", new byte[] {1, 2, 3});

        mIconMvc.perform(multipart("/api/v1/icons")
                        .file(file)
                        .param("name", "test")
                        .param("setAsDefault", "false"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockIconService);
    }

    @Test
    void updateIcon_returns429_whenRateLimited() throws Exception
    {
        mIconMvc.perform(multipart("/api/v1/icons/{name}", "test")
                        .with(request -> {
                            request.setMethod("PUT");
                            return request;
                        })
                        .param("newName", "updated"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockIconService);
    }

    @Test
    void deleteRecording_returns429_whenRateLimited() throws Exception
    {
        mRecordingMvc.perform(delete("/api/v1/recordings/sample.wav"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockRecordingService, mMockMessageRecordingService);
    }

    @Test
    void decodeRecording_returns429_whenRateLimited() throws Exception
    {
        MockMultipartFile file = new MockMultipartFile("file", "sample.bits",
                MediaType.APPLICATION_OCTET_STREAM_VALUE, new byte[] {1, 2, 3});

        mRecordingMvc.perform(multipart("/api/v1/recordings/decode")
                        .file(file)
                        .param("protocol", "DMR"))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockRecordingService, mMockMessageRecordingService);
    }
}