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

package io.github.dsheirer.alias;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AliasTest
{
    private static final String UUID_PATTERN = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-"
            + "[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";

    @Test
    void setUuid_generatesReplacementWhenValueIsMalformed()
    {
        Alias alias = new Alias();

        assertDoesNotThrow(() -> alias.setUuid("not-a-uuid"));

        assertNotNull(alias.getUuid());
        assertNotEquals("not-a-uuid", alias.getUuid());
        assertTrue(alias.getUuid().matches(UUID_PATTERN));
    }

    @Test
    void setUuid_emptyString_generatesReplacementWhenValueIsEmpty()
    {
        Alias alias = new Alias();

        assertDoesNotThrow(() -> alias.setUuid(""));

        assertNotNull(alias.getUuid());
        assertNotEquals("", alias.getUuid());
        assertTrue(alias.getUuid().matches(UUID_PATTERN));
    }

    @Test
    void setUuid_storesValidUuid()
    {
        Alias alias = new Alias();
        String validUuid = "12345678-1234-1234-1234-123456789abc";

        alias.setUuid(validUuid);

        assertEquals(validUuid, alias.getUuid());
    }

    @Test
    void setUuid_normalizesValidUuidToCanonicalLowercase()
    {
        Alias alias = new Alias();
        alias.setUuid("12345678-1234-1234-1234-123456789ABC");

        assertEquals("12345678-1234-1234-1234-123456789abc", alias.getUuid());
    }

    @Test
    void setUuid_null_generatesUuidOnRead()
    {
        Alias alias = new Alias();
        alias.setUuid("12345678-1234-1234-1234-123456789abc");

        alias.setUuid(null);

        assertNotNull(alias.getUuid());
        assertTrue(alias.getUuid().matches(UUID_PATTERN));
    }

    @Test
    void setUuid_retainsOriginalUuidWhenValueIsInvalid()
    {
        Alias alias = new Alias();
        String validUuid = "12345678-1234-1234-1234-123456789abc";
        alias.setUuid(validUuid);

        alias.setUuid("invalid");

        assertEquals(validUuid, alias.getUuid());
    }
}