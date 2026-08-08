package cortex.cache;

import java.util.concurrent.atomic.AtomicReference;

/**
 * CPSReadBuffer — Batched read buffer for Composite Pressure Score queries.
 *
 * <p>Under high-throughput burst scenarios (>10,000 req/sec), caches the evaluated
 * CPS score for 5ms intervals to eliminate lock synchronization overhead across all
 * 5 metric tracking components.</p>
 */
public final class CPSReadBuffer {

    private static final long CACHE_TTL_MS = 5L;

    private static final class CachedCPS {
        final double cpsScore;
        final long timestampMs;

        CachedCPS(double cpsScore, long timestampMs) {
            this.cpsScore = cpsScore;
            this.timestampMs = timestampMs;
        }
    }

    private final AtomicReference<CachedCPS> cachedValue = new AtomicReference<>();

    public Double getIfValid(long nowMs) {
        CachedCPS current = cachedValue.get();
        if (current != null && (nowMs - current.timestampMs) < CACHE_TTL_MS) {
            return current.cpsScore;
        }
        return null;
    }

    public void update(double cpsScore, long nowMs) {
        cachedValue.set(new CachedCPS(cpsScore, nowMs));
    }

    public void clear() {
        cachedValue.set(null);
    }
}
