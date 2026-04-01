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

import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.controller.channel.ChannelEvent;
import io.github.dsheirer.controller.channel.ChannelException;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.source.config.SourceConfigTuner;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.ChannelDTO;
import io.github.dsheirer.web.dto.ChannelRequestDTO;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade over {@link io.github.dsheirer.controller.channel.ChannelModel} and
 * {@link io.github.dsheirer.controller.channel.ChannelProcessingManager}.
 *
 * All access to the JavaFX-thread-affine {@code ObservableList} is done via a snapshot copy
 * ({@code new ArrayList<>(channelList())}) so that REST-handler threads never touch the live
 * observable collection directly.  Mutations are dispatched to the FX thread via
 * {@link FxThreadHelper#runOnFxThread}.
 */
public class ChannelService
{
    private static final Logger mLog = LoggerFactory.getLogger(ChannelService.class);
    private final PlaylistManager mPlaylistManager;
    private final ChannelProcessingManager mChannelProcessingManager;

    public ChannelService(PlaylistManager playlistManager,
                          ChannelProcessingManager channelProcessingManager)
    {
        mPlaylistManager = playlistManager;
        mChannelProcessingManager = channelProcessingManager;
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    /** Returns all standard (non-traffic) channels. */
    public List<ChannelDTO> getAllChannels()
    {
        return List.copyOf(mPlaylistManager.getChannelModel().getChannels())
                .stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /** Returns only channels that are currently processing. */
    public List<ChannelDTO> getActiveChannels()
    {
        return List.copyOf(mPlaylistManager.getChannelModel().getChannels())
                .stream()
                .filter(Channel::isProcessing)
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /** Returns a single channel by its integer channel ID, or empty if not found. */
    public Optional<ChannelDTO> getChannel(int channelId)
    {
        return List.copyOf(mPlaylistManager.getChannelModel().getChannels())
                .stream()
                .filter(c -> c.getChannelID() == channelId)
                .findFirst()
                .map(this::toDTO);
    }

    /** Returns a single channel by its UUID, or empty if not found. */
    public Optional<ChannelDTO> getChannelByUuid(String uuid)
    {
        return findByUuid(uuid).map(this::toDTO);
    }

    // ── Writes ────────────────────────────────────────────────────────────────

    /**
     * Creates a new channel from the given request and adds it to the channel model.
     *
     * @param req channel properties
     * @return DTO of the newly created channel
     */
    public ChannelDTO createChannel(ChannelRequestDTO req)
    {
        String name = req.getName() != null ? req.getName() : "";
        Channel channel = new Channel(name);
        channel.setUuid(UUID.randomUUID().toString());
        applyRequest(channel, req);

        FxThreadHelper.runOnFxThread(() -> mPlaylistManager.getChannelModel().addChannel(channel));
        return toDTO(channel);
    }

    /**
     * Updates an existing channel identified by UUID.
     *
     * @param uuid UUID of the channel to update
     * @param req  new property values
     * @return updated DTO, or empty if no channel with that UUID exists
     */
    public Optional<ChannelDTO> updateChannel(String uuid, ChannelRequestDTO req)
    {
        Optional<Channel> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        Channel channel = match.get();
        FxThreadHelper.runOnFxThread(() -> {
            applyRequest(channel, req);
            // Notify listeners (including PlaylistManager) that the config changed so the playlist is saved.
            mPlaylistManager.getChannelModel().receive(
                    new ChannelEvent(channel, ChannelEvent.Event.NOTIFICATION_CONFIGURATION_CHANGE));
        });
        return Optional.of(toDTO(channel));
    }

    /**
     * Deletes the channel identified by UUID, stopping it first if it is processing.
     *
     * @param uuid UUID of the channel to delete
     * @return true if the channel was found and removed, false if not found
     */
    public boolean deleteChannel(String uuid)
    {
        Optional<Channel> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return false;
        }
        Channel channel = match.get();

        if(channel.isProcessing())
        {
            try
            {
                mChannelProcessingManager.stop(channel);
            }
            catch(ChannelException e)
            {
                mLog.debug("Failed to stop channel '{}' before deletion; proceeding anyway",
                        channel.getName(), e);
            }
        }

        FxThreadHelper.runOnFxThread(() -> mPlaylistManager.getChannelModel().removeChannel(channel));
        return true;
    }

    /**
     * Starts the channel identified by UUID.
     *
     * @param uuid UUID of the channel to start
     * @return updated DTO, or empty if not found
     * @throws ChannelException if the channel cannot be started
     */
    public Optional<ChannelDTO> startChannel(String uuid) throws ChannelException
    {
        Optional<Channel> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        Channel channel = match.get();
        mChannelProcessingManager.start(channel);
        return Optional.of(toDTO(channel));
    }

    /**
     * Stops the channel identified by UUID.
     *
     * @param uuid UUID of the channel to stop
     * @return updated DTO, or empty if not found
     * @throws ChannelException if the channel cannot be stopped
     */
    public Optional<ChannelDTO> stopChannel(String uuid) throws ChannelException
    {
        Optional<Channel> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        Channel channel = match.get();
        mChannelProcessingManager.stop(channel);
        return Optional.of(toDTO(channel));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Optional<Channel> findByUuid(String uuid)
    {
        if(uuid == null)
        {
            return Optional.empty();
        }
        return List.copyOf(mPlaylistManager.getChannelModel().getChannels())
                .stream()
                .filter(c -> uuid.equals(c.getUuid()))
                .findFirst();
    }

    /**
     * Applies mutable properties from the request DTO onto the channel.
     * Must be called on the FX thread when modifying a channel that is already in the model.
     */
    private void applyRequest(Channel channel, ChannelRequestDTO req)
    {
        if(req.getName() != null)
        {
            channel.setName(req.getName());
        }
        if(req.getSystem() != null)
        {
            channel.setSystem(req.getSystem());
        }
        if(req.getSite() != null)
        {
            channel.setSite(req.getSite());
        }
        if(req.getAliasListName() != null)
        {
            channel.setAliasListName(req.getAliasListName());
        }
        if(req.getFrequencyHz() != null)
        {
            if(channel.getSourceConfiguration() instanceof SourceConfigTuner existing)
            {
                existing.setFrequency(req.getFrequencyHz());
            }
            else
            {
                SourceConfigTuner src = new SourceConfigTuner();
                src.setFrequency(req.getFrequencyHz());
                channel.setSourceConfiguration(src);
            }
        }
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private ChannelDTO toDTO(Channel channel)
    {
        String decoderType = channel.getDecodeConfiguration() != null
                ? channel.getDecodeConfiguration().getDecoderType().name()
                : null;

        return new ChannelDTO(
                channel.getChannelID(),
                channel.getUuid(),
                channel.getName(),
                channel.getSystem(),
                channel.getSite(),
                channel.getAliasListName(),
                decoderType,
                List.copyOf(channel.getFrequencyList()),
                // enabled = true means this is a user-managed channel (not an auto-created traffic channel)
                !channel.isTrafficChannel(),
                channel.isProcessing()
        );
    }
}
