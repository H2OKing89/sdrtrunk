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

import io.github.dsheirer.web.dto.ChannelMapDTO;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.ChannelMapService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for channel map CRUD operations.
 *
 * Uses UUID-based identity rather than name-based because channel map names may contain
 * slashes, spaces, or other URL-special characters that break REST routing.
 */
@RestController
@RequestMapping("/api/v1/channel-maps")
@Tag(name = "Channel Maps", description = "Trunked radio channel map management")
public class ChannelMapController
{
    private final ChannelMapService mChannelMapService;
    private final MutationRateLimiter mMutationRateLimiter;

    public ChannelMapController(ChannelMapService channelMapService, MutationRateLimiter mutationRateLimiter)
    {
        mChannelMapService = Objects.requireNonNull(channelMapService, "channelMapService must not be null");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter,
                "mutationRateLimiter must not be null");
    }

    @GetMapping
    @Operation(summary = "List all channel maps")
    public ResponseEntity<List<ChannelMapDTO>> getAllChannelMaps()
    {
        return ResponseEntity.ok(mChannelMapService.getAllChannelMaps());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single channel map by UUID")
    public ResponseEntity<ChannelMapDTO> getChannelMap(@PathVariable String id)
    {
        return mChannelMapService.getChannelMap(id)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Channel map not found: " + id));
    }

    @PostMapping
    @Operation(summary = "Create a new channel map")
    public ResponseEntity<ChannelMapDTO> createChannelMap(@Valid @RequestBody ChannelMapDTO req,
                                                          HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(mChannelMapService.createChannelMap(req));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing channel map")
    public ResponseEntity<ChannelMapDTO> updateChannelMap(@PathVariable String id,
                                                          @Valid @RequestBody ChannelMapDTO req,
                                                          HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        return mChannelMapService.updateChannelMap(id, req)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Channel map not found: " + id));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a channel map")
    public ResponseEntity<Void> deleteChannelMap(@PathVariable String id, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        if(!mChannelMapService.deleteChannelMap(id))
        {
            throw new NoSuchElementException("Channel map not found: " + id);
        }
        return ResponseEntity.noContent().build();
    }
}
