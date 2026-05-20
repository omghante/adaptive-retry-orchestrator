package cortex.model;

/**
 * Retry Context -- Encapsulates all information about a retry attempt.
 *
 * Passed to the CORTEX engine when evaluating whether to retry.
 * Immutable after construction.
 */
public final class RetryContext {

    private final String serviceId;
    private final String endpoint;
    private final int attemptNumber;
    private final RequestPriority priority;
    private final boolean retryable;
    private final long originalLatencyMs;
    private final String errorType;
    private final long timestampMs;

    private RetryContext(Builder builder) {
        this.serviceId = builder.serviceId;
        this.endpoint = builder.endpoint;
        this.attemptNumber = builder.attemptNumber;
        this.priority = builder.priority;
        this.retryable = builder.retryable;
        this.originalLatencyMs = builder.originalLatencyMs;
        this.errorType = builder.errorType;
        this.timestampMs = System.currentTimeMillis();
    }

    public static Builder builder() { return new Builder(); }

    public String getServiceId() { return serviceId; }
    public String getEndpoint() { return endpoint; }
    public int getAttemptNumber() { return attemptNumber; }
    public RequestPriority getPriority() { return priority; }
    public boolean isRetryable() { return retryable; }
    public long getOriginalLatencyMs() { return originalLatencyMs; }
    public String getErrorType() { return errorType; }
    public long getTimestampMs() { return timestampMs; }

    @Override
    public String toString() {
        return String.format("RetryContext[service=%s, endpoint=%s, attempt=%d, priority=%s, retryable=%s]",
            serviceId, endpoint, attemptNumber, priority, retryable);
    }

    public static final class Builder {
        private String serviceId = "unknown";
        private String endpoint = "/";
        private int attemptNumber = 0;
        private RequestPriority priority = RequestPriority.CONTENT;
        private boolean retryable = true;
        private long originalLatencyMs = 0;
        private String errorType = "UNKNOWN";

        public Builder serviceId(String id) { this.serviceId = id; return this; }
        public Builder endpoint(String ep) { this.endpoint = ep; return this; }
        public Builder attemptNumber(int n) { this.attemptNumber = n; return this; }
        public Builder priority(RequestPriority p) { this.priority = p; return this; }
        public Builder priority(int level) { this.priority = RequestPriority.fromLevel(level); return this; }
        public Builder retryable(boolean r) { this.retryable = r; return this; }
        public Builder originalLatencyMs(long ms) { this.originalLatencyMs = ms; return this; }
        public Builder errorType(String type) { this.errorType = type; return this; }

        public RetryContext build() { return new RetryContext(this); }
    }
}
