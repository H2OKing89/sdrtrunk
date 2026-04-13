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

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Request body for channel create and update operations.
 */
public class ChannelRequestDTO
{
    @NotBlank
    private String name;
    private String system;
    private String site;
    private String aliasListName;
    /**
     * Frequency in Hz. May be {@code null} when no tuner source is configured for this channel.
     * When specified, must be a positive value.
     */
    @Positive(message = "frequencyHz must be > 0 when specified")
    private Long frequencyHz;
    private List<Long> frequencyList = new ArrayList<>();
    private String preferredTuner;
    @Positive(message = "preferredFrequencyHz must be > 0 when specified")
    private Long preferredFrequencyHz;
    private Integer frequencyRotationDelayMs;
    private Integer autoStartOrder;
    @NotBlank(message = "decoderType must not be blank")
    private String decoderType;
    @NotNull
    private Map<String, Object> decoderConfig = new HashMap<>();
    @NotNull
    private List<String> auxiliaryDecoders = new ArrayList<>();
    @NotNull
    private List<String> recordingTypes = new ArrayList<>();
    @NotNull
    private List<String> eventLogTypes = new ArrayList<>();
    private Boolean autoStart;

    // ── Getters / Setters ─────────────────────────────────────────────────────

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getSystem() { return system; }
    public void setSystem(String system) { this.system = system; }

    public String getSite() { return site; }
    public void setSite(String site) { this.site = site; }

    public String getAliasListName() { return aliasListName; }
    public void setAliasListName(String aliasListName) { this.aliasListName = aliasListName; }

    /** Frequency in Hz. May be null for channels without a tuner source configured. */
    public Long getFrequencyHz() { return frequencyHz; }
    public void setFrequencyHz(Long frequencyHz) { this.frequencyHz = frequencyHz; }

    /** Ordered tuner frequencies in Hz for single- or multi-frequency tuner sources. */
    public List<Long> getFrequencyList() { return Collections.unmodifiableList(frequencyList); }
    public void setFrequencyList(List<Long> frequencyList) { this.frequencyList = frequencyList != null ? new ArrayList<>(frequencyList) : new ArrayList<>(); }

    /** Preferred tuner name for single- and multi-frequency tuner sources. */
    public String getPreferredTuner() { return preferredTuner; }
    public void setPreferredTuner(String preferredTuner) { this.preferredTuner = preferredTuner; }

    /** Preferred starting frequency in Hz when a multi-frequency source is configured. */
    public Long getPreferredFrequencyHz() { return preferredFrequencyHz; }
    public void setPreferredFrequencyHz(Long preferredFrequencyHz) { this.preferredFrequencyHz = preferredFrequencyHz; }

    /** Frequency rotation delay in milliseconds for multi-frequency tuner sources. */
    public Integer getFrequencyRotationDelayMs() { return frequencyRotationDelayMs; }
    public void setFrequencyRotationDelayMs(Integer frequencyRotationDelayMs) { this.frequencyRotationDelayMs = frequencyRotationDelayMs; }

    /** Auto-start ordering. Values less than or equal to zero clear the explicit order. */
    public Integer getAutoStartOrder() { return autoStartOrder; }
    public void setAutoStartOrder(Integer autoStartOrder) { this.autoStartOrder = autoStartOrder; }

    /** Decoder type enum name (e.g. "P25_PHASE1", "DMR"). See {@code ChannelService.applyRequest()} for supported values. */
    public String getDecoderType() { return decoderType; }
    public void setDecoderType(String decoderType) { this.decoderType = decoderType; }

    /** Decoder-specific configuration parameters. Keys and value types are decoder-specific; see {@code ChannelService.applyDecoderConfig()}. */
    public Map<String, Object> getDecoderConfig() { return Collections.unmodifiableMap(decoderConfig); }
    public void setDecoderConfig(Map<String, Object> decoderConfig) { this.decoderConfig = decoderConfig != null ? decoderConfig : new HashMap<>(); }

    /** List of auxiliary decoder type enum names (e.g. "APCO25_P1"). Unknown names are validated by {@link io.github.dsheirer.web.service.ChannelService} and will cause an {@link IllegalArgumentException} (HTTP 400) to be thrown. */
    public List<String> getAuxiliaryDecoders() { return Collections.unmodifiableList(auxiliaryDecoders); }
    public void setAuxiliaryDecoders(List<String> auxiliaryDecoders) { this.auxiliaryDecoders = auxiliaryDecoders != null ? auxiliaryDecoders : new ArrayList<>(); }

    /** List of recorder type enum names (e.g. "BASEBAND_AUDIO"). Unknown names are validated by {@link io.github.dsheirer.web.service.ChannelService} and will cause an {@link IllegalArgumentException} (HTTP 400) to be thrown. */
    public List<String> getRecordingTypes() { return Collections.unmodifiableList(recordingTypes); }
    public void setRecordingTypes(List<String> recordingTypes) { this.recordingTypes = recordingTypes != null ? recordingTypes : new ArrayList<>(); }

    /** List of event log type enum names (e.g. "CALL_EVENT"). Unknown names are validated by {@link io.github.dsheirer.web.service.ChannelService} and will cause an {@link IllegalArgumentException} (HTTP 400) to be thrown. */
    public List<String> getEventLogTypes() { return Collections.unmodifiableList(eventLogTypes); }
    public void setEventLogTypes(List<String> eventLogTypes) { this.eventLogTypes = eventLogTypes != null ? eventLogTypes : new ArrayList<>(); }

    public Boolean getAutoStart() { return autoStart; }
    public void setAutoStart(Boolean autoStart) { this.autoStart = autoStart; }
}
