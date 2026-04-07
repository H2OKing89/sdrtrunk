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

import io.github.dsheirer.web.dto.DecodeEventDTO;
import io.github.dsheirer.web.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for aggregated retained decode-event history.
 */
@RestController
@RequestMapping("/api/v1/events")
@Tag(name = "Events", description = "Aggregated retained decode-event history")
public class EventController
{
    private static final int DEFAULT_LIMIT = 500;
    private static final int MAX_LIMIT = 5_000;

    private final EventService mEventService;

    public EventController(EventService eventService)
    {
        mEventService = eventService;
    }

    @GetMapping
    @Operation(summary = "Get aggregated retained decode events")
    public ResponseEntity<List<DecodeEventDTO>> getEvents(@RequestParam(required = false) String channel,
                                                          @RequestParam(required = false) String protocol,
                                                          @RequestParam(required = false, name = "type") String eventType,
                                                          @RequestParam(required = false) Long since,
                                                          @RequestParam(defaultValue = "" + DEFAULT_LIMIT) int limit,
                                                          @RequestParam(defaultValue = "0") int offset)
    {
        if(since != null && since < 0)
        {
            throw new IllegalArgumentException("since must be non-negative");
        }
        if(limit <= 0)
        {
            throw new IllegalArgumentException("limit must be greater than 0");
        }

        int effectiveLimit = Math.min(limit, MAX_LIMIT);
        if(offset < 0)
        {
            throw new IllegalArgumentException("offset must be non-negative");
        }
        int effectiveOffset = offset;

        // EventService.getEvents() returns an in-memory list bounded by the active decode event
        // history window (a fixed-size deque capped at a few thousand entries), so loading the
        // full list here and slicing with subList is safe and avoids added DB infrastructure.
        List<DecodeEventDTO> all = mEventService.getEvents(channel, protocol, eventType, since);
        int fromIndex = Math.min(effectiveOffset, all.size());
        int toIndex = Math.min(fromIndex + effectiveLimit, all.size());
        return ResponseEntity.ok(all.subList(fromIndex, toIndex));
    }
}