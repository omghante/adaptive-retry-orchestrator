package cortex.metrics;

/**
 * Latency Tracker -- Computes Signal L (Latency Deviation) for the CPS formula.
 *
 * Tracks baseline P99 latency and computes deviation from it.
 * Latency rises 3-5 seconds BEFORE failure rate -- the earliest warning signal.
 */
public final class LatencyTracker {

    private final cortex.resilience.SlidingWindow window;
    private long baselineP99Ms;
    private final double deviationScale;

    /**
     * @param window         Sliding window providing raw latency data
     * @param baselineP99Ms  Initial baseline P99 latency in milliseconds
     * @param deviationScale Normalization factor (default 10.0 = 10x deviation -> signal 1.0)
     */
    public LatencyTracker(cortex.resilience.SlidingWindow window,
                          long baselineP99Ms, double deviationScale) {
        this.window = window;
        this.baselineP99Ms = Math.max(1, baselineP99Ms);
        this.deviationScale = deviationScale;
    }

    /**
     * Returns Signal L: latency deviation in range [0.0, 1.0].
     */
    public double getSignal() {
        long currentP99 = window.getP99LatencyMs();
        if (currentP99 <= baselineP99Ms) return 0.0;

        double deviation = (double) (currentP99 - baselineP99Ms) / baselineP99Ms;
        return Math.min(1.0, deviation / deviationScale);
    }

    /**
     * Returns the current baseline P99 in milliseconds.
     */
    public long getBaselineP99Ms() {
        return baselineP99Ms;
    }

    /**
     * Returns the current P99 latency from the sliding window.
     */
    public long getCurrentP99Ms() {
        return window.getP99LatencyMs();
    }

    /**
     * Updates baseline using exponential moving average.
     * Only called when system is healthy (low failure rate).
     */
    public void updateBaseline(long latencyMs) {
        if (latencyMs > 0) {
            baselineP99Ms = (long) (baselineP99Ms * 0.99 + latencyMs * 0.01);
        }
    }

    /**
     * Resets baseline to a specific value.
     */
    public void resetBaseline(long baselineMs) {
        this.baselineP99Ms = Math.max(1, baselineMs);
    }
}
