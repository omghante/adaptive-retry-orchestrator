package cortex.core;

import cortex.model.CPSState;

/**
 * Recovery Manager -- Prevents recovery storms via natural CPS decay.
 *
 * When a circuit breaker transitions from OPEN to CLOSED, this manager
 * ensures traffic ramps up gradually instead of flooding the recovered service.
 *
 * This is the component that prevents the October 2025 DynamoDB outage pattern:
 *   Circuit closes -> ALL traffic floods back -> service crashes again -> repeat
 *
 * With CORTEX:
 *   Circuit closes -> CPS still elevated (sliding window memory) ->
 *   traffic ramps gradually -> smooth recovery -> no oscillation
 */
public final class RecoveryManager {

    private boolean inRecovery;
    private long recoveryStartMs;
    private double recoveryStartCps;

    public RecoveryManager() {
        this.inRecovery = false;
    }

    /**
     * Called when circuit breaker transitions from OPEN to CLOSED.
     * Marks the start of a recovery phase.
     */
    public synchronized void startRecovery(double currentCps) {
        this.inRecovery = true;
        this.recoveryStartMs = System.currentTimeMillis();
        this.recoveryStartCps = currentCps;
    }

    /**
     * Checks if recovery is complete (CPS has settled back to HEALTHY).
     */
    public synchronized void evaluateRecovery(double currentCps) {
        if (!inRecovery) return;

        if (CPSState.fromCPS(currentCps) == CPSState.HEALTHY) {
            inRecovery = false;
        }
    }

    /**
     * Returns true if the system is currently in recovery mode.
     */
    public synchronized boolean isInRecovery() {
        return inRecovery;
    }

    /**
     * Returns the duration of the current recovery phase in milliseconds.
     */
    public synchronized long getRecoveryDurationMs() {
        if (!inRecovery) return 0;
        return System.currentTimeMillis() - recoveryStartMs;
    }

    /**
     * Returns the CPS at which recovery started.
     */
    public synchronized double getRecoveryStartCps() {
        return recoveryStartCps;
    }

    /**
     * Resets recovery state.
     */
    public synchronized void reset() {
        inRecovery = false;
        recoveryStartMs = 0;
        recoveryStartCps = 0;
    }
}
