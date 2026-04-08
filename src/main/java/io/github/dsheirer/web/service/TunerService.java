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

import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.source.SourceException;
import io.github.dsheirer.source.tuner.airspy.AirspyTunerConfiguration;
import io.github.dsheirer.source.tuner.airspy.AirspyTunerController;
import io.github.dsheirer.source.tuner.configuration.TunerConfiguration;
import io.github.dsheirer.source.tuner.hydrasdr.HydraSdrTunerConfiguration;
import io.github.dsheirer.source.tuner.hydrasdr.HydraSdrTunerController;
import io.github.dsheirer.source.tuner.manager.DiscoveredRecordingTuner;
import io.github.dsheirer.source.tuner.manager.DiscoveredTuner;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.source.tuner.recording.RecordingTunerConfiguration;
import io.github.dsheirer.source.tuner.rtl.RTL2832TunerController;
import io.github.dsheirer.source.tuner.sdrplay.RspTunerController;
import io.github.dsheirer.source.tuner.sdrplay.api.parameter.tuner.Rsp2AntennaSelection;
import io.github.dsheirer.source.tuner.sdrplay.rsp2.Rsp2TunerController;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.TunerDTO;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade over {@link TunerManager}.
 */
public class TunerService
{
    private static final Logger LOGGER = LoggerFactory.getLogger(TunerService.class);

    private enum TunerField
    {
        BIAS_T,
        LNA_MIXER_AGC,
        IF_GAIN,
        MIXER_GAIN,
        LNA_GAIN,
        AGC_MODE,
        BASEBAND_GR,
        ANTENNA_SELECTION
    }
    private final TunerManager mTunerManager;
    private final UserPreferences mUserPreferences;

    public TunerService(TunerManager tunerManager, UserPreferences userPreferences)
    {
        mTunerManager = tunerManager;
        mUserPreferences = userPreferences;
    }

    /** Returns all discovered tuners, including unstarted recording tuners. */
    public List<TunerDTO> getAllTuners()
    {
        return getAllDiscoveredTuners().stream()
                .filter(dt -> dt.hasTuner() || dt instanceof DiscoveredRecordingTuner)
                .map(this::toDTO)
                .toList();
    }

    /** Returns a single tuner by its unique ID string. */
    public Optional<TunerDTO> getTuner(String uniqueId)
    {
        return getAllDiscoveredTuners().stream()
                .filter(dt -> {
                    if(dt.hasTuner() && uniqueId.equals(dt.getTuner().getUniqueID()))
                        return true;
                    if(dt instanceof DiscoveredRecordingTuner drt)
                        return uniqueId.equals(drt.getRecordingTunerConfiguration().getUniqueID());
                    return false;
                })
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
        if(!dt.hasTuner() || dt.getTuner() == null || dt.getTuner().getTunerController() == null)
        {
            return Optional.empty();
        }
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
        FxThreadHelper.runAndWait(() -> dt.setEnabled(enabled));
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

    /**
     * Creates a new recording tuner from the given WAV file path with the specified center frequency.
     *
     * @param path          absolute path to a baseband IQ WAV recording
     * @param frequencyHz   optional center frequency of the recording in Hz; when null, the
     *                      recording tuner retains its default configuration frequency
     * @return DTO for the newly created recording tuner
     */
    public TunerDTO addRecordingTuner(String path, Long frequencyHz)
    {
        RecordingTunerConfiguration config = RecordingTunerConfiguration.create();
        config.setPath(path);
        if(frequencyHz != null)
        {
            config.setFrequency(frequencyHz);
        }
        mTunerManager.getTunerConfigurationManager().addTunerConfiguration(config);
        DiscoveredRecordingTuner drt = new DiscoveredRecordingTuner(mUserPreferences, config);
        drt.addTunerStatusListener(mTunerManager);
        mTunerManager.getDiscoveredTunerModel().addDiscoveredTuner(drt);
        return toDTO(drt);
    }

    /**
     * Removes the recording tuner with the given configuration unique ID.
     *
     * @param uniqueId configuration unique ID (from {@link TunerDTO#getId()})
     * @return true if found and removed, false if not found
     */
    public boolean removeRecordingTuner(String uniqueId)
    {
        Optional<DiscoveredRecordingTuner> match = findDiscoveredRecordingTuner(uniqueId);
        if(match.isEmpty())
        {
            return false;
        }
        DiscoveredRecordingTuner drt = match.get();
        drt.stop();
        mTunerManager.getTunerConfigurationManager().removeTunerConfiguration(drt.getTunerConfiguration());
        mTunerManager.getDiscoveredTunerModel().removeDiscoveredTuner(drt);
        return true;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Optional<DiscoveredTuner> findDiscoveredTuner(String uniqueId)
    {
        var availableTuners = mTunerManager.getDiscoveredTunerModel().getAvailableTuners();
        List<DiscoveredTuner> snapshot;

        synchronized(availableTuners)
        {
            snapshot = new ArrayList<>(availableTuners);
        }

        return snapshot
                .stream()
                .filter(dt -> dt.hasTuner() && uniqueId.equals(dt.getTuner().getUniqueID()))
                .findFirst();
    }

    private Optional<DiscoveredRecordingTuner> findDiscoveredRecordingTuner(String uniqueId)
    {
        return getAllDiscoveredTuners().stream()
                .filter(dt -> dt instanceof DiscoveredRecordingTuner drt
                        && uniqueId.equals(drt.getRecordingTunerConfiguration().getUniqueID()))
                .map(dt -> (DiscoveredRecordingTuner) dt)
                .findFirst();
    }

    /**
     * Returns a snapshot of all discovered tuners including unstarted recording tuners.
     * Uses index-based iteration since {@link io.github.dsheirer.source.tuner.ui.DiscoveredTunerModel#getAvailableTuners()}
     * only returns started tuners.
     */
    private List<DiscoveredTuner> getAllDiscoveredTuners()
    {
        var model = mTunerManager.getDiscoveredTunerModel();
        synchronized(model)
        {
            return new ArrayList<>(model.getDiscoveredTunerList());
        }
    }

    private void applyHardwareUpdates(DiscoveredTuner dt, TunerDTO req) throws SourceException
    {
        if(dt.getTuner() == null || dt.getTuner().getTunerController() == null)
        {
            throw new SourceException("Tuner or tuner controller is not available");
        }
        var controller = dt.getTuner().getTunerController();

        if(req.getFrequencyCorrection() != null)
        {
            controller.setFrequencyCorrection(req.getFrequencyCorrection());
        }

        if(controller instanceof RTL2832TunerController rtl)
        {
            // Validate unsupported fields before applying any hardware state.
            rejectUnsupported(req, EnumSet.of(TunerField.LNA_MIXER_AGC, TunerField.ANTENNA_SELECTION));

            try
            {
                if(req.getBiasTEnabled() != null)
                {
                    rtl.setBiasT(req.getBiasTEnabled());
                }
            }
            catch(Exception e)
            {
                throw new SourceException("RTL2832 hardware error: " + e.getMessage(), e);
            }
        }
        else if(controller instanceof HydraSdrTunerController hydra)
        {
            rejectUnsupported(req, EnumSet.of(TunerField.AGC_MODE, TunerField.ANTENNA_SELECTION));
            try
            {
                if(req.getBiasTEnabled() != null) hydra.setBiasT(req.getBiasTEnabled());
                if(req.getLnaGain() != null) hydra.setLNAGain(req.getLnaGain());
                if(req.getIfGain() != null) hydra.setIFGain(req.getIfGain());
                if(req.getMixerGain() != null) hydra.setMixerGain(req.getMixerGain());
                if(req.getLnaAgc() != null) hydra.setLNAAGC(req.getLnaAgc());
                if(req.getMixerAgc() != null) hydra.setMixerAGC(req.getMixerAgc());
            }
            catch(Exception e)
            {
                throw new SourceException("HydraSDR hardware error: " + e.getMessage(), e);
            }
        }
        else if(controller instanceof AirspyTunerController airspy)
        {
            rejectUnsupported(req, EnumSet.of(TunerField.BIAS_T, TunerField.ANTENNA_SELECTION));
            try
            {
                if(req.getLnaGain() != null) airspy.setLNAGain(req.getLnaGain());
                if(req.getIfGain() != null) airspy.setIFGain(req.getIfGain());
                if(req.getMixerGain() != null) airspy.setMixerGain(req.getMixerGain());
                if(req.getLnaAgc() != null) airspy.setLNAAGC(req.getLnaAgc());
                if(req.getMixerAgc() != null) airspy.setMixerAGC(req.getMixerAgc());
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
                    synchronized(rsp)
                    {
                        int lna = req.getLnaGain() != null ? req.getLnaGain()
                                : rsp.getControlRsp().getLNA();
                        int bbgr = req.getBasebandGainReduction() != null ? req.getBasebandGainReduction()
                                : rsp.getControlRsp().getBasebandGainReduction();
                        rsp.getControlRsp().setGain(lna, bbgr);
                    }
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

                // RSP2-specific: biasT and antenna selection
                if(rsp instanceof Rsp2TunerController rsp2)
                {
                    rejectUnsupported(req, EnumSet.of(TunerField.LNA_MIXER_AGC, TunerField.IF_GAIN,
                            TunerField.MIXER_GAIN));
                    if(req.getBiasTEnabled() != null)
                    {
                        rsp2.getControlRsp().setBiasT(req.getBiasTEnabled());
                    }
                    if(req.getAntennaSelection() != null)
                    {
                        Rsp2AntennaSelection sel;
                        try
                        {
                            sel = Rsp2AntennaSelection.valueOf(req.getAntennaSelection().toUpperCase());
                        }
                        catch(IllegalArgumentException e)
                        {
                            throw new IllegalArgumentException("Unknown antennaSelection: " + req.getAntennaSelection()
                                    + " — valid values: ANT_A, ANT_B, HIGH_Z");
                        }
                        rsp2.getControlRsp().setAntennaSelection(sel);
                    }
                }
                else
                {
                    // non-RSP2: biasT and antenna not supported
                    rejectUnsupported(req, EnumSet.of(TunerField.BIAS_T, TunerField.LNA_MIXER_AGC,
                            TunerField.IF_GAIN, TunerField.MIXER_GAIN, TunerField.ANTENNA_SELECTION));
                }
            }
            catch(Exception e)
            {
                throw new SourceException("RSP hardware error: " + e.getMessage(), e);
            }
        }
        else
        {
            rejectUnsupported(req, EnumSet.allOf(TunerField.class));
        }
    }

    /**
     * Rejects unsupported hardware-specific fields in the request.
     *
     * @param rejectBiasT         true if biasTEnabled should be rejected
     * @param rejectLnaMixerAgc   true if lnaAgc/mixerAgc should be rejected
     * @param rejectIfGain        true if ifGain should be rejected
     * @param rejectMixerGain     true if mixerGain should be rejected
     * @param rejectLnaGain       true if lnaGain should be rejected
     * @param rejectAgcMode           true if agcMode should be rejected
     * @param rejectBasebandGR        true if basebandGainReduction should be rejected
     * @param rejectAntennaSelection  true if antennaSelection should be rejected
     */
    private void rejectUnsupported(TunerDTO req, EnumSet<TunerField> unsupported)
    {
        if(unsupported.contains(TunerField.BIAS_T) && req.getBiasTEnabled() != null)
            throw new IllegalArgumentException("biasTEnabled is not supported by this tuner type");
        if(unsupported.contains(TunerField.LNA_MIXER_AGC) && (req.getLnaAgc() != null || req.getMixerAgc() != null))
            throw new IllegalArgumentException("lnaAgc/mixerAgc are not supported by this tuner type");
        if(unsupported.contains(TunerField.IF_GAIN) && req.getIfGain() != null)
            throw new IllegalArgumentException("ifGain is not supported by this tuner type");
        if(unsupported.contains(TunerField.MIXER_GAIN) && req.getMixerGain() != null)
            throw new IllegalArgumentException("mixerGain is not supported by this tuner type");
        if(unsupported.contains(TunerField.LNA_GAIN) && req.getLnaGain() != null)
            throw new IllegalArgumentException("lnaGain is not supported by this tuner type");
        if(unsupported.contains(TunerField.AGC_MODE) && req.getAgcMode() != null)
            throw new IllegalArgumentException("agcMode is not supported by this tuner type");
        if(unsupported.contains(TunerField.BASEBAND_GR) && req.getBasebandGainReduction() != null)
            throw new IllegalArgumentException("basebandGainReduction is not supported by this tuner type");
        if(unsupported.contains(TunerField.ANTENNA_SELECTION) && req.getAntennaSelection() != null)
            throw new IllegalArgumentException("antennaSelection is only supported by RSP2");
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private TunerDTO toDTO(DiscoveredTuner dt)
    {
        TunerDTO dto = new TunerDTO();
        dto.setControlReadError(false);
        dto.setControlReadErrorMessage(null);

        if(!dt.hasTuner())
        {
            // For recording tuners that haven't been started yet, populate id and name from config.
            if(dt instanceof DiscoveredRecordingTuner drt)
            {
                dto.setId(drt.getRecordingTunerConfiguration().getUniqueID());
                dto.setName(drt.getRecordingTunerConfiguration().getPath());
                dto.setRecordingPath(drt.getRecordingTunerConfiguration().getPath());
            }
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

        // For started recording tuners, also populate recordingPath.
        if(dt instanceof DiscoveredRecordingTuner drt)
        {
            dto.setRecordingPath(drt.getRecordingTunerConfiguration().getPath());
        }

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
            boolean controlReadSuccess = true;
            String controlReadErrorMessage = null;

            try
            {
                dto.setLnaGain(rsp.getControlRsp().getLNA());
                dto.setBasebandGainReduction(rsp.getControlRsp().getBasebandGainReduction());
                dto.setAgcMode(rsp.getControlRsp().getAgcMode().name());
            }
            catch(Exception e)
            {
                dto.setLnaGain(null);
                dto.setBasebandGainReduction(null);
                dto.setAgcMode(null);
                controlReadSuccess = false;
                controlReadErrorMessage = e.getMessage();
                LOGGER.warn("Transient RSP control read error ({}): {}",
                        e.getClass().getSimpleName(), e.getMessage(), e);
            }

            // RSP2-specific: biasT and antenna port
            if(rsp instanceof Rsp2TunerController rsp2)
            {
                try
                {
                    dto.setBiasTEnabled(rsp2.getControlRsp().isBiasT());
                    dto.setAntennaSelection(rsp2.getControlRsp().getAntennaSelection().name());
                }
                catch(Exception e)
                {
                    dto.setBiasTEnabled(null);
                    dto.setAntennaSelection(null);
                    controlReadSuccess = false;
                    if(controlReadErrorMessage == null || controlReadErrorMessage.isBlank())
                    {
                        controlReadErrorMessage = e.getMessage();
                    }

                    // Logged at WARN so repeated hardware initialisation failures are visible
                    // to operators without requiring debug-level logging enabled.
                    LOGGER.warn("Transient RSP2 control read error ({}): {}",
                            e.getClass().getSimpleName(), e.getMessage(), e);
                }
            }

            dto.setControlReadError(!controlReadSuccess);
            dto.setControlReadErrorMessage(controlReadSuccess ? null : controlReadErrorMessage);
        }

        return dto;
    }
}
