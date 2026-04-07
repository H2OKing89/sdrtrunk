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

import com.google.errorprone.annotations.concurrent.GuardedBy;
import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.module.ProcessingChain;
import io.github.dsheirer.sample.Listener;
import io.github.dsheirer.source.SourceEvent;
import io.github.dsheirer.web.dto.SignalQualityDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;

/**
 * Bridges channel signal quality (power, squelch) events onto the STOMP topic
 * {@code /topic/channels/signal} for the web console.
 *
 * <p>Publishes at most 4 Hz (every 250 ms) per the WEB_PLATFORM_PLAN spec. Each publish cycle
 * sends one {@link SignalQualityDTO} per active channel that has received a power update since
 * the last cycle.
 */
public class WebSignalBridgeService
{
    private static final Logger LOGGER = LoggerFactory.getLogger(WebSignalBridgeService.class);

    private static final String TOPIC_SIGNAL = "/topic/channels/signal";
    private static final long PUBLISH_INTERVAL_MS = 250L;
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 5L;

    /** Peak-hold decay applied once per 250 ms publish cycle: 1.5 dB/update, about 6 dB/sec at 4 Hz. */
    private static final double PEAK_DECAY_DB = 1.5;

    private final ChannelProcessingManager mChannelProcessingManager;
    private final SimpMessagingTemplate mMessaging;

    /** Currently tracked per-channel signal state.  Thread-safe via ConcurrentHashMap. */
    private final Map<String, ChannelSignalState> mSignalStates = new ConcurrentHashMap<>();

    /** ProcessingChain → registration (so we can detach listeners). */
    private final Map<ProcessingChain, SignalRegistration> mRegistrations = new ConcurrentHashMap<>();

    private final ScheduledExecutorService mScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "web-signal-bridge");
        t.setDaemon(true);
        return t;
    });

    public WebSignalBridgeService(ChannelProcessingManager channelProcessingManager,
                                  SimpMessagingTemplate messaging)
    {
        mChannelProcessingManager = channelProcessingManager;
        mMessaging = messaging;
    }

    @PostConstruct
    public void start()
    {
        syncListeners();
        mScheduler.scheduleWithFixedDelay(this::publishAndSync,
                PUBLISH_INTERVAL_MS, PUBLISH_INTERVAL_MS, TimeUnit.MILLISECONDS);
        LOGGER.info("WebSignalBridgeService started (publish interval={}ms)", PUBLISH_INTERVAL_MS);
    }

    @PreDestroy
    public void stop()
    {
        mScheduler.shutdownNow();

        try
        {
            if(!mScheduler.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            {
                LOGGER.warn("WebSignalBridgeService scheduler did not terminate cleanly within {}s",
                        SHUTDOWN_TIMEOUT_SECONDS);
            }
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            LOGGER.warn("Interrupted while stopping WebSignalBridgeService scheduler", e);
        }

        detachAll();
        LOGGER.info("WebSignalBridgeService stopped");
    }

    // ── Periodic publish + listener sync ──────────────────────────────────────

    private void publishAndSync()
    {
        try
        {
            syncListeners();
            publishSignalSnapshots();
        }
        catch(Exception e)
        {
            LOGGER.warn("Error in signal bridge publish cycle", e);
        }
    }

    private void publishSignalSnapshots()
    {
        if(mSignalStates.isEmpty())
        {
            return;
        }

        long now = System.currentTimeMillis();

        for(Map.Entry<String, ChannelSignalState> entry : mSignalStates.entrySet())
        {
            ChannelSignalState state = entry.getValue();
            String channelUuid;
            double powerDb;
            double peakPowerDb;
            double squelchThresholdDb;
            boolean squelchAutoTrack;

            synchronized(state)
            {
                // Per-cycle peak-hold decay — applied once every 250 ms regardless of event arrival
                if(state.mPeakPowerDb > state.mPowerDb)
                {
                    state.mPeakPowerDb = Math.max(state.mPeakPowerDb - PEAK_DECAY_DB, state.mPowerDb);
                    state.mDirty = true;
                }

                if(!state.mDirty)
                {
                    continue;
                }

                state.mDirty = false;
                channelUuid = entry.getKey();
                powerDb = state.mPowerDb;
                peakPowerDb = state.mPeakPowerDb;
                squelchThresholdDb = state.mSquelchThresholdDb;
                squelchAutoTrack = state.mSquelchAutoTrack;
            }

            SignalQualityDTO dto = new SignalQualityDTO(
                    channelUuid,
                    powerDb,
                    peakPowerDb,
                    squelchThresholdDb,
                    squelchAutoTrack,
                    now
            );

            try
            {
                mMessaging.convertAndSend(TOPIC_SIGNAL, dto);
            }
            catch(Exception e)
            {
                LOGGER.warn("Error publishing signal quality for channel {}", channelUuid, e);
            }
        }
    }

    // ── SourceEvent handling ──────────────────────────────────────────────────

    private void onSourceEvent(String channelUuid, SourceEvent event)
    {
        ChannelSignalState state = mSignalStates.get(channelUuid);
        if(state == null)
        {
            return;
        }

        switch(event.getEvent())
        {
            case NOTIFICATION_CHANNEL_POWER ->
            {
                Number value = event.getValue();
                if(value == null)
                {
                    LOGGER.warn("Ignoring source event {} for channel {} from source {}: value is null",
                            event.getEvent(), channelUuid, event.getSource());
                    break;
                }

                double power = value.doubleValue();
                synchronized(state)
                {
                    state.mPowerDb = power;
                    if(power > state.mPeakPowerDb)
                    {
                        state.mPeakPowerDb = power;
                    }
                    state.mDirty = true;
                }
            }
            case NOTIFICATION_SQUELCH_THRESHOLD ->
            {
                Number value = event.getValue();
                if(value == null)
                {
                    LOGGER.warn("Ignoring source event {} for channel {} from source {}: value is null",
                            event.getEvent(), channelUuid, event.getSource());
                    break;
                }

                double squelchThreshold = value.doubleValue();
                synchronized(state)
                {
                    state.mSquelchThresholdDb = squelchThreshold;
                    state.mDirty = true;
                }
            }
            case NOTIFICATION_SQUELCH_AUTO_TRACK ->
            {
                if(event.getValue() == null)
                {
                    LOGGER.warn("Ignoring source event {} for channel {} from source {}: value is null",
                            event.getEvent(), channelUuid, event.getSource());
                    break;
                }

                int autoTrackValue = event.getValue().intValue();
                if(autoTrackValue == 1)
                {
                    synchronized(state)
                    {
                        state.mSquelchAutoTrack = true;
                        state.mDirty = true;
                    }
                }
                else if(autoTrackValue == 0)
                {
                    synchronized(state)
                    {
                        state.mSquelchAutoTrack = false;
                        state.mDirty = true;
                    }
                }
                else
                {
                    LOGGER.warn("Unexpected squelch auto-track value {} for channel {} from source {}; ignoring",
                            autoTrackValue, channelUuid, event.getSource());
                }
            }
            default -> { /* ignore other source events */ }
        }
    }

    // ── Listener lifecycle (mirrors WebEventBridgeService pattern) ────────────

    private void syncListeners()
    {
        Map<Channel, ProcessingChain> snapshot = mChannelProcessingManager.getProcessingChainsSnapshot();
        Map<ProcessingChain, Channel> channelByChain = new IdentityHashMap<>();
        snapshot.forEach((channel, chain) -> channelByChain.put(chain, channel));

        // Remove stale registrations
        for(Map.Entry<ProcessingChain, SignalRegistration> entry :
                new ArrayList<>(mRegistrations.entrySet()))
        {
            ProcessingChain chain = entry.getKey();
            SignalRegistration reg = entry.getValue();
            Channel currentChannel = channelByChain.get(chain);

            if(currentChannel == null || !currentChannel.getUuid().equals(reg.channelUuid()))
            {
                detach(chain, reg);
                mSignalStates.remove(reg.channelUuid());
            }
        }

        // Attach new listeners
        for(Map.Entry<ProcessingChain, Channel> entry : channelByChain.entrySet())
        {
            ProcessingChain chain = entry.getKey();
            Channel channel = entry.getValue();
            SignalRegistration reg = mRegistrations.get(chain);

            if(reg == null)
            {
                attach(channel, chain);
            }
        }
    }

    private void attach(Channel channel, ProcessingChain processingChain)
    {
        String uuid = channel.getUuid();
        if(uuid == null || uuid.isBlank())
        {
            return;
        }

        mSignalStates.putIfAbsent(uuid, new ChannelSignalState());

        Listener<SourceEvent> listener = event -> onSourceEvent(uuid, event);
        processingChain.addSourceEventListener(listener);
        mRegistrations.put(processingChain, new SignalRegistration(uuid, listener));
    }

    private void detachAll()
    {
        for(Map.Entry<ProcessingChain, SignalRegistration> entry :
                new ArrayList<>(mRegistrations.entrySet()))
        {
            detach(entry.getKey(), entry.getValue());
        }
        mSignalStates.clear();
    }

    private void detach(ProcessingChain processingChain, SignalRegistration registration)
    {
        processingChain.removeSourceEventListener(registration.listener());
        mRegistrations.remove(processingChain, registration);
    }

    // ── Inner types ───────────────────────────────────────────────────────────

    private static class ChannelSignalState
    {
        // All mutable fields below must only be accessed while synchronized on this
        // ChannelSignalState instance (i.e., synchronized(this)).
        @GuardedBy("this")
        double mPowerDb = -120.0;
        @GuardedBy("this")
        double mPeakPowerDb = -120.0;
        @GuardedBy("this")
        double mSquelchThresholdDb = -78.0;
        @GuardedBy("this")
        boolean mSquelchAutoTrack = false;
        @GuardedBy("this")
        boolean mDirty = false;
    }

    private record SignalRegistration(String channelUuid, Listener<SourceEvent> listener)
    {
    }
}
