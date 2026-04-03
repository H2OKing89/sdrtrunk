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

package io.github.dsheirer.web.controller;

import io.github.dsheirer.web.dto.ErrorDTO;
import io.github.dsheirer.web.dto.PlaylistFileDTO;
import io.github.dsheirer.web.service.PlaylistService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for playlist file management (list / switch / create / clone / delete).
 */
@RestController
@RequestMapping("/api/v1/playlists")
@Tag(name = "Playlists", description = "Playlist file management")
public class PlaylistController
{
    private final PlaylistService mPlaylistService;

    /** Request body for switch-active and create/clone operations. */
    @SuppressWarnings("unused")
    private static class NameRequest
    {
        private String name;
        private String sourceName;

        public String getName()
        {
            return name;
        }

        public void setName(String name)
        {
            this.name = name;
        }

        public String getSourceName()
        {
            return sourceName;
        }

        public void setSourceName(String sourceName)
        {
            this.sourceName = sourceName;
        }
    }

    public PlaylistController(PlaylistService playlistService)
    {
        mPlaylistService = playlistService;
    }

    private boolean hasInvalidName(NameRequest req)
    {
        return req == null || req.getName() == null || req.getName().isBlank();
    }

    private static String normalizeRequiredName(String value)
    {
        return value.trim();
    }

    private static String validateCloneSource(NameRequest req)
    {
        if(req == null || req.getSourceName() == null)
        {
            return null;
        }

        return req.getSourceName().isBlank() ? "sourceName must not be blank" : null;
    }

    @GetMapping
    @Operation(summary = "List all known playlist files")
    public ResponseEntity<List<PlaylistFileDTO>> getPlaylists()
    {
        return ResponseEntity.ok(mPlaylistService.getPlaylists());
    }

    @GetMapping("/active")
    @Operation(summary = "Get the currently active playlist")
    public ResponseEntity<PlaylistFileDTO> getActivePlaylist()
    {
        PlaylistFileDTO active = mPlaylistService.getActivePlaylist();
        if(active == null)
        {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(active);
    }

    @PostMapping("/active")
    @Operation(summary = "Switch to a different playlist (triggers full reload)")
    public ResponseEntity<?> switchActivePlaylist(@RequestBody NameRequest req)
    {
        if(hasInvalidName(req))
        {
            return ResponseEntity.badRequest().body(new ErrorDTO("name must not be blank"));
        }
        try
        {
            return ResponseEntity.ok(mPlaylistService.switchActivePlaylist(normalizeRequiredName(req.getName())));
        }
        catch(IOException e)
        {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorDTO(e.getMessage()));
        }
    }

    @PostMapping
    @Operation(summary = "Create a new empty playlist file")
    public ResponseEntity<?> createPlaylist(@RequestBody NameRequest req)
    {
        if(hasInvalidName(req))
        {
            return ResponseEntity.badRequest().body(new ErrorDTO("name must not be blank"));
        }
        try
        {
            PlaylistFileDTO created = mPlaylistService.createPlaylist(normalizeRequiredName(req.getName()));
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        }
        catch(IOException e)
        {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorDTO(e.getMessage()));
        }
    }

    @PostMapping("/clone")
    @Operation(summary = "Clone a playlist to a new file")
    public ResponseEntity<?> clonePlaylist(@RequestBody NameRequest req)
    {
        if(hasInvalidName(req))
        {
            return ResponseEntity.badRequest().body(new ErrorDTO("name must not be blank"));
        }

        String sourceError = validateCloneSource(req);
        if(sourceError != null)
        {
            return ResponseEntity.badRequest().body(new ErrorDTO(sourceError));
        }

        try
        {
            PlaylistFileDTO cloned = mPlaylistService.clonePlaylist(
                    req.getSourceName() != null ? req.getSourceName().trim() : null,
                    normalizeRequiredName(req.getName()));
            return ResponseEntity.status(HttpStatus.CREATED).body(cloned);
        }
        catch(IOException e)
        {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorDTO(e.getMessage()));
        }
    }

    @DeleteMapping
    @Operation(summary = "Delete a named playlist file (rejected if it is the active playlist)")
    public ResponseEntity<?> deletePlaylist(@RequestParam String name)
    {
        if(name == null || name.isBlank())
        {
            return ResponseEntity.badRequest().body(new ErrorDTO("name must not be blank"));
        }

        try
        {
            mPlaylistService.deletePlaylist(normalizeRequiredName(name));
            return ResponseEntity.noContent().build();
        }
        catch(IOException e)
        {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorDTO(e.getMessage()));
        }
    }

}
