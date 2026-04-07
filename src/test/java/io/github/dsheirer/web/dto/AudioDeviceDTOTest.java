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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AudioDeviceDTOTest
{
    private static final ObjectMapper mObjectMapper = new ObjectMapper();

    @Test
    void record_serializesAndDeserializesWithJackson() throws Exception
    {
        AudioDeviceDTO dto = new AudioDeviceDTO("pulse|vendor|1.0|2", "PulseAudio", "Built-in audio", true);

        String json = mObjectMapper.writeValueAsString(dto);
        AudioDeviceDTO restored = mObjectMapper.readValue(json, AudioDeviceDTO.class);

        JsonNode node = mObjectMapper.readTree(json);
        assertEquals("pulse|vendor|1.0|2", node.get("id").asText());
        assertEquals("PulseAudio", node.get("name").asText());
        assertEquals("Built-in audio", node.get("description").asText());
        assertTrue(node.get("active").asBoolean());
        assertEquals(dto, restored);
    }

    @Test
    void record_rejectsNullIdOrName()
    {
        assertThrows(NullPointerException.class,
                () -> new AudioDeviceDTO(null, "PulseAudio", "Built-in audio", true));
        assertThrows(NullPointerException.class,
                () -> new AudioDeviceDTO("pulse|vendor|1.0|2", null, "Built-in audio", true));
    }
}