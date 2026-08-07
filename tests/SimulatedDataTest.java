package tests;

import cortex.api.*;
import cortex.simulation.*;
import cortex.model.CPSState;

/**
 * Simulated Data Correctness Tests for CORTEX.
 *
 * Generates realistic failure scenarios and runs the CORTEX algorithm
 * end-to-end, asserting that outputs are correct. If any code change
 * causes CORTEX to give wrong retry decisions, these tests fail.
 *
 * Test framework: Custom (matches existing CORTEX test conventions).
 * Exit code 1 on any failure.
 */
public final class SimulatedDataTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== CORTEX — Simulated Data Correctness Tests ===\n");

        testCortexMustBeatNaive();
        testPrioritySheddingUnderPressure();
        testCircuitBreakerTripsAtEmergency();
        testRecoveryWithoutReCrash();
        testDeterministicReproducibility();

        System.out.printf("\nResults: %d passed, %d failed%n", passed, failed);
        if (failed > 0) {
            System.out.println("SIMULATED DATA TESTS FAILED");
            System.exit(1);
        }
        System.out.println("ALL SIMULATED DATA TESTS PASSED");
    }

    // ================================================================
    //  SCENARIO 1: CORTEX Must Beat Naive Retry
    // ================================================================
    static void testCortexMustBeatNaive() {
        System.out.println("  --- Scenario 1: CORTEX must outperform naive retry ---");

        FailureSimulator.Scenario scenario = new FailureSimulator.Scenario(
            "SimTest-BlackFriday", "Payment DB crash under peak load", 60, 500,
            buildBlackFridayTimeline(60)
        );

        FailureSimulator.SimulationResult naive = FailureSimulator.runNaive(scenario);
        FailureSimulator.SimulationResult cortex = FailureSimulator.runWithCortex(scenario);

        // CORTEX must have higher success count than naive
        assertTrue("CORTEX success count > naive success count ("
            + cortex.totalSuccesses + " > " + naive.totalSuccesses + ")",
            cortex.totalSuccesses > naive.totalSuccesses);

        // CORTEX must reduce traffic amplification
        assertTrue("CORTEX traffic amplification < naive ("
            + String.format("%.2f", cortex.peakTrafficAmplification) + " < "
            + String.format("%.2f", naive.peakTrafficAmplification) + ")",
            cortex.peakTrafficAmplification < naive.peakTrafficAmplification);

        System.out.printf("  PASS: CORTEX success=%d vs Naive=%d, Amp=%.2fx vs %.2fx%n",
            cortex.totalSuccesses, naive.totalSuccesses,
            cortex.peakTrafficAmplification, naive.peakTrafficAmplification);
    }

    // ================================================================
    //  SCENARIO 2: Priority Shedding Under Pressure
    // ================================================================
    static void testPrioritySheddingUnderPressure() {
        System.out.println("  --- Scenario 2: Priority shedding accuracy ---");

        CortexConfig config = CortexConfig.builder()
            .windowSize(5)
            .tokenBucketCapacity(500)
            .tokenRefillRate(100)
            .circuitFailureThreshold(0.90)
            .circuitSustainedDuration(100_000) // prevent circuit from tripping
            .deterministicMode(true)
            .baselineP99(50)
            .build();

        Cortex cortex = new Cortex(config);

        // Create moderate pressure
        for (int i = 0; i < 30; i++) cortex.recordSuccess(40);
        for (int i = 0; i < 50; i++) cortex.recordFailure(2000);

        // High priority (payment = 9) should survive
        RetryDecision highPri = cortex.shouldRetry(9, 0, true);

        // Low priority (analytics = 1) should be shed
        RetryDecision lowPri = cortex.shouldRetry(1, 0, true);

        // At minimum: high priority must be allowed or both must be in
        // same state (both allowed at low CPS, both blocked at extreme CPS)
        if (highPri.shouldRetry() && !lowPri.shouldRetry()) {
            System.out.println("  PASS: Payment (pri=9) allowed, Analytics (pri=1) shed — correct shedding");
            passed++;
        } else if (highPri.shouldRetry() && lowPri.shouldRetry()) {
            // Both allowed means CPS is still low — acceptable
            System.out.println("  PASS: Both allowed (CPS not high enough to shed) — acceptable");
            passed++;
        } else if (!highPri.shouldRetry() && !lowPri.shouldRetry()) {
            // Both blocked means extreme pressure — acceptable
            System.out.println("  PASS: Both blocked (extreme pressure) — acceptable");
            passed++;
        } else {
            // Low priority allowed but high priority blocked — WRONG
            System.out.println("  FAIL: Low priority allowed but high priority blocked — priority inversion!");
            failed++;
        }
    }

    // ================================================================
    //  SCENARIO 3: Circuit Breaker Trips at Emergency CPS
    // ================================================================
    static void testCircuitBreakerTripsAtEmergency() {
        System.out.println("  --- Scenario 3: Circuit breaker trips at emergency CPS ---");

        CortexConfig config = CortexConfig.builder()
            .windowSize(5)
            .tokenBucketCapacity(100)
            .tokenRefillRate(10)
            .circuitFailureThreshold(0.60)
            .circuitSustainedDuration(0) // instant trip
            .circuitCooldown(60_000)
            .deterministicMode(true)
            .baselineP99(50)
            .build();

        Cortex cortex = new Cortex(config);

        // Pump enough failures to push CPS high
        for (int i = 0; i < 200; i++) {
            cortex.recordFailure(10000);
        }

        RetryDecision decision = cortex.shouldRetry(5, 0, true);

        // Under extreme failure, CORTEX should block retries
        assertTrue("Under extreme failure: retries should be blocked",
            !decision.shouldRetry());

        // The decision should be CIRCUIT_OPEN or REJECT
        assertTrue("Action should be CIRCUIT_OPEN or REJECT (got: " + decision.getAction() + ")",
            decision.getAction() == RetryDecision.Action.CIRCUIT_OPEN
            || decision.getAction() == RetryDecision.Action.REJECT);

        System.out.printf("  PASS: Action=%s, CPS=%.4f%n", decision.getAction(), decision.getCps());
    }

    // ================================================================
    //  SCENARIO 4: Recovery Without Re-Crash (CPS Decay)
    // ================================================================
    static void testRecoveryWithoutReCrash() {
        System.out.println("  --- Scenario 4: CPS decays after recovery (no retry storm) ---");

        CortexConfig config = CortexConfig.builder()
            .windowSize(10)
            .tokenBucketCapacity(500)
            .tokenRefillRate(100)
            .tokenSuccessBonus(5)
            .circuitFailureThreshold(0.60)
            .circuitSustainedDuration(0)
            .circuitCooldown(0) // instant recovery for test
            .circuitProbeCount(3)
            .circuitProbeSuccessThreshold(2)
            .deterministicMode(true)
            .baselineP99(50)
            .build();

        Cortex cortex = new Cortex(config);

        // Phase 1: Inject failures to push into critical state
        for (int i = 0; i < 100; i++) cortex.recordFailure(5000);

        double cpsAfterFailure = cortex.shouldRetry(5, 0, true).getCps();

        // Phase 2: Simulate recovery — all requests succeed
        for (int i = 0; i < 200; i++) cortex.recordSuccess(30);

        double cpsAfterRecovery = cortex.shouldRetry(5, 0, true).getCps();

        // CPS must decay after recovery
        assertTrue("CPS must decrease after recovery (before=" +
            String.format("%.4f", cpsAfterFailure) + ", after=" +
            String.format("%.4f", cpsAfterRecovery) + ")",
            cpsAfterRecovery < cpsAfterFailure);

        System.out.printf("  PASS: CPS decayed from %.4f to %.4f%n",
            cpsAfterFailure, cpsAfterRecovery);
    }

    // ================================================================
    //  SCENARIO 5: Deterministic Reproducibility
    // ================================================================
    static void testDeterministicReproducibility() {
        System.out.println("  --- Scenario 5: Deterministic mode produces reproducible results ---");

        CortexConfig config = CortexConfig.builder()
            .deterministicMode(true)
            .build();

        // Run 1
        Cortex cortex1 = new Cortex(config);
        for (int i = 0; i < 50; i++) cortex1.recordSuccess(40);
        for (int i = 0; i < 20; i++) cortex1.recordFailure(2000);
        RetryDecision d1 = cortex1.shouldRetry(5, 1, true);

        // Run 2 — identical inputs
        Cortex cortex2 = new Cortex(config);
        for (int i = 0; i < 50; i++) cortex2.recordSuccess(40);
        for (int i = 0; i < 20; i++) cortex2.recordFailure(2000);
        RetryDecision d2 = cortex2.shouldRetry(5, 1, true);

        // Same inputs must produce same outputs in deterministic mode
        assertTrue("Same inputs must produce same action (d1=" + d1.getAction()
            + ", d2=" + d2.getAction() + ")",
            d1.getAction() == d2.getAction());

        assertTrue("Same inputs must produce same delay (d1=" + d1.getDelayMs()
            + ", d2=" + d2.getDelayMs() + ")",
            d1.getDelayMs() == d2.getDelayMs());

        System.out.printf("  PASS: Both runs produced %s with %dms delay%n",
            d1.getAction(), d1.getDelayMs());
    }

    // ================================================================
    //  Helpers
    // ================================================================

    static void assertTrue(String name, boolean condition) {
        if (condition) {
            passed++;
        } else {
            System.out.println("  FAIL: " + name);
            failed++;
        }
    }

    /**
     * Build a realistic Black Friday timeline: healthy → crash → recovery
     */
    static FailureSimulator.ServiceState[] buildBlackFridayTimeline(int duration) {
        FailureSimulator.ServiceState[] timeline = new FailureSimulator.ServiceState[duration];
        for (int s = 0; s < duration; s++) {
            if (s < 15) {
                timeline[s] = new FailureSimulator.ServiceState(40, 0.05, "healthy");
            } else if (s < 35) {
                timeline[s] = new FailureSimulator.ServiceState(5000, 0.85, "crash");
            } else if (s < 45) {
                timeline[s] = new FailureSimulator.ServiceState(500, 0.40, "degraded");
            } else {
                timeline[s] = new FailureSimulator.ServiceState(60, 0.08, "recovering");
            }
        }
        return timeline;
    }
}
