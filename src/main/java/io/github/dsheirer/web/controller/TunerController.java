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
import io.github.dsheirer.web.dto.TunerDTO;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.TunerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for tuner management (read and write operations).
 * Exposes GET endpoints to list/inspect tuners and PUT endpoints to
 * update frequency ({@code /tuners/{id}/frequency}) and enabled state
 * ({@code /tuners/{id}/enabled}).
 */
@RestController
@RequestMapping("/api/v1/tuners")
@Tag(name = "Tuners", description = "SDR hardware tuner management")
public class TunerController
{
    private final TunerService mTunerService;
    private final MutationRateLimiter mMutationRateLimiter;

    /** Typed request body for the set-frequency endpoint. */
    private record FrequencyRequest(@NotNull(message = "frequencyHz is required")
                                    @Positive(message = "frequencyHz must be a positive integer")
                                    Long frequencyHz) {}

    /** Typed request body for the set-frequency-by-name endpoint (avoids encoded-slash issue in path). */
    private record FrequencyByNameRequest(@NotBlank(message = "tunerId is required") String tunerId,
                                          @NotNull(message = "frequencyHz is required")
                                          @Positive(message = "frequencyHz must be a positive integer")
                                          Long frequencyHz) {}

    /** Typed request body for the set-enabled endpoint. */
    private record EnabledRequest(@NotNull(message = "enabled field is required") Boolean enabled) {}

    /** Typed request body for creating a recording tuner. */
    private record AddRecordingRequest(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Path to the WAV recording that backs the virtual tuner")
            @NotBlank(message = "recordingPath is required")
            String recordingPath,
            @Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true,
                    description = "Optional center frequency override in Hz; defaults to the recording tuner preset")
            @Positive(message = "centerFrequencyHz must be a positive integer")
            Long centerFrequencyHz) {}

    public TunerController(TunerService tunerService, MutationRateLimiter mutationRateLimiter)
    {
        mTunerService = Objects.requireNonNull(tunerService, "tunerService");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter");
    }

    @GetMapping
    @Operation(summary = "List all discovered tuners")
    public ResponseEntity<List<TunerDTO>> getAllTuners()
    {
        return ResponseEntity.ok(mTunerService.getAllTuners());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single tuner by its unique ID")
    public ResponseEntity<TunerDTO> getTuner(@PathVariable String id)
    {
        return mTunerService.getTuner(id)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Tuner not found: " + id));
    }

    @PutMapping("/{id}/frequency")
    @Operation(summary = "Retune to the specified frequency (Hz)")
    public ResponseEntity<TunerDTO> setFrequency(@PathVariable String id,
                                                 @Valid @RequestBody FrequencyRequest request,
                                                 HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        try
        {
            return mTunerService.setFrequency(id, request.frequencyHz())
                    .map(ResponseEntity::ok)
                    .orElseThrow(() -> new NoSuchElementException("Tuner not found: " + id));
        }
        catch(SourceException e)
        {
            throw new IllegalArgumentException("Frequency rejected: " + e.getMessage(), e);
        }
    }

    @PutMapping("/frequency")
    @Operation(summary = "Retune by name (tunerId in body — avoids %2F path encoding issues)")
    public ResponseEntity<TunerDTO> setFrequencyByName(@Valid @RequestBody FrequencyByNameRequest request,
                                                        HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        try
        {
            return mTunerService.setFrequency(request.tunerId(), request.frequencyHz())
                    .map(ResponseEntity::ok)
                    .orElseThrow(() -> new NoSuchElementException("Tuner not found: " + request.tunerId()));
        }
        catch(SourceException e)
        {
            throw new IllegalArgumentException("Frequency rejected: " + e.getMessage(), e);
        }
    }

    @PutMapping("/{id}/enabled")
    @Operation(summary = "Enable or disable a tuner")
    public ResponseEntity<TunerDTO> setEnabled(@PathVariable String id,
                                               @Valid @RequestBody EnabledRequest request,
                                               HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        return mTunerService.setEnabled(id, request.enabled())
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Tuner not found: " + id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update hardware controls (PPM, gains, AGC, Bias-T, etc.)")
    public ResponseEntity<TunerDTO> updateTuner(@PathVariable String id,
                                                 @Valid @RequestBody TunerDTO request,
                                                 HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        try
        {
            return mTunerService.updateTuner(id, request)
                    .map(ResponseEntity::ok)
                    .orElseThrow(() -> new NoSuchElementException("Tuner not found: " + id));
        }
        catch(SourceException e)
        {
            throw new IllegalArgumentException("Hardware control rejected: " + e.getMessage(), e);
        }
    }

    @PostMapping("/recordings")
    @Operation(summary = "Add a new recording-based tuner from a WAV file path")
    public ResponseEntity<TunerDTO> addRecordingTuner(@Valid @RequestBody AddRecordingRequest request,
                                                      HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        TunerDTO created = mTunerService.addRecordingTuner(request.recordingPath(), request.centerFrequencyHz());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @DeleteMapping("/recordings/{id}")
    @Operation(summary = "Remove a recording tuner by its configuration unique ID")
    public ResponseEntity<Void> removeRecordingTuner(@PathVariable String id,
                                                     HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        boolean removed = mTunerService.removeRecordingTuner(id);
        if(!removed)
        {
            throw new NoSuchElementException("Recording tuner not found: " + id);
        }
        return ResponseEntity.noContent().build();
    }
}
