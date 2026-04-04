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

import io.github.dsheirer.web.dto.PlaylistFileDTO;
import io.github.dsheirer.web.exception.BadRequestException;
import io.github.dsheirer.web.exception.InternalServerException;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.PlaylistService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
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
    private final MutationRateLimiter mMutationRateLimiter;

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

    public PlaylistController(PlaylistService playlistService, MutationRateLimiter mutationRateLimiter)
    {
        mPlaylistService = playlistService;
        mMutationRateLimiter = mutationRateLimiter;
    }

    private static String normalizeRequiredName(String value)
    {
        if(value == null)
        {
            throw new BadRequestException("name must not be blank");
        }

        String normalized = value.trim();
        if(normalized.isEmpty())
        {
            throw new BadRequestException("name must not be blank");
        }

        return normalized;
    }

    private static String normalizeOptionalSourceName(NameRequest req)
    {
        if(req == null || req.getSourceName() == null)
        {
            return null;
        }

        String normalized = req.getSourceName().trim();
        if(normalized.isEmpty())
        {
            throw new BadRequestException("sourceName must not be blank");
        }

        return normalized;
    }

    private static InternalServerException playlistOperationFailed(String action, IOException e)
    {
        return new InternalServerException("Unable to " + action + ": " + e.getMessage(), e);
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
    public ResponseEntity<PlaylistFileDTO> switchActivePlaylist(@RequestBody NameRequest req,
                                                                HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        try
        {
            return ResponseEntity.ok(mPlaylistService.switchActivePlaylist(
                    normalizeRequiredName(req != null ? req.getName() : null)));
        }
        catch(IOException e)
        {
            throw playlistOperationFailed("switch active playlist", e);
        }
    }

    @PostMapping
    @Operation(summary = "Create a new empty playlist file")
    public ResponseEntity<PlaylistFileDTO> createPlaylist(@RequestBody NameRequest req,
                                                          HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        try
        {
            PlaylistFileDTO created = mPlaylistService.createPlaylist(
                    normalizeRequiredName(req != null ? req.getName() : null));
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        }
        catch(IOException e)
        {
            throw playlistOperationFailed("create playlist", e);
        }
    }

    @PostMapping("/clone")
    @Operation(summary = "Clone a playlist to a new file")
    public ResponseEntity<PlaylistFileDTO> clonePlaylist(@RequestBody NameRequest req,
                                                         HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        try
        {
            PlaylistFileDTO cloned = mPlaylistService.clonePlaylist(
                    normalizeOptionalSourceName(req),
                    normalizeRequiredName(req != null ? req.getName() : null));
            return ResponseEntity.status(HttpStatus.CREATED).body(cloned);
        }
        catch(IOException e)
        {
            throw playlistOperationFailed("clone playlist", e);
        }
    }

    @DeleteMapping
    @Operation(summary = "Delete a named playlist file (rejected if it is the active playlist)")
    public ResponseEntity<Void> deletePlaylist(@RequestParam(required = true) String name,
                                               HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        try
        {
            mPlaylistService.deletePlaylist(normalizeRequiredName(name));
            return ResponseEntity.noContent().build();
        }
        catch(IOException e)
        {
            throw playlistOperationFailed("delete playlist", e);
        }
    }

}
