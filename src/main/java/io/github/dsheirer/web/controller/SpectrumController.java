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

import io.github.dsheirer.source.tuner.Tuner;
import io.github.dsheirer.source.tuner.manager.DiscoveredTuner;
import io.github.dsheirer.source.tuner.ui.DiscoveredTunerModel;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.spectrum.DFTSize;
import io.github.dsheirer.web.dto.TunerSpectralInfoDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for spectrum WebSocket metadata.
 *
 * <ul>
 *   <li>{@code GET /api/v1/spectrum} — list all available tuners and their spectral parameters</li>
 *   <li>{@code GET /api/v1/spectrum/{tunerId}} — parameters for a specific tuner</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/spectrum")
@Tag(name = "Spectrum", description = "Spectrum WebSocket metadata endpoints")
public class SpectrumController
{
    /** Default DFT size used by {@link io.github.dsheirer.web.bridge.WebSpectralService}. */
    private static final DFTSize DEFAULT_DFT_SIZE = DFTSize.FFT04096;

    /** Default frame rate used by {@link io.github.dsheirer.web.bridge.WebSpectralService}. */
    private static final int DEFAULT_FRAME_RATE = 20;

    private final DiscoveredTunerModel mDiscoveredTunerModel;

    public SpectrumController(TunerManager tunerManager)
    {
        mDiscoveredTunerModel = tunerManager.getDiscoveredTunerModel();
    }

    @GetMapping
    @Operation(summary = "List all available tuners with spectral parameters")
    public List<TunerSpectralInfoDTO> listTuners()
    {
        return mDiscoveredTunerModel.getAvailableTuners()
                .stream()
                .filter(DiscoveredTuner::hasTuner)
                .map(dt -> toDTO(dt.getId(), dt.getTuner()))
                .toList();
    }

    @GetMapping("/{tunerId}")
    @Operation(summary = "Get spectral parameters for a specific tuner")
    public ResponseEntity<TunerSpectralInfoDTO> getTunerInfo(@PathVariable String tunerId)
    {
        DiscoveredTuner discovered = mDiscoveredTunerModel.getDiscoveredTuner(tunerId);
        if(discovered == null || !discovered.hasTuner())
        {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(toDTO(tunerId, discovered.getTuner()));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private TunerSpectralInfoDTO toDTO(String tunerId, Tuner tuner)
    {
        long centerHz = 0L;
        double sampleRate = 0.0;
        try
        {
            centerHz = tuner.getTunerController().getFrequency();
            sampleRate = tuner.getTunerController().getSampleRate();
        }
        catch(Exception e)
        {
            // Return zeros if metadata cannot be read right now
        }

        return new TunerSpectralInfoDTO(
                tunerId,
                tuner.getPreferredName(),
                centerHz,
                sampleRate,
                DEFAULT_DFT_SIZE.getSize() / 2,
                DEFAULT_FRAME_RATE
        );
    }
}
