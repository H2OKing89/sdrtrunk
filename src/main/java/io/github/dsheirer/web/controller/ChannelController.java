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

import io.github.dsheirer.controller.channel.ChannelException;
import io.github.dsheirer.web.dto.ChannelDTO;
import io.github.dsheirer.web.dto.ChannelRequestDTO;
import io.github.dsheirer.web.dto.ChannelTypeOptionsDTO;
import io.github.dsheirer.web.dto.DecodeEventDTO;
import io.github.dsheirer.web.dto.ErrorDTO;
import io.github.dsheirer.web.dto.MessageHistoryDTO;
import io.github.dsheirer.web.service.ChannelService;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * REST controller for channel management.
 */
@RestController
@RequestMapping("/api/v1/channels")
@Tag(name = "Channels", description = "Channel management and monitoring")
public class ChannelController
{
    private static final Logger mLog = LoggerFactory.getLogger(ChannelController.class);

    private final ChannelService mChannelService;
    private final MutationRateLimiter mMutationRateLimiter;

    public ChannelController(ChannelService channelService, MutationRateLimiter mutationRateLimiter)
    {
        mChannelService = Objects.requireNonNull(channelService, "channelService must not be null");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter must not be null");
    }

    @FunctionalInterface
    private interface ChannelOperation
    {
        Optional<ChannelDTO> execute() throws ChannelException;
    }

    private ResponseEntity<?> handleChannelOperation(String uuid, ChannelOperation operation)
    {
        try
        {
            return operation.execute()
                    .map(dto -> (ResponseEntity<?>) ResponseEntity.ok(dto))
                    // Intentionally let NoSuchElementException escape so GlobalExceptionHandler
                    // can render the standard 404 ProblemDetail for missing channels.
                    .orElseThrow(() -> new NoSuchElementException("Channel not found: " + uuid));
        }
        catch(ChannelException e)
        {
            String sanitizedError = "Channel operation conflict";
            mLog.error("Channel operation failed for uuid {}", uuid, e);

            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .header("X-Error", sanitizedError)
                    .body(new ErrorDTO(sanitizedError));
        }
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    @GetMapping
    @Operation(summary = "List all channels")
    public ResponseEntity<List<ChannelDTO>> getAllChannels()
    {
        return ResponseEntity.ok(mChannelService.getAllChannels());
    }

    @GetMapping("/active")
    @Operation(summary = "List actively processing channels")
    public ResponseEntity<List<ChannelDTO>> getActiveChannels()
    {
        return ResponseEntity.ok(mChannelService.getActiveChannels());
    }

    @GetMapping("/type-options")
    @Operation(summary = "Get supported decoder, auxiliary decoder, recorder, and event-log types for channel editors")
    public ResponseEntity<ChannelTypeOptionsDTO> getChannelTypeOptions()
    {
        return ResponseEntity.ok(mChannelService.getChannelTypeOptions());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single channel by its integer ID")
    public ResponseEntity<ChannelDTO> getChannel(@PathVariable int id)
    {
        return mChannelService.getChannel(id)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Channel not found: " + id));
    }

    @GetMapping("/uuid/{uuid}")
    @Operation(summary = "Get a single channel by UUID")
    public ResponseEntity<ChannelDTO> getChannelByUuid(@PathVariable String uuid)
    {
        return mChannelService.getChannelByUuid(uuid)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new NoSuchElementException("Channel not found: " + uuid));
    }

    @GetMapping("/uuid/{uuid}/events")
    @Operation(summary = "Get the retained decode-event history for a channel")
    public ResponseEntity<List<DecodeEventDTO>> getDecodeEventHistory(@PathVariable String uuid)
    {
        mChannelService.getChannelByUuid(uuid)
                .orElseThrow(() -> new NoSuchElementException("Channel not found: " + uuid));
        return ResponseEntity.ok(mChannelService.getDecodeEventHistory(uuid));
    }

    @GetMapping("/uuid/{uuid}/messages")
    @Operation(summary = "Get the retained message history for a channel")
    public ResponseEntity<List<MessageHistoryDTO>> getMessageHistory(@PathVariable String uuid)
    {
        mChannelService.getChannelByUuid(uuid)
                .orElseThrow(() -> new NoSuchElementException("Channel not found: " + uuid));
        return ResponseEntity.ok(mChannelService.getMessageHistory(uuid));
    }

    @GetMapping("/decoder-defaults/{decoderType}")
    @Operation(summary = "Get the default decoder-specific configuration for a channel editor")
    public ResponseEntity<Map<String, Object>> getDecoderDefaults(@PathVariable String decoderType)
    {
        return ResponseEntity.ok(mChannelService.getDecoderConfigDefaults(decoderType));
    }

    // ── Writes ────────────────────────────────────────────────────────────────

    @PostMapping
    @Operation(summary = "Create a new channel")
    public ResponseEntity<?> createChannel(@Valid @RequestBody ChannelRequestDTO req, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        ChannelDTO created = mChannelService.createChannel(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{uuid}")
    @Operation(summary = "Update an existing channel by UUID")
    public ResponseEntity<?> updateChannel(@PathVariable String uuid,
                                            @Valid @RequestBody ChannelRequestDTO req,
                                            HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        return mChannelService.updateChannel(uuid, req)
                .map(dto -> (ResponseEntity<?>) ResponseEntity.ok(dto))
                .orElseThrow(() -> new NoSuchElementException("Channel not found: " + uuid));
    }

    @PostMapping("/{uuid}/clone")
    @Operation(summary = "Clone an existing channel by UUID")
    public ResponseEntity<?> cloneChannel(@PathVariable String uuid, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        return mChannelService.cloneChannel(uuid)
                .map(dto -> (ResponseEntity<?>) ResponseEntity.status(HttpStatus.CREATED).body(dto))
                .orElseThrow(() -> new NoSuchElementException("Channel not found: " + uuid));
    }

    @DeleteMapping("/{uuid}")
    @Operation(summary = "Delete a channel by UUID")
    public ResponseEntity<?> deleteChannel(@PathVariable String uuid, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        if(!mChannelService.deleteChannel(uuid))
        {
            throw new NoSuchElementException("Channel not found: " + uuid);
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{uuid}/start")
    @Operation(summary = "Start processing a channel")
    public ResponseEntity<?> startChannel(@PathVariable String uuid, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        return handleChannelOperation(uuid, () -> mChannelService.startChannel(uuid));
    }

    @PostMapping("/{uuid}/stop")
    @Operation(summary = "Stop processing a channel")
    public ResponseEntity<?> stopChannel(@PathVariable String uuid, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        return handleChannelOperation(uuid, () -> mChannelService.stopChannel(uuid));
    }
}
