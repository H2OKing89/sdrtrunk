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
import io.github.dsheirer.web.service.DiagnosticsService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DiagnosticsControllerTest
{
    private DiagnosticsService mMockDiagnosticsService;
    private MutationRateLimiter mMockMutationRateLimiter;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockDiagnosticsService = mock(DiagnosticsService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        mMvc = MockMvcBuilders
                .standaloneSetup(new DiagnosticsController(mMockDiagnosticsService, mMockMutationRateLimiter))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void downloadProcessingReport_getRouteStreamsReport() throws Exception
    {
        Path report = Files.createTempFile("processing-report", ".log");
        report.toFile().deleteOnExit();
        Files.writeString(report, "processing-report-body", StandardCharsets.UTF_8);
        when(mMockDiagnosticsService.generateProcessingReport()).thenReturn(report);

        mMvc.perform(get("/api/v1/diagnostics/reports/processing"))
                .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN_VALUE))
            .andExpect(header().exists("Content-Length"))
            .andExpect(content().string("processing-report-body"));
    }

    @Test
    void downloadThreadDumpReport_getRouteStreamsReport() throws Exception
    {
        Path report = Files.createTempFile("thread-dump-report", ".log");
        report.toFile().deleteOnExit();
        Files.writeString(report, "thread-dump-body", StandardCharsets.UTF_8);
        when(mMockDiagnosticsService.generateThreadDumpReport()).thenReturn(report);

        mMvc.perform(get("/api/v1/diagnostics/reports/thread-dump"))
                .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN_VALUE))
            .andExpect(header().exists("Content-Length"))
            .andExpect(header().exists("Content-Disposition"))
            .andExpect(content().string("thread-dump-body"));
    }
}