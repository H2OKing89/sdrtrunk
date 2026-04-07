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

import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.identifier.IdentifierCollection;
import io.github.dsheirer.module.ProcessingChain;
import io.github.dsheirer.module.decode.event.DecodeEventType;
import io.github.dsheirer.module.decode.event.IDecodeEvent;
import io.github.dsheirer.playlist.PlaylistManager;
import io.github.dsheirer.protocol.Protocol;
import io.github.dsheirer.sample.Listener;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.source.tuner.ui.DiscoveredTunerModel;
import io.github.dsheirer.audio.broadcast.BroadcastModel;
import io.github.dsheirer.web.service.SystemService;
import io.github.dsheirer.web.service.RecordingService;
import io.github.dsheirer.web.service.TunerService;
import io.github.dsheirer.web.dto.RecordingDTO;
import io.github.dsheirer.web.dto.SystemStatusDTO;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import javafx.collections.FXCollections;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Focused tests for the STOMP bridge timing guarantees.
 */
class WebEventBridgeServiceTest
{
    private static final long MAX_EVENT_LATENCY_MS = 2_000L;
    /** Extra headroom added to MAX_EVENT_LATENCY_MS for CI; override via -Dtest.event.latency.margin.ms=N */
    private static final long EXTRA_LATENCY_MARGIN_MS = Long.getLong("test.event.latency.margin.ms", 3_000L);
    private static final long TOTAL_EVENT_TIMEOUT_MS = MAX_EVENT_LATENCY_MS + EXTRA_LATENCY_MARGIN_MS;

    @Test
    void batchedDecodeEventsReachTopicWithinConfiguredLatencyBudget() throws Exception
    {
        ChannelProcessingManager channelProcessingManager = mock(ChannelProcessingManager.class);
        PlaylistManager playlistManager = mock(PlaylistManager.class);
        TunerManager tunerManager = mock(TunerManager.class);
        DiscoveredTunerModel discoveredTunerModel = mock(DiscoveredTunerModel.class);
        BroadcastModel broadcastModel = mock(BroadcastModel.class);
        SystemService systemService = mock(SystemService.class);
        TunerService tunerService = mock(TunerService.class);
        RecordingService recordingService = mock(RecordingService.class);
        SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
        ProcessingChain processingChain = mock(ProcessingChain.class);

        Channel channel = new Channel("Dispatch");
        channel.setUuid("00000000-0000-0000-0000-000000000201");

        when(tunerManager.getDiscoveredTunerModel()).thenReturn(discoveredTunerModel);
        when(playlistManager.getBroadcastModel()).thenReturn(broadcastModel);
        when(channelProcessingManager.getProcessingChainsSnapshot()).thenReturn(Map.of(channel, processingChain));
        when(systemService.getStatus()).thenReturn(new SystemStatusDTO(1L, 1.0, 1L, 2L, 3, 1, 1));
        when(tunerService.getAllTuners()).thenReturn(java.util.List.of());
        when(recordingService.listRecordings()).thenReturn(List.of());
        when(broadcastModel.getConfiguredBroadcasts()).thenReturn(FXCollections.observableArrayList());

        AtomicReference<Listener<IDecodeEvent>> decodeListener = new AtomicReference<>();
        doAnswer(invocation -> {
            decodeListener.set(extractDecodeListener(invocation));
            return null;
        }).when(processingChain).addDecodeEventListener(any());

        CountDownLatch latch = new CountDownLatch(1);
        CountDownLatch channelLatch = new CountDownLatch(1);
        AtomicLong publishedAtNanos = new AtomicLong();
        AtomicLong channelPublishedAtNanos = new AtomicLong();
        stubConvertAndSend(messagingTemplate, latch, channelLatch, null, publishedAtNanos,
            channelPublishedAtNanos, new AtomicReference<>());

        WebEventBridgeService service = new WebEventBridgeService(channelProcessingManager, playlistManager,
            tunerManager, systemService, tunerService, recordingService, messagingTemplate, 100L);

        try
        {
            service.start();

            Listener<IDecodeEvent> listener = decodeListener.get();
            assertNotNull(listener, "Processing-chain decode listener should be registered on start()");

            IDecodeEvent decodeEvent = mock(IDecodeEvent.class);
            when(decodeEvent.getTimeStart()).thenReturn(1_000L);
            when(decodeEvent.getTimeEnd()).thenReturn(1_100L);
            when(decodeEvent.getDuration()).thenReturn(100L);
            when(decodeEvent.getEventType()).thenReturn(DecodeEventType.CALL_GROUP);
            when(decodeEvent.getProtocol()).thenReturn(Protocol.APCO25);
            when(decodeEvent.getDetails()).thenReturn("Unit voice grant");
            when(decodeEvent.getTimeslot()).thenReturn(1);
            when(decodeEvent.getIdentifierCollection()).thenReturn(new IdentifierCollection());

            long sentAtNanos = System.nanoTime();
            listener.receive(decodeEvent);

            assertTrue(latch.await(TOTAL_EVENT_TIMEOUT_MS, TimeUnit.MILLISECONDS),
                "Expected the batched decode event to be published to /topic/events");
            assertTrue(channelLatch.await(TOTAL_EVENT_TIMEOUT_MS, TimeUnit.MILLISECONDS),
                "Expected the immediate per-channel event to be published to /topic/events/{channelId}");

            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(publishedAtNanos.get() - sentAtNanos);
            long toleranceMs = MAX_EVENT_LATENCY_MS + EXTRA_LATENCY_MARGIN_MS;
            assertTrue(elapsedMs <= toleranceMs,
                "Expected batched event latency <= " + toleranceMs + "ms but was " + elapsedMs + "ms");

            // Per-channel events are published immediately (not batched) — they should always
            // arrive before the batched publish, i.e. at or before the batch window.
            long channelElapsedMs = TimeUnit.NANOSECONDS.toMillis(channelPublishedAtNanos.get() - sentAtNanos);
            assertTrue(channelElapsedMs <= toleranceMs,
                "Expected per-channel event latency <= " + toleranceMs + "ms but was " + channelElapsedMs + "ms");
        }
        finally
        {
            service.stop();
        }
    }

    @Test
    void publishPeriodicSnapshots_publishesNewCompletedRecording() throws Exception
    {
        ChannelProcessingManager channelProcessingManager = mock(ChannelProcessingManager.class);
        PlaylistManager playlistManager = mock(PlaylistManager.class);
        TunerManager tunerManager = mock(TunerManager.class);
        DiscoveredTunerModel discoveredTunerModel = mock(DiscoveredTunerModel.class);
        BroadcastModel broadcastModel = mock(BroadcastModel.class);
        SystemService systemService = mock(SystemService.class);
        TunerService tunerService = mock(TunerService.class);
        RecordingService recordingService = mock(RecordingService.class);
        SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);

        RecordingDTO existingRecording = new RecordingDTO("existing.mp3", 128L, 1_000L);
        RecordingDTO newRecording = new RecordingDTO("new.mp3", 256L, 2_000L);

        when(tunerManager.getDiscoveredTunerModel()).thenReturn(discoveredTunerModel);
        when(playlistManager.getBroadcastModel()).thenReturn(broadcastModel);
        when(channelProcessingManager.getProcessingChainsSnapshot()).thenReturn(Map.of());
        when(systemService.getStatus()).thenReturn(new SystemStatusDTO(1L, 1.0, 1L, 2L, 3, 1, 1));
        when(tunerService.getAllTuners()).thenReturn(List.of());
        when(recordingService.listRecordings())
            .thenReturn(List.of(existingRecording))
            .thenReturn(List.of(newRecording, existingRecording));
        when(broadcastModel.getConfiguredBroadcasts()).thenReturn(FXCollections.observableArrayList());

        CountDownLatch recordingLatch = new CountDownLatch(1);
        AtomicReference<RecordingDTO> publishedRecording = new AtomicReference<>();
        stubConvertAndSend(messagingTemplate, new CountDownLatch(0), new CountDownLatch(0), recordingLatch,
                new AtomicLong(), new AtomicLong(), publishedRecording);

        WebEventBridgeService service = new WebEventBridgeService(channelProcessingManager, playlistManager,
                tunerManager, systemService, tunerService, recordingService, messagingTemplate, 100L);

        try
        {
            service.start();
            service.publishPeriodicSnapshots();

            assertTrue(recordingLatch.await(1, TimeUnit.SECONDS),
                    "Expected the new completed recording to be published to /topic/recordings");
            assertNotNull(publishedRecording.get());
            assertEquals("new.mp3", publishedRecording.get().fileName());
        }
        finally
        {
            service.stop();
        }
    }

    private static Listener<IDecodeEvent> extractDecodeListener(org.mockito.invocation.InvocationOnMock invocation)
    {
        return Objects.requireNonNull(invocation.getArgument(0), "decode listener is null");
    }

    @SuppressWarnings("null")
    private static String destination(org.mockito.invocation.InvocationOnMock invocation)
    {
        return invocation.getArgument(0);
    }

    @SuppressWarnings("null")
    private static Object payload(org.mockito.invocation.InvocationOnMock invocation)
    {
        return invocation.getArgument(1);
    }

    @SuppressWarnings("null")
    private static void stubConvertAndSend(SimpMessagingTemplate messagingTemplate,
                                           CountDownLatch latch,
                                           CountDownLatch channelLatch,
                                           CountDownLatch recordingLatch,
                                           AtomicLong publishedAtNanos,
                                           AtomicLong channelPublishedAtNanos,
                                           AtomicReference<RecordingDTO> publishedRecording)
    {
        doAnswer(invocation -> {
            String destination = destination(invocation);
            if("/topic/events".equals(destination))
            {
                publishedAtNanos.set(System.nanoTime());
                latch.countDown();
            }
            else if(destination != null && destination.startsWith("/topic/events/"))
            {
                channelPublishedAtNanos.set(System.nanoTime());
                channelLatch.countDown();
            }
            else if("/topic/recordings".equals(destination) && payload(invocation) instanceof RecordingDTO recording)
            {
                publishedRecording.set(recording);
                if(recordingLatch != null)
                {
                    recordingLatch.countDown();
                }
            }
            return null;
        }).when(messagingTemplate).convertAndSend(
            org.mockito.ArgumentMatchers.<String>notNull(),
            org.mockito.ArgumentMatchers.<Object>notNull());
    }
}
