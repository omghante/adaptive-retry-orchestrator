package cortex.core;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Adaptive Backoff Engine
 *
 * Calculates retry delays using exponential backoff with full jitter,
 * modulated by the Composite Pressure Score (CPS).
 *
 * Formula:
 *   Step 1: exponentialDelay = baseDelay * 2^attempt
 *   Step 2: cappedDelay = min(exponentialDelay, maxDelay)
 *   Step 3: pressureDelay = cappedDelay * (1 + CPS * pressureMultiplier)
 *   Step 4: finalDelay = random(0, pressureDelay)  [full jitter]
 *
 * When CPS is low (healthy):  delays are normal
 * When CPS is high (stressed): delays stretch dramatically, spreading retries wider
 *
 * This is the key difference from Amazon's approach:
 *   Amazon: delay = random(0, base * 2^attempt)  -- same regardless of system health
 *   CORTEX: delay = random(0, base * 2^attempt * pressureMultiplier) -- adapts to pressure
 */
public final class AdaptiveBackoff {

    private final long baseDelayMs;
    private final long maxDelayMs;
    private final double pressureMultiplierFactor;
    private final boolean deterministicMode;

    /**
     * Creates an adaptive backoff calculator.
     *
     * @param baseDelayMs              Base delay in milliseconds (first retry)
     * @param maxDelayMs               Maximum delay cap in milliseconds
     * @param pressureMultiplierFactor  How aggressively delays scale with CPS (default: 10.0)
     * @param deterministicMode        If true, disables jitter for testing
     */
    public AdaptiveBackoff(long baseDelayMs, long maxDelayMs,
                           double pressureMultiplierFactor, boolean deterministicMode) {
        if (baseDelayMs <= 0) throw new IllegalArgumentException("Base delay must be positive");
        if (maxDelayMs < baseDelayMs) throw new IllegalArgumentException("Max delay must be >= base delay");

        this.baseDelayMs = baseDelayMs;
        this.maxDelayMs = maxDelayMs;
        this.pressureMultiplierFactor = pressureMultiplierFactor;
        this.deterministicMode = deterministicMode;
    }

    /**
     * Calculates the retry delay for a given attempt number and CPS value.
     *
     * @param attempt  The retry attempt number (0-based: first retry = 0)
     * @param cps      The current Composite Pressure Score (0.0 to 1.0)
     * @return         The delay in milliseconds before the retry should be executed
     */
    public long calculateDelay(int attempt, double cps) {
        // Step 1: Exponential backoff
        long exponentialDelay = baseDelayMs * (1L << Math.min(attempt, 20));

        // Step 2: Cap at maximum
        long cappedDelay = Math.min(exponentialDelay, maxDelayMs);

        // Step 3: Apply pressure multiplier
        double pressureMultiplier = 1.0 + (cps * pressureMultiplierFactor);
        long pressureDelay = (long) (cappedDelay * pressureMultiplier);

        // Ensure we don't exceed a reasonable maximum (5 minutes)
        pressureDelay = Math.min(pressureDelay, 300_000L);

        // Step 4: Apply full jitter
        if (deterministicMode) {
            // In deterministic mode, return the midpoint for predictable testing
            return pressureDelay / 2;
        }

        if (pressureDelay <= 0) return 0;
        return ThreadLocalRandom.current().nextLong(0, pressureDelay + 1);
    }

    /**
     * Calculates delay without CPS influence (standard exponential backoff with jitter).
     * Used as fallback when CPS computation fails.
     *
     * @param attempt The retry attempt number (0-based)
     * @return        The delay in milliseconds
     */
    public long calculateFallbackDelay(int attempt) {
        return calculateDelay(attempt, 0.0);
    }

    /**
     * Returns what the maximum possible delay would be for given attempt and CPS.
     * Useful for logging and debugging.
     */
    public long getMaxPossibleDelay(int attempt, double cps) {
        long exponentialDelay = baseDelayMs * (1L << Math.min(attempt, 20));
        long cappedDelay = Math.min(exponentialDelay, maxDelayMs);
        double pressureMultiplier = 1.0 + (cps * pressureMultiplierFactor);
        return Math.min((long) (cappedDelay * pressureMultiplier), 300_000L);
    }

    /**
     * Returns the base delay in milliseconds.
     */
    public long getBaseDelayMs() {
        return baseDelayMs;
    }

    /**
     * Returns the max delay cap in milliseconds.
     */
    public long getMaxDelayMs() {
        return maxDelayMs;
    }

    /**
     * Returns whether deterministic mode is enabled.
     */
    public boolean isDeterministicMode() {
        return deterministicMode;
    }

    @Override
    public String toString() {
        return String.format("AdaptiveBackoff[base=%dms, max=%dms, pressureFactor=%.1f, deterministic=%s]",
            baseDelayMs, maxDelayMs, pressureMultiplierFactor, deterministicMode);
    }
}
