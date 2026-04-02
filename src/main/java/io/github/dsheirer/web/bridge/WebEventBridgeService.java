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

import io.github.dsheirer.controller.channel.ChannelEvent;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.identifier.Role;
import io.github.dsheirer.module.decode.event.IDecodeEvent;
import io.github.dsheirer.sample.Listener;
import io.github.dsheirer.web.dto.ChannelStateDTO;
import io.github.dsheirer.web.dto.DecodeEventDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;

/**
 * Bridge service that subscribes to {@link ChannelProcessingManager} events and publishes them
 * to STOMP topics so browser clients can receive live updates.
 *
 * <ul>
 *   <li>{@code /topic/channels/state} — channel start / stop / configuration events</li>
 *   <li>{@code /topic/events} — batched decode events (default 100 ms window)</li>
 * </ul>
 *
 * Channel state events are forwarded immediately.  Decode events are buffered and flushed
 * every {@code eventBatchMs} milliseconds to avoid flooding the STOMP broker with per-message
 * publishes on busy trunked channels.
 */
public class WebEventBridgeService
{
    private static final Logger LOGGER = LoggerFactory.getLogger(WebEventBridgeService.class);
    private static final String TOPIC_CHANNEL_STATE = "/topic/channels/state";
    private static final String TOPIC_EVENTS = "/topic/events";
    private static final int MAX_BATCH_SIZE = 500;

    private final ChannelProcessingManager mChannelProcessingManager;
    private final SimpMessagingTemplate mMessaging;
    private final long mEventBatchMs;

    /** Pending decode events waiting to be flushed. */
    private final ConcurrentLinkedQueue<DecodeEventDTO> mPendingEvents = new ConcurrentLinkedQueue<>();

    private final ScheduledExecutorService mScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "web-event-bridge");
        t.setDaemon(true);
        return t;
    });

    /**
     * Strong-reference lambdas so we can remove them from the broadcaster on shutdown.
     * A plain method reference creates a new object each time, making remove() a no-op.
     */
    private final Listener<ChannelEvent> mChannelEventListener = this::onChannelEvent;
    private final Listener<IDecodeEvent> mDecodeEventListener = this::onDecodeEvent;

    public WebEventBridgeService(ChannelProcessingManager channelProcessingManager,
                                 SimpMessagingTemplate messaging,
                                 long eventBatchMs)
    {
        mChannelProcessingManager = channelProcessingManager;
        mMessaging = messaging;
        mEventBatchMs = eventBatchMs;
    }

    @PostConstruct
    public void start()
    {
        mChannelProcessingManager.addChannelEventListener(mChannelEventListener);
        mChannelProcessingManager.addDecodeEventListener(mDecodeEventListener);
        mScheduler.scheduleWithFixedDelay(this::flushEvents,
                mEventBatchMs, mEventBatchMs, TimeUnit.MILLISECONDS);
        LOGGER.info("WebEventBridgeService started (event batch={}ms)", mEventBatchMs);
    }

    @PreDestroy
    public void stop()
    {
        mChannelProcessingManager.removeChannelEventListener(mChannelEventListener);
        mChannelProcessingManager.removeDecodeEventListener(mDecodeEventListener);
        flushEvents();
        mScheduler.shutdownNow();
        LOGGER.info("WebEventBridgeService stopped");
    }

    // ── Listeners ─────────────────────────────────────────────────────────────

    private void onChannelEvent(ChannelEvent event)
    {
        try
        {
            mMessaging.convertAndSend(TOPIC_CHANNEL_STATE, toDTO(event));
        }
        catch(Exception e)
        {
            LOGGER.warn("Error publishing channel state event", e);
        }
    }

    private void onDecodeEvent(IDecodeEvent event)
    {
        mPendingEvents.offer(toDTO(event));
    }

    // ── Flush ──────────────────────────────────────────────────────────────────

    private void flushEvents()
    {
        if(mPendingEvents.isEmpty())
        {
            return;
        }

        List<DecodeEventDTO> batch = new ArrayList<>();
        DecodeEventDTO dto;
        while(batch.size() < MAX_BATCH_SIZE && (dto = mPendingEvents.poll()) != null)
        {
            batch.add(dto);
        }

        if(!batch.isEmpty())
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
    }

    // ── Mapping ────────────────────────────────────────────────────────────────

    private ChannelStateDTO toDTO(ChannelEvent event)
    {
        var channel = event.getChannel();
        ChannelStateDTO dto = new ChannelStateDTO();
        dto.setUuid(channel.getUuid());
        dto.setName(channel.getName());
        dto.setProcessing(channel.isProcessing());
        dto.setEvent(event.getEvent().name());
        return dto;
    }

    private DecodeEventDTO toDTO(IDecodeEvent event)
    {
        DecodeEventDTO dto = new DecodeEventDTO();
        dto.setTimeStart(event.getTimeStart());
        dto.setTimeEnd(event.getTimeEnd());
        dto.setDuration(event.getDuration());
        dto.setEventType(event.getEventType() != null ? event.getEventType().name() : null);
        dto.setProtocol(event.getProtocol() != null ? event.getProtocol().name() : null);
        dto.setDetails(event.getDetails());
        dto.setTimeslot(event.getTimeslot());

        var ids = event.getIdentifierCollection();
        if(ids != null)
        {
            var fromList = ids.getIdentifiers(Role.FROM);
            if(!fromList.isEmpty())
            {
                dto.setFrom(fromList.get(0).toString());
            }
            var toList = ids.getIdentifiers(Role.TO);
            if(!toList.isEmpty())
            {
                dto.setTo(toList.get(0).toString());
            }
        }

        return dto;
    }
}
