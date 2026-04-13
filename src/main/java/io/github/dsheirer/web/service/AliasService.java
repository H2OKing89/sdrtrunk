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
import io.github.dsheirer.alias.action.AliasAction;
import io.github.dsheirer.alias.action.AliasActionType;
import io.github.dsheirer.alias.action.beep.BeepAction;
import io.github.dsheirer.alias.action.clip.ClipAction;
import io.github.dsheirer.alias.action.script.ScriptAction;
import io.github.dsheirer.alias.id.AliasID;
import io.github.dsheirer.alias.id.AliasIDType;
import io.github.dsheirer.alias.id.broadcast.BroadcastChannel;
import io.github.dsheirer.alias.id.dcs.Dcs;
import io.github.dsheirer.alias.id.esn.Esn;
import io.github.dsheirer.alias.id.lojack.LoJackFunctionAndID;
import io.github.dsheirer.alias.id.priority.Priority;
import io.github.dsheirer.alias.id.radio.P25FullyQualifiedRadio;
import io.github.dsheirer.alias.id.radio.Radio;
import io.github.dsheirer.alias.id.radio.RadioRange;
import io.github.dsheirer.alias.id.status.UnitStatusID;
import io.github.dsheirer.alias.id.status.UserStatusID;
import io.github.dsheirer.alias.id.talkgroup.P25FullyQualifiedTalkgroup;
import io.github.dsheirer.alias.id.talkgroup.Talkgroup;
import io.github.dsheirer.alias.id.talkgroup.TalkgroupRange;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.protocol.Protocol;
import io.github.dsheirer.web.FxThreadHelper;
import io.github.dsheirer.web.dto.AliasActionDTO;
import io.github.dsheirer.web.dto.AliasDTO;
import io.github.dsheirer.web.dto.AliasIdentifierDTO;
import io.github.dsheirer.web.dto.AliasRequestDTO;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade over {@link io.github.dsheirer.alias.AliasModel}.
 *
 * All access to the JavaFX-thread-affine {@code ObservableList} is done via a snapshot
 * copy so REST-handler threads never touch the live observable collection directly.
 * Mutations are dispatched synchronously on the FX thread via {@link FxThreadHelper#runAndWait(Runnable)}.
 */
public class AliasService
{
    private static final Logger mLog = LoggerFactory.getLogger(AliasService.class);

    /**
     * Identifier types that the write API can fully reconstruct from a DTO.
     * When applying an identifier update only these types are removed and
     * replaced; all other types (DCS, LOJACK, UNIT_STATUS, STATUS, etc.) are
     * left untouched so they are not silently lost.
     */
    private static final Set<AliasIDType> WRITABLE_ID_TYPES = EnumSet.of(
            AliasIDType.TALKGROUP,
            AliasIDType.TALKGROUP_RANGE,
            AliasIDType.RADIO_ID,
            AliasIDType.RADIO_ID_RANGE,
            AliasIDType.P25_FULLY_QUALIFIED_TALKGROUP,
            AliasIDType.P25_FULLY_QUALIFIED_RADIO_ID,
            AliasIDType.ESN,
            AliasIDType.BROADCAST_CHANNEL
    );

    private final PlaylistManager mPlaylistManager;

    public AliasService(PlaylistManager playlistManager)
    {
        mPlaylistManager = playlistManager;
    }

    // ── Reads ─────────────────────────────────────────────────────────────────

    /** Returns all aliases across all alias lists. */
    public List<AliasDTO> getAllAliases()
    {
        return snapshotAliases()
                .stream()
                .map(this::toDTO)
                .collect(Collectors.toUnmodifiableList());
    }

    /** Returns all distinct alias list names. */
    public List<String> getAliasListNames()
    {
        AtomicReference<List<String>> snapshot = new AtomicReference<>(List.of());
        FxThreadHelper.runAndWait(() ->
                snapshot.set(new ArrayList<>(mPlaylistManager.getAliasModel().aliasListNames())));
        return List.copyOf(snapshot.get());
    }

    /** Returns all aliases belonging to the specified alias list, if the list exists. */
    public Optional<List<AliasDTO>> getAliasesByList(String listName)
    {
        if(listName == null)
        {
            return Optional.empty();
        }

        AtomicReference<List<String>> aliasListNames = new AtomicReference<>(List.of());
        AtomicReference<List<Alias>> aliasesSnapshot = new AtomicReference<>(List.of());

        FxThreadHelper.runAndWait(() ->
        {
            aliasListNames.set(new ArrayList<>(mPlaylistManager.getAliasModel().aliasListNames()));
            aliasesSnapshot.set(new ArrayList<>(mPlaylistManager.getAliasModel().getAliases()));
        });

        if(!aliasListNames.get().contains(listName))
        {
            return Optional.empty();
        }

        return Optional.of(aliasesSnapshot.get()
                .stream()
                .filter(a -> Objects.equals(listName, a.getAliasListName()))
                .map(this::toDTO)
                .collect(Collectors.toList()));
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
        AtomicReference<AliasDTO> created = new AtomicReference<>();

        FxThreadHelper.runAndWait(() ->
        {
            alias.setUuid(UUID.randomUUID().toString());
            applyRequest(alias, req);
            mPlaylistManager.getAliasModel().addAlias(alias);
            mPlaylistManager.schedulePlaylistSave();
            created.set(toDTO(alias));
        });
        return created.get();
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
        if(uuid == null)
        {
            return Optional.empty();
        }

        AtomicReference<Alias> updatedAlias = new AtomicReference<>();

        FxThreadHelper.runAndWait(() ->
        {
            for(Alias alias : mPlaylistManager.getAliasModel().getAliases())
            {
                if(uuid.equals(alias.getUuid()))
                {
                    applyRequest(alias, req);
                    mPlaylistManager.schedulePlaylistSave();
                    updatedAlias.set(alias);
                    break;
                }
            }
        });

        return Optional.ofNullable(updatedAlias.get()).map(this::toDTO);
    }

    /**
     * Creates an empty alias list with the given name.
     *
     * @param name list name; must not be null or blank
     * @return true if created, false if a list with that name already exists
     */
    public boolean createAliasList(String name)
    {
        if(name == null || name.isBlank())
        {
            return false;
        }
        AtomicBoolean created = new AtomicBoolean(false);
        FxThreadHelper.runAndWait(() ->
        {
            List<String> existing = new ArrayList<>(mPlaylistManager.getAliasModel().aliasListNames());
            if(!existing.contains(name))
            {
                mPlaylistManager.getAliasModel().addAliasList(name);
                mPlaylistManager.schedulePlaylistSave();
                created.set(true);
            }
        });
        return created.get();
    }

    /**
     * Deletes an alias list and all aliases it contains.
     *
     * @param name list name
     * @return true if found and removed, false if the list did not exist
     */
    public boolean deleteAliasList(String name)
    {
        if(name == null || name.isBlank())
        {
            return false;
        }
        AtomicBoolean removed = new AtomicBoolean(false);
        FxThreadHelper.runAndWait(() ->
        {
            List<String> existing = new ArrayList<>(mPlaylistManager.getAliasModel().aliasListNames());
            if(existing.contains(name))
            {
                mPlaylistManager.getAliasModel().deleteAliasList(name);
                // AliasModel.deleteAliasList() removes aliases and cached map entries, but not the
                // tracked alias-list name collection used by the playlist editor.
                mPlaylistManager.getAliasModel().aliasListNames().remove(name);
                mPlaylistManager.schedulePlaylistSave();
                removed.set(true);
            }
        });
        return removed.get();
    }

    /**
     * Outcome of a {@link #renameAliasList(String, String)} call.
     */
    public enum RenameResult
    {
        /** List was successfully renamed. */
        RENAMED,
        /** Source list name was not found. */
        NOT_FOUND,
        /** Target name already exists. */
        CONFLICT
    }

    /**
     * Renames an alias list and re-assigns all aliases in it to the new name.
     *
     * @param oldName current list name
     * @param newName desired new name; must not be null, blank, or identical to oldName
     * @return {@link RenameResult#RENAMED} on success, {@link RenameResult#NOT_FOUND} if the
     *         source list does not exist, or {@link RenameResult#CONFLICT} if the target name
     *         is already taken
     */
    public RenameResult renameAliasList(String oldName, String newName)
    {
        if(oldName == null || newName == null || oldName.isBlank() || newName.isBlank()
                || oldName.equals(newName))
        {
            return RenameResult.NOT_FOUND;
        }
        AtomicReference<RenameResult> result = new AtomicReference<>(RenameResult.NOT_FOUND);
        FxThreadHelper.runAndWait(() ->
        {
            List<String> existing = new ArrayList<>(mPlaylistManager.getAliasModel().aliasListNames());
            if(!existing.contains(oldName))
            {
                result.set(RenameResult.NOT_FOUND);
                return;
            }
            if(existing.contains(newName))
            {
                result.set(RenameResult.CONFLICT);
                return;
            }
            // Re-assign all aliases in the old list to the new name
            for(Alias alias : mPlaylistManager.getAliasModel().getAliases())
            {
                if(oldName.equals(alias.getAliasListName()))
                {
                    alias.setAliasListName(newName);
                }
            }
            // Add new list name, then remove old one (deleteAliasList clears the map entry
            // and removes any remaining aliases, but does not remove from mAliasListNames,
            // so we remove it explicitly here.
            mPlaylistManager.getAliasModel().addAliasList(newName);
            mPlaylistManager.getAliasModel().aliasListNames().remove(oldName);
            mPlaylistManager.schedulePlaylistSave();
            result.set(RenameResult.RENAMED);
        });
        return result.get();
    }

    /**
     * Deletes the alias identified by UUID.
     *
     * @param uuid UUID of the alias to delete
     * @return true if found and removed, false if not found
     */
    public boolean deleteAlias(String uuid)
    {
        if(uuid == null)
        {
            return false;
        }
        AtomicBoolean removed = new AtomicBoolean(false);
        FxThreadHelper.runAndWait(() ->
        {
            mPlaylistManager.getAliasModel().getAliases().stream()
                    .filter(a -> uuid.equals(a.getUuid()))
                    .findFirst()
                    .ifPresent(alias ->
                    {
                        mPlaylistManager.getAliasModel().removeAlias(alias);
                        mPlaylistManager.schedulePlaylistSave();
                        removed.set(true);
                    });
        });
        return removed.get();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private List<Alias> snapshotAliases()
    {
        AtomicReference<List<Alias>> snapshot = new AtomicReference<>(List.of());
        FxThreadHelper.runAndWait(() ->
                snapshot.set(new ArrayList<>(mPlaylistManager.getAliasModel().getAliases())));
        return snapshot.get();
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
            alias.setGroup(req.getGroup().isBlank() ? null : req.getGroup());
        }
        if(req.getColorHex() != null)
        {
            try
            {
                String hex = req.getColorHex().startsWith("#")
                        ? req.getColorHex().substring(1)
                        : req.getColorHex();
                alias.setColor((int)Integer.parseUnsignedInt(hex, 16));
            }
            catch(NumberFormatException e)
            {
                throw new IllegalArgumentException("Invalid colorHex: '" + req.getColorHex() +
                        "' — expected 6 or 8 hex digits, optionally prefixed with '#'");
            }
        }
        if(req.getIconName() != null)
        {
            String iconName = req.getIconName().trim();
            alias.setIconName(iconName.isEmpty() ? null : iconName);
        }
        if(req.getPriority() != null)
        {
            int priority = req.getPriority();
            alias.setCallPriority(priority == Priority.SELECTED_PRIORITY ? Priority.DEFAULT_PRIORITY : priority);
        }
        if(req.getRecordable() != null)
        {
            alias.setRecordable(req.getRecordable());
        }
        if(req.getIdentifiers() != null)
        {
            // Only remove identifier types that the API can fully reconstruct.
            // Types outside WRITABLE_ID_TYPES (DCS, LOJACK, UNIT_STATUS, STATUS, etc.)
            // are preserved in place so they are never silently dropped.
            List<AliasID> toRemove = new ArrayList<>();
            for(AliasID id : alias.getAliasIdentifiers())
            {
                if(WRITABLE_ID_TYPES.contains(id.getType()))
                {
                    toRemove.add(id);
                }
            }
            toRemove.forEach(alias::removeAliasID);
            for(AliasIdentifierDTO idDTO : req.getIdentifiers())
            {
                AliasID newId = fromIdentifierDTO(idDTO);
                if(newId != null)
                {
                    alias.addAliasID(newId);
                }
            }
        }
        if(req.getActions() != null)
        {
            List<AliasAction> actions = req.getActions().stream()
                    .map(this::fromActionDTO)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
            alias.setAliasActions(actions);
        }
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private AliasDTO toDTO(Alias alias)
    {
        List<AliasIdentifierDTO> identifiers = alias.getAliasIdentifiers()
                .stream()
                .map(this::toIdentifierDTO)
                .collect(Collectors.toList());

        List<AliasActionDTO> actions = alias.getAliasActions()
                .stream()
                .map(this::toActionDTO)
                .collect(Collectors.toList());

        return new AliasDTO(
                alias.getUuid(),
                alias.getName(),
                alias.getAliasListName(),
                alias.getGroup(),
                alias.getColorHex(),
                alias.getIconName(),
                alias.isRecordable(),
                alias.isStreamable(),
                alias.getPlaybackPriority(),
                identifiers,
                actions
        );
    }

    private AliasAction fromActionDTO(AliasActionDTO dto)
    {
        if(dto == null || dto.getType() == null)
        {
            return null;
        }

        AliasActionType type;
        try
        {
            type = AliasActionType.valueOf(dto.getType().trim().toUpperCase());
        }
        catch(IllegalArgumentException e)
        {
            mLog.warn("Unknown AliasActionType '{}' — skipping action", dto.getType());
            return null;
        }

        return switch(type)
        {
            case BEEP -> new BeepAction();
            case CLIP ->
            {
                if(dto.getPath() == null || dto.getPath().isBlank())
                {
                    mLog.warn("CLIP action missing path — skipping action");
                    yield null;
                }

                ClipAction clipAction = new ClipAction();
                clipAction.setPath(dto.getPath().trim());
                yield clipAction;
            }
            case SCRIPT ->
            {
                if(dto.getScript() == null || dto.getScript().isBlank())
                {
                    mLog.warn("SCRIPT action missing script — skipping action");
                    yield null;
                }

                ScriptAction scriptAction = new ScriptAction();
                scriptAction.setScript(dto.getScript().trim());
                yield scriptAction;
            }
        };
    }

    private AliasID fromIdentifierDTO(AliasIdentifierDTO dto)
    {
        if(dto == null || dto.getType() == null)
        {
            return null;
        }
        AliasIDType type;
        try
        {
            type = AliasIDType.valueOf(dto.getType());
        }
        catch(IllegalArgumentException e)
        {
            mLog.warn("Unknown AliasIDType '{}' — skipping identifier", dto.getType());
            return null;
        }

        Protocol protocol = null;
        if(dto.getProtocol() != null)
        {
            try
            {
                protocol = Protocol.valueOf(dto.getProtocol());
            }
            catch(IllegalArgumentException e)
            {
                mLog.warn("Unknown Protocol '{}' — skipping identifier", dto.getProtocol());
                return null;
            }
        }

        return switch(type)
        {
            case TALKGROUP ->
            {
                if(protocol == null || dto.getValue() == null) yield null;
                yield new Talkgroup(protocol, dto.getValue());
            }
            case TALKGROUP_RANGE ->
            {
                if(protocol == null || dto.getMinValue() == null || dto.getMaxValue() == null) yield null;
                if(dto.getMinValue() > dto.getMaxValue())
                {
                    mLog.warn("TALKGROUP_RANGE has invalid bounds — min {} > max {} — skipping identifier",
                            dto.getMinValue(), dto.getMaxValue());
                    yield null;
                }
                yield new TalkgroupRange(protocol, dto.getMinValue(), dto.getMaxValue());
            }
            case RADIO_ID ->
            {
                if(protocol == null || dto.getValue() == null) yield null;
                yield new Radio(protocol, dto.getValue());
            }
            case RADIO_ID_RANGE ->
            {
                if(protocol == null || dto.getMinValue() == null || dto.getMaxValue() == null) yield null;
                if(dto.getMinValue() > dto.getMaxValue())
                {
                    mLog.warn("RADIO_ID_RANGE has invalid bounds — min {} > max {} — skipping identifier",
                            dto.getMinValue(), dto.getMaxValue());
                    yield null;
                }
                yield new RadioRange(protocol, dto.getMinValue(), dto.getMaxValue());
            }
            case P25_FULLY_QUALIFIED_TALKGROUP ->
            {
                if(dto.getWacn() == null || dto.getSystem() == null || dto.getValue() == null) yield null;
                yield new P25FullyQualifiedTalkgroup(dto.getWacn(), dto.getSystem(), dto.getValue());
            }
            case P25_FULLY_QUALIFIED_RADIO_ID ->
            {
                if(dto.getWacn() == null || dto.getSystem() == null || dto.getValue() == null) yield null;
                yield new P25FullyQualifiedRadio(dto.getWacn(), dto.getSystem(), dto.getValue());
            }
            case ESN ->
            {
                if(dto.getEsn() == null) yield null;
                Esn esn = new Esn();
                esn.setEsn(dto.getEsn().trim());
                yield esn;
            }
            case BROADCAST_CHANNEL ->
            {
                if(dto.getChannelName() == null) yield null;
                yield new BroadcastChannel(dto.getChannelName().trim());
            }
            default ->
            {
                mLog.warn("Unsupported AliasIDType for write: '{}' — skipping", type);
                yield null;
            }
        };
    }

    private AliasIdentifierDTO toIdentifierDTO(AliasID id)
    {
        AliasIdentifierDTO dto = new AliasIdentifierDTO();
        dto.setType(id.getType().name());

        switch(id.getType())
        {
            case TALKGROUP ->
            {
                Talkgroup tg = (Talkgroup) id;
                dto.setProtocol(tg.getProtocol().name());
                dto.setValue(tg.getValue());
            }
            case TALKGROUP_RANGE ->
            {
                TalkgroupRange tgr = (TalkgroupRange) id;
                dto.setProtocol(tgr.getProtocol().name());
                dto.setMinValue(tgr.getMinTalkgroup());
                dto.setMaxValue(tgr.getMaxTalkgroup());
            }
            case RADIO_ID ->
            {
                Radio radio = (Radio) id;
                dto.setProtocol(radio.getProtocol().name());
                dto.setValue(radio.getValue());
            }
            case RADIO_ID_RANGE ->
            {
                RadioRange rr = (RadioRange) id;
                dto.setProtocol(rr.getProtocol().name());
                dto.setMinValue(rr.getMinRadio());
                dto.setMaxValue(rr.getMaxRadio());
            }
            case P25_FULLY_QUALIFIED_TALKGROUP ->
            {
                P25FullyQualifiedTalkgroup fqt = (P25FullyQualifiedTalkgroup) id;
                dto.setProtocol(fqt.getProtocol().name());
                dto.setWacn(fqt.getWacn());
                dto.setSystem(fqt.getSystem());
                dto.setValue(fqt.getValue());
            }
            case P25_FULLY_QUALIFIED_RADIO_ID ->
            {
                P25FullyQualifiedRadio fqr = (P25FullyQualifiedRadio) id;
                dto.setProtocol(fqr.getProtocol().name());
                dto.setWacn(fqr.getWacn());
                dto.setSystem(fqr.getSystem());
                dto.setValue(fqr.getValue());
            }
            case UNIT_STATUS ->
            {
                dto.setStatus(((UnitStatusID) id).getStatus());
            }
            case STATUS ->
            {
                dto.setStatus(((UserStatusID) id).getStatus());
            }
            case BROADCAST_CHANNEL ->
            {
                dto.setChannelName(((BroadcastChannel) id).getChannelName());
            }
            case PRIORITY ->
            {
                dto.setPriority(((Priority) id).getPriority());
            }
            case ESN ->
            {
                dto.setEsn(((Esn) id).getEsn());
            }
            case DCS ->
            {
                Dcs dcs = (Dcs) id;
                dto.setDcsCode(dcs.getDCSCode() != null ? dcs.getDCSCode().toString() : null);
            }
            case LOJACK ->
            {
                LoJackFunctionAndID lj = (LoJackFunctionAndID) id;
                dto.setLoJackId(lj.getID());
                dto.setLoJackFunction(lj.getFunction() != null ? lj.getFunction().toString() : null);
            }
            default ->
            {
                dto.setDisplayValue(id.toString());
            }
        }

        return dto;
    }

    private AliasActionDTO toActionDTO(AliasAction action)
    {
        AliasActionDTO dto = new AliasActionDTO();
        dto.setType(action.getType().name());

        if(action.getType() == AliasActionType.CLIP)
        {
            dto.setPath(((ClipAction) action).getPath());
        }
        else if(action.getType() == AliasActionType.SCRIPT)
        {
            dto.setScript(((ScriptAction) action).getScript());
        }
        else
        {
            mLog.warn("toActionDTO: unhandled AliasActionType '{}' — returning type-only DTO", action.getType());
        }

        return dto;
    }
}
