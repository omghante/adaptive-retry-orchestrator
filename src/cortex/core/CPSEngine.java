package cortex.core;

import cortex.metrics.MetricsSnapshot;
import cortex.model.CPSState;

/**
 * Composite Pressure Score (CPS) Engine -- The Brain of CORTEX
 *
 * Computes a single unified score from 0.0 to 1.0 representing system pressure.
 * This score drives ALL retry decisions: permission, delay, priority, circuit state.
 *
 * Formula:
 *   CPS = w1*F + w2*L + w3*Q + w4*B + w5*C
 *
 * Weights are adaptive: they self-adjust every 30 seconds based on
 * which signal was the best leading indicator of actual failure.
 * Adaptation is bounded (min 0.05, max 0.50, max 2% change per cycle).
 */
public final class CPSEngine {

    private static final int W_FAILURE = 0;
    private static final int W_LATENCY = 1;
    private static final int W_QUEUE = 2;
    private static final int W_BUDGET = 3;
    private static final int W_CIRCUIT = 4;
    private static final int NUM_WEIGHTS = 5;

    private static final double[] DEFAULT_WEIGHTS = {0.30, 0.25, 0.20, 0.15, 0.10};
    private static final double MIN_WEIGHT = 0.05;
    private static final double MAX_WEIGHT = 0.50;
    private static final double MAX_ADJUSTMENT = 0.02;
    private static final double MAX_DRIFT_FROM_DEFAULT = 0.40;

    private final boolean adaptiveWeightsEnabled;
    private final long adaptationIntervalMs;

    private final double[] weights;
    private long lastAdaptationMs;
    private MetricsSnapshot lastSnapshot;

    // History for correlation analysis
    private final double[] failureRateHistory;
    private final double[] latencyHistory;
    private final double[] queueHistory;
    private final double[] budgetHistory;
    private final double[] circuitHistory;
    private int historyIndex;
    private int historyCount;
    private static final int HISTORY_SIZE = 60;

    public CPSEngine(boolean adaptiveWeightsEnabled) {
        this(DEFAULT_WEIGHTS.clone(), adaptiveWeightsEnabled, 30_000L);
    }

    public CPSEngine(double[] initialWeights, boolean adaptiveWeightsEnabled, long adaptationIntervalMs) {
        if (initialWeights.length != NUM_WEIGHTS) {
            throw new IllegalArgumentException("Exactly 5 weights required");
        }
        this.weights = initialWeights.clone();
        this.adaptiveWeightsEnabled = adaptiveWeightsEnabled;
        this.adaptationIntervalMs = adaptationIntervalMs;
        this.lastAdaptationMs = System.currentTimeMillis();

        this.failureRateHistory = new double[HISTORY_SIZE];
        this.latencyHistory = new double[HISTORY_SIZE];
        this.queueHistory = new double[HISTORY_SIZE];
        this.budgetHistory = new double[HISTORY_SIZE];
        this.circuitHistory = new double[HISTORY_SIZE];
        this.historyIndex = 0;
        this.historyCount = 0;

        normalizeWeights();
    }

    /**
     * Computes the Composite Pressure Score from 5 input signals.
     * Returns a MetricsSnapshot with the result and all inputs.
     */
    public synchronized MetricsSnapshot compute(double failureRate, double latencyDeviation,
                                                 double queuePressure, double budgetBurnRate,
                                                 double circuitState) {
        double f = clamp(failureRate);
        double l = clamp(latencyDeviation);
        double q = clamp(queuePressure);
        double b = clamp(budgetBurnRate);
        double c = clamp(circuitState);

        recordHistory(f, l, q, b, c);

        double cps = weights[W_FAILURE] * f
                   + weights[W_LATENCY] * l
                   + weights[W_QUEUE] * q
                   + weights[W_BUDGET] * b
                   + weights[W_CIRCUIT] * c;
        cps = clamp(cps);

        if (adaptiveWeightsEnabled) {
            maybeAdaptWeights();
        }

        lastSnapshot = new MetricsSnapshot(f, l, q, b, c, cps, weights);
        return lastSnapshot;
    }

    /**
     * Returns the minimum request priority for a given CPS value.
     */
    public int getMinimumPriority(double cps) {
        return (int) Math.floor(clamp(cps) * 10);
    }

    public synchronized double[] getWeights() { return weights.clone(); }
    public synchronized MetricsSnapshot getLastSnapshot() { return lastSnapshot; }
    public boolean isAdaptiveWeightsEnabled() { return adaptiveWeightsEnabled; }

    public synchronized void resetWeights() {
        System.arraycopy(DEFAULT_WEIGHTS, 0, weights, 0, NUM_WEIGHTS);
        historyIndex = 0;
        historyCount = 0;
    }

    // --- Private Methods ---

    private void recordHistory(double f, double l, double q, double b, double c) {
        int idx = historyIndex % HISTORY_SIZE;
        failureRateHistory[idx] = f;
        latencyHistory[idx] = l;
        queueHistory[idx] = q;
        budgetHistory[idx] = b;
        circuitHistory[idx] = c;
        historyIndex++;
        historyCount = Math.min(historyCount + 1, HISTORY_SIZE);
    }

    private void maybeAdaptWeights() {
        long now = System.currentTimeMillis();
        if (now - lastAdaptationMs < adaptationIntervalMs) return;
        if (historyCount < 10) return;

        lastAdaptationMs = now;

        double[] correlations = new double[NUM_WEIGHTS];
        correlations[W_FAILURE] = 0;
        correlations[W_LATENCY] = computeLeadingCorrelation(latencyHistory);
        correlations[W_QUEUE] = computeLeadingCorrelation(queueHistory);
        correlations[W_BUDGET] = computeLeadingCorrelation(budgetHistory);
        correlations[W_CIRCUIT] = computeLeadingCorrelation(circuitHistory);

        int bestSignal = W_LATENCY;
        double bestCorrelation = correlations[W_LATENCY];
        for (int i = W_QUEUE; i < NUM_WEIGHTS; i++) {
            if (correlations[i] > bestCorrelation) {
                bestCorrelation = correlations[i];
                bestSignal = i;
            }
        }

        if (bestCorrelation < 0.1) return;

        double boost = MAX_ADJUSTMENT;
        double reduction = boost / (NUM_WEIGHTS - 1);
        for (int i = 0; i < NUM_WEIGHTS; i++) {
            if (i == bestSignal) {
                weights[i] = Math.min(MAX_WEIGHT, weights[i] + boost);
            } else {
                weights[i] = Math.max(MIN_WEIGHT, weights[i] - reduction);
            }
        }
        normalizeWeights();
        checkDrift();
    }

    private double computeLeadingCorrelation(double[] signalHistory) {
        if (historyCount < 10) return 0.0;
        int count = Math.min(historyCount, HISTORY_SIZE);
        double totalCorrelation = 0;
        int correlationSamples = 0;

        for (int i = 5; i < count; i++) {
            int fIdx = (historyIndex - count + i) % HISTORY_SIZE;
            int fIdxPrev = (historyIndex - count + i - 1) % HISTORY_SIZE;
            if (fIdx < 0) fIdx += HISTORY_SIZE;
            if (fIdxPrev < 0) fIdxPrev += HISTORY_SIZE;

            double failureJump = failureRateHistory[fIdx] - failureRateHistory[fIdxPrev];
            if (failureJump > 0.10) {
                double signalRise = 0;
                for (int lag = 2; lag <= Math.min(5, i); lag++) {
                    int lagIdx = (historyIndex - count + i - lag) % HISTORY_SIZE;
                    int lagIdxPrev = (historyIndex - count + i - lag - 1) % HISTORY_SIZE;
                    if (lagIdx < 0) lagIdx += HISTORY_SIZE;
                    if (lagIdxPrev < 0) lagIdxPrev += HISTORY_SIZE;
                    signalRise = Math.max(signalRise, signalHistory[lagIdx] - signalHistory[lagIdxPrev]);
                }
                totalCorrelation += signalRise;
                correlationSamples++;
            }
        }
        if (correlationSamples == 0) return 0.0;
        return Math.min(1.0, totalCorrelation / correlationSamples);
    }

    private void normalizeWeights() {
        double sum = 0;
        for (double w : weights) sum += w;
        if (sum > 0) {
            for (int i = 0; i < NUM_WEIGHTS; i++) weights[i] /= sum;
        }
    }

    private void checkDrift() {
        double totalDrift = 0;
        for (int i = 0; i < NUM_WEIGHTS; i++) {
            totalDrift += Math.abs(weights[i] - DEFAULT_WEIGHTS[i]);
        }
        if (totalDrift / NUM_WEIGHTS > MAX_DRIFT_FROM_DEFAULT) {
            if (historyCount > 0) {
                int lastIdx = (historyIndex - 1) % HISTORY_SIZE;
                if (lastIdx < 0) lastIdx += HISTORY_SIZE;
                if (failureRateHistory[lastIdx] > 0.30) {
                    System.arraycopy(DEFAULT_WEIGHTS, 0, weights, 0, NUM_WEIGHTS);
                }
            }
        }
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
