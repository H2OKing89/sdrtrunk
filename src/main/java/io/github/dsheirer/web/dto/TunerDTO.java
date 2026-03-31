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
 */
public class TunerDTO
{
    private String id;
    private String type;
    private String name;
    private long centerFrequencyHz;
    private double sampleRate;
    private boolean enabled;
    private String status;

    public TunerDTO() {}

    public TunerDTO(String id, String type, String name,
                     long centerFrequencyHz, double sampleRate,
                     boolean enabled, String status)
    {
        this.id = id;
        this.type = type;
        this.name = name;
        this.centerFrequencyHz = centerFrequencyHz;
        this.sampleRate = sampleRate;
        this.enabled = enabled;
        this.status = status;
    }

    public String getId() { return id; }
    public String getType() { return type; }
    public String getName() { return name; }
    public long getCenterFrequencyHz() { return centerFrequencyHz; }
    public double getSampleRate() { return sampleRate; }
    public boolean isEnabled() { return enabled; }
    public String getStatus() { return status; }
}
