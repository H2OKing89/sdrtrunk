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
import io.github.dsheirer.alias.AliasList;
import io.github.dsheirer.icon.IconModel;
import io.github.dsheirer.identifier.Identifier;
import io.github.dsheirer.identifier.IdentifierCollection;
import io.github.dsheirer.identifier.configuration.AliasListConfigurationIdentifier;
import io.github.dsheirer.map.MapService;
import io.github.dsheirer.map.PlottableEntityHistory;
import io.github.dsheirer.map.TimestampedGeoPosition;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.settings.MapViewSetting;
import io.github.dsheirer.settings.SettingsManager;
import io.github.dsheirer.web.dto.MapEntityDTO;
import io.github.dsheirer.web.dto.MapTrackPointDTO;
import io.github.dsheirer.web.dto.MapViewSettingsDTO;
import java.awt.EventQueue;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import org.jdesktop.swingx.mapviewer.GeoPosition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service facade for the shared desktop/web map entity model and persisted map view state.
 */
public class MapEntityService
{
    private static final Logger mLog = LoggerFactory.getLogger(MapEntityService.class);
    private static final String DEFAULT_VIEW_NAME = "Default";
    private static final GeoPosition DEFAULT_CENTER = new GeoPosition(43.048, -76.147);
    private static final int MIN_ZOOM = 1;
    private static final int MAX_ZOOM = 16;
    private static final int DEFAULT_ZOOM = 7;
    private static final String NO_ALIAS_LIST = "(no alias list)";
    private static final String MODEL_ENTITY_KEY_SEPARATOR = "\u001F";
    private static final Base64.Encoder ENTITY_ID_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder ENTITY_ID_DECODER = Base64.getUrlDecoder();
    private static final String ENTITY_ID_SEPARATOR = ".";

    private final MapService mMapService;
    private final PlaylistManager mPlaylistManager;
    private final IconModel mIconModel;
    private final SettingsManager mSettingsManager;

    public MapEntityService(MapService mapService,
                            PlaylistManager playlistManager,
                            IconModel iconModel,
                            SettingsManager settingsManager)
    {
        mMapService = Objects.requireNonNull(mapService, "mapService must not be null");
        mPlaylistManager = Objects.requireNonNull(playlistManager, "playlistManager must not be null");
        mIconModel = Objects.requireNonNull(iconModel, "iconModel must not be null");
        mSettingsManager = Objects.requireNonNull(settingsManager, "settingsManager must not be null");
    }

    public List<MapEntityDTO> getEntities()
    {
        return runOnEdt(() -> mMapService.getPlottableEntityModel().getAll()
                .stream()
                .map(this::toDTO)
                .filter(Objects::nonNull)
                .toList());
    }

    public MapViewSettingsDTO getMapView()
    {
        return runOnEdt(() -> toViewDTO(mSettingsManager.getMapViewSetting(DEFAULT_VIEW_NAME,
                DEFAULT_CENTER, DEFAULT_ZOOM)));
    }

    public MapViewSettingsDTO updateMapView(MapViewSettingsDTO request)
    {
        double latitude = requireLatitude(request);
        double longitude = requireLongitude(request);
        int zoom = requireZoom(request);

        return runOnEdt(() -> {
            mSettingsManager.setMapViewSetting(DEFAULT_VIEW_NAME, new GeoPosition(latitude, longitude), zoom);
            return toViewDTO(mSettingsManager.getMapViewSetting(DEFAULT_VIEW_NAME, DEFAULT_CENTER, DEFAULT_ZOOM));
        });
    }

    public boolean deleteEntity(String entityId)
    {
        if(entityId == null || entityId.isBlank())
        {
            throw new IllegalArgumentException("entityId must not be blank");
        }

        EntityIdComponents components;
        try
        {
            components = parseEntityId(entityId);
        }
        catch(IllegalArgumentException e)
        {
            mLog.warn("Failed to parse map entity id '{}': {}", entityId, e.getMessage());
            return false;
        }

        String entityKey = components.aliasListName() + MODEL_ENTITY_KEY_SEPARATOR + components.identifier();

        return runOnEdt(() -> {
            PlottableEntityHistory match = mMapService.getPlottableEntityModel().getByEntityKey(entityKey);

            if(match == null)
            {
                mLog.debug("Map entity delete miss for id='{}' (aliasList='{}', identifier='{}')",
                        entityId, components.aliasListName(), components.identifier());
                return false;
            }

            mMapService.getPlottableEntityModel().delete(List.of(match));
            return true;
        });
    }

    public void deleteAllEntities()
    {
        runOnEdt(() -> {
            mMapService.getPlottableEntityModel().deleteAllTracks();
            return null;
        });
    }

    private MapEntityDTO toDTO(PlottableEntityHistory entityHistory)
    {
        TimestampedGeoPosition latest = entityHistory.getLatestPosition();
        if(latest == null)
        {
            return null;
        }

        Alias alias = resolvePrimaryAlias(entityHistory);

        MapEntityDTO dto = new MapEntityDTO();
        dto.setId(createEntityId(entityHistory));
        dto.setLabel(alias != null && alias.getName() != null && !alias.getName().isBlank()
                ? alias.getName() : String.valueOf(entityHistory.getIdentifier()));
        dto.setLatitude(latest.getLatitude());
        dto.setLongitude(latest.getLongitude());
        dto.setLastSeen(latest.getTimestamp());
        dto.setProtocol(entityHistory.getCurrentEvent().getProtocol() != null
                ? entityHistory.getCurrentEvent().getProtocol().name() : null);
        dto.setAliasColor(alias != null ? alias.getColorHex() : null);
        dto.setAliasIcon(alias != null ? normalizeIconName(alias.getIconName()) : null);
        dto.setTrackHistory(entityHistory.getTrackHistoryModel().getTrackHistory().stream()
                .map(this::toTrackPointDTO)
                .toList());
        return dto;
    }

    private MapTrackPointDTO toTrackPointDTO(TimestampedGeoPosition position)
    {
        return new MapTrackPointDTO(position.getLatitude(), position.getLongitude(), position.getTimestamp());
    }

    private Alias resolvePrimaryAlias(PlottableEntityHistory entityHistory)
    {
        AliasList aliasList = mPlaylistManager.getAliasModel().getAliasList(entityHistory.getIdentifierCollection());
        if(aliasList == null)
        {
            return null;
        }

        List<Alias> aliases = aliasList.getAliases(entityHistory.getIdentifier());
        return aliases.isEmpty() ? null : aliases.getFirst();
    }

    private String normalizeIconName(String iconName)
    {
        if(iconName == null || iconName.isBlank())
        {
            return mIconModel.getDefaultIcon() != null ? mIconModel.getDefaultIcon().getName() : null;
        }
        return iconName;
    }

    /**
     * Creates the opaque web/API entity identifier consumed by {@link #parseEntityId(String)} and
     * validated by {@link #isValidEntityId(String)}.
     */
    public static String createEntityId(PlottableEntityHistory entityHistory)
    {
        IdentifierCollection identifierCollection = entityHistory.getIdentifierCollection();
        AliasListConfigurationIdentifier aliasList = identifierCollection != null
                ? identifierCollection.getAliasListConfiguration() : null;
        Identifier<?> identifier = entityHistory.getIdentifier();
        String aliasListName = aliasList != null && aliasList.isValid() ? aliasList.toString() : NO_ALIAS_LIST;
        return encodeEntityIdComponent(aliasListName) + ENTITY_ID_SEPARATOR
                + encodeEntityIdComponent(String.valueOf(identifier));
    }

    public static boolean isValidEntityId(String entityId)
    {
        try
        {
            EntityIdComponents components = parseEntityId(entityId);
            boolean validAliasList = NO_ALIAS_LIST.equals(components.aliasListName())
                    || !components.aliasListName().isBlank();
            return validAliasList && !components.identifier().isBlank();
        }
        catch(IllegalArgumentException e)
        {
            return false;
        }
    }

    private static String encodeEntityIdComponent(String value)
    {
        return ENTITY_ID_ENCODER.encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String decodeEntityIdComponent(String encodedValue)
    {
        try
        {
            return new String(ENTITY_ID_DECODER.decode(encodedValue), StandardCharsets.UTF_8);
        }
        catch(IllegalArgumentException e)
        {
            throw new IllegalArgumentException("entityId contains invalid Base64 URL component", e);
        }
    }

    private static EntityIdComponents parseEntityId(String entityId)
    {
        int separatorIndex = entityId.indexOf(ENTITY_ID_SEPARATOR);

        if(separatorIndex <= 0 || separatorIndex >= entityId.length() - 1
                || entityId.indexOf(ENTITY_ID_SEPARATOR, separatorIndex + 1) != -1)
        {
            throw new IllegalArgumentException("entityId must contain exactly two encoded components");
        }

        String aliasListName = decodeEntityIdComponent(entityId.substring(0, separatorIndex));
        String identifier = decodeEntityIdComponent(entityId.substring(separatorIndex + ENTITY_ID_SEPARATOR.length()));
        return new EntityIdComponents(aliasListName, identifier);
    }

    private MapViewSettingsDTO toViewDTO(MapViewSetting setting)
    {
        MapViewSettingsDTO dto = new MapViewSettingsDTO();
        dto.setLatitude(setting.getLatitude());
        dto.setLongitude(setting.getLongitude());
        dto.setZoom(setting.getZoom());
        return dto;
    }

    private static double requireLatitude(MapViewSettingsDTO request)
    {
        Double latitude = request != null ? request.getLatitude() : null;
        if(latitude == null || !Double.isFinite(latitude) || latitude < -90.0 || latitude > 90.0)
        {
            throw new IllegalArgumentException("latitude must be between -90 and 90");
        }
        return latitude;
    }

    private static double requireLongitude(MapViewSettingsDTO request)
    {
        Double longitude = request != null ? request.getLongitude() : null;
        if(longitude == null || !Double.isFinite(longitude) || longitude < -180.0 || longitude > 180.0)
        {
            throw new IllegalArgumentException("longitude must be between -180 and 180");
        }
        return longitude;
    }

    private static int requireZoom(MapViewSettingsDTO request)
    {
        Integer zoom = request != null ? request.getZoom() : null;
        if(zoom == null || zoom < MIN_ZOOM || zoom > MAX_ZOOM)
        {
            throw new IllegalArgumentException("zoom must be between 1 and 16");
        }
        return zoom;
    }

    private static <T> T runOnEdt(Callable<T> callable)
    {
        if(EventQueue.isDispatchThread())
        {
            try
            {
                return callable.call();
            }
            catch(RuntimeException e)
            {
                throw e;
            }
            catch(Exception e)
            {
                throw new IllegalStateException("Failed to execute map operation on EDT", e);
            }
        }

        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        try
        {
            EventQueue.invokeAndWait(() -> {
                try
                {
                    result.set(callable.call());
                }
                catch(Throwable t)
                {
                    failure.set(t);
                }
            });
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for EDT map operation", e);
        }
        catch(InvocationTargetException e)
        {
            throw new IllegalStateException("Failed to execute map operation on EDT", e);
        }

        if(failure.get() != null)
        {
            if(failure.get() instanceof RuntimeException runtimeException)
            {
                throw runtimeException;
            }
            throw new IllegalStateException("Failed to execute map operation on EDT", failure.get());
        }

        return result.get();
    }

    private record EntityIdComponents(String aliasListName, String identifier)
    {
    }
}