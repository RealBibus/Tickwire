package tickwirecore.voice;

import java.util.Map;
import java.util.TreeMap;

/**
 * Reorder and playout buffer for one remote speaker.
 *
 * <p>The mixer calls {@link #poll(long)} exactly once per frame and expects exactly one frame
 * worth of audio back. The buffer therefore never leaves a hole in the speaker stream:
 * a missing packet is concealed by repeating the last played frame with a fade, and the
 * playout clock keeps running. When the link keeps underrunning, the target depth grows by
 * one frame so the next burst starts with a deeper cushion.</p>
 *
 * <p>Latency is bounded from above too: while the queue is at its capacity the newest frames
 * are dropped instead of the oldest ones, so the audio that is already queued still plays
 * back-to-back without a skip.</p>
 */
public final class VoiceJitterBuffer {

    /** A stream that has been silent for this long resets its playout clock. */
    private static final long IDLE_RESET_NANOS = 500_000_000L;
    /** Consecutive conceals before the adaptive target grows. */
    private static final int REBUFFER_AFTER = 3;
    /** Stable time after which an adaptive target shrinks by one frame. */
    private static final long SHRINK_AFTER_NANOS = 8_000_000_000L;
    /** Frames kept above the target before the newest arrivals are dropped. */
    private static final int HEADROOM = 3;

    private final VoiceConfig config;
    private final TreeMap<Long, short[]> frames = new TreeMap<>();

    private int targetFrames;
    private long lastExtended = -1;
    private long expected = -1;
    private long lastPushNanos;
    private long lastPollNanos;
    private boolean playing;
    private boolean rebuffering;
    private int misses;

    private short[] lastFrame;
    private float concealGain = 1f;
    private long lastUnderrunNanos;
    private long lastShrinkNanos;

    private long received;
    private long played;
    private long dropped;
    private long late;
    private long duplicates;
    private long reordered;
    private long concealed;
    private long underruns;

    public VoiceJitterBuffer(VoiceConfig config) {
        this.config = config == null ? VoiceConfig.DEFAULT : config;
        this.targetFrames = this.config.jitterTargetFrames();
    }

    public synchronized boolean push(int sequence, short[] pcm, long nowNanos) {
        if (pcm == null || pcm.length == 0) return false;
        if (pcm.length * 2 > config.maxPacketBytes()) {
            dropped++;
            return false;
        }
        received++;
        long ext = extend(sequence);
        if (frames.containsKey(ext)) {
            duplicates++;
            return false;
        }
        if (ext < expected) {
            late++;
            return false;
        }
        if (expected >= 0 && ext > expected) reordered++;
        int capacity = Math.min(config.jitterMaxFrames(), targetFrames + HEADROOM);
        while (frames.size() >= capacity) {
            Long oldest = frames.firstKey();
            if (oldest == null || ext <= oldest) {
                dropped++;
                return false;
            }
            frames.pollFirstEntry();
            dropped++;
        }
        frames.put(ext, pcm);
        lastPushNanos = nowNanos;
        shrinkTarget(nowNanos);
        return true;
    }

    /**
     * Mixes one frame. Returns {@code null} only before startup or after the stream has been
     * idle long enough to reset; while flowing it always returns real or concealed audio so
     * the mixer never inserts a timing hole.
     */
    public synchronized short[] poll(long nowNanos) {
        if (lastPushNanos <= 0 || nowNanos - lastPushNanos > IDLE_RESET_NANOS) {
            if (playing || frames.size() > 0) resetForIdle();
            lastPollNanos = nowNanos;
            return null;
        }
        if (!playing) {
            if (frames.size() < targetFrames) {
                lastPollNanos = nowNanos;
                return null;
            }
            playing = true;
            rebuffering = false;
            misses = 0;
        }
        if (expected >= 0) {
            Map.Entry<Long, short[]> stale = frames.firstEntry();
            while (stale != null && stale.getKey() < expected) {
                frames.pollFirstEntry();
                late++;
                stale = frames.firstEntry();
            }
        }
        if (frames.isEmpty()) {
            lastPollNanos = nowNanos;
            underruns++;
            misses++;
            rebuffering = true;
            if (misses >= REBUFFER_AFTER) {
                misses = 0;
                raiseTarget(nowNanos);
            }
            return conceal();
        }
        if (rebuffering && frames.size() < Math.max(1, targetFrames - 1)) {
            lastPollNanos = nowNanos;
            return conceal();
        }

        Map.Entry<Long, short[]> first = frames.firstEntry();
        long ext = first.getKey();
        if (expected >= 0 && ext > expected) {
            long missing = ext - expected;
            if (missing > config.jitterMaxFrames()) {
                expected = ext;
            } else {
                expected++;
                concealed++;
                lastPollNanos = nowNanos;
                return conceal();
            }
        }
        frames.pollFirstEntry();
        expected = ext + 1;
        played++;
        misses = 0;
        rebuffering = false;
        lastFrame = first.getValue();
        concealGain = 1f;
        lastPollNanos = nowNanos;
        return first.getValue();
    }

    private short[] conceal() {
        int n = config.frameSamples();
        short[] out = new short[n];
        if (lastFrame != null && concealGain > 0.02f) {
            int m = Math.min(n, lastFrame.length);
            for (int i = 0; i < m; i++) {
                out[i] = (short) (lastFrame[i] * concealGain);
            }
        }
        concealGain *= 0.82f;
        return out;
    }

    private void raiseTarget(long nowNanos) {
        lastUnderrunNanos = nowNanos;
        if (!config.adaptiveJitter()) return;
        if (targetFrames < config.jitterMaxFrames()) targetFrames++;
    }

    private void shrinkTarget(long nowNanos) {
        if (!config.adaptiveJitter()) {
            targetFrames = config.jitterTargetFrames();
            return;
        }
        int base = config.jitterTargetFrames();
        if (targetFrames <= base) return;
        if (nowNanos - lastUnderrunNanos < SHRINK_AFTER_NANOS) return;
        if (nowNanos - lastShrinkNanos < SHRINK_AFTER_NANOS) return;
        targetFrames--;
        lastShrinkNanos = nowNanos;
    }

    private long extend(int sequence) {
        if (lastExtended < 0) {
            lastExtended = sequence;
            return sequence;
        }
        long base = lastExtended & ~0xffffL;
        long candidate = base | (sequence & 0xffffL);
        if (candidate < lastExtended - 32768L) candidate += 65536L;
        else if (candidate > lastExtended + 32768L) candidate -= 65536L;
        if (candidate > lastExtended) lastExtended = candidate;
        return candidate;
    }

    public synchronized boolean active(long nowNanos) {
        return lastPushNanos > 0 && nowNanos - lastPushNanos < 400_000_000L;
    }

    public synchronized int queued() {
        return frames.size();
    }

    public synchronized int targetFrames() {
        return targetFrames;
    }

    public synchronized long received() {
        return received;
    }

    public synchronized long played() {
        return played;
    }

    public synchronized long dropped() {
        return dropped;
    }

    public synchronized long late() {
        return late;
    }

    public synchronized long duplicates() {
        return duplicates;
    }

    public synchronized long reordered() {
        return reordered;
    }

    public synchronized long concealed() {
        return concealed;
    }

    public synchronized long underruns() {
        return underruns;
    }

    private void resetForIdle() {
        frames.clear();
        lastExtended = -1;
        expected = -1;
        playing = false;
        rebuffering = false;
        misses = 0;
        lastFrame = null;
        concealGain = 1f;
        targetFrames = config.jitterTargetFrames();
    }

    public synchronized void reset() {
        frames.clear();
        lastExtended = -1;
        expected = -1;
        playing = false;
        rebuffering = false;
        misses = 0;
        lastPushNanos = 0;
        lastPollNanos = 0;
        lastFrame = null;
        concealGain = 1f;
        lastUnderrunNanos = 0;
        lastShrinkNanos = 0;
        targetFrames = config.jitterTargetFrames();
        received = 0;
        played = 0;
        dropped = 0;
        late = 0;
        duplicates = 0;
        reordered = 0;
        concealed = 0;
        underruns = 0;
    }
}
