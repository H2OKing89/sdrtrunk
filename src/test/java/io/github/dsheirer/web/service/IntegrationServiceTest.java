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

package io.github.dsheirer.web.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IntegrationServiceTest
{
    @Test
    void normalizeReferenceName_returnsEmptyStringForNullOrBlankValues()
    {
        assertEquals("", IntegrationService.normalizeReferenceName(null));
        assertEquals("", IntegrationService.normalizeReferenceName("   "));
    }

    @Test
    void normalizeReferenceName_returnsEmptyStringForEmptyInput()
    {
        assertEquals("", IntegrationService.normalizeReferenceName(""));
    }

    @Test
    void normalizeReferenceName_returnsTrimmedValue()
    {
        assertEquals("County A", IntegrationService.normalizeReferenceName("  County A  "));
    }

    @Test
    void normalizeReferenceName_trimsNonBreakingSpaceBoundaries()
    {
        assertEquals("County A", IntegrationService.normalizeReferenceName("\u00A0County A\u00A0"));
    }

    @Test
    void normalizeReferenceName_preservesInternalWhitespace()
    {
        assertEquals("County  A", IntegrationService.normalizeReferenceName("County  A"));
    }
}
