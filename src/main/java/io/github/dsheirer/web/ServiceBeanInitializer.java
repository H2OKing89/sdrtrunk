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

package io.github.dsheirer.web;

import io.github.dsheirer.icon.IconModel;
import io.github.dsheirer.map.MapService;
import io.github.dsheirer.monitor.ResourceMonitor;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.settings.SettingsManager;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import java.util.Objects;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.lang.NonNull;

/**
 * Registers existing sdrtrunk service objects as named Spring beans before the application context
 * is refreshed.  This replaces a static holder pattern and allows tests to create isolated contexts
 * by constructing a new ServiceBeanInitializer with mocks.
 *
 * All managers are passed via constructor — no static fields.
 */
public class ServiceBeanInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext>
{
    private static final String BEAN_PLAYLIST_MANAGER = "playlistManager";
    private static final String BEAN_TUNER_MANAGER = "tunerManager";
    private static final String BEAN_USER_PREFERENCES = "userPreferences";
    private static final String BEAN_RESOURCE_MONITOR = "resourceMonitor";
    private static final String BEAN_ICON_MODEL = "iconModel";
    private static final String BEAN_MAP_SERVICE = "mapService";
    private static final String BEAN_SETTINGS_MANAGER = "settingsManager";

    private final PlaylistManager mPlaylistManager;
    private final TunerManager mTunerManager;
    private final UserPreferences mUserPreferences;
    private final ResourceMonitor mResourceMonitor;
    private final IconModel mIconModel;
    private final MapService mMapService;
    private final SettingsManager mSettingsManager;

    public ServiceBeanInitializer(PlaylistManager playlistManager,
                                  TunerManager tunerManager,
                                  UserPreferences userPreferences,
                                  ResourceMonitor resourceMonitor,
                                  IconModel iconModel,
                                  MapService mapService,
                                  SettingsManager settingsManager)
    {
        mPlaylistManager = Objects.requireNonNull(playlistManager, "playlistManager must not be null");
        mTunerManager = Objects.requireNonNull(tunerManager, "tunerManager must not be null");
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
        mResourceMonitor = Objects.requireNonNull(resourceMonitor, "resourceMonitor must not be null");
        mIconModel = Objects.requireNonNull(iconModel, "iconModel must not be null");
        mMapService = Objects.requireNonNull(mapService, "mapService must not be null");
        mSettingsManager = Objects.requireNonNull(settingsManager, "settingsManager must not be null");
    }

    @Override
    public void initialize(@NonNull ConfigurableApplicationContext ctx)
    {
        if(!(ctx.getBeanFactory() instanceof DefaultListableBeanFactory bf))
        {
            throw new IllegalStateException("Expected DefaultListableBeanFactory, got: " +
                    ctx.getBeanFactory().getClass().getName());
        }
        bf.registerSingleton(BEAN_PLAYLIST_MANAGER, Objects.requireNonNull(mPlaylistManager));
        bf.registerSingleton(BEAN_TUNER_MANAGER, Objects.requireNonNull(mTunerManager));
        bf.registerSingleton(BEAN_USER_PREFERENCES, Objects.requireNonNull(mUserPreferences));
        bf.registerSingleton(BEAN_RESOURCE_MONITOR, Objects.requireNonNull(mResourceMonitor));
        bf.registerSingleton(BEAN_ICON_MODEL, Objects.requireNonNull(mIconModel));
        bf.registerSingleton(BEAN_MAP_SERVICE, Objects.requireNonNull(mMapService));
        bf.registerSingleton(BEAN_SETTINGS_MANAGER, Objects.requireNonNull(mSettingsManager));
    }
}
