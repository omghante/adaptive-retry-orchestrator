package cortex.resilience;

/**
 * Circuit Breaker -- 3-State Failure Isolation Switch
 *
 * Tracks downstream service health and transitions between three states:
 *
 *   CLOSED    (0.0) -> Service healthy, all traffic flows normally
 *   OPEN      (1.0) -> Service dead, all requests rejected instantly (fail fast)
 *   HALF_OPEN (0.5) -> Testing recovery, limited probe requests allowed
 *
 * State transitions:
 *   CLOSED -> OPEN:       failure rate exceeds threshold for sustained duration
 *   OPEN -> HALF_OPEN:    cooldown period elapsed
 *   HALF_OPEN -> CLOSED:  sufficient probe requests succeed
 *   HALF_OPEN -> OPEN:    probe requests fail
 *
 * This is Signal C (Circuit State) in the Composite Pressure Score formula.
 * It also serves as the emergency brake -- even if CPS computation fails,
 * the circuit breaker provides independent safety.
 */
public final class CircuitBreaker {

    /**
     * The three possible states of the circuit breaker.
     */
    public enum State {
        CLOSED(0.0),
        HALF_OPEN(0.5),
        OPEN(1.0);

        private final double value;

        State(double value) {
            this.value = value;
        }

        /** Returns the numerical value used in CPS calculation. */
        public double getValue() {
            return value;
        }
    }

    // Configuration
    private final double failureRateThreshold;
    private final long sustainedFailureDurationMs;
    private final long cooldownDurationMs;
    private final int probeRequestCount;
    private final int probeSuccessThreshold;

    // Current state
    private State state;
    private long stateEnteredAtMs;

    // Failure tracking for CLOSED -> OPEN transition
    private long failureThresholdExceededSinceMs;
    private boolean failureThresholdExceeded;

    // Probe tracking for HALF_OPEN state
    private int probesSent;
    private int probesSucceeded;
    private int probesFailed;

    // Metrics
    private long totalTrips;
    private long totalRecoveries;

    /**
     * Creates a circuit breaker with the specified configuration.
     *
     * @param failureRateThreshold      Failure rate (0.0-1.0) to trigger OPEN state
     * @param sustainedFailureDurationMs How long failure rate must exceed threshold (ms)
     * @param cooldownDurationMs         Time to wait in OPEN before testing (ms)
     * @param probeRequestCount          Number of test requests in HALF_OPEN state
     * @param probeSuccessThreshold      How many probes must succeed to close circuit
     */
    public CircuitBreaker(
            double failureRateThreshold,
            long sustainedFailureDurationMs,
            long cooldownDurationMs,
            int probeRequestCount,
            int probeSuccessThreshold) {

        if (failureRateThreshold <= 0 || failureRateThreshold > 1.0) {
            throw new IllegalArgumentException("Failure rate threshold must be in (0, 1.0]");
        }

        this.failureRateThreshold = failureRateThreshold;
        this.sustainedFailureDurationMs = sustainedFailureDurationMs;
        this.cooldownDurationMs = cooldownDurationMs;
        this.probeRequestCount = probeRequestCount;
        this.probeSuccessThreshold = probeSuccessThreshold;

        this.state = State.CLOSED;
        this.stateEnteredAtMs = System.currentTimeMillis();
        this.failureThresholdExceeded = false;
        this.totalTrips = 0;
        this.totalRecoveries = 0;
    }

    /**
     * Checks whether a request should be allowed through.
     *
     * @return true if the request is allowed, false if rejected by the circuit breaker
     */
    public synchronized boolean allowRequest() {
        long now = System.currentTimeMillis();

        switch (state) {
            case CLOSED:
                return true;

            case OPEN:
                // Check if cooldown has elapsed
                if (now - stateEnteredAtMs >= cooldownDurationMs) {
                    transitionTo(State.HALF_OPEN);
                    return true; // Allow first probe
                }
                return false; // Still in cooldown, reject

            case HALF_OPEN:
                // Allow up to probeRequestCount requests
                if (probesSent < probeRequestCount) {
                    probesSent++;
                    return true;
                }
                return false; // All probes sent, waiting for results

            default:
                return false;
        }
    }

    /**
     * Records a successful request result and updates circuit breaker state.
     */
    public synchronized void recordSuccess() {
        switch (state) {
            case CLOSED:
                // Reset failure tracking on success
                failureThresholdExceeded = false;
                break;

            case HALF_OPEN:
                probesSucceeded++;
                evaluateProbeResults();
                break;

            case OPEN:
                // Shouldn't happen (requests blocked), but ignore gracefully
                break;
        }
    }

    /**
     * Records a failed request result and updates circuit breaker state.
     */
    public synchronized void recordFailure() {
        switch (state) {
            case CLOSED:
                // Failure tracking handled by evaluateFailureRate()
                break;

            case HALF_OPEN:
                probesFailed++;
                evaluateProbeResults();
                break;

            case OPEN:
                // Shouldn't happen (requests blocked), but ignore gracefully
                break;
        }
    }

    /**
     * Evaluates whether the circuit should trip based on the current failure rate.
     * Called by the CPS engine with the sliding window's failure rate.
     *
     * @param currentFailureRate The current failure rate from the sliding window
     */
    public synchronized void evaluateFailureRate(double currentFailureRate) {
        if (state != State.CLOSED) return;

        long now = System.currentTimeMillis();

        if (currentFailureRate >= failureRateThreshold) {
            if (!failureThresholdExceeded) {
                // First time exceeding threshold -- start the clock
                failureThresholdExceeded = true;
                failureThresholdExceededSinceMs = now;
            } else if (now - failureThresholdExceededSinceMs >= sustainedFailureDurationMs) {
                // Threshold exceeded for sustained duration -- trip the circuit
                transitionTo(State.OPEN);
            }
        } else {
            // Below threshold -- reset tracking
            failureThresholdExceeded = false;
        }
    }

    /**
     * Forces the circuit breaker into OPEN state.
     * Used by the CPS engine during EMERGENCY (CPS >= 0.75).
     */
    public synchronized void forceOpen() {
        if (state != State.OPEN) {
            transitionTo(State.OPEN);
        }
    }

    /**
     * Returns the current state of the circuit breaker.
     */
    public synchronized State getState() {
        // Check for automatic OPEN -> HALF_OPEN transition
        if (state == State.OPEN) {
            long now = System.currentTimeMillis();
            if (now - stateEnteredAtMs >= cooldownDurationMs) {
                transitionTo(State.HALF_OPEN);
            }
        }
        return state;
    }

    /**
     * Returns the numerical value of the current state for CPS calculation.
     * CLOSED=0.0, HALF_OPEN=0.5, OPEN=1.0
     */
    public synchronized double getStateValue() {
        return getState().getValue();
    }

    /**
     * Returns true if the circuit is currently OPEN.
     */
    public synchronized boolean isOpen() {
        return getState() == State.OPEN;
    }

    /**
     * Returns the total number of times the circuit has tripped (CLOSED -> OPEN).
     */
    public long getTotalTrips() {
        return totalTrips;
    }

    /**
     * Returns the total number of successful recoveries (HALF_OPEN -> CLOSED).
     */
    public long getTotalRecoveries() {
        return totalRecoveries;
    }

    /**
     * Returns time spent in current state in milliseconds.
     */
    public synchronized long getTimeInCurrentStateMs() {
        return System.currentTimeMillis() - stateEnteredAtMs;
    }

    /**
     * Returns the failure rate threshold that triggers the circuit.
     */
    public double getFailureRateThreshold() {
        return failureRateThreshold;
    }

    /**
     * Resets the circuit breaker to CLOSED state.
     */
    public synchronized void reset() {
        state = State.CLOSED;
        stateEnteredAtMs = System.currentTimeMillis();
        failureThresholdExceeded = false;
        probesSent = 0;
        probesSucceeded = 0;
        probesFailed = 0;
    }

    @Override
    public String toString() {
        return String.format("CircuitBreaker[state=%s, trips=%d, recoveries=%d]",
            state, totalTrips, totalRecoveries);
    }

    // --- Private Methods ---

    private void transitionTo(State newState) {
        State oldState = this.state;
        this.state = newState;
        this.stateEnteredAtMs = System.currentTimeMillis();

        if (newState == State.OPEN) {
            totalTrips++;
        }

        if (newState == State.HALF_OPEN) {
            probesSent = 0;
            probesSucceeded = 0;
            probesFailed = 0;
        }

        if (oldState == State.HALF_OPEN && newState == State.CLOSED) {
            totalRecoveries++;
        }
    }

    private void evaluateProbeResults() {
        int totalProbeResults = probesSucceeded + probesFailed;

        if (totalProbeResults >= probeRequestCount) {
            if (probesSucceeded >= probeSuccessThreshold) {
                // Recovery successful
                transitionTo(State.CLOSED);
            } else {
                // Recovery failed -- go back to OPEN
                transitionTo(State.OPEN);
            }
        }
    }
}
