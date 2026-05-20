package cortex.api;

import cortex.core.*;
import cortex.metrics.*;
import cortex.model.*;
import cortex.resilience.*;

/**
 * CORTEX -- Coordinated Retry Throttling and Execution
 *
 * The main entry point. Provides a simple 3-method API:
 *
 *   1. cortex.shouldRetry(priority, attempt, retryable)  -> RetryDecision
 *   2. cortex.recordSuccess(latencyMs)                   -> void
 *   3. cortex.recordFailure(latencyMs)                   -> void
 *
 * Thread-safe. Pure local computation. Zero external dependencies.
 *
 * Fallback guarantee: if CPS computation fails for ANY reason,
 * falls back to independent checks (Amazon's approach).
 * CORTEX's worst case = Amazon's normal case.
 */
public final class Cortex {

    private final CortexConfig config;

    // Resilience primitives
    private final SlidingWindow slidingWindow;
    private final TokenBucket tokenBucket;
    private final CircuitBreaker circuitBreaker;

    // Core logic
    private final CPSEngine cpsEngine;
    private final AdaptiveBackoff adaptiveBackoff;
    private final RecoveryManager recoveryManager;
    private final PriorityManager priorityManager;

    // Metrics trackers
    private final FailureTracker failureTracker;
    private final LatencyTracker latencyTracker;
    private final QueueTracker queueTracker;

    // Counters
    private long totalDecisions;
    private long totalRetries;
    private long totalRejections;
    private long totalCircuitOpens;
    private long totalFallbacks;

    public static Cortex withDefaults() {
        return new Cortex(CortexConfig.defaults());
    }

    public static Cortex withConfig(CortexConfig config) {
        return new Cortex(config);
    }

    public Cortex(CortexConfig config) {
        this.config = config;

        // Resilience primitives
        this.slidingWindow = new SlidingWindow(config.getWindowSizeSeconds());
        this.tokenBucket = new TokenBucket(
            config.getTokenBucketCapacity(), config.getTokenRefillRate(), config.getTokenSuccessBonus());
        this.circuitBreaker = new CircuitBreaker(
            config.getCircuitFailureThreshold(), config.getCircuitSustainedDurationMs(),
            config.getCircuitCooldownMs(), config.getCircuitProbeCount(),
            config.getCircuitProbeSuccessThreshold());

        // Core
        this.cpsEngine = new CPSEngine(
            config.getInitialWeights(), config.isAdaptiveWeightsEnabled(),
            config.getWeightAdaptationIntervalMs());
        this.adaptiveBackoff = new AdaptiveBackoff(
            config.getBackoffBaseDelayMs(), config.getBackoffMaxDelayMs(),
            config.getBackoffPressureFactor(), config.isDeterministicMode());
        this.recoveryManager = new RecoveryManager();
        this.priorityManager = new PriorityManager();

        // Metrics
        this.failureTracker = new FailureTracker(slidingWindow);
        this.latencyTracker = new LatencyTracker(
            slidingWindow, config.getBaselineP99Ms(), config.getLatencyDeviationScale());
        this.queueTracker = new QueueTracker(config.getMaxQueueCapacity());
    }

    // =========================================================================
    // PUBLIC API -- 3 Methods
    // =========================================================================

    /**
     * Evaluates whether a failed request should be retried.
     */
    public synchronized RetryDecision shouldRetry(int priority, int attempt, boolean retryable) {
        totalDecisions++;

        if (!retryable) {
            return decision(RetryDecision.Action.NOT_RETRYABLE, 0, 0, CPSState.HEALTHY,
                priority, 0, "Error is not retryable (client error)", null);
        }
        if (attempt >= config.getMaxRetryAttempts()) {
            return decision(RetryDecision.Action.MAX_RETRIES_EXCEEDED, 0, 0, CPSState.HEALTHY,
                priority, 0, "Max retry attempts (" + config.getMaxRetryAttempts() + ") exceeded", null);
        }

        try {
            return computeUnifiedDecision(priority, attempt);
        } catch (Exception e) {
            totalFallbacks++;
            return computeFallbackDecision(priority, attempt, e);
        }
    }

    /**
     * Records a successful request.
     */
    public void recordSuccess(long latencyMs) {
        slidingWindow.recordSuccess(latencyMs);
        tokenBucket.recordSuccess();
        circuitBreaker.recordSuccess();
        queueTracker.dequeue();

        if (slidingWindow.getFailureRate() < 0.05) {
            latencyTracker.updateBaseline(latencyMs);
        }

        recoveryManager.evaluateRecovery(getLastCps());
    }

    /**
     * Records a failed request.
     */
    public void recordFailure(long latencyMs) {
        slidingWindow.recordFailure(latencyMs);
        circuitBreaker.recordFailure();
        circuitBreaker.evaluateFailureRate(slidingWindow.getFailureRate());
        queueTracker.dequeue();
    }

    // =========================================================================
    // DECISION LOGIC
    // =========================================================================

    private RetryDecision computeUnifiedDecision(int priority, int attempt) {
        double f = failureTracker.getSignal();
        double l = latencyTracker.getSignal();
        double q = queueTracker.getSignal();
        double b = tokenBucket.getBurnRate();
        double c = circuitBreaker.getStateValue();

        MetricsSnapshot snapshot = cpsEngine.compute(f, l, q, b, c);
        double cps = snapshot.getCps();
        CPSState state = CPSState.fromCPS(cps);
        int minPriority = priorityManager.getMinimumPriority(cps);

        if (circuitBreaker.isOpen()) {
            totalCircuitOpens++;
            return decision(RetryDecision.Action.CIRCUIT_OPEN, 0, cps, state,
                priority, minPriority, "Circuit breaker OPEN. Fail fast.", snapshot);
        }

        if (state == CPSState.EMERGENCY) {
            circuitBreaker.forceOpen();
            totalCircuitOpens++;
            return decision(RetryDecision.Action.CIRCUIT_OPEN, 0, cps, state,
                priority, minPriority, "CPS EMERGENCY (>= 0.75). Circuit forced OPEN.", snapshot);
        }

        if (!tokenBucket.tryAcquire()) {
            totalRejections++;
            return decision(RetryDecision.Action.REJECT, 0, cps, state,
                priority, minPriority, "Retry budget exhausted.", snapshot);
        }

        if (!priorityManager.isAllowed(priority, cps)) {
            totalRejections++;
            return decision(RetryDecision.Action.REJECT, 0, cps, state,
                priority, minPriority,
                String.format("Priority %d < threshold %d (CPS=%.2f)", priority, minPriority, cps),
                snapshot);
        }

        long delay = adaptiveBackoff.calculateDelay(attempt, cps);
        totalRetries++;
        queueTracker.enqueue();

        return decision(RetryDecision.Action.RETRY, delay, cps, state,
            priority, minPriority,
            String.format("Retry allowed. CPS=%.2f, delay=%dms, attempt=%d/%d",
                cps, delay, attempt + 1, config.getMaxRetryAttempts()),
            snapshot);
    }

    private RetryDecision computeFallbackDecision(int priority, int attempt, Exception error) {
        if (circuitBreaker.isOpen()) {
            return decision(RetryDecision.Action.CIRCUIT_OPEN, 0, -1, CPSState.EMERGENCY,
                priority, 0, "FALLBACK: Circuit open. [" + error.getMessage() + "]", null);
        }
        if (!tokenBucket.tryAcquire()) {
            return decision(RetryDecision.Action.REJECT, 0, -1, CPSState.DEGRADED,
                priority, 0, "FALLBACK: Budget empty. [" + error.getMessage() + "]", null);
        }
        long delay = adaptiveBackoff.calculateFallbackDelay(attempt);
        return decision(RetryDecision.Action.RETRY, delay, -1, CPSState.DEGRADED,
            priority, 0, "FALLBACK: Standard retry. [" + error.getMessage() + "]", null);
    }

    private RetryDecision decision(RetryDecision.Action action, long delay, double cps,
                                    CPSState state, int priority, int minPriority,
                                    String reason, MetricsSnapshot snapshot) {
        return new RetryDecision(action, delay, cps, state, priority, minPriority, reason, snapshot);
    }

    private double getLastCps() {
        MetricsSnapshot snap = cpsEngine.getLastSnapshot();
        return snap != null ? snap.getCps() : 0.0;
    }

    // =========================================================================
    // ACCESSORS
    // =========================================================================

    public MetricsSnapshot getCurrentSnapshot() { return cpsEngine.getLastSnapshot(); }
    public SlidingWindow getSlidingWindow() { return slidingWindow; }
    public TokenBucket getTokenBucket() { return tokenBucket; }
    public CircuitBreaker getCircuitBreaker() { return circuitBreaker; }
    public CPSEngine getCpsEngine() { return cpsEngine; }
    public RecoveryManager getRecoveryManager() { return recoveryManager; }
    public CortexConfig getConfig() { return config; }

    public long getTotalDecisions() { return totalDecisions; }
    public long getTotalRetries() { return totalRetries; }
    public long getTotalRejections() { return totalRejections; }
    public long getTotalCircuitOpens() { return totalCircuitOpens; }
    public long getTotalFallbacks() { return totalFallbacks; }
    public int getCurrentQueueSize() { return queueTracker.getCurrentSize(); }

    public synchronized void reset() {
        slidingWindow.reset();
        tokenBucket.reset();
        circuitBreaker.reset();
        cpsEngine.resetWeights();
        queueTracker.reset();
        recoveryManager.reset();
        totalDecisions = totalRetries = totalRejections = totalCircuitOpens = totalFallbacks = 0;
    }

    @Override
    public String toString() {
        MetricsSnapshot snap = cpsEngine.getLastSnapshot();
        return String.format(
            "CORTEX[decisions=%d, retries=%d, rejections=%d, circuitOpens=%d, fallbacks=%d, CPS=%s]",
            totalDecisions, totalRetries, totalRejections, totalCircuitOpens, totalFallbacks,
            snap != null ? String.format("%.4f", snap.getCps()) : "N/A");
    }
}
