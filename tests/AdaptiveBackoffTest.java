package tests;

import cortex.core.AdaptiveBackoff;

/**
 * AdaptiveBackoff Test -- Validates CPS-modulated delay calculation.
 */
public final class AdaptiveBackoffTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== AdaptiveBackoff Tests ===\n");

        testDeterministicMode();
        testDelayIncreasesWithAttempt();
        testDelayIncreasesWithCPS();
        testDelayCappedAtMax();
        testFallbackDelay();

        System.out.printf("\nResults: %d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
    }

    static void testDeterministicMode() {
        AdaptiveBackoff ab = new AdaptiveBackoff(1000, 30_000, 10.0, true);
        long d1 = ab.calculateDelay(0, 0.0);
        long d2 = ab.calculateDelay(0, 0.0);
        assertEq("Deterministic: same input = same output", d1, d2);
    }

    static void testDelayIncreasesWithAttempt() {
        AdaptiveBackoff ab = new AdaptiveBackoff(1000, 30_000, 10.0, true);
        long d0 = ab.calculateDelay(0, 0.0);
        long d1 = ab.calculateDelay(1, 0.0);
        long d2 = ab.calculateDelay(2, 0.0);
        assertTrue("Delay increases: attempt 1 > attempt 0", d1 > d0);
        assertTrue("Delay increases: attempt 2 > attempt 1", d2 > d1);
    }

    static void testDelayIncreasesWithCPS() {
        AdaptiveBackoff ab = new AdaptiveBackoff(1000, 30_000, 10.0, true);
        long dHealthy = ab.calculateDelay(1, 0.0);
        long dCritical = ab.calculateDelay(1, 0.5);
        long dEmergency = ab.calculateDelay(1, 1.0);
        assertTrue("Higher CPS = longer delay (critical > healthy)", dCritical > dHealthy);
        assertTrue("Higher CPS = longer delay (emergency > critical)", dEmergency > dCritical);
    }

    static void testDelayCappedAtMax() {
        AdaptiveBackoff ab = new AdaptiveBackoff(1000, 30_000, 10.0, true);
        long d = ab.calculateDelay(20, 1.0); // Very high attempt + max CPS
        assertTrue("Delay capped at 5 minutes", d <= 300_000);
    }

    static void testFallbackDelay() {
        AdaptiveBackoff ab = new AdaptiveBackoff(1000, 30_000, 10.0, true);
        long fallback = ab.calculateFallbackDelay(1);
        long normal = ab.calculateDelay(1, 0.0);
        assertEq("Fallback = zero-CPS delay", normal, fallback);
    }

    static void assertEq(String name, long expected, long actual) {
        if (expected == actual) { System.out.printf("  PASS: %s%n", name); passed++; }
        else { System.out.printf("  FAIL: %s (expected=%d, actual=%d)%n", name, expected, actual); failed++; }
    }

    static void assertTrue(String name, boolean cond) {
        if (cond) { System.out.printf("  PASS: %s%n", name); passed++; }
        else { System.out.printf("  FAIL: %s%n", name); failed++; }
    }
}
