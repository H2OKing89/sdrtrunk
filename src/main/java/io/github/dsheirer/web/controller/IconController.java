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
import java.io.IOException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.UriUtils;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * REST controller for icon listing, preview, upload, update, deletion, and default-icon management.
 */
@RestController
@RequestMapping("/api/v1/icons")
@Tag(name = "Icons", description = "Custom alias icon management")
public class IconController
{
    private static final Logger mLog = LoggerFactory.getLogger(IconController.class);
    private static final Pattern SAFE_ICON_NAME = Pattern.compile("^[^/\\\\\\p{Cntrl}]+$");
    /** Maximum accepted upload size for icon images (1 MiB). */
    private static final long MAX_ICON_UPLOAD_BYTES = 1_048_576L;

    private final IconService mIconService;
    private final MutationRateLimiter mMutationRateLimiter;

    public IconController(IconService iconService, MutationRateLimiter mutationRateLimiter)
    {
        mIconService = Objects.requireNonNull(iconService, "iconService must not be null");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter must not be null");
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

        @GetMapping(value = "/{name}/image", produces = {
            MediaType.IMAGE_PNG_VALUE,
            MediaType.IMAGE_GIF_VALUE,
            MediaType.IMAGE_JPEG_VALUE,
            MediaType.APPLICATION_OCTET_STREAM_VALUE
        })
    @Operation(summary = "Get the raw image content for an icon preview")
    public ResponseEntity<byte[]> getIconImage(@PathVariable String name,
                                               HttpServletRequest request) throws IOException
    {
        IconService.IconImage image = mIconService.getIconImage(decodeAndValidateName(name));
        String contentType = image.contentType();
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        final String etag;
        try
        {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(image.bytes());
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for(byte b : hash)
            {
                hex.append(String.format("%02x", b));
            }
            etag = '"' + hex.toString() + '"';
        }
        catch(NoSuchAlgorithmException e)
        {
            // SHA-256 is guaranteed present in every JDK; fall back to hashCode only if absent
            throw new IllegalStateException("SHA-256 MessageDigest not available", e);
        }
        String ifNoneMatch = request.getHeader(HttpHeaders.IF_NONE_MATCH);
        String cacheControl = CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic().getHeaderValue();

        if(contentType != null && !contentType.isBlank())
        {
            try
            {
                mediaType = MediaType.valueOf(contentType);
            }
            catch(InvalidMediaTypeException e)
            {
                mLog.warn("Icon '{}' has invalid content type '{}'; defaulting to application/octet-stream",
                        name, contentType);
            }
        }

        if(ifNoneMatch != null && !ifNoneMatch.isBlank()
            && java.util.Arrays.stream(ifNoneMatch.split(","))
            .map(String::trim)
            .anyMatch(tag -> tag.equals(etag) || "*".equals(tag)))
        {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                .header(HttpHeaders.CACHE_CONTROL, cacheControl)
                .header(HttpHeaders.ETAG, etag)
                .build();
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, mediaType.toString())
                .header(HttpHeaders.CACHE_CONTROL, cacheControl)
                .header(HttpHeaders.ETAG, etag)
                .contentLength(image.bytes().length)
                .body(image.bytes());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Create a new custom icon from an uploaded image file")
    public ResponseEntity<IconDTO> createIcon(@RequestParam("name") String name,
                                              @RequestParam("file") MultipartFile file,
                                              @RequestParam(value = "setAsDefault", defaultValue = "false") boolean setAsDefault,
                                              HttpServletRequest request) throws IOException
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        if(file.getSize() > MAX_ICON_UPLOAD_BYTES)
        {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        }

        String originalFileName = file.getOriginalFilename();
        if(originalFileName == null || originalFileName.isBlank())
        {
            throw new IllegalArgumentException("Uploaded icon file must include a filename with extension");
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mIconService.createIcon(validateName(name), originalFileName, file.getBytes(), setAsDefault));
    }

    @PutMapping(value = "/{name}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Rename a custom icon and/or replace its image file")
    public ResponseEntity<IconDTO> updateIcon(@PathVariable String name,
                                              @RequestParam(value = "newName", required = false) String newName,
                                              @RequestParam(value = "file", required = false) MultipartFile file,
                                              HttpServletRequest request) throws IOException
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        if(file != null && file.getSize() > MAX_ICON_UPLOAD_BYTES)
        {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        }

        String validatedNewName = newName == null || newName.isBlank() ? null : validateName(newName);
        String originalFileName = file != null ? file.getOriginalFilename() : null;
        byte[] imageBytes = file != null && !file.isEmpty() ? file.getBytes() : null;

        return ResponseEntity.ok(mIconService.updateIcon(decodeAndValidateName(name), validatedNewName,
                originalFileName, imageBytes));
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
        return validateName(decoded);
    }

    private static String validateName(String rawName)
    {
        String trimmed = Objects.requireNonNull(rawName).trim();
        if(trimmed.isBlank() || trimmed.contains("..")
                || !SAFE_ICON_NAME.matcher(trimmed).matches())
        {
            throw new IllegalArgumentException("Invalid icon name");
        }
        return trimmed;
    }
}
