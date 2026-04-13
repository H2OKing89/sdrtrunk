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

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Channel representation returned by the REST API.
 */
public class ChannelDTO
{
    private int id;
    private String uuid;
    private String name;
    private String system;
    private String site;
    private String aliasListName;
    private String decoderType;
    private List<Long> frequencyList;
    private boolean enabled;
    private boolean processing;
    private boolean autoStart;
    private Map<String, Object> decoderConfig;
    private List<String> auxiliaryDecoders;
    private List<String> recordingTypes;
    private List<String> eventLogTypes;
    private Integer autoStartOrder;
    private String preferredTuner;
    private Long preferredFrequencyHz;
    private Integer frequencyRotationDelayMs;

    public ChannelDTO() {}

    /** Convenience constructor for tests — new fields default to null/false. */
    public ChannelDTO(int id, String uuid, String name, String system, String site,
                       String aliasListName, String decoderType,
                       List<Long> frequencyList, boolean enabled, boolean processing)
    {
        this(id, uuid, name, system, site, aliasListName, decoderType,
                frequencyList, enabled, processing, false, null, null, null, null);
    }

    public ChannelDTO(int id, String uuid, String name, String system, String site,
                       String aliasListName, String decoderType,
                       List<Long> frequencyList, boolean enabled, boolean processing,
                       boolean autoStart, Map<String, Object> decoderConfig,
                       List<String> auxiliaryDecoders, List<String> recordingTypes,
                       List<String> eventLogTypes)
    {
        this(id, uuid, name, system, site, aliasListName, decoderType,
                frequencyList, enabled, processing, autoStart, decoderConfig,
                auxiliaryDecoders, recordingTypes, eventLogTypes, null, null, null, null);
    }

    public ChannelDTO(int id, String uuid, String name, String system, String site,
                       String aliasListName, String decoderType,
                       List<Long> frequencyList, boolean enabled, boolean processing,
                       boolean autoStart, Map<String, Object> decoderConfig,
                       List<String> auxiliaryDecoders, List<String> recordingTypes,
                       List<String> eventLogTypes, Integer autoStartOrder,
                       String preferredTuner, Long preferredFrequencyHz,
                       Integer frequencyRotationDelayMs)
    {
        this.id = id;
        this.uuid = uuid;
        this.name = name;
        this.system = system;
        this.site = site;
        this.aliasListName = aliasListName;
        this.decoderType = decoderType;
        this.frequencyList = frequencyList != null ? Collections.unmodifiableList(new ArrayList<>(frequencyList)) : null;
        this.enabled = enabled;
        this.processing = processing;
        this.autoStart = autoStart;
        this.decoderConfig = decoderConfig != null ? deepCopyConfig(decoderConfig) : null;
        this.auxiliaryDecoders = auxiliaryDecoders != null ? Collections.unmodifiableList(new ArrayList<>(auxiliaryDecoders)) : null;
        this.recordingTypes = recordingTypes != null ? Collections.unmodifiableList(new ArrayList<>(recordingTypes)) : null;
        this.eventLogTypes = eventLogTypes != null ? Collections.unmodifiableList(new ArrayList<>(eventLogTypes)) : null;
        this.autoStartOrder = autoStartOrder;
        this.preferredTuner = preferredTuner;
        this.preferredFrequencyHz = preferredFrequencyHz;
        this.frequencyRotationDelayMs = frequencyRotationDelayMs;
    }

    private static Map<String, Object> deepCopyConfig(Map<String, Object> decoderConfig)
    {
        LinkedHashMap<String, Object> copy = new LinkedHashMap<>();

        for(Map.Entry<String, Object> entry : decoderConfig.entrySet())
        {
            copy.put(entry.getKey(), deepCopyValue(entry.getValue()));
        }

        return Collections.unmodifiableMap(copy);
    }

    private static Object deepCopyValue(Object value)
    {
        if(value instanceof Map<?, ?> nestedMap)
        {
            LinkedHashMap<String, Object> nestedCopy = new LinkedHashMap<>();
            for(Map.Entry<?, ?> entry : nestedMap.entrySet())
            {
                nestedCopy.put(String.valueOf(entry.getKey()), deepCopyValue(entry.getValue()));
            }
            return Collections.unmodifiableMap(nestedCopy);
        }

        if(value instanceof List<?> nestedList)
        {
            List<Object> nestedCopy = new ArrayList<>(nestedList.size());
            for(Object item : nestedList)
            {
                nestedCopy.add(deepCopyValue(item));
            }
            return Collections.unmodifiableList(nestedCopy);
        }

        return value;
    }

    public int getId() { return id; }
    public String getUuid() { return uuid; }
    public String getName() { return name; }
    public String getSystem() { return system; }
    public String getSite() { return site; }
    public String getAliasListName() { return aliasListName; }
    public String getDecoderType() { return decoderType; }
    public List<Long> getFrequencyList() { return frequencyList != null ? frequencyList : Collections.emptyList(); }
    public boolean isEnabled() { return enabled; }
    public boolean isProcessing() { return processing; }
    public boolean isAutoStart() { return autoStart; }
    public Map<String, Object> getDecoderConfig() { return decoderConfig != null ? decoderConfig : Collections.emptyMap(); }
    public List<String> getAuxiliaryDecoders() { return auxiliaryDecoders != null ? auxiliaryDecoders : Collections.emptyList(); }
    public List<String> getRecordingTypes() { return recordingTypes != null ? recordingTypes : Collections.emptyList(); }
    public List<String> getEventLogTypes() { return eventLogTypes != null ? eventLogTypes : Collections.emptyList(); }
    public Integer getAutoStartOrder() { return autoStartOrder; }
    public String getPreferredTuner() { return preferredTuner; }
    public Long getPreferredFrequencyHz() { return preferredFrequencyHz; }
    public Integer getFrequencyRotationDelayMs() { return frequencyRotationDelayMs; }
}
