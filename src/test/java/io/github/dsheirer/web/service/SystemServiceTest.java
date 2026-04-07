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

package io.github.dsheirer.web.service;

import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.web.dto.SystemResourcesDTO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class SystemServiceTest
{
    @Test
    void constructor_rejectsNullDependencies()
    {
        PlaylistManager playlistManager = mock(PlaylistManager.class);
        TunerManager tunerManager = mock(TunerManager.class);
        UserPreferences userPreferences = mock(UserPreferences.class);

        assertConstructorThrowsNull(null, tunerManager, userPreferences,
                "playlistManager must not be null");
        assertConstructorThrowsNull(playlistManager, null, userPreferences,
                "tunerManager must not be null");
        assertConstructorThrowsNull(playlistManager, tunerManager, null,
                "userPreferences must not be null");
    }

    @Test
    void getResources_heapMetricsAreNonZero()
    {
        SystemService service = new SystemService(
                mock(PlaylistManager.class), mock(TunerManager.class), mock(UserPreferences.class));

        SystemResourcesDTO dto = service.getResources();

        assertNotNull(dto);
        assertTrue(dto.getHeapTotalMb() > 0, "heapTotalMb should be positive");
        assertTrue(dto.getHeapUsedMb() >= 0, "heapUsedMb should be non-negative");
        assertTrue(dto.getHeapUsedMb() <= dto.getHeapTotalMb(), "heapUsedMb must not exceed heapTotalMb");
    }

    private static void assertConstructorThrowsNull(PlaylistManager playlistManager,
                                                    TunerManager tunerManager,
                                                    UserPreferences userPreferences,
                                                    String expectedMessage)
    {
        NullPointerException exception = assertThrows(NullPointerException.class,
                () -> new SystemService(playlistManager, tunerManager, userPreferences));
        assertEquals(expectedMessage, exception.getMessage());
    }
}