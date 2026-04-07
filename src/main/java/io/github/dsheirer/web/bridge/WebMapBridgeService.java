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

package io.github.dsheirer.web.bridge;

import io.github.dsheirer.map.IPlottableUpdateListener;
import io.github.dsheirer.map.MapService;
import io.github.dsheirer.map.PlottableEntityHistory;
import io.github.dsheirer.web.service.MapEntityService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;

/**
 * Bridges live map entity snapshots onto {@code /topic/map/entities}.
 */
public class WebMapBridgeService implements IPlottableUpdateListener
{
    private static final Logger LOGGER = LoggerFactory.getLogger(WebMapBridgeService.class);
    private static final String TOPIC_MAP_ENTITIES = "/topic/map/entities";
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 5L;

    private final MapService mMapService;
    private final MapEntityService mMapEntityService;
    private final SimpMessagingTemplate mMessaging;
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "web-map-bridge");
        thread.setDaemon(true);
        return thread;
    });
    private final Object mPublishStateLock = new Object();
    private boolean mPublishQueued = false;
    private boolean mRepublishRequested = false;

    public WebMapBridgeService(MapService mapService,
                               MapEntityService mapEntityService,
                               SimpMessagingTemplate messaging)
    {
        mMapService = Objects.requireNonNull(mapService, "mapService");
        mMapEntityService = Objects.requireNonNull(mapEntityService, "mapEntityService");
        mMessaging = Objects.requireNonNull(messaging, "messaging");
    }

    @PostConstruct
    public void start()
    {
        mMapService.addListener(this);
        publishSnapshotAsync();
        LOGGER.info("WebMapBridgeService started");
    }

    @PreDestroy
    public void stop()
    {
        mMapService.removeListener(this);
        mExecutor.shutdown();

        try
        {
            if(!mExecutor.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            {
                LOGGER.warn("WebMapBridgeService executor did not terminate cleanly within {}s",
                        SHUTDOWN_TIMEOUT_SECONDS);
                mExecutor.shutdownNow();
            }
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            LOGGER.warn("Interrupted while stopping WebMapBridgeService", e);
            mExecutor.shutdownNow();
        }

        LOGGER.info("WebMapBridgeService stopped");
    }

    public void publishSnapshotAsync()
    {
        boolean shouldQueue = false;

        synchronized(mPublishStateLock)
        {
            if(!mPublishQueued)
            {
                mPublishQueued = true;
                shouldQueue = true;
            }
            else
            {
                mRepublishRequested = true;
            }
        }

        if(shouldQueue)
        {
            if(!mExecutor.isShutdown())
            {
                try
                {
                    mExecutor.execute(this::publishSnapshotTask);
                }
                catch(RejectedExecutionException e)
                {
                    synchronized(mPublishStateLock)
                    {
                        mPublishQueued = false;
                    }
                    LOGGER.debug("publishSnapshotAsync rejected because executor is shutting down", e);
                }
            }
        }
    }

    private void publishSnapshotTask()
    {
        try
        {
            Object entities = mMapEntityService.getEntities();
            Object payload;
            if(entities instanceof java.util.Collection<?>)
            {
                payload = entities;
            }
            else if(entities != null)
            {
                LOGGER.warn("publishSnapshotTask: unexpected type from getEntities(): {}; sending empty list",
                        entities.getClass().getName());
                payload = List.of();
            }
            else
            {
                payload = List.of();
            }
            mMessaging.convertAndSend(TOPIC_MAP_ENTITIES, payload);
        }
        catch(Exception e)
        {
            LOGGER.warn("Error publishing map entity snapshot", e);
        }
        finally
        {
            boolean shouldRepublish = false;

            synchronized(mPublishStateLock)
            {
                if(mRepublishRequested)
                {
                    mRepublishRequested = false;
                    shouldRepublish = true;
                }
                else
                {
                    mPublishQueued = false;
                }
            }

            if(shouldRepublish)
            {
                if(!mExecutor.isShutdown())
                {
                    try
                    {
                        mExecutor.execute(this::publishSnapshotTask);
                    }
                    catch(RejectedExecutionException e)
                    {
                        synchronized(mPublishStateLock)
                        {
                            mPublishQueued = false;
                        }
                        LOGGER.debug("Republish request dropped because executor is shutting down", e);
                    }
                }
            }
        }
    }

    @Override
    public void entitiesUpdated()
    {
        publishSnapshotAsync();
    }

    @Override
    public void addPlottableEntity(PlottableEntityHistory entity)
    {
        publishSnapshotAsync();
    }

    @Override
    public void removePlottableEntity(PlottableEntityHistory entity)
    {
        publishSnapshotAsync();
    }
}