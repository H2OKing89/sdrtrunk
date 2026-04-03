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

import java.util.List;

/**
 * Map entity snapshot for the web console.
 */
public class MapEntityDTO
{
    private String id;
    private String label;
    private double latitude;
    private double longitude;
    private long lastSeen;
    private String protocol;
    private String aliasColor;
    private String aliasIcon;
    private List<MapTrackPointDTO> trackHistory = List.of();

    public String getId()
    {
        return id;
    }

    public void setId(String id)
    {
        this.id = id;
    }

    public String getLabel()
    {
        return label;
    }

    public void setLabel(String label)
    {
        this.label = label;
    }

    public double getLatitude()
    {
        return latitude;
    }

    public void setLatitude(double latitude)
    {
        this.latitude = latitude;
    }

    public double getLongitude()
    {
        return longitude;
    }

    public void setLongitude(double longitude)
    {
        this.longitude = longitude;
    }

    public long getLastSeen()
    {
        return lastSeen;
    }

    public void setLastSeen(long lastSeen)
    {
        this.lastSeen = lastSeen;
    }

    public String getProtocol()
    {
        return protocol;
    }

    public void setProtocol(String protocol)
    {
        this.protocol = protocol;
    }

    public String getAliasColor()
    {
        return aliasColor;
    }

    public void setAliasColor(String aliasColor)
    {
        this.aliasColor = aliasColor;
    }

    public String getAliasIcon()
    {
        return aliasIcon;
    }

    public void setAliasIcon(String aliasIcon)
    {
        this.aliasIcon = aliasIcon;
    }

    public List<MapTrackPointDTO> getTrackHistory()
    {
        return trackHistory;
    }

    public void setTrackHistory(List<MapTrackPointDTO> trackHistory)
    {
        this.trackHistory = trackHistory == null ? List.of() : List.copyOf(trackHistory);
    }
}