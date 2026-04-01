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

import io.github.dsheirer.source.SourceException;
import io.github.dsheirer.source.tuner.airspy.AirspyTunerConfiguration;
import io.github.dsheirer.source.tuner.airspy.AirspyTunerController;
import io.github.dsheirer.source.tuner.configuration.TunerConfiguration;
import io.github.dsheirer.source.tuner.hydrasdr.HydraSdrTunerConfiguration;
import io.github.dsheirer.source.tuner.hydrasdr.HydraSdrTunerController;
import io.github.dsheirer.source.tuner.manager.DiscoveredTuner;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.source.tuner.rtl.RTL2832TunerController;
import io.github.dsheirer.source.tuner.sdrplay.RspTunerController;
import io.github.dsheirer.source.tuner.sdrplay.RspTunerConfiguration;
import io.github.dsheirer.web.FxThreadHelper;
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

    // ── Mutations ─────────────────────────────────────────────────────────────

    /**
     * Retunes the specified tuner to the given frequency in Hz.
     *
     * @param uniqueId   tuner unique ID
     * @param frequencyHz target frequency in Hz
     * @return updated DTO, or empty if tuner not found
     * @throws SourceException if the underlying controller rejects the frequency
     */
    public Optional<TunerDTO> setFrequency(String uniqueId, long frequencyHz) throws SourceException
    {
        Optional<DiscoveredTuner> match = findDiscoveredTuner(uniqueId);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        DiscoveredTuner dt = match.get();
        dt.getTuner().getTunerController().setFrequency(frequencyHz);
        return Optional.of(toDTO(dt));
    }

    /**
     * Enables or disables the specified tuner.
     *
     * @param uniqueId tuner unique ID
     * @param enabled  target enabled state
     * @return updated DTO, or empty if tuner not found
     */
    public Optional<TunerDTO> setEnabled(String uniqueId, boolean enabled)
    {
        Optional<DiscoveredTuner> match = findDiscoveredTuner(uniqueId);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        DiscoveredTuner dt = match.get();
        FxThreadHelper.runOnFxThread(() -> dt.setEnabled(enabled));
        return Optional.of(toDTO(dt));
    }

    /**
     * Updates hardware-specific tuner controls from the supplied DTO.
     * Only non-null fields in the request are applied; unsupported fields cause a
     * {@link IllegalArgumentException} with HTTP 422.
     *
     * @param uniqueId tuner unique ID
     * @param req      DTO containing only the fields to change
     * @return updated DTO, or empty if tuner not found
     */
    public Optional<TunerDTO> updateTuner(String uniqueId, TunerDTO req) throws SourceException
    {
        Optional<DiscoveredTuner> match = findDiscoveredTuner(uniqueId);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        DiscoveredTuner dt = match.get();
        applyHardwareUpdates(dt, req);
        return Optional.of(toDTO(dt));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Optional<DiscoveredTuner> findDiscoveredTuner(String uniqueId)
    {
        return mTunerManager.getDiscoveredTunerModel().getAvailableTuners()
                .stream()
                .filter(dt -> dt.hasTuner() && uniqueId.equals(dt.getTuner().getUniqueID()))
                .findFirst();
    }

    private void applyHardwareUpdates(DiscoveredTuner dt, TunerDTO req) throws SourceException
    {
        var controller = dt.getTuner().getTunerController();

        if(req.getFrequencyCorrection() != null)
        {
            controller.setFrequencyCorrection(req.getFrequencyCorrection());
        }

        if(controller instanceof RTL2832TunerController rtl)
        {
            if(req.getBiasTEnabled() != null) rtl.setBiasT(req.getBiasTEnabled());
            rejectUnsupported(req, false, true, false, false, false, false, false);
        }
        else if(controller instanceof HydraSdrTunerController hydra)
        {
            try
            {
                if(req.getBiasTEnabled() != null) hydra.setBiasT(req.getBiasTEnabled());
                if(req.getLnaGain() != null) hydra.setLNAGain(req.getLnaGain());
                if(req.getIfGain() != null) hydra.setIFGain(req.getIfGain());
                if(req.getMixerGain() != null) hydra.setMixerGain(req.getMixerGain());
                if(req.getLnaAgc() != null) hydra.setLNAAGC(req.getLnaAgc());
                if(req.getMixerAgc() != null) hydra.setMixerAGC(req.getMixerAgc());
                rejectUnsupported(req, false, false, false, false, false, true, false);
            }
            catch(Exception e)
            {
                throw new SourceException("HydraSDR hardware error: " + e.getMessage(), e);
            }
        }
        else if(controller instanceof AirspyTunerController airspy)
        {
            try
            {
                if(req.getLnaGain() != null) airspy.setLNAGain(req.getLnaGain());
                if(req.getIfGain() != null) airspy.setIFGain(req.getIfGain());
                if(req.getMixerGain() != null) airspy.setMixerGain(req.getMixerGain());
                if(req.getLnaAgc() != null) airspy.setLNAAGC(req.getLnaAgc());
                if(req.getMixerAgc() != null) airspy.setMixerAGC(req.getMixerAgc());
                rejectUnsupported(req, true, false, false, false, false, false, false);
            }
            catch(Exception e)
            {
                throw new SourceException("Airspy hardware error: " + e.getMessage(), e);
            }
        }
        else if(controller instanceof RspTunerController rsp)
        {
            try
            {
                if(req.getLnaGain() != null || req.getBasebandGainReduction() != null)
                {
                    int lna = req.getLnaGain() != null ? req.getLnaGain()
                            : rsp.getControlRsp().getLNA();
                    int bbgr = req.getBasebandGainReduction() != null ? req.getBasebandGainReduction()
                            : rsp.getControlRsp().getBasebandGainReduction();
                    rsp.getControlRsp().setGain(lna, bbgr);
                }
                if(req.getAgcMode() != null)
                {
                    io.github.dsheirer.source.tuner.sdrplay.api.parameter.control.AgcMode mode;
                    try
                    {
                        mode = io.github.dsheirer.source.tuner.sdrplay.api.parameter.control.AgcMode
                                .valueOf(req.getAgcMode().toUpperCase());
                    }
                    catch(IllegalArgumentException e)
                    {
                        throw new IllegalArgumentException("Unknown AgcMode: " + req.getAgcMode());
                    }
                    rsp.getControlRsp().setAgcMode(mode);
                }
                rejectUnsupported(req, true, true, true, true, false, false, true);
            }
            catch(IllegalArgumentException e)
            {
                throw e;
            }
            catch(Exception e)
            {
                throw new SourceException("RSP hardware error: " + e.getMessage(), e);
            }
        }
        else
        {
            rejectUnsupported(req, true, true, true, true, true, true, true);
        }
    }

    /**
     * Rejects unsupported hardware-specific fields in the request.
     *
     * @param rejectBiasT         true if biasTEnabled should be rejected
     * @param rejectLnaIfMixer    true if lnaGain/ifGain/mixerGain should be rejected
     * @param rejectLnaMixerAgc   true if lnaAgc/mixerAgc should be rejected
     * @param rejectAgcMode       true if agcMode should be rejected
     * @param rejectMixerGain     true if mixerGain specifically should be rejected (Airspy has no mixerGain without biasT)
     * @param rejectBiasTOnly     true if biasTEnabled is unsupported (distinct from rejectBiasT)
     * @param rejectBasebandGR    true if basebandGainReduction should be rejected
     */
    private void rejectUnsupported(TunerDTO req,
                                    boolean rejectBiasT,
                                    boolean rejectLnaMixerAgc,
                                    boolean rejectIfGain,
                                    boolean rejectMixerGain,
                                    boolean rejectLnaGain,
                                    boolean rejectAgcMode,
                                    boolean rejectBasebandGR)
    {
        if(rejectBiasT && req.getBiasTEnabled() != null)
            throw new IllegalArgumentException("biasTEnabled is not supported by this tuner type");
        if(rejectLnaMixerAgc && (req.getLnaAgc() != null || req.getMixerAgc() != null))
            throw new IllegalArgumentException("lnaAgc/mixerAgc are not supported by this tuner type");
        if(rejectIfGain && req.getIfGain() != null)
            throw new IllegalArgumentException("ifGain is not supported by this tuner type");
        if(rejectMixerGain && req.getMixerGain() != null)
            throw new IllegalArgumentException("mixerGain is not supported by this tuner type");
        if(rejectLnaGain && req.getLnaGain() != null)
            throw new IllegalArgumentException("lnaGain is not supported by this tuner type");
        if(rejectAgcMode && req.getAgcMode() != null)
            throw new IllegalArgumentException("agcMode is not supported by this tuner type");
        if(rejectBasebandGR && req.getBasebandGainReduction() != null)
            throw new IllegalArgumentException("basebandGainReduction is not supported by this tuner type");
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private TunerDTO toDTO(DiscoveredTuner dt)
    {
        TunerDTO dto = new TunerDTO();

        if(!dt.hasTuner())
        {
            dto.setType(dt.getTunerClass().name());
            dto.setEnabled(dt.isEnabled());
            dto.setStatus(dt.getTunerStatus().name());
            return dto;
        }

        dto.setId(dt.getTuner().getUniqueID());
        dto.setType(dt.getTuner().getTunerType().name());
        dto.setName(dt.getTuner().getPreferredName());
        dto.setCenterFrequencyHz(dt.getTuner().getTunerController().getFrequency());
        dto.setSampleRate(dt.getTuner().getTunerController().getSampleRate());
        dto.setEnabled(dt.isEnabled());
        dto.setStatus(dt.getTunerStatus().name());
        dto.setFrequencyCorrection(dt.getTuner().getTunerController().getFrequencyCorrection());

        TunerConfiguration config = dt.getTunerConfiguration();

        if(dt.getTuner().getTunerController() instanceof RTL2832TunerController rtl)
        {
            dto.setBiasTEnabled(rtl.isBiasT());
        }
        else if(dt.getTuner().getTunerController() instanceof HydraSdrTunerController
                && config instanceof HydraSdrTunerConfiguration hydraConf)
        {
            dto.setBiasTEnabled(hydraConf.isBiasT());
            dto.setLnaGain(hydraConf.getLNAGain());
            dto.setIfGain(hydraConf.getIFGain());
            dto.setMixerGain(hydraConf.getMixerGain());
            dto.setLnaAgc(hydraConf.isLNAAGC());
            dto.setMixerAgc(hydraConf.isMixerAGC());
        }
        else if(dt.getTuner().getTunerController() instanceof AirspyTunerController
                && config instanceof AirspyTunerConfiguration airspyConf)
        {
            dto.setLnaGain(airspyConf.getLNAGain());
            dto.setIfGain(airspyConf.getIFGain());
            dto.setMixerGain(airspyConf.getMixerGain());
            dto.setLnaAgc(airspyConf.isLNAAGC());
            dto.setMixerAgc(airspyConf.isMixerAGC());
        }
        else if(dt.getTuner().getTunerController() instanceof RspTunerController rsp)
        {
            dto.setLnaGain(rsp.getControlRsp().getLNA());
            dto.setBasebandGainReduction(rsp.getControlRsp().getBasebandGainReduction());
            dto.setAgcMode(rsp.getControlRsp().getAgcMode().name());
        }

        return dto;
    }
}
