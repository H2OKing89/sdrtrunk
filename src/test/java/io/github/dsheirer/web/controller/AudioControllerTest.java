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

import io.github.dsheirer.web.bridge.WebAudioService;
import io.github.dsheirer.web.dto.AudioDeviceDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.AudioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AudioControllerTest
{
    private AudioService mMockAudioService;
    private WebAudioService mMockWebAudioService;
    private MutationRateLimiter mMockMutationRateLimiter;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockAudioService = mock(AudioService.class);
        mMockWebAudioService = mock(WebAudioService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mMvc = MockMvcBuilders
                .standaloneSetup(new AudioController(mMockAudioService, mMockWebAudioService, mMockMutationRateLimiter))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void setActiveDevice_nullName_returns422() throws Exception
    {
        mMvc.perform(put("/api/v1/audio/devices/active")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{}"))
                        .andExpect(status().is(422));

        verify(mMockAudioService, never()).setActiveDevice(anyString());
    }

    @Test
    void setActiveDevice_blankName_returns422() throws Exception
    {
        mMvc.perform(put("/api/v1/audio/devices/active")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"   "}
                                """))
                    .andExpect(status().is(422));

        verify(mMockAudioService, never()).setActiveDevice(anyString());
    }

    @Test
    void setActiveDevice_validName_returns200() throws Exception
    {
        when(mMockAudioService.setActiveDevice("Desk Speakers"))
                .thenReturn(new AudioDeviceDTO("desk-speakers", "Desk Speakers", "USB", true));

        mMvc.perform(put("/api/v1/audio/devices/active")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"Desk Speakers"}
                                """))
            .andExpect(status().isOk());

        verify(mMockAudioService).setActiveDevice("Desk Speakers");
    }

    @Test
    void setActiveDevice_rateLimitExceeded_returns429() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(put("/api/v1/audio/devices/active")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"Desk Speakers"}
                                """))
                .andExpect(status().isTooManyRequests());

        verify(mMockAudioService, never()).setActiveDevice(anyString());
    }

    @Test
    void playTestTone_blankTone_returns422() throws Exception
    {
        mMvc.perform(post("/api/v1/audio/test-tone")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"tone":"   "}
                                """))
                    .andExpect(status().is(422));

        verify(mMockAudioService, never()).playTestTone(anyString(), anyString(), anyString());
    }

    @Test
    void playTestTone_validRequest_returns202() throws Exception
    {
        mMvc.perform(post("/api/v1/audio/test-tone")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"tone":"START","frequency":"F900","volume":"V4"}
                                """))
                .andExpect(status().isAccepted());

        verify(mMockAudioService).playTestTone("START", "F900", "V4");
    }

    @Test
    void playTestTone_rateLimitExceeded_returns429() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/audio/test-tone")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"tone":"PLAYBACK"}
                                """))
                .andExpect(status().isTooManyRequests());

        verify(mMockAudioService, never()).playTestTone(anyString(), anyString(), anyString());
    }
}
