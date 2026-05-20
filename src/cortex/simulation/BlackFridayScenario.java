package cortex.simulation;

import cortex.simulation.FailureSimulator.Scenario;
import cortex.simulation.FailureSimulator.ServiceState;

/**
 * Black Friday Scenario -- Payment database slowdown during peak e-commerce traffic.
 * Simulates gradual degradation -> total failure -> recovery cycle.
 */
public final class BlackFridayScenario {

    public static Scenario create() {
        int duration = 60;
        ServiceState[] timeline = new ServiceState[duration];
        for (int i = 0; i < duration; i++) {
            if (i < 5) {
                timeline[i] = new ServiceState(40, 0.002, "Normal");
            } else if (i < 10) {
                double lat = 40 + (i - 5) * 160;
                double fail = 0.002 + (i - 5) * 0.06;
                timeline[i] = new ServiceState(lat, fail, "Degrading");
            } else if (i < 20) {
                double lat = 800 + (i - 10) * 200;
                double fail = 0.30 + (i - 10) * 0.05;
                timeline[i] = new ServiceState(lat, Math.min(fail, 0.90), "Failing");
            } else if (i < 30) {
                timeline[i] = new ServiceState(5000, 0.95, "Dead");
            } else if (i < 35) {
                double lat = 5000 - (i - 30) * 900;
                double fail = 0.95 - (i - 30) * 0.15;
                timeline[i] = new ServiceState(Math.max(lat, 100), Math.max(fail, 0.05), "Recovering");
            } else {
                timeline[i] = new ServiceState(50, 0.005, "Recovered");
            }
        }
        return new Scenario(
            "Payment Service Slowdown (Black Friday)",
            "Payment database runs out of memory during peak traffic.\nSimulates gradual degradation -> failure -> recovery cycle.",
            duration, 10000, timeline);
    }
}
