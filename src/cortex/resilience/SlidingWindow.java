package cortex.resilience;

/**
 * Sliding Window Failure Tracker
 *
 * Tracks request outcomes (success/failure) and latency over a rolling time window
 * divided into per-second buckets. As time advances, the oldest bucket is cleared
 * and reused, providing a continuous view of recent system health.
 *
 * This is Signal F (Failure Rate) and partial input for Signal L (Latency Deviation)
 * in the Composite Pressure Score formula.
 *
 * Memory cost: O(windowSize) -- one bucket per second.
 * CPU cost: O(windowSize) per query, O(1) per record.
 */
public final class SlidingWindow {

    private final int windowSizeSeconds;
    private final long[] successCounts;
    private final long[] failureCounts;
    private final long[] totalLatencyMs;
    private final long[] latencySampleCounts;
    private final long[] maxLatencyMs;

    private long currentSecond;
    private int headIndex;

    // Sorted latency samples for percentile calculation (last 10 seconds)
    private final long[] latencySamples;
    private int latencySampleIndex;
    private static final int MAX_LATENCY_SAMPLES = 10_000;

    public SlidingWindow(int windowSizeSeconds) {
        if (windowSizeSeconds < 5 || windowSizeSeconds > 300) {
            throw new IllegalArgumentException(
                "Window size must be between 5 and 300 seconds, got: " + windowSizeSeconds
            );
        }

        this.windowSizeSeconds = windowSizeSeconds;
        this.successCounts = new long[windowSizeSeconds];
        this.failureCounts = new long[windowSizeSeconds];
        this.totalLatencyMs = new long[windowSizeSeconds];
        this.latencySampleCounts = new long[windowSizeSeconds];
        this.maxLatencyMs = new long[windowSizeSeconds];

        this.currentSecond = System.currentTimeMillis() / 1000;
        this.headIndex = 0;

        this.latencySamples = new long[MAX_LATENCY_SAMPLES];
        this.latencySampleIndex = 0;
        this.errorSketch = new cortex.sketch.FrequencySketch(256);
    }

    private final cortex.sketch.FrequencySketch errorSketch;

    public cortex.sketch.FrequencySketch getErrorSketch() {
        return errorSketch;
    }

    /**
     * Records a successful request with its latency.
     */
    public synchronized void recordSuccess(long latencyMs) {
        advanceWindow();
        successCounts[headIndex]++;
        recordLatency(latencyMs);
    }

    /**
     * Records a failed request with its latency (time spent before failure).
     */
    public synchronized void recordFailure(long latencyMs) {
        advanceWindow();
        failureCounts[headIndex]++;
        errorSketch.increment((int) currentSecond);
        recordLatency(latencyMs);
    }

    /**
     * Returns the failure rate across the entire window.
     * Value range: 0.0 (no failures) to 1.0 (all failures).
     */
    public synchronized double getFailureRate() {
        advanceWindow();
        long totalSuccess = 0;
        long totalFailure = 0;

        for (int i = 0; i < windowSizeSeconds; i++) {
            totalSuccess += successCounts[i];
            totalFailure += failureCounts[i];
        }

        long total = totalSuccess + totalFailure;
        if (total == 0) return 0.0;
        return (double) totalFailure / total;
    }

    /**
     * Returns total request count across the window.
     */
    public synchronized long getTotalRequests() {
        advanceWindow();
        long total = 0;
        for (int i = 0; i < windowSizeSeconds; i++) {
            total += successCounts[i] + failureCounts[i];
        }
        return total;
    }

    /**
     * Returns total failure count across the window.
     */
    public synchronized long getTotalFailures() {
        advanceWindow();
        long total = 0;
        for (int i = 0; i < windowSizeSeconds; i++) {
            total += failureCounts[i];
        }
        return total;
    }

    /**
     * Returns total success count across the window.
     */
    public synchronized long getTotalSuccesses() {
        advanceWindow();
        long total = 0;
        for (int i = 0; i < windowSizeSeconds; i++) {
            total += successCounts[i];
        }
        return total;
    }

    /**
     * Returns the average latency across the window in milliseconds.
     */
    public synchronized double getAverageLatencyMs() {
        advanceWindow();
        long totalLat = 0;
        long totalSamples = 0;

        for (int i = 0; i < windowSizeSeconds; i++) {
            totalLat += totalLatencyMs[i];
            totalSamples += latencySampleCounts[i];
        }

        if (totalSamples == 0) return 0.0;
        return (double) totalLat / totalSamples;
    }

    /**
     * Returns the approximate P99 latency from recent samples.
     * Uses a simple sorted-sample approach for accuracy.
     */
    public synchronized long getP99LatencyMs() {
        int sampleCount = Math.min(latencySampleIndex, MAX_LATENCY_SAMPLES);
        if (sampleCount == 0) return 0;

        // Copy and sort the samples
        long[] sorted = new long[sampleCount];
        System.arraycopy(latencySamples, 0, sorted, 0, sampleCount);
        java.util.Arrays.sort(sorted);

        int p99Index = (int) Math.ceil(sampleCount * 0.99) - 1;
        return sorted[Math.max(0, p99Index)];
    }

    /**
     * Returns the maximum latency observed in the window.
     */
    public synchronized long getMaxLatencyMs() {
        advanceWindow();
        long max = 0;
        for (int i = 0; i < windowSizeSeconds; i++) {
            max = Math.max(max, maxLatencyMs[i]);
        }
        return max;
    }

    /**
     * Returns the request rate (requests per second) based on the window.
     */
    public synchronized double getRequestRate() {
        long total = getTotalRequests();
        return (double) total / windowSizeSeconds;
    }

    /**
     * Returns the window size in seconds.
     */
    public int getWindowSizeSeconds() {
        return windowSizeSeconds;
    }

    /**
     * Resets all data in the window.
     */
    public synchronized void reset() {
        for (int i = 0; i < windowSizeSeconds; i++) {
            successCounts[i] = 0;
            failureCounts[i] = 0;
            totalLatencyMs[i] = 0;
            latencySampleCounts[i] = 0;
            maxLatencyMs[i] = 0;
        }
        latencySampleIndex = 0;
        currentSecond = System.currentTimeMillis() / 1000;
        headIndex = 0;
    }

    // --- Private Methods ---

    private void recordLatency(long latencyMs) {
        totalLatencyMs[headIndex] += latencyMs;
        latencySampleCounts[headIndex]++;
        maxLatencyMs[headIndex] = Math.max(maxLatencyMs[headIndex], latencyMs);

        // Store sample for percentile calculation (circular buffer)
        if (latencySampleIndex < MAX_LATENCY_SAMPLES) {
            latencySamples[latencySampleIndex] = latencyMs;
        } else {
            // Overwrite oldest samples using modular index
            latencySamples[latencySampleIndex % MAX_LATENCY_SAMPLES] = latencyMs;
        }
        latencySampleIndex++;
    }

    /**
     * Advances the window to the current time, clearing any buckets that have expired.
     */
    private void advanceWindow() {
        long nowSecond = System.currentTimeMillis() / 1000;
        long elapsed = nowSecond - currentSecond;

        if (elapsed <= 0) return;

        // Clear elapsed buckets
        long toClear = Math.min(elapsed, windowSizeSeconds);
        for (long i = 0; i < toClear; i++) {
            headIndex = (headIndex + 1) % windowSizeSeconds;
            successCounts[headIndex] = 0;
            failureCounts[headIndex] = 0;
            totalLatencyMs[headIndex] = 0;
            latencySampleCounts[headIndex] = 0;
            maxLatencyMs[headIndex] = 0;
        }

        // If more time elapsed than window size, reset latency samples too
        if (elapsed >= windowSizeSeconds) {
            latencySampleIndex = 0;
        }

        currentSecond = nowSecond;
    }
}
