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

package io.github.dsheirer.web.dto;

/**
 * Tuner representation returned by the REST API.
 *
 * <p>The hardware-specific optional fields ({@code frequencyCorrection},
 * {@code biasTEnabled}, {@code lnaGain}, {@code ifGain}, {@code mixerGain},
 * {@code lnaAgc}, {@code mixerAgc}, {@code agcMode}) are {@code null} when the
 * underlying device does not support the respective control.
 */
public class TunerDTO
{
    // ── Common ────────────────────────────────────────────────────────────────
    private String id;
    private String type;
    private String name;
    private Long centerFrequencyHz;
    private Double sampleRate;
    private Boolean enabled;
    private String status;

    // ── All hardware tuners ───────────────────────────────────────────────────
    /** PPM frequency-error correction, null if controller doesn't support it. */
    private Double frequencyCorrection;

    // ── RTL2832 / HydraSDR ───────────────────────────────────────────────────
    /** True when Bias-T (5 V phantom power on antenna port) is active. Null if unsupported. */
    private Boolean biasTEnabled;

    // ── Airspy / HydraSDR ────────────────────────────────────────────────────
    /** Current LNA gain value. Null if unsupported. */
    private Integer lnaGain;
    /** Current IF gain value. Null if unsupported. */
    private Integer ifGain;
    /** Current mixer gain value. Null if unsupported. */
    private Integer mixerGain;
    /** True when LNA automatic gain control is enabled. Null if unsupported. */
    private Boolean lnaAgc;
    /** True when Mixer automatic gain control is enabled. Null if unsupported. */
    private Boolean mixerAgc;

    // ── RSP ───────────────────────────────────────────────────────────────────
    /** AGC mode string (e.g. {@code "ENABLE"}, {@code "DISABLE"}). Null if unsupported. */
    private String agcMode;
    /** Baseband gain reduction (RSP). Null if unsupported. */
    private Integer basebandGainReduction;

    // ── RSP2 ──────────────────────────────────────────────────────────────────
    /** Antenna port selection (e.g. {@code "ANT_A"}, {@code "ANT_B"}, {@code "HIGH_Z"}). RSP2 only; null otherwise. */
    private String antennaSelection;
    /** True when a controller read failed while populating runtime control values. */
    private Boolean controlReadError;
    /** Optional message describing the control-read failure when {@code controlReadError} is true. */
    private String controlReadErrorMessage;

    // ── Recording Tuner ───────────────────────────────────────────────────────
    /** Absolute file path for recording-based tuners. Null for hardware tuners. */
    private String recordingPath;

    public TunerDTO() {}

    // ── Common getters / setters ─────────────────────────────────────────────

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Long getCenterFrequencyHz() { return centerFrequencyHz; }
    public void setCenterFrequencyHz(Long centerFrequencyHz) { this.centerFrequencyHz = centerFrequencyHz; }

    public Double getSampleRate() { return sampleRate; }
    public void setSampleRate(Double sampleRate) { this.sampleRate = sampleRate; }

    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    // ── Hardware-control getters / setters ────────────────────────────────────

    public Double getFrequencyCorrection() { return frequencyCorrection; }
    public void setFrequencyCorrection(Double frequencyCorrection) { this.frequencyCorrection = frequencyCorrection; }

    public Boolean getBiasTEnabled() { return biasTEnabled; }
    public void setBiasTEnabled(Boolean biasTEnabled) { this.biasTEnabled = biasTEnabled; }

    public Integer getLnaGain() { return lnaGain; }
    public void setLnaGain(Integer lnaGain) { this.lnaGain = lnaGain; }

    public Integer getIfGain() { return ifGain; }
    public void setIfGain(Integer ifGain) { this.ifGain = ifGain; }

    public Integer getMixerGain() { return mixerGain; }
    public void setMixerGain(Integer mixerGain) { this.mixerGain = mixerGain; }

    public Boolean getLnaAgc() { return lnaAgc; }
    public void setLnaAgc(Boolean lnaAgc) { this.lnaAgc = lnaAgc; }

    public Boolean getMixerAgc() { return mixerAgc; }
    public void setMixerAgc(Boolean mixerAgc) { this.mixerAgc = mixerAgc; }

    public String getAgcMode() { return agcMode; }
    public void setAgcMode(String agcMode) { this.agcMode = agcMode; }

    public Integer getBasebandGainReduction() { return basebandGainReduction; }
    public void setBasebandGainReduction(Integer basebandGainReduction) { this.basebandGainReduction = basebandGainReduction; }

    public String getAntennaSelection() { return antennaSelection; }
    public void setAntennaSelection(String antennaSelection) { this.antennaSelection = antennaSelection; }

    public Boolean getControlReadError() { return controlReadError; }
    public void setControlReadError(Boolean controlReadError) { this.controlReadError = controlReadError; }

    public String getControlReadErrorMessage() { return controlReadErrorMessage; }
    public void setControlReadErrorMessage(String controlReadErrorMessage) { this.controlReadErrorMessage = controlReadErrorMessage; }

    public String getRecordingPath() { return recordingPath; }
    public void setRecordingPath(String recordingPath) { this.recordingPath = recordingPath; }

    @Override
    public String toString()
    {
        return "TunerDTO{" +
                "id='" + id + '\'' +
                ", type='" + type + '\'' +
                ", name='" + name + '\'' +
                ", enabled=" + enabled +
                ", status='" + status + '\'' +
                ", centerFrequencyHz=" + centerFrequencyHz +
                '}';
    }

    /**
     * Returns a verbose representation including all hardware-control fields, suitable for debug
     * logging where detailed tuner state is required.
     */
    public String toDebugString()
    {
        return "TunerDTO{" +
                "id='" + id + '\'' +
                ", type='" + type + '\'' +
                ", name='" + name + '\'' +
                ", enabled=" + enabled +
                ", status='" + status + '\'' +
                ", centerFrequencyHz=" + centerFrequencyHz +
                ", sampleRate=" + sampleRate +
                ", frequencyCorrection=" + frequencyCorrection +
                ", biasTEnabled=" + biasTEnabled +
                ", lnaGain=" + lnaGain +
                ", ifGain=" + ifGain +
                ", mixerGain=" + mixerGain +
                ", lnaAgc=" + lnaAgc +
                ", mixerAgc=" + mixerAgc +
                ", agcMode='" + agcMode + '\'' +
                ", basebandGainReduction=" + basebandGainReduction +
                ", antennaSelection='" + antennaSelection + '\'' +
                ", controlReadError=" + controlReadError +
                ", controlReadErrorMessage='" + controlReadErrorMessage + '\'' +
                ", recordingPath='" + recordingPath + '\'' +
                '}';
    }
}
