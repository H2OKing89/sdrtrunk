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

package io.github.dsheirer.util;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link UuidValidationUtils#validateAndSetUuid}.
 */
class UuidValidationUtilsTest
{
    private static final Logger LOG = mock(Logger.class);
    private static final String EXISTING = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";

    @Test
    void nullInputReturnsNull()
    {
        assertNull(UuidValidationUtils.validateAndSetUuid(null, EXISTING, LOG, "Test"));
    }

    @Test
    void emptyStringReturnsNull()
    {
        assertNull(UuidValidationUtils.validateAndSetUuid("", EXISTING, LOG, "Test"),
                "Empty string should be treated as null (clear the value)");
    }

    @Test
    void blankStringReturnsNull()
    {
        assertNull(UuidValidationUtils.validateAndSetUuid("   ", EXISTING, LOG, "Test"),
                "Blank string should be treated as null (clear the value)");
    }

    @Test
    void validUuidIsNormalisedToLowerCase()
    {
        String upper = "AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEEE";
        String result = UuidValidationUtils.validateAndSetUuid(upper, null, LOG, "Test");
        assertEquals(upper.toLowerCase(), result);
    }

    @Test
    void invalidUuidWithNoExistingGeneratesNew()
    {
        String result = UuidValidationUtils.validateAndSetUuid("not-a-uuid", null, LOG, "Test");
        assertNotNull(result);
        // Should be a valid UUID string (parse without throwing)
        java.util.UUID.fromString(result);
    }

    @Test
    void invalidUuidWithValidExistingKeepsExisting()
    {
        String result = UuidValidationUtils.validateAndSetUuid("not-a-uuid", EXISTING, LOG, "Test");
        assertEquals(EXISTING, result);
    }
}
