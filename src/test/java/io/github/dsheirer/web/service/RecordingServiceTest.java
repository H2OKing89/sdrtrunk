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

import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.directory.DirectoryPreference;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecordingServiceTest
{
    @TempDir
    Path mTempDir;

    @Test
    void getRecordingPath_normalizesConfiguredDirectoryBeforeContainmentCheck() throws Exception
    {
        Path recordingDir = Files.createDirectories(mTempDir.resolve("recordings"));
        Path recordingFile = Files.createFile(recordingDir.resolve("sample.wav"));

        UserPreferences userPreferences = mock(UserPreferences.class);
        DirectoryPreference directoryPreference = mock(DirectoryPreference.class);
        when(userPreferences.getDirectoryPreference()).thenReturn(directoryPreference);
        when(directoryPreference.getDirectoryRecording()).thenReturn(recordingDir.resolve("nested/.."));

        RecordingService service = new RecordingService(userPreferences);

        assertEquals(recordingFile.toAbsolutePath().normalize(), service.getRecordingPath("sample.wav"));
    }

    @Test
    void getRecordingPath_rejectsTraversalSequences() throws Exception
    {
        Path recordingDir = Files.createDirectories(mTempDir.resolve("recordings"));

        UserPreferences userPreferences = mock(UserPreferences.class);
        DirectoryPreference directoryPreference = mock(DirectoryPreference.class);
        when(userPreferences.getDirectoryPreference()).thenReturn(directoryPreference);
        when(directoryPreference.getDirectoryRecording()).thenReturn(recordingDir);

        RecordingService service = new RecordingService(userPreferences);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
            () -> service.getRecordingPath("../../outside.wav"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("Invalid file name: ../../outside.wav", exception.getReason());
    }
}