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

import io.github.dsheirer.web.dto.RadioReferenceBrowserDTO;
import io.github.dsheirer.web.dto.RadioReferenceImportRequestDTO;
import io.github.dsheirer.web.dto.RadioReferenceImportResultDTO;
import io.github.dsheirer.web.dto.RadioReferenceLoginRequestDTO;
import io.github.dsheirer.web.dto.RadioReferenceLoginStatusDTO;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.IntegrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for RadioReference integration workflows.
 */
@RestController
@RequestMapping("/api/v1/integrations/radioreference")
@Tag(name = "Integrations", description = "RadioReference login, browsing, and import workflows")
public class IntegrationController
{
    private final IntegrationService mIntegrationService;
    private final MutationRateLimiter mMutationRateLimiter;

    public IntegrationController(IntegrationService integrationService, MutationRateLimiter mutationRateLimiter)
    {
        mIntegrationService = Objects.requireNonNull(integrationService, "integrationService");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter");
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with RadioReference")
    public ResponseEntity<RadioReferenceLoginStatusDTO> login(@Valid @RequestBody RadioReferenceLoginRequestDTO request,
                                                              HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        return ResponseEntity.ok(mIntegrationService.login(request));
    }

    @GetMapping("/systems")
    @Operation(summary = "Browse RadioReference systems")
    public ResponseEntity<RadioReferenceBrowserDTO> getSystems(
            @RequestParam(required = false) Integer countryId,
            @RequestParam(required = false) Integer stateId,
            @RequestParam(required = false) Integer countyId,
            @RequestParam(required = false) Integer systemId)
    {
        if(countyId != null && stateId == null)
        {
            throw new IllegalArgumentException("stateId is required when countyId is provided");
        }
        if(systemId != null && countyId == null && stateId == null)
        {
            throw new IllegalArgumentException("stateId or countyId is required when systemId is provided");
        }
        return ResponseEntity.ok(mIntegrationService.getSystems(countryId, stateId, countyId, systemId));
    }

    @PostMapping("/import")
    @Operation(summary = "Import RadioReference channels and talkgroups")
    public ResponseEntity<RadioReferenceImportResultDTO> importSystem(
            @Valid @RequestBody RadioReferenceImportRequestDTO request,
            HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        return ResponseEntity.ok(mIntegrationService.importSystem(request));
    }
}