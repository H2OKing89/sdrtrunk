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
import io.github.dsheirer.preference.directory.DirectoryPreference;
import io.github.dsheirer.preference.playlist.PlaylistPreference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PlaylistServiceTest
{
    @TempDir
    Path mTempDir;

    @ParameterizedTest
        @ValueSource(strings = {
            "../escape", "..\\escape", "foo/../escape", "foo/..\\escape",
            "..", "...", "./escape", "escape/."
        })
    void createPlaylist_rejectsPathTraversalName(String name) throws Exception
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        PlaylistPreference playlistPreference = mock(PlaylistPreference.class);
        DirectoryPreference directoryPreference = mock(DirectoryPreference.class);
        PlaylistManager playlistManager = mock(PlaylistManager.class);

        when(userPreferences.getPlaylistPreference()).thenReturn(playlistPreference);
        when(userPreferences.getDirectoryPreference()).thenReturn(directoryPreference);
        when(playlistPreference.getPlaylist()).thenReturn(null);
        when(playlistPreference.getPlaylistList()).thenReturn(new ArrayList<>());
        when(directoryPreference.getDirectoryPlaylist()).thenReturn(mTempDir);

        PlaylistService service = new PlaylistService(playlistManager, userPreferences);

        assertThrows(IllegalArgumentException.class, () -> service.createPlaylist(name));

        verifyNoInteractions(playlistManager);
    }

    @ParameterizedTest
        @ValueSource(strings = {
            "../escape", "..\\escape", "foo/../escape", "foo/..\\escape",
            "..", "...", "./escape", "escape/."
        })
    void clonePlaylist_rejectsPathTraversalNameBeforeSaving(String name) throws Exception
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        PlaylistPreference playlistPreference = mock(PlaylistPreference.class);
        PlaylistManager playlistManager = mock(PlaylistManager.class);
        Path activePlaylist = Files.writeString(mTempDir.resolve("active.xml"), "<playlist />");

        when(userPreferences.getPlaylistPreference()).thenReturn(playlistPreference);
        when(playlistPreference.getPlaylist()).thenReturn(activePlaylist);
        when(playlistPreference.getPlaylistList()).thenReturn(List.of(activePlaylist));

        PlaylistService service = new PlaylistService(playlistManager, userPreferences);

        assertThrows(IllegalArgumentException.class, () -> service.clonePlaylist(name));

        verifyNoInteractions(playlistManager);
    }
}