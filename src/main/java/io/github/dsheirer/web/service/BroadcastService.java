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

package io.github.dsheirer.web.service;

import io.github.dsheirer.audio.broadcast.BroadcastConfiguration;
import io.github.dsheirer.audio.broadcast.BroadcastModel;
import io.github.dsheirer.audio.broadcast.BroadcastServerType;
import io.github.dsheirer.audio.broadcast.broadcastify.BroadcastifyCallConfiguration;
import io.github.dsheirer.audio.broadcast.broadcastify.BroadcastifyFeedConfiguration;
import io.github.dsheirer.audio.broadcast.icecast.IcecastHTTPConfiguration;
import io.github.dsheirer.audio.broadcast.icecast.IcecastTCPConfiguration;
import io.github.dsheirer.audio.broadcast.openmhz.OpenMHzConfiguration;
import io.github.dsheirer.audio.broadcast.rdioscanner.RdioScannerConfiguration;
import io.github.dsheirer.audio.broadcast.shoutcast.v1.ShoutcastV1Configuration;
import io.github.dsheirer.audio.broadcast.shoutcast.v2.ShoutcastV2Configuration;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.web.dto.BroadcastConfigDTO;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service facade over {@link BroadcastModel}.
 */
public class BroadcastService
{
    private final PlaylistManager mPlaylistManager;

    public BroadcastService(PlaylistManager playlistManager)
    {
        mPlaylistManager = playlistManager;
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    public List<BroadcastConfigDTO> getAllBroadcastConfigs()
    {
        return List.copyOf(mPlaylistManager.getBroadcastModel().getBroadcastConfigurations())
                .stream()
                .map(this::toDTO)
                .toList();
    }

    public Optional<BroadcastConfigDTO> getBroadcastConfig(String uuid)
    {
        return findByUuid(uuid).map(this::toDTO);
    }

    /** Returns the names of all available broadcast server types. */
    public List<String> getBroadcastServerTypes()
    {
        return Arrays.stream(BroadcastServerType.values())
                .filter(t -> t != BroadcastServerType.UNKNOWN)
                .map(BroadcastServerType::name)
                .collect(Collectors.toList());
    }

    // ── Writes ────────────────────────────────────────────────────────────────

    /**
     * Creates a new broadcast configuration of the given type with default values.
     * The caller can subsequently update it with PUT /{id}.
     */
    public BroadcastConfigDTO createBroadcastConfig(BroadcastConfigDTO req)
    {
        BroadcastServerType type = parseBroadcastServerType(req.getType());
        BroadcastConfiguration config = newConfigForType(type);
        config.setUuid(UUID.randomUUID().toString());
        if(req.getName() != null && !req.getName().isBlank())
        {
            config.setName(req.getName());
        }
        if(req.getHost() != null && !req.getHost().isBlank())
        {
            config.setHost(req.getHost());
        }
        if(req.getPort() >= 1 && req.getPort() <= 65535)
        {
            config.setPort(req.getPort());
        }
        config.setEnabled(req.isEnabled());
        mPlaylistManager.getBroadcastModel().addBroadcastConfiguration(config);
        mPlaylistManager.schedulePlaylistSave();
        return toDTO(config);
    }

    /**
     * Updates name, host, port, and/or enabled state of the broadcast config identified by UUID.
     */
    public Optional<BroadcastConfigDTO> updateBroadcastConfig(String uuid, BroadcastConfigDTO req)
    {
        Optional<BroadcastConfiguration> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        BroadcastConfiguration config = match.get();
        if(req.getName() != null && !req.getName().isBlank())
        {
            config.setName(req.getName());
        }
        if(req.getHost() != null && !req.getHost().isBlank())
        {
            config.setHost(req.getHost());
        }
        if(req.getPort() >= 1 && req.getPort() <= 65535)
        {
            config.setPort(req.getPort());
        }
        config.setEnabled(req.isEnabled());
        mPlaylistManager.schedulePlaylistSave();
        return Optional.of(toDTO(config));
    }

    public boolean deleteBroadcastConfig(String uuid)
    {
        Optional<BroadcastConfiguration> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return false;
        }
        mPlaylistManager.getBroadcastModel().removeBroadcastConfiguration(match.get());
        mPlaylistManager.schedulePlaylistSave();
        return true;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Optional<BroadcastConfiguration> findByUuid(String uuid)
    {
        return List.copyOf(mPlaylistManager.getBroadcastModel().getBroadcastConfigurations())
                .stream()
                .filter(c -> uuid.equals(c.getUuid()))
                .findFirst();
    }

    private BroadcastServerType parseBroadcastServerType(String typeName)
    {
        if(typeName == null)
        {
            throw new IllegalArgumentException("type is required");
        }
        try
        {
            BroadcastServerType type = BroadcastServerType.valueOf(typeName.toUpperCase());
            if(type == BroadcastServerType.UNKNOWN)
            {
                throw new IllegalArgumentException("Unknown or unsupported broadcast server type: " + typeName);
            }
            return type;
        }
        catch(IllegalArgumentException e)
        {
            throw new IllegalArgumentException("Unknown broadcast server type: " + typeName);
        }
    }

    private BroadcastConfiguration newConfigForType(BroadcastServerType type)
    {
        return switch(type)
        {
            case ICECAST_HTTP -> new IcecastHTTPConfiguration();
            case ICECAST_TCP -> new IcecastTCPConfiguration();
            case BROADCASTIFY -> new BroadcastifyFeedConfiguration();
            case SHOUTCAST_V1 -> new ShoutcastV1Configuration();
            case SHOUTCAST_V2 -> new ShoutcastV2Configuration();
            case BROADCASTIFY_CALL -> new BroadcastifyCallConfiguration();
            case RDIOSCANNER_CALL -> new RdioScannerConfiguration();
            case OPENMHZ -> new OpenMHzConfiguration();
            default -> throw new IllegalArgumentException("Unsupported broadcast server type: " + type);
        };
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private BroadcastConfigDTO toDTO(BroadcastConfiguration config)
    {
        return new BroadcastConfigDTO(
                config.getUuid(),
                config.getName(),
                config.getBroadcastServerType().name(),
                config.getHost(),
                config.getPort(),
                config.isEnabled()
        );
    }
}
