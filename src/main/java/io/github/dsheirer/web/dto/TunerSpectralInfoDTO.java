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
 * Describes the spectral stream available for a single tuner: center frequency, sample rate,
 * the number of FFT bins in each binary frame, and the current frame rate.
 */
public class TunerSpectralInfoDTO
{
    private String tunerId;
    private String tunerName;
    private Long centerFrequencyHz;
    private Double sampleRateHz;
    private Integer binCount;
    private Integer frameRate;

    public TunerSpectralInfoDTO()
    {
    }

    public TunerSpectralInfoDTO(String tunerId, String tunerName, Long centerFrequencyHz,
                                Double sampleRateHz, Integer binCount, Integer frameRate)
    {
        this.tunerId = tunerId;
        this.tunerName = tunerName;
        setCenterFrequencyHz(centerFrequencyHz);
        setSampleRateHz(sampleRateHz);
        setBinCount(binCount);
        setFrameRate(frameRate);
    }

    public String getTunerId()
    {
        return tunerId;
    }

    public void setTunerId(String tunerId)
    {
        this.tunerId = tunerId;
    }

    public String getTunerName()
    {
        return tunerName;
    }

    public void setTunerName(String tunerName)
    {
        this.tunerName = tunerName;
    }

    public Long getCenterFrequencyHz()
    {
        return centerFrequencyHz;
    }

    public void setCenterFrequencyHz(Long centerFrequencyHz)
    {
        if(centerFrequencyHz != null && centerFrequencyHz < 0)
        {
            throw new IllegalArgumentException("centerFrequencyHz must be >= 0");
        }
        this.centerFrequencyHz = centerFrequencyHz;
    }

    public Double getSampleRateHz()
    {
        return sampleRateHz;
    }

    public void setSampleRateHz(Double sampleRateHz)
    {
        if(sampleRateHz != null && sampleRateHz <= 0)
        {
            throw new IllegalArgumentException("sampleRateHz must be > 0");
        }
        this.sampleRateHz = sampleRateHz;
    }

    public Integer getBinCount()
    {
        return binCount;
    }

    public void setBinCount(Integer binCount)
    {
        if(binCount != null && binCount <= 0)
        {
            throw new IllegalArgumentException("binCount must be > 0");
        }
        this.binCount = binCount;
    }

    public Integer getFrameRate()
    {
        return frameRate;
    }

    public void setFrameRate(Integer frameRate)
    {
        if(frameRate != null && frameRate <= 0)
        {
            throw new IllegalArgumentException("frameRate must be > 0");
        }
        this.frameRate = frameRate;
    }

    @Override
    public String toString()
    {
        return "TunerSpectralInfoDTO{" +
            "tunerId='" + tunerId + '\'' +
            ", tunerName='" + tunerName + '\'' +
            ", centerFrequencyHz=" + centerFrequencyHz +
            ", sampleRateHz=" + sampleRateHz +
            ", binCount=" + binCount +
            ", frameRate=" + frameRate +
            '}';
    }
}
