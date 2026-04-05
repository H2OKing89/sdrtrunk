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

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;

/**
 * REST representation of a {@link io.github.dsheirer.controller.channel.map.ChannelMap}.
 */
public class ChannelMapDTO
{
    private String id;
    @NotBlank(message = "name is required")
    private String name;
    private List<@Valid RangeDTO> ranges = List.of();

    public ChannelMapDTO() {}

    public ChannelMapDTO(String id, String name, List<RangeDTO> ranges)
    {
        this.id = id;
        this.name = name;
        setRanges(ranges);
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public List<RangeDTO> getRanges() { return ranges; }
    public void setId(String id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setRanges(List<RangeDTO> ranges)
    {
        this.ranges = ranges == null ? List.of() : List.copyOf(ranges);
    }

    // ── Nested range ──────────────────────────────────────────────────────────

    public static class RangeDTO
    {
        @Min(value = 1, message = "first must be at least 1")
        private int first;
        @Min(value = 1, message = "last must be at least 1")
        private int last;
        @PositiveOrZero(message = "baseFrequencyHz must be >= 0")
        private long baseFrequencyHz;
        @Positive(message = "stepSizeHz must be > 0")
        private long stepSizeHz;

        public RangeDTO() {}

        public RangeDTO(int first, int last, long baseFrequencyHz, long stepSizeHz)
        {
            this.first = first;
            this.last = last;
            this.baseFrequencyHz = baseFrequencyHz;
            this.stepSizeHz = stepSizeHz;
        }

        public int getFirst() { return first; }
        public int getLast() { return last; }
        public long getBaseFrequencyHz() { return baseFrequencyHz; }
        public long getStepSizeHz() { return stepSizeHz; }
        public void setFirst(int first) { this.first = first; }
        public void setLast(int last) { this.last = last; }
        public void setBaseFrequencyHz(long baseFrequencyHz) { this.baseFrequencyHz = baseFrequencyHz; }
        public void setStepSizeHz(long stepSizeHz) { this.stepSizeHz = stepSizeHz; }

        @JsonIgnore
        @AssertTrue(message = "last must be greater than first")
        public boolean isChannelOrderValid()
        {
            return last > first;
        }
    }
}
