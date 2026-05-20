package cortex.core;

import cortex.model.RequestPriority;

/**
 * Priority Manager -- CPS-driven priority-based load shedding.
 *
 * Determines which requests are allowed to retry based on CPS.
 * As pressure increases, lower-priority traffic is shed first:
 *
 *   CPS 0.30 -> Analytics (1), Recommendations (2) dropped
 *   CPS 0.60 -> Search (4), Content (5) also dropped
 *   CPS 0.90 -> Only Payment (9) and Health Checks (10) survive
 */
public final class PriorityManager {

    /**
     * Computes the minimum priority level required for retry acceptance.
     * Formula: minPriority = floor(CPS * 10)
     *
     * @param cps The current Composite Pressure Score
     * @return Minimum priority level (0-10) required
     */
    public int getMinimumPriority(double cps) {
        return (int) Math.floor(Math.max(0.0, Math.min(1.0, cps)) * 10);
    }

    /**
     * Checks whether a request with the given priority should be allowed to retry.
     *
     * @param priority The request's priority
     * @param cps      The current CPS value
     * @return true if the request is allowed to retry
     */
    public boolean isAllowed(RequestPriority priority, double cps) {
        return priority.getLevel() >= getMinimumPriority(cps);
    }

    /**
     * Checks whether a request with the given numeric priority should be allowed.
     *
     * @param priorityLevel The request's priority level (1-10)
     * @param cps           The current CPS value
     * @return true if the request is allowed
     */
    public boolean isAllowed(int priorityLevel, double cps) {
        return priorityLevel >= getMinimumPriority(cps);
    }

    /**
     * Returns a human-readable explanation of what's currently allowed.
     */
    public String explainShedding(double cps) {
        int minPriority = getMinimumPriority(cps);
        if (minPriority == 0) return "All priorities allowed (no shedding)";

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Min priority: %d | ", minPriority));
        sb.append("Allowed: ");

        boolean first = true;
        for (RequestPriority p : RequestPriority.values()) {
            if (p.getLevel() >= minPriority) {
                if (!first) sb.append(", ");
                sb.append(p.name());
                first = false;
            }
        }

        sb.append(" | Shed: ");
        first = true;
        for (RequestPriority p : RequestPriority.values()) {
            if (p.getLevel() < minPriority) {
                if (!first) sb.append(", ");
                sb.append(p.name());
                first = false;
            }
        }

        return sb.toString();
    }
}
