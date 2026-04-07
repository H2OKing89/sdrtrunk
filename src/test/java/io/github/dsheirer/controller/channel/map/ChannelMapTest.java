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
 * *****************************************************************************
 */

package io.github.dsheirer.controller.channel.map;

import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelMapTest
{
    @Test
    void setUuid_acceptsValidUuid()
    {
        ChannelMap channelMap = new ChannelMap();
        String uuid = "9d746982-332f-4447-99cb-4b3f8b2e0054";

        channelMap.setUuid(uuid);

        assertEquals(uuid, channelMap.getUuid());
    }

    @Test
    void setUuid_invalidWithoutExisting_generatesNewUuid()
    {
        ChannelMap channelMap = new ChannelMap();

        channelMap.setUuid("not-a-uuid");

        assertNotNull(channelMap.getUuid());
        assertDoesNotThrow(() -> UUID.fromString(channelMap.getUuid()));
    }

    @Test
    void setUuid_invalidWithExisting_keepsExistingUuid()
    {
        ChannelMap channelMap = new ChannelMap();
        String uuid = "9d746982-332f-4447-99cb-4b3f8b2e0054";

        channelMap.setUuid(uuid);
        channelMap.setUuid("not-a-uuid");

        assertEquals(uuid, channelMap.getUuid());
    }

    @Test
    void setUuid_nullRegeneratesOnRead()
    {
        ChannelMap channelMap = new ChannelMap();
        channelMap.setUuid("9d746982-332f-4447-99cb-4b3f8b2e0054");

        channelMap.setUuid(null);

        assertNotNull(channelMap.getUuid());
        assertDoesNotThrow(() -> UUID.fromString(channelMap.getUuid()));
    }

    @Test
    void hasUuid_returnsFalseBeforeAssignment()
    {
        ChannelMap channelMap = new ChannelMap();
        assertFalse(channelMap.hasUuid());
    }

    @Test
    void hasUuid_returnsTrueAfterValidAssignment()
    {
        ChannelMap channelMap = new ChannelMap();
        channelMap.setUuid("9d746982-332f-4447-99cb-4b3f8b2e0054");
        assertTrue(channelMap.hasUuid());
    }

    @Test
    void getUuid_autoGeneratesOnFirstAccess()
    {
        ChannelMap channelMap = new ChannelMap();
        // Fresh instance has no UUID set; getUuid() should auto-generate a valid one.
        String auto = channelMap.getUuid();
        assertNotNull(auto);
        assertDoesNotThrow(() -> UUID.fromString(auto));
        assertEquals(auto, channelMap.getUuid(), "repeated calls must return the same UUID");
    }
}