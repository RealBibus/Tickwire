package tickwirecore.sync;

/** Timestamped state snapshot for interpolation/reconciliation buffers. */
public record Snapshot<S>(int tick, long timeNanos, S state) {}
