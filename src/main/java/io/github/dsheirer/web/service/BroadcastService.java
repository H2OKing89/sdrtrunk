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
import io.github.dsheirer.audio.broadcast.icecast.IcecastConfiguration;
import io.github.dsheirer.audio.broadcast.icecast.IcecastHTTPConfiguration;
import io.github.dsheirer.audio.broadcast.icecast.IcecastTCPConfiguration;
import io.github.dsheirer.audio.broadcast.openmhz.OpenMHzConfiguration;
import io.github.dsheirer.audio.broadcast.rdioscanner.RdioScannerConfiguration;
import io.github.dsheirer.audio.broadcast.shoutcast.v1.ShoutcastV1Configuration;
import io.github.dsheirer.audio.broadcast.shoutcast.v2.ShoutcastV2Configuration;
import io.github.dsheirer.alias.Alias;
import io.github.dsheirer.alias.id.AliasID;
import io.github.dsheirer.alias.id.broadcast.BroadcastChannel;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.BroadcastConfigDTO;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade over {@link BroadcastModel}.
 */
public class BroadcastService
{
    private static final Logger mLog = LoggerFactory.getLogger(BroadcastService.class);
    private final PlaylistManager mPlaylistManager;

    public BroadcastService(PlaylistManager playlistManager)
    {
        mPlaylistManager = playlistManager;
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    public List<BroadcastConfigDTO> getAllBroadcastConfigs()
    {
        AtomicReference<List<BroadcastConfigDTO>> result = new AtomicReference<>(List.of());
        FxThreadHelper.runAndWait(() ->
            result.set(List.copyOf(mPlaylistManager.getBroadcastModel().getBroadcastConfigurations())
                        .stream()
                        .map(this::toDTO)
                .toList()));
        return result.get();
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
        String requestedName = req.getName() != null ? req.getName().trim() : null;

        if(requestedName != null && !requestedName.isBlank() && broadcastNameExists(requestedName))
        {
            throw new IllegalArgumentException("Broadcast configuration name already exists: " + requestedName);
        }

        AtomicReference<BroadcastConfigDTO> created = new AtomicReference<>();

        FxThreadHelper.runAndWait(() ->
        {
            config.setUuid(UUID.randomUUID().toString());

            if(req.getName() != null && !req.getName().isBlank())
            {
                config.setName(requestedName);
            }
            if(req.getHost() != null && !req.getHost().isBlank())
            {
                config.setHost(req.getHost());
            }
            if(req.getPort() != null && req.getPort() >= 1 && req.getPort() <= 65535)
            {
                config.setPort(req.getPort());
            }

            config.setEnabled(req.isEnabled());
            applyTypeSpecificUpdates(config, req);
            mPlaylistManager.getBroadcastModel().addBroadcastConfiguration(config);
            mPlaylistManager.schedulePlaylistSave();
            created.set(toDTO(config));
        });
        return created.get();
    }

    /**
     * Updates name, host, port, enabled state, and type-specific fields of the broadcast
     * config identified by UUID.
     */
    public Optional<BroadcastConfigDTO> updateBroadcastConfig(String uuid, BroadcastConfigDTO req)
    {
        Optional<BroadcastConfiguration> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }

        BroadcastConfiguration config = match.get();
        String requestedName = req.getName() != null ? req.getName().trim() : null;

        if(requestedName != null && !requestedName.isBlank())
        {
            if(broadcastNameExists(requestedName, uuid))
            {
                throw new IllegalArgumentException("Broadcast configuration name already exists: " + requestedName);
            }
        }

        AtomicReference<BroadcastConfigDTO> updated = new AtomicReference<>();

        FxThreadHelper.runAndWait(() ->
        {
            String previousName = config.getName();

            if(requestedName != null && !requestedName.isBlank())
            {
                config.setName(requestedName);
            }

            if(req.getHost() != null && !req.getHost().isBlank())
            {
                config.setHost(req.getHost());
            }
            if(req.getPort() != null && req.getPort() >= 1 && req.getPort() <= 65535)
            {
                config.setPort(req.getPort());
            }

            config.setEnabled(req.isEnabled());
            applyTypeSpecificUpdates(config, req);

            if(previousName != null && !previousName.equals(config.getName()))
            {
                migrateBroadcastChannelAssignments(previousName, config.getName());
            }

            mPlaylistManager.schedulePlaylistSave();
            updated.set(toDTO(config));
        });

        return Optional.ofNullable(updated.get());
    }

    public boolean deleteBroadcastConfig(String uuid)
    {
        Optional<BroadcastConfiguration> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return false;
        }

        BroadcastConfiguration config = match.get();

        FxThreadHelper.runAndWait(() ->
        {
            String broadcastName = config.getName();
            if(broadcastName == null || broadcastName.isBlank())
            {
                mLog.warn("Deleting broadcast configuration '{}' with null/blank name", config.getUuid());
            }
            else
            {
                removeBroadcastChannelAssignments(broadcastName);
            }

            mPlaylistManager.getBroadcastModel().removeBroadcastConfiguration(config);
            mPlaylistManager.schedulePlaylistSave();
        });
        return true;
    }

    // ── Alias-list assignment ─────────────────────────────────────────────────

    /**
     * Returns the names of alias lists that contain at least one alias whose
     * {@code BROADCAST_CHANNEL} identifier matches the given broadcast config's name.
     */
    public List<String> getAliasListsForBroadcast(String uuid)
    {
        BroadcastConfiguration config = findByUuid(uuid)
                .orElseThrow(() -> new NoSuchElementException("No broadcast config with id: " + uuid));
        return getAliasListsForBroadcastName(config.getName());
    }

    /**
     * Sets the alias-list assignments for a broadcast config.
     *
     * <p>For each alias in a newly-added list, a {@code BROADCAST_CHANNEL} identifier pointing
     * to this broadcast config's name is added.  For each alias in a removed list, any
     * {@code BROADCAST_CHANNEL} identifier pointing to this broadcast config's name is removed.
     *
     * @param uuid          UUID of the broadcast config
     * @param aliasListNames desired set of alias-list names that should route to this broadcast
     * @return the updated list of assigned alias-list names
     */
    public List<String> setAliasListsForBroadcast(String uuid, List<String> aliasListNames)
    {
        BroadcastConfiguration config = findByUuid(uuid)
                .orElseThrow(() -> new NoSuchElementException("No broadcast config with id: " + uuid));
        String broadcastName = config.getName();

        Set<String> desired = aliasListNames == null ? Set.of() : Set.copyOf(aliasListNames);

        FxThreadHelper.runAndWait(() ->
        {
            List<Alias> allAliases = List.copyOf(mPlaylistManager.getAliasModel().getAliases());

            for(Alias alias : allAliases)
            {
                String listName = alias.getAliasListName();
                if(listName == null)
                {
                    continue;
                }

                boolean currently = hasBroadcastChannelId(alias, broadcastName);
                boolean shouldHave = desired.contains(listName);

                if(shouldHave && !currently)
                {
                    BroadcastChannel bc = new BroadcastChannel();
                    bc.setChannelName(broadcastName);
                    alias.addAliasID(bc);
                }
                else if(!shouldHave && currently)
                {
                    List<AliasID> toRemove = new ArrayList<>();
                    for(AliasID id : alias.getAliasIdentifiers())
                    {
                        if(id instanceof BroadcastChannel bc && broadcastName.equals(bc.getChannelName()))
                        {
                            toRemove.add(id);
                        }
                    }
                    toRemove.forEach(alias::removeAliasID);
                }
            }
            mPlaylistManager.schedulePlaylistSave();
        });

        return getAliasListsForBroadcast(uuid);
    }

    private boolean hasBroadcastChannelId(Alias alias, String broadcastName)
    {
        return alias.getAliasIdentifiers().stream()
                .anyMatch(id -> id instanceof BroadcastChannel bc
                        && broadcastName.equals(bc.getChannelName()));
    }

    private List<String> getAliasListsForBroadcastName(String broadcastName)
    {
        if(broadcastName == null)
        {
            return List.of();
        }

        AtomicReference<List<String>> aliasListNames = new AtomicReference<>(List.of());
        FxThreadHelper.runAndWait(() -> aliasListNames.set(List.copyOf(mPlaylistManager.getAliasModel().getAliases())
                .stream()
                .filter(alias -> hasBroadcastChannelId(alias, broadcastName))
                .map(Alias::getAliasListName)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .collect(Collectors.toList())));
        return aliasListNames.get();
    }

    /**
     * Updates alias routing IDs after a broadcast configuration rename.
     * Callers are expected to invoke this method on the JavaFX application thread.
     */
    private void migrateBroadcastChannelAssignments(String previousName, String currentName)
    {
        if(previousName == null || currentName == null || previousName.equals(currentName))
        {
            return;
        }

        for(Alias alias : List.copyOf(mPlaylistManager.getAliasModel().getAliases()))
        {
            for(AliasID id : alias.getAliasIdentifiers())
            {
                if(id instanceof BroadcastChannel broadcastChannel && previousName.equals(broadcastChannel.getChannelName()))
                {
                    broadcastChannel.setChannelName(currentName);
                }
            }
        }
    }

    /**
     * Removes {@link BroadcastChannel} alias identifiers for the given broadcast name.
     * <p>
     * This method mutates {@link Alias} and {@link AliasID} instances and therefore must be
     * invoked on the JavaFX thread (for example via {@link FxThreadHelper#runAndWait(Runnable)}).
     */
    private void removeBroadcastChannelAssignments(String broadcastName)
    {
        if(broadcastName == null)
        {
            return;
        }

        for(Alias alias : List.copyOf(mPlaylistManager.getAliasModel().getAliases()))
        {
            List<AliasID> toRemove = new ArrayList<>();

            for(AliasID id : alias.getAliasIdentifiers())
            {
                if(id instanceof BroadcastChannel broadcastChannel && broadcastName.equals(broadcastChannel.getChannelName()))
                {
                    toRemove.add(id);
                }
            }

            toRemove.forEach(alias::removeAliasID);
        }
    }

    private boolean broadcastNameExists(String requestedName)
    {
        return broadcastNameExists(requestedName, null);
    }

    private boolean broadcastNameExists(String requestedName, String excludedUuid)
    {
        AtomicReference<Boolean> exists = new AtomicReference<>(false);

        FxThreadHelper.runAndWait(() -> exists.set(List.copyOf(mPlaylistManager.getBroadcastModel()
                .getBroadcastConfigurations())
            .stream()
            .filter(config -> excludedUuid == null || !excludedUuid.equals(config.getUuid()))
            .map(BroadcastConfiguration::getName)
            .filter(Objects::nonNull)
            .map(String::trim)
            .anyMatch(existingName -> existingName.equalsIgnoreCase(requestedName))));

        return exists.get();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Optional<BroadcastConfiguration> findByUuid(String uuid)
    {
        if(uuid == null)
        {
            return Optional.empty();
        }

        AtomicReference<Optional<BroadcastConfiguration>> match = new AtomicReference<>(Optional.empty());
        FxThreadHelper.runAndWait(() -> match.set(List.copyOf(mPlaylistManager.getBroadcastModel()
                        .getBroadcastConfigurations())
                .stream()
                .filter(c -> uuid.equals(c.getUuid()))
                .findFirst()));
        return match.get();
    }

    private BroadcastServerType parseBroadcastServerType(String typeName)
    {
        if(typeName == null)
        {
            throw new IllegalArgumentException("type is required");
        }
        BroadcastServerType type;
        try
        {
            type = BroadcastServerType.valueOf(typeName.toUpperCase());
        }
        catch(IllegalArgumentException e)
        {
            throw new IllegalArgumentException("Unknown broadcast server type: " + typeName, e);
        }
        if(type == BroadcastServerType.UNKNOWN)
        {
            throw new IllegalArgumentException("Unknown or unsupported broadcast server type: " + typeName);
        }
        return type;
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

    private void applyTypeSpecificUpdates(BroadcastConfiguration config, BroadcastConfigDTO req)
    {
        switch(config.getBroadcastServerType())
        {
            case BROADCASTIFY_CALL ->
            {
                BroadcastifyCallConfiguration c = (BroadcastifyCallConfiguration) config;
                if(req.getApiKey() != null) c.setApiKey(req.getApiKey());
                if(req.getSystemId() != null) c.setSystemID(req.getSystemId());
            }
            case RDIOSCANNER_CALL ->
            {
                RdioScannerConfiguration c = (RdioScannerConfiguration) config;
                if(req.getApiKey() != null) c.setApiKey(req.getApiKey());
                if(req.getSystemId() != null) c.setSystemID(req.getSystemId());
            }
            case OPENMHZ ->
            {
                OpenMHzConfiguration c = (OpenMHzConfiguration) config;
                if(req.getApiKey() != null) c.setApiKey(req.getApiKey());
                if(req.getSystemName() != null) c.setSystemName(req.getSystemName());
            }
            case BROADCASTIFY, ICECAST_HTTP, ICECAST_TCP ->
            {
                IcecastConfiguration c = (IcecastConfiguration) config;
                if(req.getMountPoint() != null) c.setMountPoint(req.getMountPoint());
                if(req.getPassword() != null) c.setPassword(req.getPassword());
                if(req.getGenre() != null) c.setGenre(req.getGenre());
                if(req.getDescription() != null) c.setDescription(req.getDescription());
                if(req.getBitRate() != null) c.setBitRate(req.getBitRate());
                if(config instanceof BroadcastifyFeedConfiguration feedCfg && req.getFeedId() != null)
                {
                    feedCfg.setFeedID(req.getFeedId());
                }
            }
            case SHOUTCAST_V1 ->
            {
                ShoutcastV1Configuration c = (ShoutcastV1Configuration) config;
                if(req.getPassword() != null) c.setPassword(req.getPassword());
                if(req.getGenre() != null) c.setGenre(req.getGenre());
                if(req.getDescription() != null) c.setDescription(req.getDescription());
                if(req.getBitRate() != null) c.setBitRate(req.getBitRate());
            }
            case SHOUTCAST_V2 ->
            {
                ShoutcastV2Configuration c = (ShoutcastV2Configuration) config;
                if(req.getPassword() != null) c.setPassword(req.getPassword());
                if(req.getStreamId() != null) c.setStreamID(req.getStreamId());
                if(req.getUserId() != null) c.setUserID(req.getUserId());
                if(req.getBitRate() != null) c.setBitRate(req.getBitRate());
                if(req.getGenre() != null) c.setGenre(req.getGenre());
            }
            default -> { /* no type-specific fields */ }
        }
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private BroadcastConfigDTO toDTO(BroadcastConfiguration config)
    {
        BroadcastConfigDTO dto = new BroadcastConfigDTO();
        dto.setId(config.getUuid());
        dto.setName(config.getName());
        dto.setType(config.getBroadcastServerType().name());
        dto.setHost(config.getHost());
        dto.setPort(config.getPort());
        dto.setEnabled(config.isEnabled());

        switch(config.getBroadcastServerType())
        {
            case BROADCASTIFY_CALL ->
            {
                BroadcastifyCallConfiguration c = (BroadcastifyCallConfiguration) config;
                dto.setApiKey(c.getApiKey());
                dto.setSystemId(c.getSystemID());
            }
            case RDIOSCANNER_CALL ->
            {
                RdioScannerConfiguration c = (RdioScannerConfiguration) config;
                dto.setApiKey(c.getApiKey());
                dto.setSystemId(c.getSystemID());
            }
            case OPENMHZ ->
            {
                OpenMHzConfiguration c = (OpenMHzConfiguration) config;
                dto.setApiKey(c.getApiKey());
                dto.setSystemName(c.getSystemName());
            }
            case BROADCASTIFY, ICECAST_HTTP, ICECAST_TCP ->
            {
                IcecastConfiguration c = (IcecastConfiguration) config;
                dto.setMountPoint(c.getMountPoint());
                dto.setGenre(c.getGenre());
                dto.setDescription(c.getDescription());
                dto.setBitRate(c.getBitRate());
                if(config instanceof BroadcastifyFeedConfiguration feedCfg)
                {
                    dto.setFeedId(feedCfg.getFeedID());
                }
            }
            case SHOUTCAST_V1 ->
            {
                ShoutcastV1Configuration c = (ShoutcastV1Configuration) config;
                dto.setGenre(c.getGenre());
                dto.setDescription(c.getDescription());
                dto.setBitRate(c.getBitRate());
            }
            case SHOUTCAST_V2 ->
            {
                ShoutcastV2Configuration c = (ShoutcastV2Configuration) config;
                dto.setStreamId(c.getStreamID());
                dto.setUserId(c.getUserID());
                dto.setGenre(c.getGenre());
                dto.setBitRate(c.getBitRate());
            }
            default -> { /* no type-specific fields */ }
        }

        dto.setAliasListNames(getAliasListsForBroadcastName(config.getName()));

        return dto;
    }
}
