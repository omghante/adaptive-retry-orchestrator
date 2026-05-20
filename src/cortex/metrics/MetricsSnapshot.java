package cortex.metrics;

/**
 * Metrics Snapshot -- Point-in-time capture of all 5 CPS signals.
 *
 * Immutable record used for decision logging, debugging, and
 * historical analysis. Every retry decision creates a snapshot.
 */
public final class MetricsSnapshot {

    private final double failureRate;
    private final double latencyDeviation;
    private final double queuePressure;
    private final double budgetBurnRate;
    private final double circuitState;
    private final double cps;
    private final double[] weights;
    private final long timestampMs;

    public MetricsSnapshot(double failureRate, double latencyDeviation,
                           double queuePressure, double budgetBurnRate,
                           double circuitState, double cps, double[] weights) {
        this.failureRate = failureRate;
        this.latencyDeviation = latencyDeviation;
        this.queuePressure = queuePressure;
        this.budgetBurnRate = budgetBurnRate;
        this.circuitState = circuitState;
        this.cps = cps;
        this.weights = weights != null ? weights.clone() : new double[]{0.30, 0.25, 0.20, 0.15, 0.10};
        this.timestampMs = System.currentTimeMillis();
    }

    public double getFailureRate() { return failureRate; }
    public double getLatencyDeviation() { return latencyDeviation; }
    public double getQueuePressure() { return queuePressure; }
    public double getBudgetBurnRate() { return budgetBurnRate; }
    public double getCircuitState() { return circuitState; }
    public double getCps() { return cps; }
    public double[] getWeights() { return weights.clone(); }
    public long getTimestampMs() { return timestampMs; }

    /**
     * Returns a detailed human-readable explanation for 3 AM debugging.
     */
    public String explain() {
        StringBuilder sb = new StringBuilder();
        sb.append("CORTEX Decision Report:\n");
        sb.append(String.format("  Failure Rate:      %.3f  (weight: %.2f, contribution: %.4f)\n",
            failureRate, weights[0], weights[0] * failureRate));
        sb.append(String.format("  Latency Deviation: %.3f  (weight: %.2f, contribution: %.4f)\n",
            latencyDeviation, weights[1], weights[1] * latencyDeviation));
        sb.append(String.format("  Queue Pressure:    %.3f  (weight: %.2f, contribution: %.4f)\n",
            queuePressure, weights[2], weights[2] * queuePressure));
        sb.append(String.format("  Budget Burn Rate:  %.3f  (weight: %.2f, contribution: %.4f)\n",
            budgetBurnRate, weights[3], weights[3] * budgetBurnRate));
        sb.append(String.format("  Circuit State:     %.3f  (weight: %.2f, contribution: %.4f)\n",
            circuitState, weights[4], weights[4] * circuitState));
        sb.append("  ------------------------------------------\n");
        sb.append(String.format("  CPS = %.4f\n", cps));

        // Find top contributor
        double[] contributions = {
            weights[0] * failureRate,
            weights[1] * latencyDeviation,
            weights[2] * queuePressure,
            weights[3] * budgetBurnRate,
            weights[4] * circuitState
        };
        String[] names = {"FAILURE_RATE", "LATENCY", "QUEUE", "BUDGET", "CIRCUIT"};
        int topIdx = 0;
        for (int i = 1; i < contributions.length; i++) {
            if (contributions[i] > contributions[topIdx]) topIdx = i;
        }
        if (cps > 0) {
            sb.append(String.format("  Top contributor: %s (%.0f%% of score)\n",
                names[topIdx], (contributions[topIdx] / cps) * 100));
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return String.format("CPS=%.4f (F=%.3f L=%.3f Q=%.3f B=%.3f C=%.1f)",
            cps, failureRate, latencyDeviation, queuePressure, budgetBurnRate, circuitState);
    }
}
