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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
    void setUuid_rejectsMalformedValue()
    {
        ChannelMap channelMap = new ChannelMap();

        assertThrows(IllegalArgumentException.class, () -> channelMap.setUuid("not-a-uuid"));
    }

    @Test
    void setUuid_rejectsNullValue()
    {
        ChannelMap channelMap = new ChannelMap();

        assertThrows(IllegalArgumentException.class, () -> channelMap.setUuid(null));
    }
}