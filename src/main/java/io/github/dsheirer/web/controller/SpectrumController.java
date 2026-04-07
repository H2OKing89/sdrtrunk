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
import io.github.dsheirer.web.bridge.WebSpectralService;
import io.github.dsheirer.web.dto.TunerSpectralInfoDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    private static final Logger LOGGER = LoggerFactory.getLogger(SpectrumController.class);

    private final DiscoveredTunerModel mDiscoveredTunerModel;
    private final WebSpectralService mWebSpectralService;

    public SpectrumController(TunerManager tunerManager, WebSpectralService webSpectralService)
    {
        mDiscoveredTunerModel = Objects.requireNonNull(tunerManager, "tunerManager").getDiscoveredTunerModel();
        mWebSpectralService = Objects.requireNonNull(webSpectralService, "webSpectralService");
    }

    @GetMapping
    @Operation(summary = "List all available tuners with spectral parameters")
    public List<TunerSpectralInfoDTO> listTuners()
    {
        return mDiscoveredTunerModel.getAvailableTuners()
                .stream()
                .filter(DiscoveredTuner::isAvailable)
                .map(dt -> toDTO(dt.getId(), dt.getTuner()))
                .toList();
    }

    @GetMapping("/{tunerId}")
    @Operation(summary = "Get spectral parameters for a specific tuner")
    public ResponseEntity<TunerSpectralInfoDTO> getTunerInfo(@PathVariable String tunerId)
    {
        DiscoveredTuner discovered = mDiscoveredTunerModel.getDiscoveredTuner(tunerId);
        if(discovered == null || !discovered.isAvailable())
        {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(toDTO(tunerId, discovered.getTuner()));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private TunerSpectralInfoDTO toDTO(String tunerId, Tuner tuner)
    {
        Long centerHz = null;
        Double sampleRate = null;
        var tunerController = tuner != null ? tuner.getTunerController() : null;

        if(tunerController != null)
        {
            try
            {
                centerHz = tunerController.getFrequency();
            }
            catch(IllegalStateException e)
            {
                LOGGER.warn("Spectrum: could not read center frequency for '{}': {}", tunerId, e.getMessage());
            }

            try
            {
                sampleRate = tunerController.getSampleRate();
            }
            catch(IllegalStateException e)
            {
                LOGGER.warn("Spectrum: could not read sample rate for '{}': {}", tunerId, e.getMessage());
            }
        }

        return new TunerSpectralInfoDTO(
                tunerId,
            tuner != null ? tuner.getPreferredName() : tunerId,
                centerHz,
                sampleRate,
                mWebSpectralService.getDftSize().getSize() / 2,
                mWebSpectralService.getFrameRate()
        );
    }
}
