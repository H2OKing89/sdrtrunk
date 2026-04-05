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
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BroadcastConfigDTOTest
{
    private final ObjectMapper mObjectMapper = new ObjectMapper();

    @Test
    void aliasListNames_returnsEmptyWhenMissing() throws Exception
    {
        BroadcastConfigDTO missing = mObjectMapper.readValue("""
                {
                  "type": "BROADCASTIFY_CALL"
                }
                """, BroadcastConfigDTO.class);
        BroadcastConfigDTO explicitEmpty = mObjectMapper.readValue("""
                {
                  "type": "BROADCASTIFY_CALL",
                  "aliasListNames": []
                }
                """, BroadcastConfigDTO.class);

        assertTrue(missing.getAliasListNames().isEmpty());
        assertTrue(explicitEmpty.getAliasListNames().isEmpty());
        assertEquals(List.of(), explicitEmpty.getAliasListNames());
    }

    @Test
    void aliasListNames_isUnmodifiable() throws Exception
    {
        BroadcastConfigDTO missing = mObjectMapper.readValue("""
                {
                  "type": "BROADCASTIFY_CALL"
                }
                """, BroadcastConfigDTO.class);
        BroadcastConfigDTO explicitEmpty = mObjectMapper.readValue("""
                {
                  "type": "BROADCASTIFY_CALL",
                  "aliasListNames": []
                }
                """, BroadcastConfigDTO.class);

        assertThrows(UnsupportedOperationException.class, () -> missing.getAliasListNames().add("x"));
        assertThrows(UnsupportedOperationException.class, () -> explicitEmpty.getAliasListNames().add("Ops"));
    }

    @Test
    void aliasListNames_preservesJsonSemantics() throws Exception
    {
        BroadcastConfigDTO missing = mObjectMapper.readValue("""
                {
                  "type": "BROADCASTIFY_CALL"
                }
                """, BroadcastConfigDTO.class);
        BroadcastConfigDTO explicitEmpty = mObjectMapper.readValue("""
                {
                  "type": "BROADCASTIFY_CALL",
                  "aliasListNames": []
                }
                """, BroadcastConfigDTO.class);

        JsonNode missingJson = mObjectMapper.readTree(mObjectMapper.writeValueAsBytes(missing));
        JsonNode explicitEmptyJson = mObjectMapper.readTree(mObjectMapper.writeValueAsBytes(explicitEmpty));

        assertFalse(missingJson.has("aliasListNames"));
        assertTrue(explicitEmptyJson.has("aliasListNames"));
        assertTrue(explicitEmptyJson.get("aliasListNames").isArray());
        assertEquals(0, explicitEmptyJson.get("aliasListNames").size());
    }
}
