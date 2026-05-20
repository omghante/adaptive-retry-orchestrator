package cortex.metrics;

/**
 * Failure Tracker -- Computes Signal F (Failure Rate) for the CPS formula.
 *
 * Delegates to the SlidingWindow for data storage and provides
 * a clean signal interface to the CPS engine.
 */
public final class FailureTracker {

    private final cortex.resilience.SlidingWindow window;

    public FailureTracker(cortex.resilience.SlidingWindow window) {
        this.window = window;
    }

    /**
     * Returns Signal F: failure rate in range [0.0, 1.0].
     */
    public double getSignal() {
        return window.getFailureRate();
    }

    /**
     * Returns total failures in the current window.
     */
    public long getTotalFailures() {
        return window.getTotalFailures();
    }

    /**
     * Returns total requests in the current window.
     */
    public long getTotalRequests() {
        return window.getTotalRequests();
    }

    /**
     * Returns the request rate (requests per second).
     */
    public double getRequestRate() {
        return window.getRequestRate();
    }
}
