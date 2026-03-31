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

package io.github.dsheirer.web.service;

import io.github.dsheirer.source.tuner.manager.DiscoveredTuner;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.web.dto.TunerDTO;
import java.util.List;
import java.util.Optional;

/**
 * Service facade over {@link TunerManager}.
 */
public class TunerService
{
    private final TunerManager mTunerManager;

    public TunerService(TunerManager tunerManager)
    {
        mTunerManager = tunerManager;
    }

    /** Returns all discovered tuners. */
    public List<TunerDTO> getAllTuners()
    {
        return mTunerManager.getDiscoveredTunerModel().getAvailableTuners()
                .stream()
                .filter(DiscoveredTuner::hasTuner)
                .map(this::toDTO)
                .toList();
    }

    /** Returns a single tuner by its unique ID string. */
    public Optional<TunerDTO> getTuner(String uniqueId)
    {
        return mTunerManager.getDiscoveredTunerModel().getAvailableTuners()
                .stream()
                .filter(dt -> dt.hasTuner() && uniqueId.equals(dt.getTuner().getUniqueID()))
                .findFirst()
                .map(this::toDTO);
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private TunerDTO toDTO(DiscoveredTuner dt)
    {
        if(!dt.hasTuner())
        {
            return new TunerDTO(null, dt.getTunerClass().name(), null,
                    0L, 0.0, dt.isEnabled(), dt.getTunerStatus().name());
        }

        return new TunerDTO(
                dt.getTuner().getUniqueID(),
                dt.getTuner().getTunerType().name(),
                dt.getTuner().getPreferredName(),
                dt.getTuner().getTunerController().getFrequency(),
                dt.getTuner().getTunerController().getSampleRate(),
                dt.isEnabled(),
                dt.getTunerStatus().name()
        );
    }
}
