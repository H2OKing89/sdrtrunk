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

import io.github.dsheirer.audio.broadcast.BroadcastEvent;
import io.github.dsheirer.audio.broadcast.BroadcastModel;
import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.controller.channel.ChannelEvent;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.module.ProcessingChain;
import io.github.dsheirer.module.decode.event.IDecodeEvent;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.sample.Listener;
import io.github.dsheirer.source.tuner.TunerEvent;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.source.tuner.ui.DiscoveredTunerModel;
import io.github.dsheirer.web.WebDtoMapper;
import io.github.dsheirer.web.dto.BroadcastStateDTO;
import io.github.dsheirer.web.dto.CallDTO;
import io.github.dsheirer.web.dto.ChannelStateDTO;
import io.github.dsheirer.web.dto.DecodeEventDTO;
import io.github.dsheirer.web.service.SystemService;
import io.github.dsheirer.web.service.TunerService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;

/**
 * Bridges in-process radio/tuner/stream activity onto STOMP topics for the web console.
 */
public class WebEventBridgeService
{
    private static final Logger LOGGER = LoggerFactory.getLogger(WebEventBridgeService.class);

    private static final String TOPIC_CHANNEL_STATE = "/topic/channels/state";
    private static final String TOPIC_EVENTS = "/topic/events";
    private static final String TOPIC_EVENTS_PREFIX = "/topic/events/";
    private static final String TOPIC_CALLS = "/topic/calls";
    private static final String TOPIC_TUNERS_STATE = "/topic/tuners/state";
    private static final String TOPIC_SYSTEM_STATUS = "/topic/system/status";
    private static final String TOPIC_STREAMS = "/topic/streams";

    private static final int MAX_BATCH_SIZE = 500;
    /** Maximum number of flush iterations per invocation to prevent an infinite loop if events arrive faster than they drain. */
    private static final int MAX_FLUSH_ITERATIONS = 20;
    /** Log a warning when the pending-event queue exceeds this size. */
    private static final int QUEUE_ALERT_THRESHOLD = MAX_BATCH_SIZE * MAX_FLUSH_ITERATIONS;
    private static final long SYSTEM_STATUS_INTERVAL_MS = 2_000L;
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 5L;

    private final ChannelProcessingManager mChannelProcessingManager;
    private final DiscoveredTunerModel mDiscoveredTunerModel;
    private final BroadcastModel mBroadcastModel;
    private final SystemService mSystemService;
    private final TunerService mTunerService;
    private final SimpMessagingTemplate mMessaging;
    private final long mEventBatchMs;

    private final ConcurrentLinkedQueue<DecodeEventDTO> mPendingEvents = new ConcurrentLinkedQueue<>();
    private final Map<ProcessingChain, ProcessingChainRegistration> mProcessingChainRegistrations =
            new ConcurrentHashMap<>();
    private final Object mSyncLock = new Object();
    private long mDelayedEventCount = 0L;

    private final ScheduledExecutorService mScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "web-event-bridge");
        t.setDaemon(true);
        return t;
    });

    private final Listener<ChannelEvent> mChannelEventListener = this::onChannelEvent;
    private final Listener<TunerEvent> mTunerEventListener = event -> publishTunerSnapshot();
    private final Listener<BroadcastEvent> mBroadcastEventListener = event -> publishStreamSnapshot();

    public WebEventBridgeService(ChannelProcessingManager channelProcessingManager,
                                 PlaylistManager playlistManager,
                                 TunerManager tunerManager,
                                 SystemService systemService,
                                 TunerService tunerService,
                                 SimpMessagingTemplate messaging,
                                 long eventBatchMs)
    {
        mChannelProcessingManager = channelProcessingManager;
        mDiscoveredTunerModel = tunerManager.getDiscoveredTunerModel();
        mBroadcastModel = playlistManager.getBroadcastModel();
        mSystemService = systemService;
        mTunerService = tunerService;
        mMessaging = messaging;
        mEventBatchMs = eventBatchMs;
    }

    @PostConstruct
    public void start()
    {
        mChannelProcessingManager.addChannelEventListener(mChannelEventListener);
        mDiscoveredTunerModel.addListener(mTunerEventListener);
        mBroadcastModel.addListener(mBroadcastEventListener);

        syncProcessingChainListeners();
        publishSystemStatus();
        publishTunerSnapshot();
        publishStreamSnapshot();

        mScheduler.scheduleWithFixedDelay(this::publishPeriodicSnapshots,
                SYSTEM_STATUS_INTERVAL_MS, SYSTEM_STATUS_INTERVAL_MS, TimeUnit.MILLISECONDS);

        if(mEventBatchMs > 0)
        {
            mScheduler.scheduleWithFixedDelay(this::flushEvents,
                    mEventBatchMs, mEventBatchMs, TimeUnit.MILLISECONDS);
        }

        LOGGER.info("WebEventBridgeService started (event batch={}ms)", mEventBatchMs);
    }

    @PreDestroy
    public void stop()
    {
        mChannelProcessingManager.removeChannelEventListener(mChannelEventListener);
        mDiscoveredTunerModel.removeListener(mTunerEventListener);
        mBroadcastModel.removeListener(mBroadcastEventListener);
        detachProcessingChainListeners();
        flushEvents();

        mScheduler.shutdown();
        try
        {
            if(!mScheduler.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            {
                LOGGER.warn("WebEventBridgeService scheduler did not terminate cleanly; forcing shutdown");
                mScheduler.shutdownNow();
            }
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            LOGGER.warn("Interrupted while stopping WebEventBridgeService scheduler; forcing shutdown", e);
            mScheduler.shutdownNow();
        }
        LOGGER.info("WebEventBridgeService stopped");
    }

    private void publishPeriodicSnapshots()
    {
        syncProcessingChainListeners();
        publishSystemStatus();
        publishTunerSnapshot();
    }

    private void onChannelEvent(ChannelEvent event)
    {
        try
        {
            ChannelStateDTO dto = WebDtoMapper.toChannelStateDTO(event);
            if(dto != null)
            {
                mMessaging.convertAndSend(TOPIC_CHANNEL_STATE, dto);
            }
        }
        catch(Exception e)
        {
            LOGGER.warn("Error publishing channel state event", e);
        }

        syncProcessingChainListeners();
    }

    private void onDecodeEvent(Channel channel, IDecodeEvent event)
    {
        DecodeEventDTO dto = WebDtoMapper.toDecodeEventDTO(channel, event);

        if(mEventBatchMs > 0)
        {
            mPendingEvents.offer(dto);
        }
        else
        {
            publishDecodeBatch(List.of(dto));
        }

        publishPerChannelEvent(dto);

        if(WebDtoMapper.isCallEvent(event))
        {
            try
            {
                CallDTO callDTO = WebDtoMapper.toCallDTO(channel, event);
                if(callDTO != null)
                {
                    mMessaging.convertAndSend(TOPIC_CALLS, callDTO);
                }
            }
            catch(Exception e)
            {
                LOGGER.warn("Error publishing call event", e);
            }
        }
    }

    private void publishPerChannelEvent(DecodeEventDTO dto)
    {
        if(dto.getChannelUuid() == null || dto.getChannelUuid().isBlank())
        {
            return;
        }

        try
        {
            mMessaging.convertAndSend(TOPIC_EVENTS_PREFIX + dto.getChannelUuid(), dto);
        }
        catch(Exception e)
        {
            LOGGER.warn("Error publishing per-channel decode event for {}", dto.getChannelUuid(), e);
        }
    }

    private void flushEvents()
    {
        int queueSize = mPendingEvents.size();
        if(queueSize == 0)
        {
            return;
        }

        if(queueSize > QUEUE_ALERT_THRESHOLD)
        {
            LOGGER.warn("WebEventBridgeService: pending event queue size {} exceeds alert threshold {} "
                    + "(MAX_BATCH_SIZE={}, MAX_FLUSH_ITERATIONS={}); events may be delayed. Total delayed so far: {}",
                    queueSize, QUEUE_ALERT_THRESHOLD, MAX_BATCH_SIZE, MAX_FLUSH_ITERATIONS, mDelayedEventCount);
        }

        List<DecodeEventDTO> batch;
        DecodeEventDTO dto;
        int iterations = 0;

        do
        {
            batch = new ArrayList<>();
            while(batch.size() < MAX_BATCH_SIZE && (dto = mPendingEvents.poll()) != null)
            {
                batch.add(dto);
            }

            if(!batch.isEmpty())
            {
                publishDecodeBatch(batch);
            }
            iterations++;
        }
        while(!batch.isEmpty() && iterations < MAX_FLUSH_ITERATIONS);

        // Count events that remain after the iteration cap was reached.
        int remaining = mPendingEvents.size();
        if(remaining > 0)
        {
            mDelayedEventCount += remaining;
            LOGGER.warn("WebEventBridgeService: flush cap reached; {} events remain queued for later delivery. "
                    + "Cumulative delayed: {}", remaining, mDelayedEventCount);
        }
    }

    private void publishDecodeBatch(List<DecodeEventDTO> batch)
    {
        try
        {
            mMessaging.convertAndSend(TOPIC_EVENTS, batch);
        }
        catch(Exception e)
        {
            LOGGER.warn("Error publishing decode events batch (size={})", batch.size(), e);
        }
    }

    private void publishSystemStatus()
    {
        try
        {
            mMessaging.convertAndSend(TOPIC_SYSTEM_STATUS, mSystemService.getStatus());
        }
        catch(Exception e)
        {
            LOGGER.warn("Error publishing system status", e);
        }
    }

    private void publishTunerSnapshot()
    {
        try
        {
            mMessaging.convertAndSend(TOPIC_TUNERS_STATE, mTunerService.getAllTuners());
        }
        catch(Exception e)
        {
            LOGGER.warn("Error publishing tuner state snapshot", e);
        }
    }

    private void publishStreamSnapshot()
    {
        try
        {
            List<BroadcastStateDTO> snapshot = List.copyOf(mBroadcastModel.getConfiguredBroadcasts()).stream()
                    .map(WebDtoMapper::toBroadcastStateDTO)
                    .toList();
            mMessaging.convertAndSend(TOPIC_STREAMS, snapshot);
        }
        catch(Exception e)
        {
            LOGGER.warn("Error publishing stream state snapshot", e);
        }
    }

    private void syncProcessingChainListeners()
    {
        synchronized(mSyncLock)
        {
            Map<Channel,ProcessingChain> snapshot = mChannelProcessingManager.getProcessingChainsSnapshot();
            Map<ProcessingChain,Channel> channelByChain = new IdentityHashMap<>();
            snapshot.forEach((channel, chain) -> channelByChain.put(chain, channel));

            Set<ProcessingChain> activeChains = new HashSet<>(channelByChain.keySet());

            for(Map.Entry<ProcessingChain, ProcessingChainRegistration> entry :
                    new ArrayList<>(mProcessingChainRegistrations.entrySet()))
            {
                ProcessingChain chain = entry.getKey();
                ProcessingChainRegistration registration = entry.getValue();
                Channel currentChannel = channelByChain.get(chain);

                if(currentChannel == null || currentChannel != registration.channel())
                {
                    detachProcessingChainListener(chain, registration);
                }
            }

            for(Map.Entry<ProcessingChain,Channel> entry : channelByChain.entrySet())
            {
                ProcessingChain chain = entry.getKey();
                Channel channel = entry.getValue();
                ProcessingChainRegistration registration = mProcessingChainRegistrations.get(chain);

                if(registration == null && activeChains.contains(chain))
                {
                    attachProcessingChainListener(channel, chain);
                }
            }
        }
    }

    private void attachProcessingChainListener(Channel channel, ProcessingChain processingChain)
    {
        Listener<IDecodeEvent> listener = event -> onDecodeEvent(channel, event);
        processingChain.addDecodeEventListener(listener);
        mProcessingChainRegistrations.put(processingChain, new ProcessingChainRegistration(channel, listener));
    }

    private void detachProcessingChainListeners()
    {
        for(Map.Entry<ProcessingChain, ProcessingChainRegistration> entry :
                new ArrayList<>(mProcessingChainRegistrations.entrySet()))
        {
            detachProcessingChainListener(entry.getKey(), entry.getValue());
        }
    }

    private void detachProcessingChainListener(ProcessingChain processingChain,
                                               ProcessingChainRegistration registration)
    {
        processingChain.removeDecodeEventListener(registration.listener());
        mProcessingChainRegistrations.remove(processingChain, registration);
    }

    private record ProcessingChainRegistration(Channel channel, Listener<IDecodeEvent> listener)
    {
    }
}
