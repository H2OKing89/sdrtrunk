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

import io.github.dsheirer.controller.channel.map.ChannelMap;
import io.github.dsheirer.controller.channel.map.ChannelRange;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.ChannelMapDTO;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service facade over {@link io.github.dsheirer.controller.channel.map.ChannelMapModel}.
 */
public class ChannelMapService
{
    private final PlaylistManager mPlaylistManager;

    public ChannelMapService(PlaylistManager playlistManager)
    {
        mPlaylistManager = playlistManager;
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    public List<ChannelMapDTO> getAllChannelMaps()
    {
        return List.copyOf(mPlaylistManager.getChannelMapModel().getChannelMaps())
                .stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    public Optional<ChannelMapDTO> getChannelMap(String uuid)
    {
        return findByUuid(uuid).map(this::toDTO);
    }

    // ── Writes ────────────────────────────────────────────────────────────────

    public ChannelMapDTO createChannelMap(ChannelMapDTO req)
    {
        String name = req.getName() != null ? req.getName().trim() : "New Channel Map";
        ChannelMap map = new ChannelMap(name);
        map.setUuid(UUID.randomUUID().toString());
        applyRanges(map, req.getRanges());
        FxThreadHelper.runOnFxThread(() ->
        {
            mPlaylistManager.getChannelMapModel().addChannelMap(map);
            mPlaylistManager.schedulePlaylistSave();
        });
        return toDTO(map);
    }

    public Optional<ChannelMapDTO> updateChannelMap(String uuid, ChannelMapDTO req)
    {
        Optional<ChannelMap> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        ChannelMap map = match.get();
        String responseName = req.getName() != null ? req.getName().trim() : map.getName();
        List<ChannelMapDTO.RangeDTO> responseRanges = req.getRanges() != null
                ? req.getRanges()
                : map.getRanges().stream()
                .map(r -> new ChannelMapDTO.RangeDTO(
                        r.getFirstChannelNumber(),
                        r.getLastChannelNumber(),
                        r.getBaseFrequency(),
                        r.getStepSize()))
                .toList();

        FxThreadHelper.runOnFxThread(() -> {
            if(req.getName() != null)
            {
                map.nameProperty().set(req.getName().trim());
            }
            applyRanges(map, req.getRanges());
            mPlaylistManager.schedulePlaylistSave();
        });

        return Optional.of(new ChannelMapDTO(map.getUuid(), responseName, responseRanges));
    }

    public boolean deleteChannelMap(String uuid)
    {
        Optional<ChannelMap> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return false;
        }
        FxThreadHelper.runOnFxThread(() ->
        {
            mPlaylistManager.getChannelMapModel().removeChannelMap(match.get());
            mPlaylistManager.schedulePlaylistSave();
        });
        return true;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Optional<ChannelMap> findByUuid(String uuid)
    {
        if(uuid == null)
        {
            return Optional.empty();
        }

        return List.copyOf(mPlaylistManager.getChannelMapModel().getChannelMaps())
                .stream()
                .filter(m -> uuid.equals(m.getUuid()))
                .findFirst();
    }

    private void applyRanges(ChannelMap map, List<ChannelMapDTO.RangeDTO> rangeDTOs)
    {
        if(rangeDTOs == null)
        {
            return;
        }
        List<ChannelRange> ranges = rangeDTOs.stream()
                .map(r -> new ChannelRange(r.getFirst(), r.getLast(),
                        safeToInt(r.getBaseFrequencyHz(), "baseFrequencyHz"),
                        safeToInt(r.getStepSizeHz(), "stepSizeHz")))
                .collect(Collectors.toList());
        map.setRanges(ranges);
    }

    /**
     * Converts a {@code long} to {@code int}, throwing {@link IllegalArgumentException} with a
     * descriptive message (including {@code fieldName} and {@code value}) if the value is outside
     * {@link Integer#MIN_VALUE}–{@link Integer#MAX_VALUE}.
     */
    private static int safeToInt(long value, String fieldName)
    {
        if(value < Integer.MIN_VALUE || value > Integer.MAX_VALUE)
        {
            throw new IllegalArgumentException(
                    fieldName + " value " + value + " is out of range [" +
                    Integer.MIN_VALUE + ", " + Integer.MAX_VALUE + "]");
        }
        return (int) value;
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private ChannelMapDTO toDTO(ChannelMap map)
    {
        List<ChannelMapDTO.RangeDTO> ranges = map.getRanges().stream()
                .map(r -> new ChannelMapDTO.RangeDTO(
                        r.getFirstChannelNumber(),
                        r.getLastChannelNumber(),
                        r.getBaseFrequency(),
                        r.getStepSize()))
                .collect(Collectors.toList());
        return new ChannelMapDTO(map.getUuid(), map.getName(), ranges);
    }
}
