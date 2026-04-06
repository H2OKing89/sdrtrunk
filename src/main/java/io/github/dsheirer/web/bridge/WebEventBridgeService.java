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
import io.github.dsheirer.web.dto.RecordingDTO;
import io.github.dsheirer.web.service.RecordingService;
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
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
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
    private static final String TOPIC_RECORDINGS = "/topic/recordings";

    private static final int MAX_BATCH_SIZE = 500;
    /** Maximum number of flush iterations per invocation to prevent an infinite loop if events arrive faster than they drain. */
    private static final int MAX_FLUSH_ITERATIONS = 20;
    /** Hard ceiling for queued decode events. */
    private static final int MAX_QUEUE_SIZE = MAX_BATCH_SIZE * MAX_FLUSH_ITERATIONS;
    /** Log a warning when the pending-event queue exceeds this size. */
    private static final int QUEUE_ALERT_THRESHOLD = (MAX_QUEUE_SIZE * 3) / 4;
    /** Drop queued decode events that have waited too long to keep the stream responsive under sustained load. */
    private static final long MAX_EVENT_AGE_MS = TimeUnit.SECONDS.toMillis(30);
    private static final long SYSTEM_STATUS_INTERVAL_MS = 2_000L;
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 5L;

    private final ChannelProcessingManager mChannelProcessingManager;
    private final DiscoveredTunerModel mDiscoveredTunerModel;
    private final BroadcastModel mBroadcastModel;
    private final SystemService mSystemService;
    private final TunerService mTunerService;
    private final RecordingService mRecordingService;
    private final SimpMessagingTemplate mMessaging;
    private final long mEventBatchMs;

    private final BlockingQueue<PendingDecodeEvent> mPendingEvents = new LinkedBlockingDeque<>(MAX_QUEUE_SIZE);
    private final Map<ProcessingChain, ProcessingChainRegistration> mProcessingChainRegistrations =
            new ConcurrentHashMap<>();
    private final Object mSyncLock = new Object();
    private final AtomicLong mDelayedEventCount = new AtomicLong(0L);
    private final AtomicLong mDroppedEventCount = new AtomicLong(0L);
    private Set<String> mKnownRecordingFiles = Set.of();
    private boolean mRecordingSnapshotInitialized;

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
                                 RecordingService recordingService,
                                 SimpMessagingTemplate messaging,
                                 long eventBatchMs)
    {
        mChannelProcessingManager = channelProcessingManager;
        mDiscoveredTunerModel = tunerManager.getDiscoveredTunerModel();
        mBroadcastModel = playlistManager.getBroadcastModel();
        mSystemService = systemService;
        mTunerService = tunerService;
        mRecordingService = recordingService;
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
        initializeRecordingSnapshot();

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

    void publishPeriodicSnapshots()
    {
        syncProcessingChainListeners();
        publishSystemStatus();
        publishTunerSnapshot();
        publishRecordingUpdates();
    }

    private void initializeRecordingSnapshot()
    {
        try
        {
            mKnownRecordingFiles = toRecordingFileNames(mRecordingService.listRecordings());
            mRecordingSnapshotInitialized = true;
        }
        catch(Exception e)
        {
            LOGGER.warn("Error initializing recording snapshot", e);
        }
    }

    private void publishRecordingUpdates()
    {
        try
        {
            List<RecordingDTO> snapshot = mRecordingService.listRecordings();
            Set<String> currentFiles = toRecordingFileNames(snapshot);

            if(!mRecordingSnapshotInitialized)
            {
                mKnownRecordingFiles = currentFiles;
                mRecordingSnapshotInitialized = true;
                return;
            }

            for(RecordingDTO recording : snapshot)
            {
                if(!mKnownRecordingFiles.contains(recording.fileName()))
                {
                    mMessaging.convertAndSend(TOPIC_RECORDINGS, recording);
                }
            }

            mKnownRecordingFiles = currentFiles;
        }
        catch(Exception e)
        {
            LOGGER.warn("Error publishing recording updates", e);
        }
    }

    private static Set<String> toRecordingFileNames(List<RecordingDTO> snapshot)
    {
        Set<String> fileNames = new HashSet<>();

        for(RecordingDTO recording : snapshot)
        {
            fileNames.add(recording.fileName());
        }

        return fileNames;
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
            enqueueDecodeEvent(dto);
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

    private void enqueueDecodeEvent(DecodeEventDTO dto)
    {
        PendingDecodeEvent pending = new PendingDecodeEvent(dto, System.currentTimeMillis());

        if(mPendingEvents.offer(pending))
        {
            int queueSize = mPendingEvents.size();
            if(queueSize > QUEUE_ALERT_THRESHOLD)
            {
                LOGGER.warn("WebEventBridgeService: pending queue nearing capacity (size={} threshold={} max={})",
                        queueSize, QUEUE_ALERT_THRESHOLD, MAX_QUEUE_SIZE);
            }
            return;
        }

        boolean droppedOldest = false;
        boolean droppedNewest = false;
        long droppedTotal = mDroppedEventCount.get();
        int queueSize;

        synchronized(mPendingEvents)
        {
            if(!mPendingEvents.offer(pending))
            {
                PendingDecodeEvent evicted = mPendingEvents.poll();
                if(evicted != null)
                {
                    droppedOldest = true;
                    droppedTotal = mDroppedEventCount.incrementAndGet();
                }

                if(!mPendingEvents.offer(pending))
                {
                    droppedNewest = true;
                    droppedTotal = mDroppedEventCount.incrementAndGet();
                }
            }

            queueSize = mPendingEvents.size();
        }

        if(droppedNewest)
        {
            LOGGER.warn("WebEventBridgeService: queue overflow persisted while enqueueing event; "
                            + "dropped oldest and newest event. droppedTotal={} queueSize={} max={}",
                    droppedTotal, queueSize, MAX_QUEUE_SIZE);
            return;
        }

        if(droppedOldest)
        {
            LOGGER.warn("WebEventBridgeService: queue full; dropped oldest decode event to enqueue latest. "
                            + "droppedTotal={} queueSize={} max={} alertThreshold={}",
                    droppedTotal, queueSize, MAX_QUEUE_SIZE, QUEUE_ALERT_THRESHOLD);
            return;
        }

        if(queueSize > QUEUE_ALERT_THRESHOLD)
        {
            LOGGER.warn("WebEventBridgeService: pending queue nearing capacity (size={} threshold={} max={})",
                    queueSize, QUEUE_ALERT_THRESHOLD, MAX_QUEUE_SIZE);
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
                    + "(MAX_BATCH_SIZE={}, MAX_FLUSH_ITERATIONS={}, MAX_QUEUE_SIZE={}); events may be delayed. "
                    + "Total delayed so far: {}",
                    queueSize, QUEUE_ALERT_THRESHOLD, MAX_BATCH_SIZE, MAX_FLUSH_ITERATIONS, MAX_QUEUE_SIZE,
                    mDelayedEventCount.get());
        }

        int droppedThisFlush = 0;
        int iterations = 0;
        long now = System.currentTimeMillis();

        while(iterations < MAX_FLUSH_ITERATIONS)
        {
            List<DecodeEventDTO> batch = new ArrayList<>(MAX_BATCH_SIZE);
            PendingDecodeEvent pending;

            while(batch.size() < MAX_BATCH_SIZE && (pending = mPendingEvents.poll()) != null)
            {
                if(now - pending.enqueuedAtMs() > MAX_EVENT_AGE_MS)
                {
                    droppedThisFlush++;
                    continue;
                }

                batch.add(pending.dto());
            }

            if(batch.isEmpty())
            {
                break;
            }

            publishDecodeBatch(batch);
            iterations++;
        }

        if(droppedThisFlush > 0)
        {
            long droppedTotal = mDroppedEventCount.addAndGet(droppedThisFlush);
            LOGGER.warn("WebEventBridgeService: dropped {} stale decode events older than {} ms during flush. "
                            + "droppedTotal={} queueSize={}.",
                    droppedThisFlush, MAX_EVENT_AGE_MS, droppedTotal, mPendingEvents.size());
        }

        // Count events that remain after the iteration cap was reached.
        int remaining = mPendingEvents.size();
        if(remaining > 0)
        {
            long delayedTotal = mDelayedEventCount.addAndGet(remaining);
            LOGGER.warn("WebEventBridgeService: flush cap reached; {} events remain queued for later delivery. "
                    + "Cumulative delayed: {}", remaining, delayedTotal);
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
        Map<Channel,ProcessingChain> snapshot = mChannelProcessingManager.getProcessingChainsSnapshot();

        synchronized(mSyncLock)
        {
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

    private record PendingDecodeEvent(DecodeEventDTO dto, long enqueuedAtMs)
    {
    }

    private record ProcessingChainRegistration(Channel channel, Listener<IDecodeEvent> listener)
    {
    }
}
