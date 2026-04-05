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

import io.github.dsheirer.web.bridge.WebMapBridgeService;
import io.github.dsheirer.web.dto.MapEntityDTO;
import io.github.dsheirer.web.dto.MapViewSettingsDTO;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.MapEntityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for live map entity state and persisted default map view settings.
 */
@RestController
@RequestMapping("/api/v1/map")
@Tag(name = "Map", description = "Live plottable entity map and persisted view settings")
public class MapController
{
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(MapController.class);

    private final MapEntityService mMapEntityService;
    private final MutationRateLimiter mMutationRateLimiter;
    private final WebMapBridgeService mWebMapBridgeService;

    public MapController(MapEntityService mapEntityService,
                         MutationRateLimiter mutationRateLimiter,
                         WebMapBridgeService webMapBridgeService)
    {
        mMapEntityService = Objects.requireNonNull(mapEntityService, "mapEntityService must not be null");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter,
            "mutationRateLimiter must not be null");
        mWebMapBridgeService = Objects.requireNonNull(webMapBridgeService,
            "webMapBridgeService must not be null");
    }

    @GetMapping("/entities")
    @Operation(summary = "Get all plottable map entities")
    public ResponseEntity<List<MapEntityDTO>> getEntities()
    {
        return ResponseEntity.ok(mMapEntityService.getEntities());
    }

    @DeleteMapping("/entities")
    @Operation(summary = "Delete all plotted map entities and track histories")
    public ResponseEntity<Void> deleteAllEntities(HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        mMapEntityService.deleteAllEntities();
        mWebMapBridgeService.publishSnapshotAsync();
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/entities/{entityId}")
    @Operation(summary = "Delete a plotted map entity and its track history")
    public ResponseEntity<Void> deleteEntity(@PathVariable String entityId, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        String decodedEntityId = URLDecoder.decode(entityId, StandardCharsets.UTF_8);
        if(!mMapEntityService.deleteEntity(decodedEntityId))
        {
            LOGGER.debug("deleteEntity: entity not found for id '{}'", decodedEntityId);
            throw new NoSuchElementException("Map entity not found");
        }

        mWebMapBridgeService.publishSnapshotAsync();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/view")
    @Operation(summary = "Get persisted default center and zoom for the map view")
    public ResponseEntity<MapViewSettingsDTO> getView()
    {
        return ResponseEntity.ok(mMapEntityService.getMapView());
    }

    @PutMapping("/view")
    @Operation(summary = "Persist the default center and zoom for the map view")
    public ResponseEntity<MapViewSettingsDTO> updateView(@Valid @RequestBody MapViewSettingsDTO request,
                                                         HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        return ResponseEntity.ok(mMapEntityService.updateMapView(request));
    }
}