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

import io.github.dsheirer.monitor.ResourceMonitor;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class SystemServiceTest
{
    @Test
    void constructor_rejectsNullDependencies()
    {
        ResourceMonitor resourceMonitor = mock(ResourceMonitor.class);
        PlaylistManager playlistManager = mock(PlaylistManager.class);
        TunerManager tunerManager = mock(TunerManager.class);
        UserPreferences userPreferences = mock(UserPreferences.class);

        Executable resourceGuard = () -> {
            NullPointerException resourceException = assertThrows(NullPointerException.class,
                    () -> new SystemService(null, playlistManager, tunerManager, userPreferences));
            assertEquals("resourceMonitor must not be null", resourceException.getMessage());
        };

        Executable playlistGuard = () -> {
            NullPointerException playlistException = assertThrows(NullPointerException.class,
                    () -> new SystemService(resourceMonitor, null, tunerManager, userPreferences));
            assertEquals("playlistManager must not be null", playlistException.getMessage());
        };

        Executable tunerGuard = () -> {
            NullPointerException tunerException = assertThrows(NullPointerException.class,
                    () -> new SystemService(resourceMonitor, playlistManager, null, userPreferences));
            assertEquals("tunerManager must not be null", tunerException.getMessage());
        };

        Executable userPreferencesGuard = () -> {
            NullPointerException userPreferencesException = assertThrows(NullPointerException.class,
                    () -> new SystemService(resourceMonitor, playlistManager, tunerManager, null));
            assertEquals("userPreferences must not be null", userPreferencesException.getMessage());
        };

        assertAll(resourceGuard, playlistGuard, tunerGuard, userPreferencesGuard);
    }
}