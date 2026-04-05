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

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.ArrayList;
import java.util.List;

/**
 * Request body for alias create and update operations.
 */
public class AliasRequestDTO
{
    @NotBlank
    private String name;
    private String aliasListName;
    private String group;
    /** Color as a 6- or 8-digit hex string, e.g. "#FF0000", "FF0000", or "#FF0000FF". */
    @Pattern(regexp = "^#?[A-Fa-f0-9]{6}([A-Fa-f0-9]{2})?$",
             message = "colorHex must be a 6- or 8-digit hex string, optionally prefixed with '#'")
    private String colorHex;
    /** Identifiers to associate with this alias (TALKGROUP, RADIO_ID, etc.). When non-null, replaces all existing user identifiers. */
    @Valid
    private List<AliasIdentifierDTO> identifiers;

    // ── Getters / Setters ─────────────────────────────────────────────────────

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getAliasListName() { return aliasListName; }
    public void setAliasListName(String aliasListName) { this.aliasListName = aliasListName; }

    public String getGroup() { return group; }
    public void setGroup(String group) { this.group = group; }

    public String getColorHex() { return colorHex; }
    public void setColorHex(String colorHex) { this.colorHex = colorHex; }

    public List<AliasIdentifierDTO> getIdentifiers() { return identifiers == null ? null : new ArrayList<>(identifiers); }
    public void setIdentifiers(List<AliasIdentifierDTO> identifiers) { this.identifiers = identifiers == null ? null : new ArrayList<>(identifiers); }
}
