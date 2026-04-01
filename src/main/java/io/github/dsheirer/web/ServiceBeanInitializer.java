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
import io.github.dsheirer.monitor.ResourceMonitor;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import java.util.Objects;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/**
 * Registers existing sdrtrunk service objects as named Spring beans before the application context
 * is refreshed.  This replaces a static holder pattern and allows tests to create isolated contexts
 * by constructing a new ServiceBeanInitializer with mocks.
 *
 * All managers are passed via constructor — no static fields.
 */
public class ServiceBeanInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext>
{
    private final PlaylistManager mPlaylistManager;
    private final TunerManager mTunerManager;
    private final UserPreferences mUserPreferences;
    private final ResourceMonitor mResourceMonitor;
    private final IconModel mIconModel;

    public ServiceBeanInitializer(PlaylistManager playlistManager,
                                  TunerManager tunerManager,
                                  UserPreferences userPreferences,
                                  ResourceMonitor resourceMonitor,
                                  IconModel iconModel)
    {
        mPlaylistManager = Objects.requireNonNull(playlistManager, "playlistManager must not be null");
        mTunerManager = Objects.requireNonNull(tunerManager, "tunerManager must not be null");
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences must not be null");
        mResourceMonitor = Objects.requireNonNull(resourceMonitor, "resourceMonitor must not be null");
        mIconModel = Objects.requireNonNull(iconModel, "iconModel must not be null");
    }

    @Override
    public void initialize(ConfigurableApplicationContext ctx)
    {
        if(!(ctx.getBeanFactory() instanceof DefaultListableBeanFactory bf))
        {
            throw new IllegalStateException("Expected DefaultListableBeanFactory, got: " +
                    ctx.getBeanFactory().getClass().getName());
        }
        bf.registerSingleton("playlistManager", mPlaylistManager);
        bf.registerSingleton("tunerManager", mTunerManager);
        bf.registerSingleton("userPreferences", mUserPreferences);
        bf.registerSingleton("resourceMonitor", mResourceMonitor);
        bf.registerSingleton("iconModel", mIconModel);
    }
}
