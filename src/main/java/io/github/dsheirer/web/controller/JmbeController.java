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

import io.github.dsheirer.jmbe.github.Release;
import io.github.dsheirer.web.dto.JmbeStatusDTO;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.JmbeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.MethodArgumentNotValidException;

/**
 * REST controller for JMBE library status, path configuration, and async download.
 */
@RestController
@RequestMapping("/api/v1/jmbe")
@Tag(name = "JMBE", description = "JMBE codec library management")
public class JmbeController
{
    private final JmbeService mJmbeService;
    private final MutationRateLimiter mMutationRateLimiter;

    /** Request body for the set-path endpoint. */
    private record PathRequest(@NotBlank(message = "path must not be blank") String path) {}

    public JmbeController(JmbeService jmbeService, MutationRateLimiter mutationRateLimiter)
    {
        mJmbeService = jmbeService;
        mMutationRateLimiter = mutationRateLimiter;
    }

    @GetMapping
    @Operation(summary = "Get JMBE library installation status")
    public ResponseEntity<JmbeStatusDTO> getStatus()
    {
        return ResponseEntity.ok(mJmbeService.getStatus());
    }

    @PutMapping("/path")
    @Operation(summary = "Set the JMBE library path")
    public ResponseEntity<JmbeStatusDTO> setPath(@Valid @RequestBody PathRequest req, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        return ResponseEntity.ok(mJmbeService.setLibraryPath(req.path()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex)
    {
        FieldError fieldError = ex.getBindingResult().getFieldError();
        String detail = fieldError != null && fieldError.getDefaultMessage() != null
                ? fieldError.getDefaultMessage()
                : "Validation failed";

        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        pd.setType(URI.create("urn:sdrtrunk:error:bad-request"));
        return pd;
    }

    @GetMapping("/releases/latest")
    @Operation(summary = "Fetch the latest JMBE release metadata from GitHub")
    public ResponseEntity<Map<String, String>> getLatestRelease()
    {
        Release release = mJmbeService.getLatestRelease();
        if(release == null)
        {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        String version = release.getVersion() != null ? release.getVersion().toString() : "";
        return ResponseEntity.ok(Map.of(
                "version", version,
                "htmlUrl", release.getHtmlUrl() != null ? release.getHtmlUrl() : ""));
    }

    @PostMapping("/download")
    @Operation(summary = "Start async JMBE download and build")
    public ResponseEntity<JmbeStatusDTO> startDownload(HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        mJmbeService.startDownload();
        return ResponseEntity.accepted().body(mJmbeService.getStatus());
    }
}
