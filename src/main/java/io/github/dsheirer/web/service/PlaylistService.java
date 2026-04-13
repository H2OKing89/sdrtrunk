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

import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.preference.playlist.PlaylistPreference;
import io.github.dsheirer.web.dto.PlaylistFileDTO;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade for playlist file operations (list / switch / create / clone / delete).
 * Individual entity CRUD (channels, aliases, etc.) is handled by the dedicated services.
 */
public class PlaylistService
{
    private static final Logger mLog = LoggerFactory.getLogger(PlaylistService.class);
    private static final String PLAYLIST_EXTENSION = ".xml";
    private final PlaylistManager mPlaylistManager;
    private final UserPreferences mUserPreferences;

    public PlaylistService(PlaylistManager playlistManager, UserPreferences userPreferences)
    {
        mPlaylistManager = playlistManager;
        mUserPreferences = userPreferences;
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    /**
     * Returns a snapshot of the known playlist file list with active-flag set.
     */
    public List<PlaylistFileDTO> getPlaylists()
    {
        PlaylistPreference prefs = mUserPreferences.getPlaylistPreference();
        Path activePath = prefs.getPlaylist();

        List<PlaylistFileDTO> result = new ArrayList<>();
        for(Path p : prefs.getPlaylistList())
        {
            if(Files.exists(p))
            {
                boolean active = activePath != null && activePath.toAbsolutePath().equals(p.toAbsolutePath());
                result.add(new PlaylistFileDTO(p.getFileName().toString(), p.toAbsolutePath().toString(), active));
            }
        }
        return result;
    }

    /**
     * Returns the currently active playlist file entry.
     */
    public PlaylistFileDTO getActivePlaylist()
    {
        Path active = mUserPreferences.getPlaylistPreference().getPlaylist();
        if(active == null)
        {
            throw new NoSuchElementException("No active playlist");
        }

        return new PlaylistFileDTO(active.getFileName().toString(), active.toAbsolutePath().toString(), true);
    }

    // ── Writes ────────────────────────────────────────────────────────────────

    /**
     * Switches the active playlist to the named file (must be in the known playlist list).
     * Triggers a full playlist reload.
     *
     * @param name filename (e.g. {@code "default.xml"}) or absolute path
     * @throws NoSuchElementException  if no matching playlist is found
     * @throws IOException             if the underlying file I/O fails
     */
    public PlaylistFileDTO switchActivePlaylist(String name) throws IOException
    {
        Path target = resolvePlaylist(name);
        mPlaylistManager.setPlaylist(target);
        return getActivePlaylist();
    }

    /**
     * Creates a new empty playlist file in the playlist directory.
     *
     * @param name filename (without path; ".xml" is appended if absent)
     * @throws IllegalArgumentException if a file with that name already exists
     * @throws IOException              if file creation fails
     */
    public PlaylistFileDTO createPlaylist(String name) throws IOException
    {
        String filename = normalizeNewPlaylistFilename(name);
        Path currentPlaylist = mUserPreferences.getPlaylistPreference().getPlaylist();
        Path dir = currentPlaylist != null ? currentPlaylist.toAbsolutePath().getParent() : null;
        if(dir == null)
        {
            dir = mUserPreferences.getDirectoryPreference().getDirectoryPlaylist();
        }
        Path newPath = resolveContainedPath(dir, filename);

        if(Files.exists(newPath))
        {
            throw new IllegalArgumentException("A playlist named '" + filename + "' already exists");
        }

        Path tmpPath = Files.createTempFile(newPath.getParent(), "." + filename, ".tmp");
        boolean moved = false;

        try
        {
            mPlaylistManager.createEmptyPlaylist(tmpPath);

            try
            {
                Files.move(tmpPath, newPath, StandardCopyOption.ATOMIC_MOVE);
            }
            catch(AtomicMoveNotSupportedException e)
            {
                Files.move(tmpPath, newPath);
            }

            moved = true;
        }
        catch(FileAlreadyExistsException e)
        {
            throw new IllegalArgumentException("A playlist named '" + filename + "' already exists", e);
        }
        finally
        {
            if(!moved)
            {
                try
                {
                    Files.deleteIfExists(tmpPath);
                }
                catch(IOException cleanupException)
                {
                    mLog.warn("Failed to clean up temp playlist file after write failure: {}", tmpPath,
                            cleanupException);
                }
            }
        }

        // Register the new file in the playlist list
        Path normalizedNew = newPath.toAbsolutePath().normalize();
        List<Path> list = new ArrayList<>(mUserPreferences.getPlaylistPreference().getPlaylistList());
        if(list.stream().noneMatch(p -> p.toAbsolutePath().normalize().equals(normalizedNew)))
        {
            list.add(normalizedNew);
            mUserPreferences.getPlaylistPreference().setPlaylistList(list);
        }

        return new PlaylistFileDTO(newPath.getFileName().toString(), newPath.toAbsolutePath().toString(), false);
    }

    /**
     * Clones the currently active playlist to a new file.
     *
     * @param newName target filename (without path; ".xml" appended if absent)
     * @throws IllegalArgumentException if a file with that name already exists
     * @throws IOException              if the copy fails
     */
    public PlaylistFileDTO clonePlaylist(String newName) throws IOException
    {
        return clonePlaylist(null, newName);
    }

    /**
     * Clones the requested playlist (or the active playlist when sourceName is blank) to a new file.
     *
     * @param sourceName source playlist filename/path, or {@code null} to clone the active playlist
     * @param newName target filename (without path; ".xml" appended if absent)
     * @throws IllegalArgumentException if a file with that name already exists
     * @throws IOException              if the copy fails
     */
    public PlaylistFileDTO clonePlaylist(String sourceName, String newName) throws IOException
    {
        String filename = normalizeNewPlaylistFilename(newName);

        // Flush any pending changes to disk so the clone captures the latest state
        mPlaylistManager.saveNow();

        Path source = sourceName == null || sourceName.isBlank()
                ? mUserPreferences.getPlaylistPreference().getPlaylist()
                : resolvePlaylist(sourceName);
        if(source == null)
        {
            throw new IllegalStateException("No active playlist is configured");
        }

        if(Files.notExists(source))
        {
            String sourceDescriptor = sourceName == null || sourceName.isBlank()
                    ? source.toAbsolutePath().toString()
                    : sourceName;
            throw new IllegalArgumentException("Source playlist '" + sourceDescriptor + "' not found");
        }

        Path cloned = resolveContainedPath(source.getParent(), filename);

        try
        {
            Files.copy(source, cloned, StandardCopyOption.COPY_ATTRIBUTES);
        }
        catch(FileAlreadyExistsException e)
        {
            throw new IllegalArgumentException("A playlist named '" + filename + "' already exists", e);
        }

        List<Path> list = new ArrayList<>(mUserPreferences.getPlaylistPreference().getPlaylistList());
        Path normalizedCloned = cloned.toAbsolutePath().normalize();
        if(list.stream().noneMatch(path -> path.toAbsolutePath().normalize().equals(normalizedCloned)))
        {
            list.add(normalizedCloned);
            mUserPreferences.getPlaylistPreference().setPlaylistList(list);
        }

        return new PlaylistFileDTO(cloned.getFileName().toString(), cloned.toAbsolutePath().toString(), false);
    }

    /**
     * Adds an existing playlist file to the known playlist list.
     *
     * @param pathOrName absolute path or filename in the configured playlist directory
     * @return playlist DTO for the registered file
     * @throws IOException if path resolution against the playlist directory fails
     */
    public PlaylistFileDTO registerPlaylist(String pathOrName) throws IOException
    {
        Path candidate = resolveRegisterCandidate(pathOrName);

        if(Files.notExists(candidate))
        {
            throw new NoSuchElementException("Playlist file not found: " + candidate);
        }

        if(Files.isDirectory(candidate))
        {
            throw new IllegalArgumentException("Playlist path must reference a file: " + candidate);
        }

        String filename = candidate.getFileName().toString();
        if(!filename.endsWith(PLAYLIST_EXTENSION))
        {
            throw new IllegalArgumentException("Playlist files must end with .xml: " + filename);
        }

        Path normalizedCandidate = candidate.toAbsolutePath().normalize();
        List<Path> list = new ArrayList<>(mUserPreferences.getPlaylistPreference().getPlaylistList());

        if(list.stream().noneMatch(path -> path.toAbsolutePath().normalize().equals(normalizedCandidate)))
        {
            list.add(normalizedCandidate);
            mUserPreferences.getPlaylistPreference().setPlaylistList(list);
        }

        Path activePath = mUserPreferences.getPlaylistPreference().getPlaylist();
        boolean active = activePath != null && activePath.toAbsolutePath().normalize().equals(normalizedCandidate);

        return new PlaylistFileDTO(filename, normalizedCandidate.toString(), active);
    }

    /**
     * Removes a playlist from the known playlist list without deleting the underlying file.
     *
     * @param name filename or absolute path
     */
    public void removeKnownPlaylist(String name)
    {
        Path target = resolvePlaylist(name);
        Path active = mUserPreferences.getPlaylistPreference().getPlaylist();

        if(active != null && target.toAbsolutePath().normalize().equals(active.toAbsolutePath().normalize()))
        {
            throw new IllegalArgumentException("Cannot remove the currently active playlist from the known playlist list");
        }

        List<Path> list = new ArrayList<>(mUserPreferences.getPlaylistPreference().getPlaylistList());
        Path normalizedTarget = target.toAbsolutePath().normalize();
        list.removeIf(path -> path.toAbsolutePath().normalize().equals(normalizedTarget));
        mUserPreferences.getPlaylistPreference().setPlaylistList(list);
    }

    /**
     * Deletes a named playlist file.  Rejected if it is the currently active playlist.
     *
     * @param name filename or absolute path to delete
     * @throws IllegalArgumentException if the target is the active playlist
     * @throws NoSuchElementException   if no matching playlist is found
     * @throws IOException              if the delete fails
     */
    public void deletePlaylist(String name) throws IOException
    {
        Path target = resolvePlaylist(name);
        Path active = mUserPreferences.getPlaylistPreference().getPlaylist();

        if(active != null && target.toAbsolutePath().equals(active.toAbsolutePath()))
        {
            throw new IllegalArgumentException("Cannot delete the currently active playlist");
        }

        boolean deleted = Files.deleteIfExists(target);
        if(deleted)
        {
            mLog.info("deletePlaylist: deleted playlist file: {}", target);
        }
        else
        {
            mLog.warn("deletePlaylist: file did not exist on disk (already removed?): {}", target);
        }

        List<Path> list = new ArrayList<>(mUserPreferences.getPlaylistPreference().getPlaylistList());
        Path normalizedTarget = target.toAbsolutePath().normalize();
        list.removeIf(path -> path.toAbsolutePath().normalize().equals(normalizedTarget));
        mUserPreferences.getPlaylistPreference().setPlaylistList(list);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * Resolves a name-or-path string to a known playlist {@link Path}.
     * Matches against filename or absolute path.
     */
    private Path resolvePlaylist(String nameOrPath)
    {
        if(nameOrPath == null || nameOrPath.isBlank())
        {
            throw new IllegalArgumentException("name must not be blank");
        }

        List<Path> fileNameMatches = new ArrayList<>();
        for(Path p : mUserPreferences.getPlaylistPreference().getPlaylistList())
        {
            if(p.toAbsolutePath().toString().equals(nameOrPath))
            {
                return p;
            }

            if(p.getFileName().toString().equals(nameOrPath))
            {
                fileNameMatches.add(p);
            }
        }

        if(fileNameMatches.size() > 1)
        {
            throw new IllegalStateException("Playlist name is ambiguous: " + nameOrPath
                    + ". Supply the full absolute path instead.");
        }
        if(fileNameMatches.size() == 1)
        {
            return fileNameMatches.get(0);
        }

        throw new NoSuchElementException("Playlist not found: " + nameOrPath);
    }

    private Path resolveRegisterCandidate(String pathOrName) throws IOException
    {
        if(pathOrName == null || pathOrName.isBlank())
        {
            throw new IllegalArgumentException("path must not be blank");
        }

        String trimmed = pathOrName.trim();
        Path candidate = Path.of(trimmed);

        if(candidate.isAbsolute())
        {
            return candidate.toAbsolutePath().normalize();
        }

        if(candidate.getNameCount() != 1 || trimmed.contains("..") || trimmed.contains("/") || trimmed.contains("\\"))
        {
            throw new IllegalArgumentException("Playlist path must be an absolute path or a single filename: " + trimmed);
        }

        Path currentPlaylist = mUserPreferences.getPlaylistPreference().getPlaylist();
        Path dir = currentPlaylist != null ? currentPlaylist.toAbsolutePath().getParent() : null;
        if(dir == null)
        {
            dir = mUserPreferences.getDirectoryPreference().getDirectoryPlaylist();
        }

        String filename = trimmed.endsWith(PLAYLIST_EXTENSION) ? trimmed : trimmed + PLAYLIST_EXTENSION;
        return resolveContainedPath(dir, filename);
    }

    private static String normalizeNewPlaylistFilename(String name)
    {
        if(name == null || name.isBlank())
        {
            throw new IllegalArgumentException("name must not be blank");
        }

        String trimmed = name.trim();

        try
        {
            Path candidate = Path.of(trimmed);
            if(candidate.isAbsolute() || candidate.getNameCount() != 1 || trimmed.contains("..")
                    || trimmed.contains("/") || trimmed.contains("\\"))
            {
                throw new IllegalArgumentException("Playlist name must not contain path separators or '..': "
                        + trimmed);
            }
        }
        catch(InvalidPathException e)
        {
            throw new IllegalArgumentException("Invalid playlist name: " + trimmed, e);
        }

        return trimmed.endsWith(PLAYLIST_EXTENSION) ? trimmed : trimmed + PLAYLIST_EXTENSION;
    }

    private static Path resolveContainedPath(Path parent, String filename) throws IOException
    {
        if(parent == null)
        {
            throw new IllegalStateException("Playlist directory is not configured");
        }

        Path normalizedParent = Files.exists(parent)
                ? parent.toRealPath()
                : parent.toAbsolutePath().normalize();
        Path resolved = normalizedParent.resolve(filename).normalize();

        if(!resolved.startsWith(normalizedParent))
        {
            throw new IllegalArgumentException("Playlist path resolves outside the playlist directory: " + filename);
        }

        return resolved;
    }
}
