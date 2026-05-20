package cortex.simulation;

import cortex.simulation.FailureSimulator.Scenario;
import cortex.simulation.FailureSimulator.ServiceState;

/**
 * UPI Surge Scenario -- Bank verification API overload on salary day.
 * Tests gradual degradation (memory leak pattern) where latency detection
 * provides the earliest warning signal before failures spike.
 */
public final class UpiSurgeScenario {

    public static Scenario create() {
        int duration = 90;
        ServiceState[] timeline = new ServiceState[duration];
        for (int i = 0; i < duration; i++) {
            if (i < 30) {
                // Slow degradation -- salary day transactions building up
                double lat = 30 + i * 10;
                double fail = 0.001 + i * 0.005;
                timeline[i] = new ServiceState(lat, Math.min(fail, 0.50), "Slowly degrading");
            } else if (i < 50) {
                // Accelerating degradation -- bank API overwhelmed
                double lat = 330 + (i - 30) * 50;
                double fail = 0.15 + (i - 30) * 0.03;
                timeline[i] = new ServiceState(lat, Math.min(fail, 0.90), "Accelerating failure");
            } else if (i < 60) {
                // Critical -- bank API barely responding
                timeline[i] = new ServiceState(3000, 0.85, "Critical");
            } else if (i < 70) {
                // Recovery -- bank team scales up infrastructure
                double lat = 3000 - (i - 60) * 280;
                double fail = 0.85 - (i - 60) * 0.08;
                timeline[i] = new ServiceState(Math.max(lat, 40), Math.max(fail, 0.01), "Recovering");
            } else {
                // Recovered
                timeline[i] = new ServiceState(40, 0.002, "Recovered");
            }
        }
        return new Scenario(
            "UPI Salary Day Surge (Bank API Overload)",
            "Bank verification API degrades under salary-day transaction volume.\nTests CORTEX's early latency detection and gradual response.",
            duration, 8000, timeline);
    }
}
