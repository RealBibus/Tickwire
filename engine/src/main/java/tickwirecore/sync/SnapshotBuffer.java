package tickwirecore.sync;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Client-side interpolation buffer for remote entities/world snapshots.
 * Keeps timestamped snapshots and samples at render time = now - delay.
 */
public final class SnapshotBuffer<S> {

    public interface Sample<S> {
        S sample(S from, S to, float alpha);
    }

    public record Frame<S>(Snapshot<S> from, Snapshot<S> to, float alpha, boolean extrapolating) {
        public boolean hasBoth() { return from != null && to != null; }
    }

    private final Deque<Snapshot<S>> buffer = new ArrayDeque<>();
    private final int maxSnapshots;
    private final long interpolationDelayNanos;
    private final long maxExtrapolationNanos;
    private final Sample<S> sampler;

    public SnapshotBuffer(int maxSnapshots, int interpolationDelayMs, int maxExtrapolationMs, Sample<S> sampler) {
        this.maxSnapshots = Math.max(2, maxSnapshots);
        this.interpolationDelayNanos = Math.max(0, interpolationDelayMs) * 1_000_000L;
        this.maxExtrapolationNanos = Math.max(0, maxExtrapolationMs) * 1_000_000L;
        this.sampler = sampler;
    }

    public synchronized void clear() {
        buffer.clear();
    }

    public synchronized int size() {
        return buffer.size();
    }

    public synchronized void push(Snapshot<S> snapshot) {
        if (snapshot == null || snapshot.state() == null) return;
        Snapshot<S> last = buffer.peekLast();
        if (last != null && snapshot.tick() < last.tick()) return;
        if (last != null && snapshot.tick() == last.tick()) {
            buffer.removeLast();
        }
        buffer.addLast(snapshot);
        while (buffer.size() > maxSnapshots) buffer.removeFirst();
    }

    public synchronized Frame<S> sampleFrame(long nowNanos) {
        if (buffer.isEmpty()) return null;
        long renderTime = nowNanos - interpolationDelayNanos;
        Snapshot<S> first = buffer.peekFirst();
        Snapshot<S> last = buffer.peekLast();
        if (first == null || last == null) return null;
        if (renderTime <= first.timeNanos()) return new Frame<>(first, first, 0f, false);
        if (renderTime >= last.timeNanos()) {
            Snapshot<S> prev = previous(last);
            if (prev != null) {
                long dt = last.timeNanos() - prev.timeNanos();
                if (dt > 0) {
                    long ext = Math.min(maxExtrapolationNanos, renderTime - last.timeNanos());
                    float alpha = 1f + (ext / (float) dt);
                    return new Frame<>(prev, last, Math.min(alpha, 2f), ext > 0);
                }
            }
            return new Frame<>(last, last, 0f, false);
        }
        Snapshot<S> a = null;
        Snapshot<S> b = null;
        for (Snapshot<S> s : buffer) {
            if (s.timeNanos() <= renderTime) a = s;
            if (s.timeNanos() >= renderTime) { b = s; break; }
        }
        if (a == null) return new Frame<>(first, first, 0f, false);
        if (b == null) return new Frame<>(last, last, 0f, false);
        if (a == b) return new Frame<>(a, b, 0f, false);
        long dt = b.timeNanos() - a.timeNanos();
        float alpha = dt <= 0 ? 1f : (renderTime - a.timeNanos()) / (float) dt;
        if (alpha < 0f) alpha = 0f;
        if (alpha > 1f) alpha = 1f;
        return new Frame<>(a, b, alpha, false);
    }

    public synchronized S sample(long nowNanos) {
        Frame<S> frame = sampleFrame(nowNanos);
        if (frame == null) return null;
        if (!frame.hasBoth() || frame.from() == frame.to() || sampler == null) return frame.to().state();
        return sampler.sample(frame.from().state(), frame.to().state(), frame.alpha());
    }

    private Snapshot<S> previous(Snapshot<S> last) {
        Snapshot<S> prev = null;
        for (Snapshot<S> s : buffer) {
            if (s == last) break;
            prev = s;
        }
        return prev;
    }
}
