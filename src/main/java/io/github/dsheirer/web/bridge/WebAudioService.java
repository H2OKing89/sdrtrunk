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

import io.github.dsheirer.audio.AudioSegment;
import io.github.dsheirer.audio.convert.InputAudioFormat;
import io.github.dsheirer.audio.convert.MP3AudioConverter;
import io.github.dsheirer.audio.convert.MP3Setting;
import io.github.dsheirer.controller.channel.Channel;
import io.github.dsheirer.controller.channel.ChannelEvent;
import io.github.dsheirer.controller.channel.ChannelProcessingManager;
import io.github.dsheirer.module.ProcessingChain;
import io.github.dsheirer.preference.UserPreferences;
import io.github.dsheirer.sample.Listener;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bridge service that receives decoded audio segments from all active processing chains and
 * streams them as chunked HTTP MP3 audio to registered web clients.
 *
 * <p>Per-channel audio is supported by registering a channel-aware wrapper listener on each
 * {@link ProcessingChain} using the same {@code syncProcessingChainListeners()} pattern as
 * {@link WebEventBridgeService}.
 *
 * <p>Each stream consumer ({@link StreamConsumer}) has a bounded queue that the
 * {@link io.github.dsheirer.web.controller.AudioController} drains from an async HTTP response
 * writer.
 *
 * <p>Audio segments are processed only after they are marked complete (all PCM buffers present).
 * A 5-second silent MP3 keepalive is written to every idle consumer so that the browser's
 * {@code <audio>} element does not time out the connection between calls.
 *
 * <p>A 30-second orphan audit logs any consumer that has not been drained in over 60 seconds.
 */
public class WebAudioService
{
    private static final Logger mLog = LoggerFactory.getLogger(WebAudioService.class);
    private static final int MAX_DRAIN_ITERATIONS = 1024;

    /** Bounded pending-segment queue capacity before oldest entries are dropped. */
    private static final int INCOMING_QUEUE_CAPACITY = 512;

    /** Bounded queue capacity per consumer — older chunks are dropped when a writer falls behind. */
    private static final int CONSUMER_QUEUE_CAPACITY = 200;

    /** Keepalive is sent when no audio has been offered to a consumer for this many ms. */
    private static final long KEEPALIVE_IDLE_THRESHOLD_MS = 4_000L;

    /** Consumers with no activity for this many ms are flagged as potential orphans. */
    private static final long ORPHAN_THRESHOLD_MS = 60_000L;

    /** Pending segments that have not completed within this many ms are considered stale and evicted. */
    private static final long STALE_PENDING_THRESHOLD_MS = 30_000L;

    private final ChannelProcessingManager mChannelProcessingManager;
    private final UserPreferences mUserPreferences;

    /** Per-chain registration: chain → (channel, per-chain audio listener). */
    private final Map<ProcessingChain, ChainRegistration> mChainRegistrations = new IdentityHashMap<>();

    /** All registered HTTP stream consumers. */
    private final CopyOnWriteArrayList<StreamConsumer> mConsumers = new CopyOnWriteArrayList<>();

    /**
     * Incoming segments from audio source threads; drained to {@link #mPending} by the single
     * scheduler thread so that {@link #mPending} need not be thread-safe.
     */
    private final LinkedBlockingDeque<PendingAudioSegment> mIncoming =
            new LinkedBlockingDeque<>(INCOMING_QUEUE_CAPACITY);

    /**
     * Segments received but not yet complete — checked on each scheduler tick.
     *
     * <p>Threading invariant: this list is intentionally non-thread-safe and must only be
     * accessed by the single scheduler thread in {@link #processAudioSegments()} (and during
     * shutdown after the scheduler has stopped). New work arrives on producer threads via
     * {@link #mIncoming}, then gets drained here; stale entries are evicted when they exceed
     * {@link #STALE_PENDING_THRESHOLD_MS}.
     */
    private final List<PendingAudioSegment> mPending = new ArrayList<>();

    /** Cached ~0.5 s silent MP3 keepalive payloads keyed by MP3 setting. */
    private final Map<MP3Setting, byte[]> mSilentMp3BySetting = new ConcurrentHashMap<>();

    private final ScheduledExecutorService mScheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "sdrtrunk-web-audio");
                t.setDaemon(true);
                return t;
            });

    /** Channel-event listener that triggers resync whenever a channel starts or stops. */
    private final Listener<ChannelEvent> mChannelEventListener = event -> syncProcessingChainListeners();

    public WebAudioService(ChannelProcessingManager channelProcessingManager, UserPreferences userPreferences)
    {
        mChannelProcessingManager = channelProcessingManager;
        mUserPreferences = Objects.requireNonNull(userPreferences, "userPreferences");
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    @PostConstruct
    public void start()
    {
        mChannelProcessingManager.addChannelEventListener(mChannelEventListener);
        syncProcessingChainListeners();

        mScheduler.scheduleAtFixedRate(this::processAudioSegments, 0, 100, TimeUnit.MILLISECONDS);
        mScheduler.scheduleAtFixedRate(this::sendKeepalive, 5, 5, TimeUnit.SECONDS);
        mScheduler.scheduleAtFixedRate(this::auditConsumers, 30, 30, TimeUnit.SECONDS);

        mLog.info("WebAudioService started");
    }

    @PreDestroy
    public void stop()
    {
        mChannelProcessingManager.removeChannelEventListener(mChannelEventListener);
        mScheduler.shutdownNow();
        try
        {
            if(!mScheduler.awaitTermination(2, TimeUnit.SECONDS))
            {
                mLog.warn("WebAudioService scheduler did not terminate within 2 seconds");
            }
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
        detachAllChainListeners();

        drainQueuedSegments();

        // Close all active consumers so their servlet threads exit cleanly.
        for(StreamConsumer consumer : mConsumers)
        {
            consumer.close();
        }
        mConsumers.clear();
        mLog.info("WebAudioService stopped");
    }

    private void drainQueuedSegments()
    {
        PendingAudioSegment pendingAudioSegment;

        for(int iteration = 0; iteration < MAX_DRAIN_ITERATIONS; iteration++)
        {
            while((pendingAudioSegment = pollIncoming()) != null)
            {
                pendingAudioSegment.segment().decrementConsumerCount();
            }

            if(!mPending.isEmpty())
            {
                for(PendingAudioSegment pending : mPending)
                {
                    pending.segment().decrementConsumerCount();
                }
                mPending.clear();
            }

            if(isIncomingEmpty() && mPending.isEmpty())
            {
                return;
            }
        }

        if(!isIncomingEmpty() || !mPending.isEmpty())
        {
            mLog.warn("WebAudioService: drainQueuedSegments exceeded {} iterations during shutdown; force-clearing remaining queued audio segments",
                    MAX_DRAIN_ITERATIONS);

            while((pendingAudioSegment = pollIncoming()) != null)
            {
                pendingAudioSegment.segment().decrementConsumerCount();
            }

            if(!mPending.isEmpty())
            {
                for(PendingAudioSegment pending : mPending)
                {
                    pending.segment().decrementConsumerCount();
                }
                mPending.clear();
            }
        }
    }

    // ── Consumer registration ─────────────────────────────────────────────────

    /**
     * Registers a new HTTP stream consumer for the specified channel UUID.
     *
     * @param channelUuid the UUID of the channel to stream, or {@code null} to receive audio from
     *                    all active channels
     * @return a new {@link StreamConsumer} whose queue the caller must drain until closed
     */
    public StreamConsumer registerStream(String channelUuid)
    {
        StreamConsumer consumer = new StreamConsumer(channelUuid);
        mConsumers.add(consumer);
        mLog.debug("WebAudioService: registered stream consumer id={} channelUuid={}", consumer.getId(), channelUuid);
        return consumer;
    }

    /**
     * Unregisters and closes the given consumer.
     */
    public void unregisterStream(StreamConsumer consumer)
    {
        if(consumer == null)
        {
            return;
        }

        consumer.close();

        if(mConsumers.remove(consumer))
        {
            mLog.debug("WebAudioService: unregistered stream consumer id={}", consumer.getId());
        }
        else
        {
            mLog.debug("WebAudioService: stream consumer id={} was already unregistered", consumer.getId());
        }
    }

    // ── Per-chain audio listener management ──────────────────────────────────

    private void syncProcessingChainListeners()
    {
        Map<Channel, ProcessingChain> snapshot = mChannelProcessingManager.getProcessingChainsSnapshot();
        Map<ProcessingChain, Channel> channelByChain = new IdentityHashMap<>();
        snapshot.forEach((channel, chain) -> channelByChain.put(chain, channel));

        synchronized(mChainRegistrations)
        {
            // Detach listeners for chains that are no longer active.
            for(Iterator<Map.Entry<ProcessingChain, ChainRegistration>> it =
                    mChainRegistrations.entrySet().iterator(); it.hasNext(); )
            {
                Map.Entry<ProcessingChain, ChainRegistration> entry = it.next();
                ProcessingChain chain = entry.getKey();
                ChainRegistration reg = entry.getValue();
                Channel currentChannel = channelByChain.get(chain);

                if(currentChannel == null || currentChannel != reg.channel())
                {
                    chain.removeAudioSegmentListener(reg.listener());
                    it.remove();
                }
            }

            // Attach listeners for new active chains.
            for(Map.Entry<ProcessingChain, Channel> entry : channelByChain.entrySet())
            {
                ProcessingChain chain = entry.getKey();
                Channel channel = entry.getValue();

                if(!mChainRegistrations.containsKey(chain))
                {
                    String uuid = channel.getUuid();
                    Listener<AudioSegment> listener = segment -> receiveFromChannel(uuid, segment);
                    chain.addAudioSegmentListener(listener);
                    mChainRegistrations.put(chain, new ChainRegistration(channel, listener));
                }
            }
        }
    }

    private void detachAllChainListeners()
    {
        synchronized(mChainRegistrations)
        {
            for(Map.Entry<ProcessingChain, ChainRegistration> entry : mChainRegistrations.entrySet())
            {
                entry.getKey().removeAudioSegmentListener(entry.getValue().listener());
            }
            mChainRegistrations.clear();
        }
    }

    // ── Audio ingestion ───────────────────────────────────────────────────────

    /**
     * Called by per-chain listener lambdas on the audio-source thread.  Only enqueues
     * segments that have at least one interested consumer to avoid unnecessary encoding.
     */
    private void receiveFromChannel(String channelUuid, AudioSegment segment)
    {
        boolean hasConsumer = false;
        for(StreamConsumer consumer : mConsumers)
        {
            if(!consumer.isClosed() && (consumer.getChannelUuid() == null || consumer.getChannelUuid().equals(channelUuid)))
            {
                hasConsumer = true;
                break;
            }
        }

        if(!hasConsumer)
        {
            segment.decrementConsumerCount();
            return;
        }

        enqueueIncoming(new PendingAudioSegment(channelUuid, segment));
    }

    // ── Scheduled tasks ───────────────────────────────────────────────────────

    /**
     * Runs every 100 ms on the single scheduler thread.
     *
     * <p>All reads/writes to {@link #mPending} happen here after draining {@link #mIncoming}.
     * Any future scheduling changes must preserve this single-thread access model.
     */
    private void processAudioSegments()
    {
        try
        {
            mIncoming.drainTo(mPending);

            Iterator<PendingAudioSegment> it = mPending.iterator();
            while(it.hasNext())
            {
                PendingAudioSegment ps = it.next();
                AudioSegment segment = ps.segment();

                if(segment.isDuplicate())
                {
                    it.remove();
                    segment.decrementConsumerCount();
                }
                else if(segment.completeProperty().get())
                {
                    it.remove();
                    encodeAndDistribute(ps.channelUuid(), segment);
                }
                else if(System.currentTimeMillis() - ps.getEnqueuedAtMillis() > STALE_PENDING_THRESHOLD_MS)
                {
                    it.remove();
                    segment.decrementConsumerCount();
                    mLog.warn("WebAudioService: evicted stale pending segment for channel {} (pending >{}ms)",
                            ps.channelUuid(), STALE_PENDING_THRESHOLD_MS);
                }
                // else: not yet complete — leave in mPending for the next tick
            }
        }
        catch(Throwable t)
        {
            mLog.error("WebAudioService: unexpected error in processAudioSegments — scheduler task continues", t);
        }
    }

    /** Sends a pre-computed silent MP3 chunk to any consumer idle for > 4 seconds. */
    private void sendKeepalive()
    {
        try
        {
            long now = System.currentTimeMillis();
            byte[] silentMp3 = getSilentMp3(mUserPreferences.getMP3Preference().getMP3Setting());

            for(StreamConsumer consumer : mConsumers)
            {
                if(!consumer.isClosed() && (now - consumer.getLastActivityMs()) > KEEPALIVE_IDLE_THRESHOLD_MS)
                {
                    consumer.offer(silentMp3);
                }
            }
        }
        catch(Throwable t)
        {
            mLog.error("WebAudioService: unexpected error in sendKeepalive — scheduler task continues", t);
        }
    }

    /** Logs a warning for any consumer that has not been drained in over 60 seconds. */
    private void auditConsumers()
    {
        try
        {
            long now = System.currentTimeMillis();
            int orphanCount = 0;

            for(StreamConsumer consumer : mConsumers)
            {
                long idleMs = now - consumer.getLastActivityMs();
                if(idleMs > ORPHAN_THRESHOLD_MS)
                {
                    orphanCount++;
                    mLog.warn("WebAudioService orphan candidate: id={} channelUuid={} idleSeconds={}",
                            consumer.getId(), consumer.getChannelUuid(), idleMs / 1_000);
                }
            }

            mLog.debug("WebAudioService consumer audit: total={} orphanCandidates={}", mConsumers.size(), orphanCount);
        }
        catch(Throwable t)
        {
            mLog.error("WebAudioService: unexpected error in auditConsumers — scheduler task continues", t);
        }
    }

    // ── MP3 encoding ──────────────────────────────────────────────────────────

    private void encodeAndDistribute(String channelUuid, AudioSegment segment)
    {
        List<StreamConsumer> targets = mConsumers.stream()
                .filter(c -> !c.isClosed())
                .filter(c -> c.getChannelUuid() == null || c.getChannelUuid().equals(channelUuid))
                .toList();

        if(targets.isEmpty() || !segment.hasAudio())
        {
            segment.decrementConsumerCount();
            return;
        }

        try
        {
            MP3Setting mp3Setting = mUserPreferences.getMP3Preference().getMP3Setting();
            List<byte[]> frames = encodeMp3(mp3Setting, new ArrayList<>(segment.getAudioBuffers()));

            if(frames.isEmpty())
            {
                segment.decrementConsumerCount();
                return;
            }

            byte[] mp3Data = concatenate(frames);

            for(StreamConsumer consumer : targets)
            {
                consumer.offer(mp3Data);
            }
        }
        catch(Exception e)
        {
            mLog.warn("WebAudioService: error encoding audio segment for channel {}", channelUuid, e);
        }
        finally
        {
            segment.decrementConsumerCount();
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private List<byte[]> encodeMp3(MP3Setting mp3Setting, List<float[]> audioBuffers)
    {
        // A fresh encoder is required per segment: flush() finalises the LAME bitstream and
        // subsequent convert() calls on the same instance produce corrupt output.
        MP3AudioConverter encoder = new MP3AudioConverter(InputAudioFormat.SR_8000, mp3Setting, false);
        List<byte[]> frames = encoder.convert(audioBuffers);
        frames.addAll(encoder.flush());
        return frames;
    }

    private byte[] getSilentMp3(MP3Setting mp3Setting)
    {
        return mSilentMp3BySetting.computeIfAbsent(mp3Setting, this::generateSilentMp3);
    }

    private void enqueueIncoming(PendingAudioSegment pendingAudioSegment)
    {
        PendingAudioSegment dropped = null;
        boolean enqueued;

        enqueued = mIncoming.offerLast(pendingAudioSegment);

        if(!enqueued)
        {
            dropped = mIncoming.pollFirst();
            enqueued = mIncoming.offerLast(pendingAudioSegment);
        }

        if(dropped != null)
        {
            dropped.segment().decrementConsumerCount();
            mLog.debug("WebAudioService: incoming queue full, dropped oldest pending segment for channel {}",
                    dropped.channelUuid());
        }

        if(!enqueued)
        {
            pendingAudioSegment.segment().decrementConsumerCount();
            mLog.warn("WebAudioService: unable to enqueue pending audio segment for channel {}",
                    pendingAudioSegment.channelUuid());
        }
    }

    private PendingAudioSegment pollIncoming()
    {
        return mIncoming.pollFirst();
    }

    private boolean isIncomingEmpty()
    {
        return mIncoming.isEmpty();
    }

    private static byte[] concatenate(List<byte[]> frames)
    {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        for(byte[] frame : frames)
        {
            try
            {
                baos.write(frame);
            }
            catch(IOException e)
            {
                // ByteArrayOutputStream never throws
            }
        }
        return baos.toByteArray();
    }

    /**
     * Generates approximately 0.5 seconds of silent MP3 audio for use as a keepalive payload,
     * using the currently configured MP3 setting.
     */
    private byte[] generateSilentMp3(MP3Setting mp3Setting)
    {
        try
        {
            float[] silence = new float[4_000]; // 0.5 s @ 8 kHz
            List<byte[]> frames = encodeMp3(mp3Setting, List.of(silence));
            return concatenate(frames);
        }
        catch(Exception e)
        {
            mLog.warn("WebAudioService: failed to generate silent MP3 keepalive — returning empty array", e);
            return new byte[0];
        }
    }

    // ── Inner types ───────────────────────────────────────────────────────────

    /**
     * A pending (not-yet-complete) audio segment together with the UUID of the channel it
     * originated from and the time it was enqueued.
     */
    private static final class PendingAudioSegment
    {
        private final String mChannelUuid;
        private final AudioSegment mSegment;
        private final long mEnqueuedAtMillis;

        PendingAudioSegment(String channelUuid, AudioSegment segment)
        {
            mChannelUuid = channelUuid;
            mSegment = segment;
            mEnqueuedAtMillis = System.currentTimeMillis();
        }

        String channelUuid() { return mChannelUuid; }
        AudioSegment segment() { return mSegment; }
        long getEnqueuedAtMillis() { return mEnqueuedAtMillis; }
    }

    /**
     * Per-chain registration: the originating channel and the listener lambda attached to the chain.
     */
    private record ChainRegistration(Channel channel, Listener<AudioSegment> listener) {}

    /**
     * Represents a single HTTP streaming client.  The controller writes chunks by calling
     * {@link #getQueue()} polling; the audio service writes audio data by calling {@link #offer}.
     */
    public static class StreamConsumer
    {
        private final String mId = UUID.randomUUID().toString();
        private final String mChannelUuid; // null = "all channels"
        private final LinkedBlockingQueue<byte[]> mQueue = new LinkedBlockingQueue<>(CONSUMER_QUEUE_CAPACITY);
        private volatile long mLastActivityMs = System.currentTimeMillis();
        private volatile boolean mClosed = false;

        StreamConsumer(String channelUuid)
        {
            mChannelUuid = channelUuid;
        }

        public String getId()
        {
            return mId;
        }

        public String getChannelUuid()
        {
            return mChannelUuid;
        }

        public LinkedBlockingQueue<byte[]> getQueue()
        {
            return mQueue;
        }

        public long getLastActivityMs()
        {
            return mLastActivityMs;
        }

        public boolean isClosed()
        {
            return mClosed;
        }

        /**
         * Non-blocking offer.  Drops the chunk if the queue is full (writer back-pressure) and
         * logs a debug message with remaining capacity so the operator can tune queue sizing.
         */
        void offer(byte[] data)
        {
            if(!mClosed && data != null && data.length > 0)
            {
                if(mQueue.offer(data))
                {
                    mLastActivityMs = System.currentTimeMillis();
                }
                else
                {
                    WebAudioService.mLog.debug(
                            "WebAudioService: dropped audio packet for consumer id={} remainingCapacity={} lastActivityMs={}",
                            mId, mQueue.remainingCapacity(), mLastActivityMs);
                }
            }
        }

        /**
         * Marks this consumer as closed and inserts a zero-length sentinel so any thread blocked
         * in {@link java.util.concurrent.LinkedBlockingQueue#poll} wakes up promptly.
         */
        void close()
        {
            mClosed = true;
            mQueue.offer(new byte[0]); // sentinel to unblock polling thread
        }
    }
}
