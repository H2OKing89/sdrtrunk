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

import io.github.dsheirer.web.dto.TunerDTO;
import io.github.dsheirer.web.service.TunerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for tuner read operations (Phase 1 — read-only).
 */
@RestController
@RequestMapping("/api/v1/tuners")
@Tag(name = "Tuners", description = "SDR hardware tuner management")
public class TunerController
{
    private final TunerService mTunerService;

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
}
