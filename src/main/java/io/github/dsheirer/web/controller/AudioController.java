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

package io.github.dsheirer.web.controller;

import io.github.dsheirer.web.bridge.WebAudioService;
import io.github.dsheirer.web.bridge.WebAudioService.StreamConsumer;
import io.github.dsheirer.web.dto.AudioDeviceDTO;
import io.github.dsheirer.web.dto.SetActiveDeviceRequest;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.AudioService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.http.HttpHeaders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;

/**
 * REST endpoints for audio streaming and audio output device management.
 *
 * <h3>Streaming</h3>
 * <ul>
 *   <li>{@code GET /api/v1/audio/stream/all}          — chunked MP3 stream of all decoded audio</li>
 *   <li>{@code GET /api/v1/audio/stream/{channelUuid}} — chunked MP3 stream for one channel</li>
 * </ul>
 *
 * Streaming responses are long-lived chunked HTTP connections.  The client (browser
 * {@code <audio>} element or {@code MediaSource} reader) receives MP3 frames as they become
 * available and silent keepalive frames during quiet periods.
 *
 * <h3>Device management</h3>
 * <ul>
 *   <li>{@code GET /api/v1/audio/devices}        — list available Java Sound output devices</li>
 *   <li>{@code GET /api/v1/audio/devices/active}  — get the currently selected output device</li>
 *   <li>{@code PUT /api/v1/audio/devices/active}  — change the active output device</li>
 *   <li>{@code POST /api/v1/audio/test-tone}      — play a desktop-style test tone via the active output device</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/audio")
@Tag(name = "Audio", description = "Audio streaming and device management")
public class AudioController
{
    /** Request body for playing a test tone. */
    public record TestToneRequest(
        @jakarta.validation.constraints.NotBlank(message = "tone must not be blank") String tone,
        String frequency,
        String volume)
    {
    }

    private static final Logger mLog = LoggerFactory.getLogger(AudioController.class);
    private static final MediaType AUDIO_MPEG = MediaType.valueOf("audio/mpeg");
    /** Maximum number of concurrent audio stream writer threads. */
    private static final int MAX_STREAM_THREADS = 20;

    private final AudioService mAudioService;
    private final WebAudioService mWebAudioService;
    private final MutationRateLimiter mMutationRateLimiter;
    private final ExecutorService mStreamExecutor = new ThreadPoolExecutor(
            0, MAX_STREAM_THREADS,
            60L, TimeUnit.SECONDS,
            new SynchronousQueue<>(),
            r -> {
                Thread t = new Thread(r);
                t.setName("audio-stream-" + Integer.toHexString(System.identityHashCode(t)));
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.AbortPolicy());

    public AudioController(AudioService audioService, WebAudioService webAudioService,
                            MutationRateLimiter mutationRateLimiter)
    {
        mAudioService = Objects.requireNonNull(audioService, "audioService must not be null");
        mWebAudioService = Objects.requireNonNull(webAudioService, "webAudioService must not be null");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter must not be null");
    }

    @PreDestroy
    public void destroy()
    {
        mStreamExecutor.shutdown();
        try
        {
            if(!mStreamExecutor.awaitTermination(5, TimeUnit.SECONDS))
            {
                mStreamExecutor.shutdownNow();
            }
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            mStreamExecutor.shutdownNow();
        }
    }

    // ── Streaming ─────────────────────────────────────────────────────────────

    /**
     * Streams all decoded audio from every active channel as a continuous chunked MP3 response.
     */
    @GetMapping(value = "/stream/all", produces = "audio/mpeg")
    public ResponseEntity<ResponseBodyEmitter> streamAll()
    {
        return buildStreamingBody(null);
    }

    /**
     * Streams decoded audio for the given channel UUID as a continuous chunked MP3 response.
     */
    @GetMapping(value = "/stream/{channelUuid}", produces = "audio/mpeg")
    public ResponseEntity<ResponseBodyEmitter> streamChannel(@PathVariable String channelUuid)
    {
        return buildStreamingBody(channelUuid);
    }

    private ResponseEntity<ResponseBodyEmitter> buildStreamingBody(String channelUuid)
    {
        ResponseBodyEmitter emitter = new ResponseBodyEmitter(0L);
        AtomicBoolean cleanedUp = new AtomicBoolean(false);
        AtomicReference<StreamConsumer> consumerRef = new AtomicReference<>();

        Runnable cleanup = () -> {
            if(cleanedUp.compareAndSet(false, true))
            {
                StreamConsumer consumer = consumerRef.get();
                if(consumer != null)
                {
                    mWebAudioService.unregisterStream(consumer);
                }
            }
        };

        emitter.onCompletion(cleanup);
        emitter.onTimeout(() -> {
            cleanup.run();
            emitter.complete();
        });
        emitter.onError(error -> cleanup.run());

        final StreamConsumer consumer;
        try
        {
            consumer = mWebAudioService.registerStream(channelUuid);
            consumerRef.set(consumer);
        }
        catch(Exception e)
        {
            cleanup.run();
            mLog.warn("Unable to register audio stream consumer: channelUuid={}", channelUuid, e);
            emitter.complete();
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }

        Runnable streamTask = () -> {
            try
            {
                while(!consumer.isClosed())
                {
                    byte[] chunk = consumer.getQueue().poll(1L, TimeUnit.SECONDS);
                    if(chunk != null && chunk.length > 0)
                    {
                        emitter.send(chunk, AUDIO_MPEG);
                    }
                }

                // Flush any chunks queued just before close so callers receive final frames.
                byte[] remaining;
                while((remaining = consumer.getQueue().poll()) != null)
                {
                    if(remaining.length > 0)
                    {
                        emitter.send(remaining, AUDIO_MPEG);
                    }
                }
            }
            catch(IOException e)
            {
                mLog.debug("Audio stream client disconnected: channelUuid={}", channelUuid);
            }
            catch(IllegalStateException e)
            {
                mLog.debug("Audio stream emitter closed: channelUuid={}", channelUuid);
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }
            finally
            {
                cleanup.run();
                try
                {
                    emitter.complete();
                }
                catch(IllegalStateException ignored)
                {
                    // Emitter already completed by the container callback.
                }
            }
        };

        try
        {
            mStreamExecutor.submit(streamTask);
        }
        catch(RejectedExecutionException e)
        {
            mLog.warn("Audio stream rejected: executor saturated, returning 503: channelUuid={}", channelUuid);
            cleanup.run();
            emitter.complete();
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, AUDIO_MPEG.toString())
                .body(emitter);
    }

    // ── Device management ─────────────────────────────────────────────────────

    /**
     * Returns all available Java Sound audio output devices.
     */
    @GetMapping("/devices")
    public List<AudioDeviceDTO> getDevices()
    {
        return mAudioService.getDevices();
    }

    /**
     * Returns the currently configured audio output device, or 404 when none is configured.
     */
    @GetMapping("/devices/active")
    public ResponseEntity<AudioDeviceDTO> getActiveDevice()
    {
        return mAudioService.getActiveDevice()
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Changes the active audio output device.
     *
     * @param request JSON object with a {@code name} field matching an entry from
     *             {@code GET /api/v1/audio/devices}
     * @return the newly activated device
     */
    @PutMapping(value = "/devices/active", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AudioDeviceDTO> setActiveDevice(@Valid @RequestBody SetActiveDeviceRequest request,
                                                          HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        return ResponseEntity.ok(mAudioService.setActiveDevice(request.getName()));
    }

    /**
     * Plays a desktop-style test tone via the currently selected audio output device.
     */
    @PostMapping(value = "/test-tone", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> playTestTone(@Valid @RequestBody TestToneRequest request,
                                             HttpServletRequest servletRequest)
    {
        if(!mMutationRateLimiter.tryAcquire(servletRequest))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        mAudioService.playTestTone(request.tone(), request.frequency(), request.volume());
        return ResponseEntity.accepted().build();
    }
}
