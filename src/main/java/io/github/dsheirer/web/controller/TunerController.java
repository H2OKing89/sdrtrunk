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
import io.github.dsheirer.web.service.TunerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

    /** Typed request body for the set-frequency endpoint. */
    private record FrequencyRequest(Long frequencyHz) {}

    /** Typed request body for the set-frequency-by-name endpoint (avoids encoded-slash issue in path). */
    private record FrequencyByNameRequest(String tunerId, Long frequencyHz) {}

    /** Typed request body for the set-enabled endpoint. */
    private record EnabledRequest(Boolean enabled) {}

    /** Typed request body for creating a recording tuner. */
    private record AddRecordingRequest(String recordingPath, Long centerFrequencyHz) {}

    public TunerController(TunerService tunerService)
    {
        mTunerService = tunerService;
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
                                                  @RequestBody FrequencyRequest request)
    {
        Long frequencyHz = request.frequencyHz();
        if(frequencyHz == null || frequencyHz <= 0)
        {
            throw new IllegalArgumentException("frequencyHz must be a positive integer");
        }
        try
        {
            return mTunerService.setFrequency(id, frequencyHz)
                    .map(ResponseEntity::ok)
                    .orElseThrow(() -> new NoSuchElementException("Tuner not found: " + id));
        }
        catch(SourceException e)
        {
            throw new IllegalArgumentException("Frequency rejected: " + e.getMessage());
        }
    }

    @PutMapping("/frequency")
    @Operation(summary = "Retune by name (tunerId in body — avoids %2F path encoding issues)")
    public ResponseEntity<TunerDTO> setFrequencyByName(@RequestBody FrequencyByNameRequest request)
    {
        if(request.tunerId() == null || request.tunerId().isBlank())
        {
            throw new IllegalArgumentException("tunerId is required");
        }
        Long frequencyHz = request.frequencyHz();
        if(frequencyHz == null || frequencyHz <= 0)
        {
            throw new IllegalArgumentException("frequencyHz must be a positive integer");
        }
        try
        {
            return mTunerService.setFrequency(request.tunerId(), frequencyHz)
                    .map(ResponseEntity::ok)
                    .orElseThrow(() -> new NoSuchElementException("Tuner not found: " + request.tunerId()));
        }
        catch(SourceException e)
        {
            throw new IllegalArgumentException("Frequency rejected: " + e.getMessage());
        }
    }

    @PutMapping("/{id}/enabled")
    @Operation(summary = "Enable or disable a tuner")
    public ResponseEntity<TunerDTO> setEnabled(@PathVariable String id,
                                                @RequestBody EnabledRequest request)
    {
        Boolean enabled = request.enabled();
        if(enabled == null)
        {
            throw new IllegalArgumentException("enabled field is required");
        }
        return mTunerService.setEnabled(id, enabled)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Tuner not found: " + id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update hardware controls (PPM, gains, AGC, Bias-T, etc.)")
    public ResponseEntity<TunerDTO> updateTuner(@PathVariable String id,
                                                 @RequestBody TunerDTO request)
    {
        try
        {
            return mTunerService.updateTuner(id, request)
                    .map(ResponseEntity::ok)
                    .orElseThrow(() -> new NoSuchElementException("Tuner not found: " + id));
        }
        catch(SourceException e)
        {
            throw new IllegalArgumentException("Hardware control rejected: " + e.getMessage());
        }
    }

    @PostMapping
    @Operation(summary = "Add a new recording-based tuner from a WAV file path")
    public ResponseEntity<TunerDTO> addRecordingTuner(@RequestBody AddRecordingRequest request)
    {
        if(request.recordingPath() == null || request.recordingPath().isBlank())
        {
            throw new IllegalArgumentException("recordingPath is required");
        }
        if(request.centerFrequencyHz() == null || request.centerFrequencyHz() <= 0)
        {
            throw new IllegalArgumentException("centerFrequencyHz must be a positive integer");
        }
        TunerDTO created = mTunerService.addRecordingTuner(request.recordingPath(), request.centerFrequencyHz());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remove a recording tuner by its configuration unique ID")
    public ResponseEntity<Void> removeRecordingTuner(@PathVariable String id)
    {
        boolean removed = mTunerService.removeRecordingTuner(id);
        if(!removed)
        {
            throw new NoSuchElementException("Recording tuner not found: " + id);
        }
        return ResponseEntity.noContent().build();
    }
}
