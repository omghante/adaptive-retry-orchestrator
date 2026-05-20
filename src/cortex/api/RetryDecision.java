package cortex.api;

import cortex.model.CPSState;
import cortex.metrics.MetricsSnapshot;

/**
 * Retry Decision -- The output of a CORTEX retry evaluation.
 *
 * Contains the action, delay, CPS snapshot, and human-readable reason.
 * Designed for both programmatic consumption and 3 AM debugging.
 */
public final class RetryDecision {

    public enum Action {
        RETRY,
        REJECT,
        CIRCUIT_OPEN,
        NOT_RETRYABLE,
        MAX_RETRIES_EXCEEDED
    }

    private final Action action;
    private final long delayMs;
    private final double cps;
    private final CPSState systemState;
    private final int requestPriority;
    private final int minimumPriority;
    private final String reason;
    private final MetricsSnapshot snapshot;

    public RetryDecision(Action action, long delayMs, double cps,
                         CPSState systemState, int requestPriority,
                         int minimumPriority, String reason, MetricsSnapshot snapshot) {
        this.action = action;
        this.delayMs = delayMs;
        this.cps = cps;
        this.systemState = systemState;
        this.requestPriority = requestPriority;
        this.minimumPriority = minimumPriority;
        this.reason = reason;
        this.snapshot = snapshot;
    }

    public Action getAction() { return action; }
    public long getDelayMs() { return delayMs; }
    public double getCps() { return cps; }
    public CPSState getSystemState() { return systemState; }
    public int getRequestPriority() { return requestPriority; }
    public int getMinimumPriority() { return minimumPriority; }
    public String getReason() { return reason; }
    public MetricsSnapshot getSnapshot() { return snapshot; }
    public boolean shouldRetry() { return action == Action.RETRY; }

    @Override
    public String toString() {
        return String.format("RetryDecision[%s, delay=%dms, CPS=%.4f, state=%s, priority=%d/%d, reason=%s]",
            action, delayMs, cps, systemState, requestPriority, minimumPriority, reason);
    }
}
