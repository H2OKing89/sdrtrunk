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

import io.github.dsheirer.buffer.INativeBuffer;
import io.github.dsheirer.source.tuner.Tuner;
import io.github.dsheirer.source.tuner.TunerController;
import io.github.dsheirer.source.tuner.manager.DiscoveredTuner;
import io.github.dsheirer.source.tuner.ui.DiscoveredTunerModel;
import io.github.dsheirer.source.tuner.manager.TunerManager;
import io.github.dsheirer.spectrum.ComplexDftProcessor;
import io.github.dsheirer.spectrum.DFTResultsListener;
import io.github.dsheirer.spectrum.DFTSize;
import io.github.dsheirer.spectrum.converter.ComplexDecibelConverter;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

/**
 * Binary WebSocket bridge that streams FFT spectrum frames to connected browser clients.
 *
 * <p>Clients connect to {@code /ws/spectrum?tunerId=<id>}. On connection the service looks up
 * the named tuner (or falls back to the first available tuner when the parameter is absent),
 * attaches a {@link ComplexDftProcessor} and {@link ComplexDecibelConverter} to it (shared
 * across all sessions watching the same tuner), and starts dispatching binary frames at the
 * default 20 fps frame rate.
 *
 * <p>Binary frame layout (big-endian):
 * <pre>
 *   Bytes  0- 7  int64   center frequency, Hz
 *   Bytes  8-11  float32 sample rate, Hz
 *   Bytes 12-13  uint16  bin count  (= DFTSize / 2)
 *   Bytes 14+    float32 × binCount dB values  (range −196 … 0 dB, DC-centred)
 * </pre>
 *
 * <p>When the last session for a tuner disconnects the processor is detached and disposed.
 */
public class WebSpectralService extends AbstractWebSocketHandler
{
    private static final Logger LOGGER = LoggerFactory.getLogger(WebSpectralService.class);

    /** Default DFT size — matches the Swing spectral display default. */
    private static final DFTSize DEFAULT_DFT_SIZE = DFTSize.FFT04096;

    /** Default frame rate in frames per second. */
    private static final int DEFAULT_FRAME_RATE = 20;

    /** Binary frame header size in bytes (int64 + float32 + uint16). */
    private static final int FRAME_HEADER_BYTES = 14;

    /** Maximum FFT bin count representable by the uint16 frame header field. */
    private static final int MAX_HEADER_BIN_COUNT = 0xFFFF;

    private final DiscoveredTunerModel mDiscoveredTunerModel;

    /** Active per-tuner sessions, keyed by tunerId. */
    private final Map<String, TunerSessionGroup> mGroups = new ConcurrentHashMap<>();

    /** Reverse map: session → tunerId, used during close/error to find the group quickly. */
    private final Map<String, String> mSessionToTunerId = new ConcurrentHashMap<>();

    /** Executor used for non-blocking WebSocket sends — bounded to avoid unbounded backlog under slow clients. */
    private final ThreadPoolExecutor mSendExecutor = new ThreadPoolExecutor(
            2,
            2,
            30L,
            TimeUnit.SECONDS,
            new LinkedBlockingDeque<>(512),
            r -> {
                Thread t = new Thread(r, "web-spectrum-send");
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.AbortPolicy());

    public WebSpectralService(TunerManager tunerManager)
    {
        mDiscoveredTunerModel = tunerManager.getDiscoveredTunerModel();
    }

    /** Returns the DFT size used for all spectrum sessions. */
    public DFTSize getDftSize()
    {
        return DEFAULT_DFT_SIZE;
    }

    /** Returns the frame rate in frames-per-second used for all spectrum sessions. */
    public int getFrameRate()
    {
        return DEFAULT_FRAME_RATE;
    }

    static BinaryMessage buildSpectrumFrame(long centerHz, float sampleRate, float[] results)
    {
        Objects.requireNonNull(results, "results must not be null");

        int binCount = results.length;

        if(binCount > MAX_HEADER_BIN_COUNT)
        {
            throw new IllegalArgumentException("Spectrum bin count " + binCount +
                    " exceeds uint16 header capacity of " + MAX_HEADER_BIN_COUNT);
        }

        int totalBytes = FRAME_HEADER_BYTES + binCount * Float.BYTES;
        ByteBuffer buf = ByteBuffer.allocate(totalBytes).order(ByteOrder.BIG_ENDIAN);
        buf.putLong(centerHz);
        buf.putFloat(sampleRate);
        buf.putChar((char)binCount); // uint16 bin count encoded as Java char (16-bit unsigned, BIG_ENDIAN)

        for(float db : results)
        {
            buf.putFloat(db);
        }

        buf.flip();
        return new BinaryMessage(buf);
    }

    // ── WebSocketHandler ─────────────────────────────────────────────────────

    @Override
    public void afterConnectionEstablished(@NonNull WebSocketSession session) throws Exception
    {
        String tunerId = resolveTunerId(session.getUri());

        if(tunerId == null)
        {
            LOGGER.warn("Spectrum WebSocket: no tuners available — closing session {}", session.getId());
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("No tuners available"));
            return;
        }

        Tuner tuner = getTuner(tunerId);
        if(tuner == null)
        {
            LOGGER.warn("Spectrum WebSocket: tuner '{}' not found — closing session {}", tunerId, session.getId());
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("Tuner not found: " + tunerId));
            return;
        }

        mSessionToTunerId.put(session.getId(), tunerId);
        TunerSessionGroup joined = mGroups.compute(tunerId, (id, existing) -> {
            if(existing != null)
            {
                existing.addSession(session);
                return existing;
            }

            Tuner groupTuner = getTuner(id);
            if(groupTuner == null)
            {
                return null;
            }
            TunerSessionGroup created = new TunerSessionGroup(id, groupTuner);
            created.start();
            created.addSession(session);
            return created;
        });

        if(joined == null)
        {
            LOGGER.warn("Spectrum WebSocket: tuner '{}' disappeared before group creation — closing session {}", tunerId, session.getId());
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("Tuner not found: " + tunerId));
            return;
        }

        LOGGER.debug("Spectrum WebSocket: session {} joined tuner '{}' ({} total)",
                session.getId(), tunerId, joined.sessionCount());
    }

    @Override
    public void afterConnectionClosed(@NonNull WebSocketSession session, @NonNull CloseStatus status)
    {
        removeSession(session);
    }

    @Override
    public void handleTransportError(@NonNull WebSocketSession session, @NonNull Throwable exception)
    {
        LOGGER.debug("Spectrum WebSocket transport error on session {}: {}", session.getId(), exception.getMessage());
        removeSession(session);
    }

    @Override
    public boolean supportsPartialMessages()
    {
        return false;
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    @PreDestroy
    public void destroy()
    {
        mSendExecutor.shutdown();

        try
        {
            if(!mSendExecutor.awaitTermination(3, TimeUnit.SECONDS))
            {
                LOGGER.warn("Spectrum send executor did not terminate cleanly; forcing shutdown");
                mSendExecutor.shutdownNow();
            }
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            LOGGER.warn("Interrupted while waiting for spectrum send executor shutdown", e);
            mSendExecutor.shutdownNow();
        }

        for(TunerSessionGroup group : mGroups.values())
        {
            group.dispose();
        }
        mGroups.clear();
        mSessionToTunerId.clear();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void removeSession(WebSocketSession session)
    {
        String tunerId = mSessionToTunerId.remove(session.getId());
        if(tunerId == null)
        {
            return;
        }

        // Use compute() so the session-count check and optional group removal are atomic.
        TunerSessionGroup[] removed = {null};
        mGroups.compute(tunerId, (id, group) -> {
            if(group == null)
            {
                return null;
            }
            group.removeSession(session);
            if(group.sessionCount() == 0)
            {
                removed[0] = group;
                return null; // removes entry from map
            }
            return group;
        });

        if(removed[0] != null)
        {
            removed[0].dispose();
            LOGGER.debug("Spectrum WebSocket: DFT processor disposed for tuner '{}'", tunerId);
        }
        else
        {
            TunerSessionGroup remaining = mGroups.get(tunerId);
            LOGGER.debug("Spectrum WebSocket: session {} left tuner '{}' ({} remaining)",
                    session.getId(), tunerId, remaining != null ? remaining.sessionCount() : 0);
        }
    }

    /**
     * Extracts the {@code tunerId} query parameter from the WebSocket URI, or returns the ID of
     * the first available tuner when the parameter is absent or blank.
     */
    private String resolveTunerId(URI uri)
    {
        if(uri != null)
        {
            String query = uri.getQuery();
            if(query != null)
            {
                for(String part : query.split("&"))
                {
                    if(part.startsWith("tunerId="))
                    {
                        String id = URLDecoder.decode(part.substring("tunerId=".length()), StandardCharsets.UTF_8);
                        if(!id.isBlank())
                        {
                            return id;
                        }
                    }
                }
            }
        }

        // Fall back to first available tuner
        List<DiscoveredTuner> available =
                mDiscoveredTunerModel.getAvailableTuners();
        if(!available.isEmpty())
        {
            return available.get(0).getId();
        }

        return null;
    }

    private Tuner getTuner(String tunerId)
    {
        DiscoveredTuner discovered =
                mDiscoveredTunerModel.getDiscoveredTuner(tunerId);
        if(discovered != null && discovered.hasTuner())
        {
            return discovered.getTuner();
        }
        return null;
    }

    // ── Inner class ───────────────────────────────────────────────────────────

    /**
     * Holds the {@link ComplexDftProcessor} and its converter for one tuner, and tracks all
     * currently-active WebSocket sessions that are receiving spectrum frames for that tuner.
     */
    private class TunerSessionGroup implements DFTResultsListener
    {
        private final String mTunerId;
        private final Tuner mTuner;
        private final ComplexDftProcessor<INativeBuffer> mProcessor;
        private final ComplexDecibelConverter mConverter;
        private final CopyOnWriteArrayList<WebSocketSession> mSessions = new CopyOnWriteArrayList<>();

        TunerSessionGroup(String tunerId, Tuner tuner)
        {
            mTunerId = tunerId;
            mTuner = tuner;

            mProcessor = new ComplexDftProcessor<>();
            mProcessor.setDFTSize(DEFAULT_DFT_SIZE);
            mProcessor.setFrameRate(DEFAULT_FRAME_RATE);

            mConverter = new ComplexDecibelConverter();
            mConverter.addListener(this);

            mProcessor.addConverter(mConverter);
        }

        void start()
        {
            TunerController controller = mTuner.getTunerController();
            controller.addBufferListener(mProcessor);
            LOGGER.debug("Spectrum WebSocket: DFT processor started for tuner '{}'", mTunerId);
        }

        void stop()
        {
            try
            {
                mTuner.getTunerController().removeBufferListener(mProcessor);
            }
            catch(Exception e)
            {
                LOGGER.debug("Spectrum WebSocket: error removing buffer listener from tuner '{}': {}",
                        mTunerId, e.getMessage());
            }
        }

        void addSession(WebSocketSession session)
        {
            mSessions.add(session);
        }

        void removeSession(WebSocketSession session)
        {
            mSessions.remove(session);
        }

        int sessionCount()
        {
            return mSessions.size();
        }

        void dispose()
        {
            stop();
            mProcessor.dispose();
        }

        @Override
        public void receive(float[] results)
        {
            if(mSessions.isEmpty())
            {
                return;
            }

            // Build the binary frame with current tuner metadata
            TunerController controller = mTuner.getTunerController();
            long centerHz;
            float sampleRate;
            try
            {
                centerHz = controller.getFrequency();
                sampleRate = (float) controller.getSampleRate();
            }
            catch(Exception e)
            {
                LOGGER.debug("Spectrum WebSocket: could not read tuner frequency/sample-rate: {}", e.getMessage());
                return;
            }

            BinaryMessage template = buildSpectrumFrame(centerHz, sampleRate, results);
            java.nio.ByteBuffer payloadBuffer = template.getPayload();
            byte[] payloadBytes = new byte[payloadBuffer.remaining()];
            payloadBuffer.get(payloadBytes);

            for(WebSocketSession session : mSessions)
            {
                if(!session.isOpen())
                {
                    continue;
                }
                // Create a fresh BinaryMessage per session so each task has an independent
                // ByteBuffer state and concurrent sendMessage calls cannot race on shared state.
                final BinaryMessage sessionMessage = new BinaryMessage(payloadBytes);
                try
                {
                    mSendExecutor.execute(() -> {
                        try
                        {
                            synchronized(session)
                            {
                                if(session.isOpen())
                                {
                                    session.sendMessage(sessionMessage);
                                }
                            }
                        }
                        catch(IOException e)
                        {
                            LOGGER.trace("Spectrum WebSocket: send failed on session {} — removing: {}",
                                    session.getId(), e.getMessage());
                            // Removal happens via afterConnectionClosed / handleTransportError
                        }
                    });
                }
                catch(RejectedExecutionException e)
                {
                    LOGGER.trace("Spectrum WebSocket: dropped queued frame for session {} (send executor saturated)",
                            session.getId());
                }
            }
        }
    }
}
