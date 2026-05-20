package cortex.model;

/**
 * Service Health -- Aggregated health snapshot of a downstream service.
 *
 * Computed from the metrics layer and consumed by the CPS engine.
 * Represents the instantaneous health view at a point in time.
 */
public final class ServiceHealth {

    private final String serviceId;
    private final double failureRate;
    private final double latencyDeviation;
    private final double queuePressure;
    private final double budgetBurnRate;
    private final double circuitStateValue;
    private final CPSState systemState;
    private final long timestampMs;

    public ServiceHealth(String serviceId, double failureRate, double latencyDeviation,
                         double queuePressure, double budgetBurnRate,
                         double circuitStateValue, CPSState systemState) {
        this.serviceId = serviceId;
        this.failureRate = failureRate;
        this.latencyDeviation = latencyDeviation;
        this.queuePressure = queuePressure;
        this.budgetBurnRate = budgetBurnRate;
        this.circuitStateValue = circuitStateValue;
        this.systemState = systemState;
        this.timestampMs = System.currentTimeMillis();
    }

    public String getServiceId() { return serviceId; }
    public double getFailureRate() { return failureRate; }
    public double getLatencyDeviation() { return latencyDeviation; }
    public double getQueuePressure() { return queuePressure; }
    public double getBudgetBurnRate() { return budgetBurnRate; }
    public double getCircuitStateValue() { return circuitStateValue; }
    public CPSState getSystemState() { return systemState; }
    public long getTimestampMs() { return timestampMs; }

    /**
     * Returns true if the service is considered healthy (CPS < 0.25).
     */
    public boolean isHealthy() {
        return systemState == CPSState.HEALTHY;
    }

    /**
     * Returns true if the service is in critical or worse state.
     */
    public boolean isCritical() {
        return systemState == CPSState.CRITICAL || systemState == CPSState.EMERGENCY;
    }

    @Override
    public String toString() {
        return String.format(
            "ServiceHealth[%s: F=%.3f L=%.3f Q=%.3f B=%.3f C=%.1f -> %s]",
            serviceId, failureRate, latencyDeviation, queuePressure,
            budgetBurnRate, circuitStateValue, systemState
        );
    }
}
