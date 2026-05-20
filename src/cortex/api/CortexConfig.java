package cortex.api;

/**
 * CORTEX Configuration -- All tunable parameters in one place.
 * Builder pattern with sensible defaults for 90% of use cases.
 */
public final class CortexConfig {

    private final int windowSizeSeconds;
    private final int tokenBucketCapacity;
    private final double tokenRefillRate;
    private final int tokenSuccessBonus;
    private final double circuitFailureThreshold;
    private final long circuitSustainedDurationMs;
    private final long circuitCooldownMs;
    private final int circuitProbeCount;
    private final int circuitProbeSuccessThreshold;
    private final long backoffBaseDelayMs;
    private final long backoffMaxDelayMs;
    private final double backoffPressureFactor;
    private final double[] initialWeights;
    private final boolean adaptiveWeightsEnabled;
    private final long weightAdaptationIntervalMs;
    private final long baselineP99Ms;
    private final double latencyDeviationScale;
    private final int maxQueueCapacity;
    private final int maxRetryAttempts;
    private final boolean deterministicMode;

    private CortexConfig(Builder b) {
        this.windowSizeSeconds = b.windowSizeSeconds;
        this.tokenBucketCapacity = b.tokenBucketCapacity;
        this.tokenRefillRate = b.tokenRefillRate;
        this.tokenSuccessBonus = b.tokenSuccessBonus;
        this.circuitFailureThreshold = b.circuitFailureThreshold;
        this.circuitSustainedDurationMs = b.circuitSustainedDurationMs;
        this.circuitCooldownMs = b.circuitCooldownMs;
        this.circuitProbeCount = b.circuitProbeCount;
        this.circuitProbeSuccessThreshold = b.circuitProbeSuccessThreshold;
        this.backoffBaseDelayMs = b.backoffBaseDelayMs;
        this.backoffMaxDelayMs = b.backoffMaxDelayMs;
        this.backoffPressureFactor = b.backoffPressureFactor;
        this.initialWeights = b.initialWeights;
        this.adaptiveWeightsEnabled = b.adaptiveWeightsEnabled;
        this.weightAdaptationIntervalMs = b.weightAdaptationIntervalMs;
        this.baselineP99Ms = b.baselineP99Ms;
        this.latencyDeviationScale = b.latencyDeviationScale;
        this.maxQueueCapacity = b.maxQueueCapacity;
        this.maxRetryAttempts = b.maxRetryAttempts;
        this.deterministicMode = b.deterministicMode;
    }

    public static Builder builder() { return new Builder(); }
    public static CortexConfig defaults() { return new Builder().build(); }

    public int getWindowSizeSeconds() { return windowSizeSeconds; }
    public int getTokenBucketCapacity() { return tokenBucketCapacity; }
    public double getTokenRefillRate() { return tokenRefillRate; }
    public int getTokenSuccessBonus() { return tokenSuccessBonus; }
    public double getCircuitFailureThreshold() { return circuitFailureThreshold; }
    public long getCircuitSustainedDurationMs() { return circuitSustainedDurationMs; }
    public long getCircuitCooldownMs() { return circuitCooldownMs; }
    public int getCircuitProbeCount() { return circuitProbeCount; }
    public int getCircuitProbeSuccessThreshold() { return circuitProbeSuccessThreshold; }
    public long getBackoffBaseDelayMs() { return backoffBaseDelayMs; }
    public long getBackoffMaxDelayMs() { return backoffMaxDelayMs; }
    public double getBackoffPressureFactor() { return backoffPressureFactor; }
    public double[] getInitialWeights() { return initialWeights.clone(); }
    public boolean isAdaptiveWeightsEnabled() { return adaptiveWeightsEnabled; }
    public long getWeightAdaptationIntervalMs() { return weightAdaptationIntervalMs; }
    public long getBaselineP99Ms() { return baselineP99Ms; }
    public double getLatencyDeviationScale() { return latencyDeviationScale; }
    public int getMaxQueueCapacity() { return maxQueueCapacity; }
    public int getMaxRetryAttempts() { return maxRetryAttempts; }
    public boolean isDeterministicMode() { return deterministicMode; }

    public static final class Builder {
        private int windowSizeSeconds = 30;
        private int tokenBucketCapacity = 500;
        private double tokenRefillRate = 100.0;
        private int tokenSuccessBonus = 5;
        private double circuitFailureThreshold = 0.60;
        private long circuitSustainedDurationMs = 10_000;
        private long circuitCooldownMs = 15_000;
        private int circuitProbeCount = 5;
        private int circuitProbeSuccessThreshold = 4;
        private long backoffBaseDelayMs = 1000;
        private long backoffMaxDelayMs = 30_000;
        private double backoffPressureFactor = 10.0;
        private double[] initialWeights = {0.30, 0.25, 0.20, 0.15, 0.10};
        private boolean adaptiveWeightsEnabled = true;
        private long weightAdaptationIntervalMs = 30_000;
        private long baselineP99Ms = 100;
        private double latencyDeviationScale = 10.0;
        private int maxQueueCapacity = 1000;
        private int maxRetryAttempts = 3;
        private boolean deterministicMode = false;

        public Builder windowSize(int s) { this.windowSizeSeconds = s; return this; }
        public Builder tokenBucketCapacity(int c) { this.tokenBucketCapacity = c; return this; }
        public Builder tokenRefillRate(double r) { this.tokenRefillRate = r; return this; }
        public Builder tokenSuccessBonus(int b) { this.tokenSuccessBonus = b; return this; }
        public Builder circuitFailureThreshold(double t) { this.circuitFailureThreshold = t; return this; }
        public Builder circuitSustainedDuration(long ms) { this.circuitSustainedDurationMs = ms; return this; }
        public Builder circuitCooldown(long ms) { this.circuitCooldownMs = ms; return this; }
        public Builder circuitProbeCount(int c) { this.circuitProbeCount = c; return this; }
        public Builder circuitProbeSuccessThreshold(int t) { this.circuitProbeSuccessThreshold = t; return this; }
        public Builder backoffBaseDelay(long ms) { this.backoffBaseDelayMs = ms; return this; }
        public Builder backoffMaxDelay(long ms) { this.backoffMaxDelayMs = ms; return this; }
        public Builder backoffPressureFactor(double f) { this.backoffPressureFactor = f; return this; }
        public Builder initialWeights(double w1, double w2, double w3, double w4, double w5) {
            this.initialWeights = new double[]{w1, w2, w3, w4, w5}; return this;
        }
        public Builder adaptiveWeights(boolean e) { this.adaptiveWeightsEnabled = e; return this; }
        public Builder weightAdaptationInterval(long ms) { this.weightAdaptationIntervalMs = ms; return this; }
        public Builder baselineP99(long ms) { this.baselineP99Ms = ms; return this; }
        public Builder latencyDeviationScale(double s) { this.latencyDeviationScale = s; return this; }
        public Builder maxQueueCapacity(int c) { this.maxQueueCapacity = c; return this; }
        public Builder maxRetryAttempts(int m) { this.maxRetryAttempts = m; return this; }
        public Builder deterministicMode(boolean d) { this.deterministicMode = d; return this; }
        public CortexConfig build() { return new CortexConfig(this); }
    }
}
