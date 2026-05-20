package cortex.simulation;

import cortex.simulation.FailureSimulator.Scenario;
import cortex.simulation.FailureSimulator.ServiceState;

/**
 * Food Delivery Scenario -- Restaurant database crash during dinner rush.
 * The detailed scenario from Part 3 of the CORTEX documentation.
 * Tests priority-based shedding: active deliveries survive while search degrades.
 */
public final class FoodDeliveryScenario {

    public static Scenario create() {
        int duration = 75;
        ServiceState[] timeline = new ServiceState[duration];
        for (int i = 0; i < duration; i++) {
            if (i < 15) {
                // Dinner rush starts -- latency creeping up
                double lat = 25 + i * 10;
                double fail = 0.001 + i * 0.003;
                timeline[i] = new ServiceState(lat, Math.min(fail, 0.15), "Peak traffic");
            } else if (i < 25) {
                // Database I/O saturating
                double lat = 175 + (i - 15) * 100;
                double fail = 0.05 + (i - 15) * 0.06;
                timeline[i] = new ServiceState(lat, Math.min(fail, 0.70), "DB saturating");
            } else if (i < 35) {
                // Database crashes
                timeline[i] = new ServiceState(5000, 0.92, "DB crashed");
            } else if (i < 42) {
                // Recovery after DB restart
                double lat = 5000 - (i - 35) * 650;
                double fail = 0.92 - (i - 35) * 0.12;
                timeline[i] = new ServiceState(Math.max(lat, 40), Math.max(fail, 0.03), "Recovering");
            } else {
                // Fully recovered
                timeline[i] = new ServiceState(30, 0.002, "Recovered");
            }
        }
        return new Scenario(
            "Food Delivery Dinner Rush (Restaurant DB Crash)",
            "Restaurant database crashes during peak dinner orders.\nTests priority shedding: active deliveries must survive.",
            duration, 8000, timeline);
    }
}
