package cortex.resilience;

/**
 * Token Bucket -- Retry Budget Manager
 *
 * Controls the total volume of retries the system is allowed to perform.
 * Uses a token bucket algorithm where:
 *   - Each retry attempt consumes 1 token
 *   - Tokens refill at a constant base rate
 *   - Successful (non-retry) requests earn bonus tokens
 *
 * This creates a self-regulating system:
 *   - Healthy system -> many successes -> bucket stays full -> retries flow freely
 *   - Failing system -> no successes -> bucket drains -> retries naturally throttle
 *
 * This is Signal B (Budget Burn Rate) in the Composite Pressure Score formula.
 */
public final class TokenBucket {

    private final int capacity;
    private final double baseRefillRate;
    private final int successBonus;

    private double tokens;
    private long lastRefillTimeMs;

    // Tracking for burn rate calculation
    private long tokensConsumedThisSecond;
    private long tokensRefilledThisSecond;
    private long currentTrackingSecond;
    private double lastBurnRate;

    /**
     * Creates a token bucket with the specified parameters.
     *
     * @param capacity       Maximum number of tokens the bucket can hold
     * @param baseRefillRate Tokens added per second regardless of success
     * @param successBonus   Extra tokens added per successful non-retry request
     */
    public TokenBucket(int capacity, double baseRefillRate, int successBonus) {
        if (capacity <= 0) throw new IllegalArgumentException("Capacity must be positive");
        if (baseRefillRate < 0) throw new IllegalArgumentException("Refill rate must be non-negative");
        if (successBonus < 0) throw new IllegalArgumentException("Success bonus must be non-negative");

        this.capacity = capacity;
        this.baseRefillRate = baseRefillRate;
        this.successBonus = successBonus;
        this.tokens = capacity; // Start full
        this.lastRefillTimeMs = System.currentTimeMillis();
        this.currentTrackingSecond = System.currentTimeMillis() / 1000;
        this.tokensConsumedThisSecond = 0;
        this.tokensRefilledThisSecond = 0;
        this.lastBurnRate = 0.0;
    }

    /**
     * Attempts to acquire a token for a retry.
     *
     * @return true if token was acquired (retry allowed), false if bucket is empty (retry denied)
     */
    public synchronized boolean tryAcquire() {
        refill();
        advanceTrackingSecond();

        if (tokens >= 1.0) {
            tokens -= 1.0;
            tokensConsumedThisSecond++;
            return true;
        }
        return false;
    }

    /**
     * Records a successful request, adding bonus tokens to the bucket.
     * This is the mechanism that makes the budget self-regulating.
     */
    public synchronized void recordSuccess() {
        refill();
        advanceTrackingSecond();

        tokens = Math.min(capacity, tokens + successBonus);
        tokensRefilledThisSecond += successBonus;
    }

    /**
     * Returns the current number of available tokens.
     */
    public synchronized double getAvailableTokens() {
        refill();
        return tokens;
    }

    /**
     * Returns the budget remaining as a fraction (0.0 to 1.0).
     * 1.0 = full budget, 0.0 = empty.
     */
    public synchronized double getBudgetRemaining() {
        refill();
        return tokens / capacity;
    }

    /**
     * Returns the burn rate -- how fast tokens are being consumed vs refilled.
     * Value range: 0.0 (barely using) to 1.0 (draining faster than refilling).
     *
     * This is the raw signal B fed into the CPS formula.
     */
    public synchronized double getBurnRate() {
        advanceTrackingSecond();
        return lastBurnRate;
    }

    /**
     * Returns the maximum capacity of the bucket.
     */
    public int getCapacity() {
        return capacity;
    }

    /**
     * Returns the base refill rate in tokens per second.
     */
    public double getBaseRefillRate() {
        return baseRefillRate;
    }

    /**
     * Resets the bucket to full capacity.
     */
    public synchronized void reset() {
        tokens = capacity;
        lastRefillTimeMs = System.currentTimeMillis();
        tokensConsumedThisSecond = 0;
        tokensRefilledThisSecond = 0;
        lastBurnRate = 0.0;
        currentTrackingSecond = System.currentTimeMillis() / 1000;
    }

    @Override
    public String toString() {
        return String.format("TokenBucket[%.0f/%d tokens, burnRate=%.2f]",
            tokens, capacity, lastBurnRate);
    }

    // --- Private Methods ---

    /**
     * Refills tokens based on elapsed time since last refill.
     */
    private void refill() {
        long now = System.currentTimeMillis();
        long elapsedMs = now - lastRefillTimeMs;

        if (elapsedMs <= 0) return;

        double refillAmount = baseRefillRate * (elapsedMs / 1000.0);
        tokens = Math.min(capacity, tokens + refillAmount);
        lastRefillTimeMs = now;
    }

    /**
     * Advances the tracking second and computes burn rate for the completed second.
     */
    private void advanceTrackingSecond() {
        long nowSecond = System.currentTimeMillis() / 1000;

        if (nowSecond > currentTrackingSecond) {
            // Calculate burn rate for the completed second
            long totalRefilled = tokensRefilledThisSecond + (long) baseRefillRate;
            if (totalRefilled > 0) {
                lastBurnRate = Math.min(1.0, (double) tokensConsumedThisSecond / totalRefilled);
            } else {
                lastBurnRate = tokensConsumedThisSecond > 0 ? 1.0 : 0.0;
            }

            // Reset counters for new second
            tokensConsumedThisSecond = 0;
            tokensRefilledThisSecond = 0;
            currentTrackingSecond = nowSecond;
        }
    }
}
