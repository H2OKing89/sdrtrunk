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
import java.util.Objects;

/**
 * Runtime-backed channel editor type options used by the web client.
 *
 * @param decoderTypes      available primary decoder type names
 * @param auxiliaryDecoders available auxiliary decoder type names
 * @param recordingTypes    available recording type names
 * @param eventLogTypes     available event-log type names
 */
public record ChannelTypeOptionsDTO(List<String> decoderTypes,
                                    List<String> auxiliaryDecoders,
                                    List<String> recordingTypes,
                                    List<String> eventLogTypes)
{
    public ChannelTypeOptionsDTO
    {
        Objects.requireNonNull(decoderTypes, "decoderTypes must not be null");
        Objects.requireNonNull(auxiliaryDecoders, "auxiliaryDecoders must not be null");
        Objects.requireNonNull(recordingTypes, "recordingTypes must not be null");
        Objects.requireNonNull(eventLogTypes, "eventLogTypes must not be null");

        decoderTypes = List.copyOf(decoderTypes);
        auxiliaryDecoders = List.copyOf(auxiliaryDecoders);
        recordingTypes = List.copyOf(recordingTypes);
        eventLogTypes = List.copyOf(eventLogTypes);
    }
}
