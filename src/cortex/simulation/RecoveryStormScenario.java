package cortex.simulation;

import cortex.simulation.FailureSimulator.Scenario;
import cortex.simulation.FailureSimulator.ServiceState;

/**
 * Recovery Storm Scenario -- Sudden crash + restart (DNS failure pattern).
 * Based on the actual AWS DynamoDB outage of October 2025.
 * Tests CORTEX's ability to prevent oscillating recovery storms.
 */
public final class RecoveryStormScenario {

    public static Scenario create() {
        int duration = 45;
        ServiceState[] timeline = new ServiceState[duration];
        for (int i = 0; i < duration; i++) {
            if (i < 5) {
                timeline[i] = new ServiceState(30, 0.001, "Normal");
            } else if (i < 8) {
                timeline[i] = new ServiceState(5000, 0.98, "Crashed");
            } else if (i < 15) {
                timeline[i] = new ServiceState(5000, 0.99, "Down");
            } else if (i < 18) {
                double fail = 0.99 - (i - 15) * 0.30;
                timeline[i] = new ServiceState(200, Math.max(fail, 0.05), "Recovering");
            } else {
                timeline[i] = new ServiceState(35, 0.002, "Recovered");
            }
        }
        return new Scenario(
            "Sudden Service Crash (DNS Failure Pattern)",
            "Service crashes instantly and recovers after 10 seconds.\nTests recovery storm prevention -- the DynamoDB Oct 2025 pattern.",
            duration, 10000, timeline);
    }
}
