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

import io.github.dsheirer.web.dto.BroadcastConfigDTO;
import io.github.dsheirer.web.dto.SetAliasListsRequest;
import io.github.dsheirer.web.exception.BadRequestException;
import io.github.dsheirer.web.service.BroadcastService;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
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
 * REST controller for broadcast configuration CRUD and streaming control.
 */
@RestController
@RequestMapping("/api/v1/broadcasts")
@Tag(name = "Broadcasts", description = "Broadcast stream configuration management")
public class BroadcastController
{
    private final BroadcastService mBroadcastService;
    private final MutationRateLimiter mMutationRateLimiter;

    public BroadcastController(BroadcastService broadcastService, MutationRateLimiter mutationRateLimiter)
    {
        mBroadcastService = Objects.requireNonNull(broadcastService, "broadcastService must not be null");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter must not be null");
    }

    @GetMapping
    @Operation(summary = "List all broadcast configurations")
    public ResponseEntity<List<BroadcastConfigDTO>> getAllBroadcastConfigs()
    {
        return ResponseEntity.ok(mBroadcastService.getAllBroadcastConfigs());
    }

    @GetMapping("/types")
    @Operation(summary = "List supported broadcast server types")
    public ResponseEntity<List<String>> getBroadcastTypes()
    {
        return ResponseEntity.ok(mBroadcastService.getBroadcastServerTypes());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single broadcast configuration by UUID")
    public ResponseEntity<BroadcastConfigDTO> getBroadcastConfig(@PathVariable String id)
    {
        return mBroadcastService.getBroadcastConfig(id)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Broadcast config not found: " + id));
    }

    @PostMapping
    @Operation(summary = "Create a new broadcast configuration")
    public ResponseEntity<BroadcastConfigDTO> createBroadcastConfig(@Valid @RequestBody BroadcastConfigDTO req,
                                                                    HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(mBroadcastService.createBroadcastConfig(req));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update broadcast configuration name, host, port, and/or enabled state")
    public ResponseEntity<BroadcastConfigDTO> updateBroadcastConfig(@PathVariable String id,
                                                                    @Valid @RequestBody BroadcastConfigDTO req,
                                                                    HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        return mBroadcastService.updateBroadcastConfig(id, req)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Broadcast config not found: " + id));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a broadcast configuration (stops active stream if running)")
    public ResponseEntity<Void> deleteBroadcastConfig(@PathVariable String id, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        if(!mBroadcastService.deleteBroadcastConfig(id))
        {
            throw new NoSuchElementException("Broadcast config not found: " + id);
        }
        return ResponseEntity.noContent().build();
    }

    // ── Alias-list assignment ─────────────────────────────────────────────────

    @GetMapping("/{id}/alias-lists")
    @Operation(summary = "Get alias-list assignment",
               description = "Returns the names of alias lists that contain aliases with a "
                       + "BROADCAST_CHANNEL identifier pointing to this broadcast config.")
    public ResponseEntity<List<String>> getAliasLists(@PathVariable String id)
    {
        return ResponseEntity.ok(mBroadcastService.getAliasListsForBroadcast(id));
    }

    @PutMapping("/{id}/alias-lists")
    @Operation(summary = "Set alias-list assignment",
               description = "Adds a BROADCAST_CHANNEL identifier to all aliases in newly-added "
                       + "lists, and removes it from aliases in removed lists. Returns the "
                       + "updated set of assigned alias-list names.")
    public ResponseEntity<List<String>> setAliasLists(@PathVariable String id,
                                                      @Valid @RequestBody SetAliasListsRequest request,
                                                      HttpServletRequest httpRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(httpRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        List<String> aliasListNames = request.getAliasListNames();
        if(aliasListNames == null)
        {
            throw new BadRequestException("aliasListNames is required");
        }

        return ResponseEntity.ok(mBroadcastService.setAliasListsForBroadcast(id, aliasListNames));
    }
}
