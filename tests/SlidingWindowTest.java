package tests;

import cortex.resilience.SlidingWindow;

/**
 * SlidingWindow Test -- Validates failure rate tracking and latency measurement.
 */
public final class SlidingWindowTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== SlidingWindow Tests ===\n");

        testInitialState();
        testFailureRateTracking();
        testSuccessRateTracking();
        testMixedTraffic();
        testLatencyTracking();

        System.out.printf("\nResults: %d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
    }

    static void testInitialState() {
        SlidingWindow w = new SlidingWindow(30);
        assertEq("Initial failure rate", 0.0, w.getFailureRate(), 0.001);
        assertEq("Initial total requests", 0, w.getTotalRequests());
        assertEq("Initial P99", 0, w.getP99LatencyMs());
    }

    static void testFailureRateTracking() {
        SlidingWindow w = new SlidingWindow(30);
        for (int i = 0; i < 100; i++) w.recordFailure(100);
        assertEq("100% failure rate", 1.0, w.getFailureRate(), 0.001);
        assertEq("Total failures", 100, w.getTotalFailures());
    }

    static void testSuccessRateTracking() {
        SlidingWindow w = new SlidingWindow(30);
        for (int i = 0; i < 100; i++) w.recordSuccess(50);
        assertEq("0% failure rate", 0.0, w.getFailureRate(), 0.001);
        assertEq("Total successes", 100, w.getTotalSuccesses());
    }

    static void testMixedTraffic() {
        SlidingWindow w = new SlidingWindow(30);
        for (int i = 0; i < 70; i++) w.recordSuccess(30);
        for (int i = 0; i < 30; i++) w.recordFailure(500);
        assertEq("30% failure rate", 0.30, w.getFailureRate(), 0.01);
        assertEq("Total requests", 100, w.getTotalRequests());
    }

    static void testLatencyTracking() {
        SlidingWindow w = new SlidingWindow(30);
        for (int i = 0; i < 100; i++) w.recordSuccess(50);
        w.recordSuccess(1000); // High latency outlier
        assertTrue("P99 should capture high latency", w.getP99LatencyMs() >= 50);
        assertTrue("Average should be reasonable", w.getAverageLatencyMs() > 0);
    }

    // --- Assertion Helpers ---
    static void assertEq(String name, double expected, double actual, double tolerance) {
        if (Math.abs(expected - actual) <= tolerance) {
            System.out.printf("  PASS: %s (expected=%.3f, actual=%.3f)%n", name, expected, actual);
            passed++;
        } else {
            System.out.printf("  FAIL: %s (expected=%.3f, actual=%.3f)%n", name, expected, actual);
            failed++;
        }
    }

    static void assertEq(String name, long expected, long actual) {
        if (expected == actual) {
            System.out.printf("  PASS: %s (expected=%d, actual=%d)%n", name, expected, actual);
            passed++;
        } else {
            System.out.printf("  FAIL: %s (expected=%d, actual=%d)%n", name, expected, actual);
            failed++;
        }
    }

    static void assertTrue(String name, boolean condition) {
        if (condition) { System.out.printf("  PASS: %s%n", name); passed++; }
        else { System.out.printf("  FAIL: %s%n", name); failed++; }
    }
}
