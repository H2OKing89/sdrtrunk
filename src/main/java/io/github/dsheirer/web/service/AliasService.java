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

import io.github.dsheirer.alias.Alias;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.AliasDTO;
import io.github.dsheirer.web.dto.AliasRequestDTO;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade over {@link io.github.dsheirer.alias.AliasModel}.
 *
 * All access to the JavaFX-thread-affine {@code ObservableList} is done via a snapshot
 * copy so REST-handler threads never touch the live observable collection directly.
 * Mutations are dispatched to the FX thread via {@link FxThreadHelper#runOnFxThread}.
 */
public class AliasService
{
    private static final Logger mLog = LoggerFactory.getLogger(AliasService.class);
    private final PlaylistManager mPlaylistManager;

    public AliasService(PlaylistManager playlistManager)
    {
        mPlaylistManager = playlistManager;
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    /** Returns all aliases across all alias lists. */
    public List<AliasDTO> getAllAliases()
    {
        return List.copyOf(mPlaylistManager.getAliasModel().getAliases())
                .stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /** Returns all distinct alias list names. */
    public List<String> getAliasListNames()
    {
        return List.copyOf(mPlaylistManager.getAliasModel().aliasListNames());
    }

    /** Returns all aliases belonging to the specified alias list. */
    public List<AliasDTO> getAliasesByList(String listName)
    {
        return List.copyOf(mPlaylistManager.getAliasModel().getAliases())
                .stream()
                .filter(a -> Objects.equals(listName, a.getAliasListName()))
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    // ── Writes ────────────────────────────────────────────────────────────────

    /**
     * Creates a new alias and adds it to the alias model.
     *
     * @param req alias properties
     * @return DTO of the newly created alias
     */
    public AliasDTO createAlias(AliasRequestDTO req)
    {
        Alias alias = new Alias(req.getName() != null ? req.getName() : "");
        alias.setUuid(UUID.randomUUID().toString());
        applyRequest(alias, req);
        FxThreadHelper.runOnFxThread(() -> mPlaylistManager.getAliasModel().addAlias(alias));
        return toDTO(alias);
    }

    /**
     * Updates an existing alias identified by UUID.
     *
     * @param uuid UUID of the alias to update
     * @param req  new property values
     * @return updated DTO, or empty if no alias with that UUID exists
     */
    public Optional<AliasDTO> updateAlias(String uuid, AliasRequestDTO req)
    {
        Optional<Alias> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return Optional.empty();
        }
        Alias alias = match.get();
        FxThreadHelper.runOnFxThread(() -> applyRequest(alias, req));
        return Optional.of(toDTO(alias));
    }

    /**
     * Deletes the alias identified by UUID.
     *
     * @param uuid UUID of the alias to delete
     * @return true if found and removed, false if not found
     */
    public boolean deleteAlias(String uuid)
    {
        Optional<Alias> match = findByUuid(uuid);
        if(match.isEmpty())
        {
            return false;
        }
        Alias alias = match.get();
        FxThreadHelper.runOnFxThread(() -> mPlaylistManager.getAliasModel().removeAlias(alias));
        return true;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Optional<Alias> findByUuid(String uuid)
    {
        if(uuid == null)
        {
            return Optional.empty();
        }
        return List.copyOf(mPlaylistManager.getAliasModel().getAliases())
                .stream()
                .filter(a -> uuid.equals(a.getUuid()))
                .findFirst();
    }

    private void applyRequest(Alias alias, AliasRequestDTO req)
    {
        if(req.getName() != null)
        {
            alias.setName(req.getName());
        }
        if(req.getAliasListName() != null)
        {
            alias.setAliasListName(req.getAliasListName());
        }
        if(req.getGroup() != null)
        {
            alias.setGroup(req.getGroup());
        }
        if(req.getColorHex() != null)
        {
            try
            {
                String hex = req.getColorHex().startsWith("#")
                        ? req.getColorHex().substring(1)
                        : req.getColorHex();
                alias.setColor((int) Long.parseLong(hex, 16));
            }
            catch(NumberFormatException e)
            {
                mLog.warn("Invalid colorHex value '{}' for alias '{}' — ignoring colour change",
                        req.getColorHex(), alias.getName(), e);
                throw new IllegalArgumentException("Invalid colorHex: '" + req.getColorHex() +
                        "' — expected 6 or 8 hex digits, optionally prefixed with '#'");
            }
        }
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private AliasDTO toDTO(Alias alias)
    {
        List<String> identifiers = alias.getAliasIdentifiers()
                .stream()
                .map(Object::toString)
                .collect(Collectors.toList());

        return new AliasDTO(
                alias.getUuid(),
                alias.getName(),
                alias.getAliasListName(),
                alias.getGroup(),
                alias.getColorHex(),
                alias.isRecordable(),
                alias.isStreamable(),
                alias.getPlaybackPriority(),
                identifiers
        );
    }
}
