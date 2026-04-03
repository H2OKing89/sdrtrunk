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

import io.github.dsheirer.web.dto.IconDTO;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.IconService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriUtils;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * REST controller for icon listing, deletion, and default-icon management.
 *
 * Icon uploads are omitted: the backend stores icons as PNG files on disk with paths
 * tracked in IconModel's XML store. A multipart upload endpoint can be added in Phase 7.
 */
@RestController
@RequestMapping("/api/v1/icons")
@Tag(name = "Icons", description = "Custom alias icon management")
public class IconController
{
    private static final Pattern SAFE_ICON_NAME = Pattern.compile("^[^/\\\\\\p{Cntrl}]+$");

    private final IconService mIconService;
    private final MutationRateLimiter mMutationRateLimiter;

    public IconController(IconService iconService, MutationRateLimiter mutationRateLimiter)
    {
        mIconService = iconService;
        mMutationRateLimiter = mutationRateLimiter;
    }

    @GetMapping
    @Operation(summary = "List all icons")
    public ResponseEntity<List<IconDTO>> getAllIcons()
    {
        return ResponseEntity.ok(mIconService.getAllIcons());
    }

    @GetMapping("/default")
    @Operation(summary = "Get the current default icon")
    public ResponseEntity<IconDTO> getDefaultIcon()
    {
        return mIconService.getDefaultIcon()
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("No default icon configured"));
    }

    @PutMapping("/{name}/default")
    @Operation(summary = "Set an icon as the default alias icon")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Icon set as default"),
        @ApiResponse(responseCode = "404", description = "Icon not found"),
        @ApiResponse(responseCode = "409", description = "Icon cannot be set as default")
    })
    public ResponseEntity<IconDTO> setDefaultIcon(@PathVariable String name, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        return ResponseEntity.ok(mIconService.setDefaultIcon(decodeAndValidateName(name)));
    }

    @DeleteMapping("/{name}")
    @Operation(summary = "Delete an icon — rejected if it is standard or the current default")
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Icon deleted"),
        @ApiResponse(responseCode = "404", description = "Icon not found"),
        @ApiResponse(responseCode = "409", description = "Icon is standard or default and cannot be deleted")
    })
    public ResponseEntity<Void> deleteIcon(@PathVariable String name, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        mIconService.deleteIcon(decodeAndValidateName(name));
        return ResponseEntity.noContent().build();
    }

    private static String decodeAndValidateName(String rawName)
    {
        String decoded = UriUtils.decode(Objects.requireNonNull(rawName), Objects.requireNonNull(UTF_8));
        if(decoded == null || decoded.isBlank() || decoded.contains("..")
                || !SAFE_ICON_NAME.matcher(decoded).matches())
        {
            throw new IllegalArgumentException("Invalid icon name");
        }
        return decoded;
    }
}
