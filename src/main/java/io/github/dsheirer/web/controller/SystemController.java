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

import io.github.dsheirer.web.dto.SystemInfoDTO;
import io.github.dsheirer.web.dto.SystemPathsDTO;
import io.github.dsheirer.web.dto.SystemResourcesDTO;
import io.github.dsheirer.web.dto.SystemStatusDTO;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.SystemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for system-level endpoints.
 */
@RestController
@RequestMapping("/api/v1/system")
@Tag(name = "System", description = "System status and information")
public class SystemController
{
    private final SystemService mSystemService;
    private final MutationRateLimiter mMutationRateLimiter;

    public SystemController(SystemService systemService, MutationRateLimiter mutationRateLimiter)
    {
        mSystemService = Objects.requireNonNull(systemService, "systemService");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter");
    }

    @GetMapping("/status")
    @Operation(summary = "Current system status snapshot")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Success"),
        @ApiResponse(responseCode = "500", description = "Internal server error")
    })
    public ResponseEntity<SystemStatusDTO> getStatus()
    {
        return ResponseEntity.ok(mSystemService.getStatus());
    }

    @GetMapping("/info")
    @Operation(summary = "Application version and JVM information")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Success"),
        @ApiResponse(responseCode = "500", description = "Internal server error")
    })
    public ResponseEntity<SystemInfoDTO> getInfo()
    {
        return ResponseEntity.ok(mSystemService.getInfo());
    }

    @GetMapping("/resources")
    @Operation(summary = "Current system resource usage snapshot")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Success"),
        @ApiResponse(responseCode = "500", description = "Internal server error")
    })
    public ResponseEntity<SystemResourcesDTO> getResources()
    {
        return ResponseEntity.ok(mSystemService.getResources());
    }

    @PostMapping("/playlist/save")
    @Operation(summary = "Trigger an immediate playlist save to disk")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "No Content"),
        @ApiResponse(responseCode = "429", description = "Too Many Requests"),
        @ApiResponse(responseCode = "500", description = "Internal Server Error")
    })
    public ResponseEntity<Void> savePlaylist(HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        mSystemService.savePlaylist();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/playlist/reload")
    @Operation(summary = "Reload the full playlist from disk (stops active channel processing)")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "No Content"),
        @ApiResponse(responseCode = "409", description = "A reload is already in progress; try again shortly"),
        @ApiResponse(responseCode = "429", description = "Mutation rate limit exceeded"),
        @ApiResponse(responseCode = "500", description = "Internal Server Error")
    })
    public ResponseEntity<Void> reloadPlaylist(HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        if(!mSystemService.reloadPlaylist())
        {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/paths")
    @Operation(summary = "Server-side directory paths for logs, recordings, event logs, screen captures, and playlists")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Success"),
        @ApiResponse(responseCode = "500", description = "Internal Server Error")
    })
    public ResponseEntity<SystemPathsDTO> getPaths()
    {
        return ResponseEntity.ok(mSystemService.getPaths());
    }
}
