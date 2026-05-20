package tests;

import cortex.core.CPSEngine;
import cortex.metrics.MetricsSnapshot;
import cortex.model.CPSState;

/**
 * CPSEngine Test -- Validates the CPS formula, state derivation, and weight bounds.
 */
public final class CPSEngineTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== CPSEngine Tests ===\n");

        testHealthySignals();
        testDegradedSignals();
        testCriticalSignals();
        testEmergencySignals();
        testMaxCPS();
        testMinCPS();
        testPriorityThreshold();
        testWeightBounds();

        System.out.printf("\nResults: %d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
    }

    static void testHealthySignals() {
        CPSEngine engine = new CPSEngine(false);
        MetricsSnapshot snap = engine.compute(0.001, 0.02, 0.03, 0.01, 0.0);
        assertTrue("Healthy CPS < 0.25", snap.getCps() < 0.25);
        assertState("Healthy state", CPSState.HEALTHY, CPSState.fromCPS(snap.getCps()));
    }

    static void testDegradedSignals() {
        CPSEngine engine = new CPSEngine(false);
        MetricsSnapshot snap = engine.compute(0.15, 0.50, 0.30, 0.40, 0.0);
        assertTrue("Degraded CPS in range", snap.getCps() >= 0.25 && snap.getCps() < 0.50);
    }

    static void testCriticalSignals() {
        CPSEngine engine = new CPSEngine(false);
        MetricsSnapshot snap = engine.compute(0.50, 1.0, 0.70, 0.80, 0.0);
        assertTrue("Critical CPS in range", snap.getCps() >= 0.50 && snap.getCps() < 0.75);
    }

    static void testEmergencySignals() {
        CPSEngine engine = new CPSEngine(false);
        MetricsSnapshot snap = engine.compute(0.90, 1.0, 0.95, 0.95, 1.0);
        assertTrue("Emergency CPS >= 0.75", snap.getCps() >= 0.75);
        assertState("Emergency state", CPSState.EMERGENCY, CPSState.fromCPS(snap.getCps()));
    }

    static void testMaxCPS() {
        CPSEngine engine = new CPSEngine(false);
        MetricsSnapshot snap = engine.compute(1.0, 1.0, 1.0, 1.0, 1.0);
        assertEq("Max CPS = 1.0", 1.0, snap.getCps(), 0.001);
    }

    static void testMinCPS() {
        CPSEngine engine = new CPSEngine(false);
        MetricsSnapshot snap = engine.compute(0.0, 0.0, 0.0, 0.0, 0.0);
        assertEq("Min CPS = 0.0", 0.0, snap.getCps(), 0.001);
    }

    static void testPriorityThreshold() {
        CPSEngine engine = new CPSEngine(false);
        assertEq("CPS 0.0 -> priority 0", 0, engine.getMinimumPriority(0.0));
        assertEq("CPS 0.30 -> priority 3", 3, engine.getMinimumPriority(0.30));
        assertEq("CPS 0.62 -> priority 6", 6, engine.getMinimumPriority(0.62));
        assertEq("CPS 0.90 -> priority 9", 9, engine.getMinimumPriority(0.90));
    }

    static void testWeightBounds() {
        CPSEngine engine = new CPSEngine(false);
        double[] weights = engine.getWeights();
        double sum = 0;
        for (double w : weights) {
            assertTrue("Weight >= 0.05", w >= 0.049);
            assertTrue("Weight <= 0.50", w <= 0.501);
            sum += w;
        }
        assertEq("Weights sum to 1.0", 1.0, sum, 0.01);
    }

    static void assertEq(String name, double expected, double actual, double tol) {
        if (Math.abs(expected - actual) <= tol) { System.out.printf("  PASS: %s%n", name); passed++; }
        else { System.out.printf("  FAIL: %s (expected=%.3f, actual=%.3f)%n", name, expected, actual); failed++; }
    }

    static void assertEq(String name, int expected, int actual) {
        if (expected == actual) { System.out.printf("  PASS: %s%n", name); passed++; }
        else { System.out.printf("  FAIL: %s (expected=%d, actual=%d)%n", name, expected, actual); failed++; }
    }

    static void assertTrue(String name, boolean cond) {
        if (cond) { System.out.printf("  PASS: %s%n", name); passed++; }
        else { System.out.printf("  FAIL: %s%n", name); failed++; }
    }

    static void assertState(String name, CPSState expected, CPSState actual) {
        if (expected == actual) { System.out.printf("  PASS: %s (%s)%n", name, actual); passed++; }
        else { System.out.printf("  FAIL: %s (expected=%s, actual=%s)%n", name, expected, actual); failed++; }
    }
}
