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

import java.util.Collections;
import java.util.List;

/**
 * Channel representation returned by the REST API.
 *
 * Note: {@code id} is the integer channel-ID used in Phase 1.  UUID backfill (Phase 2) will
 * add a stable string UUID field alongside this.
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

    public ChannelDTO() {}

    public ChannelDTO(int id, String uuid, String name, String system, String site,
                       String aliasListName, String decoderType,
                       List<Long> frequencyList, boolean enabled, boolean processing)
    {
        this.id = id;
        this.uuid = uuid;
        this.name = name;
        this.system = system;
        this.site = site;
        this.aliasListName = aliasListName;
        this.decoderType = decoderType;
        this.frequencyList = frequencyList;
        this.enabled = enabled;
        this.processing = processing;
    }

    public int getId() { return id; }
    public String getUuid() { return uuid; }
    public String getName() { return name; }
    public String getSystem() { return system; }
    public String getSite() { return site; }
    public String getAliasListName() { return aliasListName; }
    public String getDecoderType() { return decoderType; }
    public List<Long> getFrequencyList() { return frequencyList != null ? Collections.unmodifiableList(frequencyList) : Collections.emptyList(); }
    public boolean isEnabled() { return enabled; }
    public boolean isProcessing() { return processing; }
}
