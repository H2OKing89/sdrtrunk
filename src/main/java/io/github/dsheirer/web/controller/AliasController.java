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

import io.github.dsheirer.web.dto.AliasDTO;
import io.github.dsheirer.web.dto.AliasRequestDTO;
import io.github.dsheirer.web.dto.NameRequest;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.AliasService;
import io.github.dsheirer.web.service.AliasService.RenameResult;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing alias management at {@code /api/v1/aliases}.
 */
@RestController
@RequestMapping("/api/v1/aliases")
@Tag(name = "Aliases", description = "Alias management")
public class AliasController
{
    private final AliasService mAliasService;
    private final MutationRateLimiter mMutationRateLimiter;

    public AliasController(AliasService aliasService, MutationRateLimiter mutationRateLimiter)
    {
        mAliasService = Objects.requireNonNull(aliasService, "aliasService must not be null");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter,
                "mutationRateLimiter must not be null");
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    @GetMapping
    @Operation(summary = "List all aliases")
    public ResponseEntity<List<AliasDTO>> getAllAliases()
    {
        return ResponseEntity.ok(mAliasService.getAllAliases());
    }

    @GetMapping("/lists")
    @Operation(summary = "List all alias list names")
    public ResponseEntity<List<String>> getAliasListNames()
    {
        return ResponseEntity.ok(mAliasService.getAliasListNames());
    }

    @GetMapping("/lists/{name}")
    @Operation(summary = "Get aliases in a specific alias list")
    public ResponseEntity<List<AliasDTO>> getAliasesByList(@PathVariable String name)
    {
        return mAliasService.getAliasesByList(name)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Alias list not found: " + name));
    }

    // ── Writes ────────────────────────────────────────────────────────────────

    @PostMapping("/lists")
    @Operation(summary = "Create a new empty alias list")
    public ResponseEntity<Void> createAliasList(@Valid @RequestBody NameRequest req,
                                                 HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        if(!mAliasService.createAliasList(req.getName()))
        {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PatchMapping("/lists/{name}")
    @Operation(summary = "Rename an alias list (also re-assigns all aliases in it)")
    public ResponseEntity<Void> renameAliasList(@PathVariable String name,
                                                 @Valid @RequestBody NameRequest req,
                                                 HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        RenameResult result = mAliasService.renameAliasList(name, req.getName());
        return switch(result)
        {
            case RENAMED   -> ResponseEntity.noContent().build();
            case NOT_FOUND -> ResponseEntity.notFound().build();
            case CONFLICT  -> ResponseEntity.status(HttpStatus.CONFLICT).build();
        };
    }

    @DeleteMapping("/lists/{name}")
    @Operation(summary = "Delete an alias list and all aliases in it")
    public ResponseEntity<Void> deleteAliasList(@PathVariable String name,
                                                 HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        if(!mAliasService.deleteAliasList(name))
        {
            throw new NoSuchElementException("Alias list not found: " + name);
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping
    @Operation(summary = "Create a new alias")
    public ResponseEntity<AliasDTO> createAlias(@Valid @RequestBody AliasRequestDTO req,
                                                HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        AliasDTO created = mAliasService.createAlias(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{uuid}")
    @Operation(summary = "Update an alias by UUID")
    public ResponseEntity<AliasDTO> updateAlias(@PathVariable String uuid,
                                                 @Valid @RequestBody AliasRequestDTO req,
                                                 HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        return mAliasService.updateAlias(uuid, req)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Alias not found: " + uuid));
    }

    @DeleteMapping("/{uuid}")
    @Operation(summary = "Delete an alias by UUID")
    public ResponseEntity<Void> deleteAlias(@PathVariable String uuid, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        if(!mAliasService.deleteAlias(uuid))
        {
            throw new NoSuchElementException("Alias not found: " + uuid);
        }
        return ResponseEntity.noContent().build();
    }
}
