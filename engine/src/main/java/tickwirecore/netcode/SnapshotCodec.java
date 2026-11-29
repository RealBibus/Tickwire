package tickwirecore.netcode;

import tickwirecore.codec.BitReader;
import tickwirecore.codec.BitWriter;

/**
 * Binary snapshot codec for a replicated state object.
 * Implementations should write stable, quantized field order and support delta against a baseline.
 */
public interface SnapshotCodec<S> {
    /** Full snapshot. */
    void writeFull(BitWriter out, S state);

    /**
     * Delta snapshot. Return false when no delta can be encoded against baseline
     * (caller may send full snapshot).
     */
    default boolean writeDelta(BitWriter out, S baseline, S current) {
        writeFull(out, current);
        return true;
    }

    /** Apply a full snapshot. */
    S readFull(BitReader in);

    /** Apply a delta snapshot over a baseline copy. */
    default S readDelta(BitReader in, S baseline) {
        return readFull(in);
    }
}
