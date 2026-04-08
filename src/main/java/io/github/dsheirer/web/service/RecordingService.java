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
import io.github.dsheirer.web.dto.RecordingDTO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service facade for listing, downloading, and deleting audio recording files.
 */
public class RecordingService
{
    private static final Logger mLog = LoggerFactory.getLogger(RecordingService.class);

    private final UserPreferences mUserPreferences;

    public RecordingService(UserPreferences userPreferences)
    {
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
    }

    /**
     * Lists all MP3, WAV, and .bits recordings in the recordings directory, sorted newest-first.
     */
    public List<RecordingDTO> listRecordings()
    {
        Path dir = getRecordingDirectory();
        if(!Files.isDirectory(dir))
        {
            return List.of();
        }

        List<RecordingDTO> results = new ArrayList<>();
        try(Stream<Path> files = Files.list(dir))
        {
            files.filter(p -> isSupportedRecordingFile(p.getFileName().toString()))
                    .forEach(p -> {
                        try
                        {
                            BasicFileAttributes attrs = Files.readAttributes(p, BasicFileAttributes.class);
                            results.add(new RecordingDTO(
                                    p.getFileName().toString(),
                                    attrs.size(),
                                    attrs.lastModifiedTime().toMillis()));
                        }
                        catch(IOException | IllegalArgumentException e)
                        {
                            mLog.warn("Could not read attributes for recording: {}", p, e);
                        }
                    });
        }
        catch(IOException e)
        {
            mLog.error("Error listing recordings directory: {}", dir, e);
        }

        results.sort(Comparator.comparingLong(RecordingDTO::lastModifiedMs).reversed());
        return results;
    }

    /**
     * Returns the validated path for a recording file.
     *
     * @param fileName file name only (no directory separator characters)
     * @return resolved and validated path
     * @throws ResponseStatusException 400 if the name contains path traversal characters,
     *                                 404 if the file does not exist
     */
    public Path getRecordingPath(String fileName)
    {
        validateFileName(fileName);
        try
        {
            Path configuredRecordingDir = getRecordingDirectory().toAbsolutePath().normalize();
            if(!Files.exists(configuredRecordingDir))
            {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Recording directory does not exist: " + configuredRecordingDir);
            }

            Path recordingDir = configuredRecordingDir.toRealPath();
            Path candidate = recordingDir.resolve(fileName);
            if(!candidate.normalize().startsWith(recordingDir))
            {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file name");
            }
            if(Files.isSymbolicLink(candidate))
            {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Symbolic links not allowed");
            }
            Path realPath = candidate.toRealPath();
            if(!realPath.startsWith(recordingDir))
            {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file name");
            }
            return realPath;
        }
        catch(NoSuchFileException e)
        {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recording not found");
        }
        catch(ResponseStatusException e)
        {
            throw e;
        }
        catch(IOException e)
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid recording path");
        }
    }

    /**
     * Deletes the named recording file.
     *
     * @param fileName file name only (no directory separator characters)
     * @throws ResponseStatusException if the file does not exist or cannot be deleted
     */
    public void deleteRecording(String fileName)
    {
        Path path = getRecordingPath(fileName);
        try
        {
            Files.delete(path);
            mLog.info("Deleted recording: {}", path);
        }
        catch(IOException e)
        {
            mLog.error("Failed to delete recording: {}", path, e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to delete recording: " + fileName);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Path getRecordingDirectory()
    {
        return mUserPreferences.getDirectoryPreference().getDirectoryRecording();
    }

    private static boolean isSupportedRecordingFile(String name)
    {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".bits");
    }

    private static void validateFileName(String fileName)
    {
        if(fileName == null || fileName.isBlank())
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File name must not be blank");
        }

        String normalized = fileName.toLowerCase(Locale.ROOT);

        if(fileName.contains("..") || fileName.contains("/") || fileName.contains("\\") || fileName.indexOf('\u0000') >= 0 ||
                normalized.contains("%2f") || normalized.contains("%5c") || normalized.contains("%2e%2e") ||
                normalized.contains("%00"))
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file name: " + fileName);
        }
    }
}
