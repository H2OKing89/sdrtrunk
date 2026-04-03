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
 * Real-time signal quality metrics for an active channel, published to STOMP {@code /topic/channels/signal}.
 */
public class SignalQualityDTO
{
    private String channelUuid;
    private double powerDb;
    private double peakPowerDb;
    private double squelchThresholdDb;
    private boolean squelchAutoTrack;
    private long timestampMs;

    public SignalQualityDTO() {}

    public SignalQualityDTO(String channelUuid, double powerDb, double peakPowerDb,
                            double squelchThresholdDb, boolean squelchAutoTrack, long timestampMs)
    {
        this.channelUuid = channelUuid;
        this.powerDb = powerDb;
        this.peakPowerDb = peakPowerDb;
        this.squelchThresholdDb = squelchThresholdDb;
        this.squelchAutoTrack = squelchAutoTrack;
        this.timestampMs = timestampMs;
    }

    public String getChannelUuid() { return channelUuid; }
    public void setChannelUuid(String channelUuid) { this.channelUuid = channelUuid; }

    public double getPowerDb() { return powerDb; }
    public void setPowerDb(double powerDb) { this.powerDb = powerDb; }

    public double getPeakPowerDb() { return peakPowerDb; }
    public void setPeakPowerDb(double peakPowerDb) { this.peakPowerDb = peakPowerDb; }

    public double getSquelchThresholdDb() { return squelchThresholdDb; }
    public void setSquelchThresholdDb(double squelchThresholdDb) { this.squelchThresholdDb = squelchThresholdDb; }

    public boolean isSquelchAutoTrack() { return squelchAutoTrack; }
    public void setSquelchAutoTrack(boolean squelchAutoTrack) { this.squelchAutoTrack = squelchAutoTrack; }

    public long getTimestampMs() { return timestampMs; }
    public void setTimestampMs(long timestampMs) { this.timestampMs = timestampMs; }
}
