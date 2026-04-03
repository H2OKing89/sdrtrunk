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

import io.github.dsheirer.web.service.PreferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.Set;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for user preference management.
 *
 * <p>Routes:
 * <ul>
 *   <li>{@code GET  /api/v1/preferences}              — list supported categories</li>
 *   <li>{@code GET  /api/v1/preferences/{category}}   — get preferences for a category</li>
 *   <li>{@code PUT  /api/v1/preferences/{category}}   — update preferences for a category</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/preferences")
@Tag(name = "Preferences", description = "User preference management")
public class PreferenceController
{
    private final PreferenceService mPreferenceService;

    @SuppressWarnings("unused")
    private static class PreferenceUpdateRequest
    {
        @NotNull(message = "updates must be provided")
        @NotEmpty(message = "updates must not be empty")
        private Map<String, Object> updates;

        public Map<String, Object> getUpdates()
        {
            return updates;
        }

        public void setUpdates(Map<String, Object> updates)
        {
            this.updates = updates;
        }
    }

    public PreferenceController(PreferenceService preferenceService)
    {
        mPreferenceService = preferenceService;
    }

    @GetMapping
    @Operation(summary = "List preference categories",
               description = "Returns the set of supported preference category names.")
    public ResponseEntity<Set<String>> getCategories()
    {
        return ResponseEntity.ok(mPreferenceService.getCategories());
    }

    @GetMapping("/{category}")
    @Operation(summary = "Get preferences by category",
               description = "Returns a key-value map of preferences for the specified category.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Preferences for the category"),
        @ApiResponse(responseCode = "404", description = "Unknown preference category")
    })
    public ResponseEntity<Map<String, Object>> getPreferences(@PathVariable String category)
    {
        Map<String, Object> prefs = mPreferenceService.getPreferences(category);
        if(prefs == null)
        {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(prefs);
    }

    @PutMapping("/{category}")
    @Operation(summary = "Update preferences by category",
               description = "Applies the provided key-value updates to the specified category and "
                       + "returns the full updated preference map.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Updated preferences for the category"),
        @ApiResponse(responseCode = "404", description = "Unknown preference category")
    })
    public ResponseEntity<Map<String, Object>> updatePreferences(@PathVariable String category,
                                                                  @Valid @RequestBody PreferenceUpdateRequest request)
    {
        Map<String, Object> result = mPreferenceService.updatePreferences(category, request.getUpdates());
        if(result == null)
        {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(result);
    }
}
