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

import io.github.dsheirer.web.dto.NameRequest;
import io.github.dsheirer.web.dto.PlaylistFileDTO;
import io.github.dsheirer.web.dto.PlaylistPathRequestDTO;
import io.github.dsheirer.web.exception.BadRequestException;
import io.github.dsheirer.web.exception.InternalServerException;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.PlaylistService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriUtils;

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

    public PlaylistController(PlaylistService playlistService, MutationRateLimiter mutationRateLimiter)
    {
        mPlaylistService = Objects.requireNonNull(playlistService, "playlistService must not be null");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter must not be null");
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
            return null;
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
    public ResponseEntity<PlaylistFileDTO> switchActivePlaylist(@Valid @RequestBody NameRequest req,
                                                                HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        try
        {
            return ResponseEntity.ok(mPlaylistService.switchActivePlaylist(
                    normalizeRequiredName(req.getName())));
        }
        catch(IOException e)
        {
            throw playlistOperationFailed("switch active playlist", e);
        }
    }

    @PostMapping
    @Operation(summary = "Create a new empty playlist file")
    public ResponseEntity<PlaylistFileDTO> createPlaylist(@Valid @RequestBody NameRequest req,
                                                          HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        try
        {
            PlaylistFileDTO created = mPlaylistService.createPlaylist(
                    normalizeRequiredName(req.getName()));
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        }
        catch(IOException e)
        {
            throw playlistOperationFailed("create playlist", e);
        }
    }

    @PostMapping("/register")
    @Operation(summary = "Add an existing playlist file to the known playlist list")
    public ResponseEntity<PlaylistFileDTO> registerPlaylist(@Valid @RequestBody PlaylistPathRequestDTO req,
                                                            HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        try
        {
            PlaylistFileDTO registered = mPlaylistService.registerPlaylist(req.getPath().trim());
            return ResponseEntity.status(HttpStatus.CREATED).body(registered);
        }
        catch(IOException e)
        {
            throw playlistOperationFailed("register playlist", e);
        }
    }

    @PostMapping("/clone")
    @Operation(summary = "Clone a playlist to a new file")
    public ResponseEntity<PlaylistFileDTO> clonePlaylist(@Valid @RequestBody NameRequest req,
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
                    normalizeRequiredName(req.getName()));
            return ResponseEntity.status(HttpStatus.CREATED).body(cloned);
        }
        catch(IOException e)
        {
            throw playlistOperationFailed("clone playlist", e);
        }
    }

    @DeleteMapping("/{name}")
    @Operation(summary = "Delete a named playlist file (rejected if it is the active playlist)")
    public ResponseEntity<Void> deletePlaylist(@PathVariable String name,
                                               HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        try
        {
            mPlaylistService.deletePlaylist(normalizeRequiredName(UriUtils.decode(name, StandardCharsets.UTF_8)));
            return ResponseEntity.noContent().build();
        }
        catch(IOException e)
        {
            throw playlistOperationFailed("delete playlist", e);
        }
    }

    @DeleteMapping("/{name}/known")
    @Operation(summary = "Remove a playlist from the known playlist list without deleting the file")
    public ResponseEntity<Void> removeKnownPlaylist(@PathVariable String name,
                                                    HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        mPlaylistService.removeKnownPlaylist(normalizeRequiredName(UriUtils.decode(name, StandardCharsets.UTF_8)));
        return ResponseEntity.noContent().build();
    }

}
