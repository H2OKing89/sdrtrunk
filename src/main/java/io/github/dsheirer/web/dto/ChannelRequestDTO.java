/*
 * *****************************************************************************
 * Copyright (C) 2014-2024 Dennis Sheirer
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
    private Long frequencyHz;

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
}
