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
import java.util.List;
import java.util.Locale;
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
        RecordingService service = createService(recordingDir);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
            () -> service.getRecordingPath("../../outside.wav"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("Invalid file name: ../../outside.wav", exception.getReason());
    }

    @Test
    void getRecordingPath_rejectsAdditionalTraversalEdgeCases() throws Exception
    {
        Path recordingDir = Files.createDirectories(mTempDir.resolve("recordings"));
        RecordingService service = createService(recordingDir);

        List<String> invalidNames = List.of(
                "..outside.wav",
                "/etc/passwd",
                "C:\\Windows\\system.ini",
                "%2e%2e%2foutside.wav",
                "%2e%2e%5coutside.wav",
                "file.wav%00.txt",
                "..\\..\\outside.wav",
                "file.wav" + '\u0000' + ".txt"
        );

        for(String invalidName : invalidNames)
        {
            ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                    () -> service.getRecordingPath(invalidName));

            assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        }
    }

    @Test
    void listRecordings_usesRootLocaleForExtensionMatching() throws Exception
    {
        Path recordingDir = Files.createDirectories(mTempDir.resolve("recordings"));
        Files.createFile(recordingDir.resolve("AUDIO.BITS"));
        RecordingService service = createService(recordingDir);
        Locale originalLocale = Locale.getDefault();

        try
        {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            assertEquals(List.of("AUDIO.BITS"),
                    service.listRecordings().stream().map(recording -> recording.fileName()).toList());
        }
        finally
        {
            Locale.setDefault(originalLocale);
        }
    }

    private RecordingService createService(Path recordingDir)
    {
        UserPreferences userPreferences = mock(UserPreferences.class);
        DirectoryPreference directoryPreference = mock(DirectoryPreference.class);
        when(userPreferences.getDirectoryPreference()).thenReturn(directoryPreference);
        when(directoryPreference.getDirectoryRecording()).thenReturn(recordingDir);
        return new RecordingService(userPreferences);
    }
}