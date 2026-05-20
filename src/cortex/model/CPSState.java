package cortex.model;

/**
 * System state derived from the Composite Pressure Score.
 * Maps CPS ranges to operational states with clear behavioral boundaries.
 */
public enum CPSState {

    HEALTHY(0.00, 0.25, "System operating normally. All retries allowed."),
    DEGRADED(0.25, 0.50, "System under pressure. Non-essential retries suspended."),
    CRITICAL(0.50, 0.75, "System critical. Only high-priority retries permitted."),
    EMERGENCY(0.75, 1.00, "System in self-preservation. Circuit forced open.");

    private final double lowerBound;
    private final double upperBound;
    private final String description;

    CPSState(double lowerBound, double upperBound, String description) {
        this.lowerBound = lowerBound;
        this.upperBound = upperBound;
        this.description = description;
    }

    public double getLowerBound() { return lowerBound; }
    public double getUpperBound() { return upperBound; }
    public String getDescription() { return description; }

    /**
     * Derives the system state from a CPS value.
     */
    public static CPSState fromCPS(double cps) {
        if (cps < 0.25) return HEALTHY;
        if (cps < 0.50) return DEGRADED;
        if (cps < 0.75) return CRITICAL;
        return EMERGENCY;
    }
}
