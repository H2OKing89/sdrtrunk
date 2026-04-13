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
import java.util.List;

/**
 * Alias representation returned by the REST API.
 */
public class AliasDTO
{
    private String uuid;
    private String name;
    private String aliasListName;
    private String group;
    private String colorHex;
    private String iconName;
    private boolean recordable;
    private boolean streamable;
    private int priority;
    private List<AliasIdentifierDTO> identifiers;
    private List<AliasActionDTO> actions;

    public AliasDTO()
    {
    }

    public AliasDTO(String uuid, String name, String aliasListName, String group, String colorHex, String iconName,
                    boolean recordable, boolean streamable, int priority,
                    List<AliasIdentifierDTO> identifiers, List<AliasActionDTO> actions)
    {
        this.uuid = uuid;
        this.name = name;
        this.aliasListName = aliasListName;
        this.group = group;
        this.colorHex = colorHex;
        this.iconName = iconName;
        this.recordable = recordable;
        this.streamable = streamable;
        this.priority = priority;
        this.identifiers = identifiers != null ? new ArrayList<>(identifiers) : null;
        this.actions = actions != null ? new ArrayList<>(actions) : null;
    }

    public String getUuid() { return uuid; }
    public String getName() { return name; }
    public String getAliasListName() { return aliasListName; }
    public String getGroup() { return group; }
    public String getColorHex() { return colorHex; }
    public String getIconName() { return iconName; }
    public boolean isRecordable() { return recordable; }
    public boolean isStreamable() { return streamable; }
    public int getPriority() { return priority; }
    public List<AliasIdentifierDTO> getIdentifiers() { return identifiers != null ? Collections.unmodifiableList(identifiers) : Collections.emptyList(); }
    public List<AliasActionDTO> getActions() { return actions != null ? Collections.unmodifiableList(actions) : Collections.emptyList(); }
}
