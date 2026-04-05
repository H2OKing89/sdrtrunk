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

import io.github.dsheirer.web.dto.CalibrationStatusDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.CalibrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CalibrationControllerTest
{
    private CalibrationService mMockCalibrationService;
    private SimpMessagingTemplate mMockMessaging;
    private MutationRateLimiter mMockMutationRateLimiter;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockCalibrationService = mock(CalibrationService.class);
        mMockMessaging = mock(SimpMessagingTemplate.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        mMvc = MockMvcBuilders
                .standaloneSetup(new CalibrationController(mMockCalibrationService, mMockMessaging,
                        mMockMutationRateLimiter))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void run_returns409WhenCalibrationAlreadyRunning() throws Exception
    {
        CalibrationStatusDTO status = new CalibrationStatusDTO(true, false, true, 1, 12, "FFT", 42);
        when(mMockCalibrationService.getStatus()).thenReturn(status);
        doThrow(new IllegalStateException("A calibration run is already in progress"))
                .when(mMockCalibrationService)
                .startCalibration(mMockMessaging);

        mMvc.perform(post("/api/v1/calibration/run").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.percentComplete").value(42));
    }

    @Test
    void run_returns202WhenCalibrationStartsSuccessfully() throws Exception
    {
        CalibrationStatusDTO status = new CalibrationStatusDTO(true, false, true, 1, 12, "FFT", 42);
        when(mMockCalibrationService.getStatus()).thenReturn(status);

        mMvc.perform(post("/api/v1/calibration/run").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.percentComplete").value(42));

        verify(mMockCalibrationService).startCalibration(mMockMessaging);
        verify(mMockCalibrationService).getStatus();
    }

    @Test
    void run_returns429WhenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/calibration/run").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockCalibrationService);
    }

    @Test
    void reset_returns429WhenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/calibration/reset").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockCalibrationService);
    }

        @Test
        void reset_returns200WhenSuccessful() throws Exception
        {
                CalibrationStatusDTO status = new CalibrationStatusDTO(false, true, false, 0, 12, null, 100);
                when(mMockCalibrationService.resetCalibrations()).thenReturn(status);

                mMvc.perform(post("/api/v1/calibration/reset").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.running").value(false))
                                .andExpect(jsonPath("$.hideDialog").value(true));

                verify(mMockCalibrationService).resetCalibrations();
        }

    @Test
    void reset_returns409WhenCalibrationAlreadyRunning() throws Exception
    {
        CalibrationStatusDTO status = new CalibrationStatusDTO(true, false, true, 1, 12, "FFT", 42);
        when(mMockCalibrationService.getStatus()).thenReturn(status);
        when(mMockCalibrationService.resetCalibrations())
                .thenThrow(new IllegalStateException("A calibration run is already in progress"));

        mMvc.perform(post("/api/v1/calibration/reset").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.percentComplete").value(42));
    }

    @Test
    void updatePreferences_returnsFreshStatusAfterApplyingChanges() throws Exception
    {
        CalibrationStatusDTO updated = new CalibrationStatusDTO(false, true, false, 0, 12, null, 0);
        when(mMockCalibrationService.getStatus()).thenReturn(updated);

        mMvc.perform(put("/api/v1/calibration/preferences")
                .accept(MediaType.APPLICATION_JSON_VALUE)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {
                                  "vectorEnabled": false,
                                  "hideDialog": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vectorEnabled").value(false))
                .andExpect(jsonPath("$.hideDialog").value(true));

        verify(mMockCalibrationService).setVectorEnabled(false);
        verify(mMockCalibrationService).setHideDialog(true);
        verify(mMockCalibrationService).getStatus();
    }

    @Test
    void updatePreferences_withoutChangesReadsCurrentStatus() throws Exception
    {
        CalibrationStatusDTO current = new CalibrationStatusDTO(true, false, false, 0, 12, null, 0);
        when(mMockCalibrationService.getStatus()).thenReturn(current);

        mMvc.perform(put("/api/v1/calibration/preferences")
                        .accept(MediaType.APPLICATION_JSON_VALUE)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vectorEnabled").value(true))
                .andExpect(jsonPath("$.hideDialog").value(false));

        verify(mMockCalibrationService).getStatus();
        verify(mMockCalibrationService, never()).setVectorEnabled(any(Boolean.class));
        verify(mMockCalibrationService, never()).setHideDialog(any(Boolean.class));
    }

    @Test
    void updatePreferences_returns429WhenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(put("/api/v1/calibration/preferences")
                        .accept(MediaType.APPLICATION_JSON_VALUE)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {
                                  "vectorEnabled": false
                                }
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockCalibrationService);
    }
}