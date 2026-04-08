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
import io.github.dsheirer.web.exception.BadRequestException;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.CalibrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for vector-calibration status, async calibration runs, and preference updates.
 *
 * <ul>
 *   <li>{@code GET  /api/v1/calibration/status} — current calibration state</li>
 *   <li>{@code POST /api/v1/calibration/run}    — start async calibration; progress via
 *       {@code /topic/calibration/status}</li>
 *   <li>{@code POST /api/v1/calibration/reset}  — reset all calibrations</li>
 *   <li>{@code PUT  /api/v1/calibration/preferences} — update vectorEnabled / hideDialog</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/calibration")
@Tag(name = "Calibration", description = "Vector SIMD calibration management")
public class CalibrationController
{
    private static final Logger mLog = LoggerFactory.getLogger(CalibrationController.class);

    private final CalibrationService mCalibrationService;
    private final SimpMessagingTemplate mMessaging;
    private final MutationRateLimiter mMutationRateLimiter;

    /** Request body for the preferences endpoint. */
    public record PreferencesRequest(Boolean vectorEnabled, Boolean hideDialog) {}

    public CalibrationController(CalibrationService calibrationService,
                                 SimpMessagingTemplate messaging,
                                 MutationRateLimiter mutationRateLimiter)
    {
        mCalibrationService = Objects.requireNonNull(calibrationService, "calibrationService");
        mMessaging = Objects.requireNonNull(messaging, "messaging");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter");
    }

    @GetMapping("/status")
    @Operation(summary = "Get current calibration status")
    public ResponseEntity<CalibrationStatusDTO> getStatus()
    {
        return ResponseEntity.ok(mCalibrationService.getStatus());
    }

    @PostMapping("/run")
    @Operation(summary = "Start an async calibration run; progress pushed to /topic/calibration/status")
    public ResponseEntity<CalibrationStatusDTO> run(HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        mLog.info("Calibration run requested via REST API");
        try
        {
            mCalibrationService.startCalibration(mMessaging);
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(mCalibrationService.getStatus());
        }
        catch(IllegalStateException e)
        {
            mLog.warn("Calibration run request rejected: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT).body(mCalibrationService.getStatus());
        }
    }

    @PostMapping("/reset")
    @Operation(summary = "Reset all calibrations to uncalibrated state")
    public ResponseEntity<CalibrationStatusDTO> reset(HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        mLog.info("Calibration reset requested via REST API");
        try
        {
            return ResponseEntity.ok(mCalibrationService.resetCalibrations());
        }
        catch(IllegalStateException e)
        {
            mLog.warn("Calibration reset request rejected: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT).body(mCalibrationService.getStatus());
        }
    }

    @PutMapping("/preferences")
    @Operation(summary = "Update vectorEnabled and/or hideDialog preferences",
            operationId = "updateCalibrationPreferences")
    public ResponseEntity<CalibrationStatusDTO> updateCalibrationPreferences(
            @Valid @NotNull @RequestBody PreferencesRequest req,
            HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        if(req == null)
        {
            throw new BadRequestException("Request body is required");
        }

        boolean changeRequested = req.vectorEnabled() != null || req.hideDialog() != null;

        if(!changeRequested)
        {
            mLog.debug("Calibration preference update requested with no preference changes");
            throw new BadRequestException("At least one preference must be provided");
        }

        return ResponseEntity.ok(mCalibrationService.updatePreferences(req.vectorEnabled(), req.hideDialog()));
    }
}
