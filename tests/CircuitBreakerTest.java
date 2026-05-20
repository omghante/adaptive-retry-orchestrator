package tests;

import cortex.resilience.CircuitBreaker;

/**
 * CircuitBreaker Test -- Validates state transitions and failure isolation.
 */
public final class CircuitBreakerTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== CircuitBreaker Tests ===\n");

        testInitialState();
        testAllowsRequestsWhenClosed();
        testTripsOnSustainedFailure();
        testHalfOpenProbeRecovery();
        testForceOpen();
        testStateValues();

        System.out.printf("\nResults: %d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
    }

    static void testInitialState() {
        CircuitBreaker cb = new CircuitBreaker(0.60, 10_000, 15_000, 5, 4);
        assertState("Initial state", CircuitBreaker.State.CLOSED, cb.getState());
        assertTrue("Initial allows requests", cb.allowRequest());
    }

    static void testAllowsRequestsWhenClosed() {
        CircuitBreaker cb = new CircuitBreaker(0.60, 10_000, 15_000, 5, 4);
        for (int i = 0; i < 100; i++) assertTrue("Closed allows request " + i, cb.allowRequest());
    }

    static void testTripsOnSustainedFailure() {
        // Use 0ms sustained duration for instant trip in tests
        CircuitBreaker cb = new CircuitBreaker(0.60, 0, 15_000, 5, 4);
        cb.evaluateFailureRate(0.70); // First call: starts the failure timer
        cb.evaluateFailureRate(0.70); // Second call: checks sustained duration (0ms elapsed >= 0ms threshold)
        assertState("Trips on sustained failure", CircuitBreaker.State.OPEN, cb.getState());
        assertTrue("Open rejects requests", !cb.allowRequest());
    }

    static void testHalfOpenProbeRecovery() {
        CircuitBreaker cb = new CircuitBreaker(0.60, 0, 0, 5, 4); // 0ms cooldown for test
        cb.evaluateFailureRate(0.70); // First call: starts timer
        cb.evaluateFailureRate(0.70); // Second call: trips circuit
        // With 0ms cooldown, getState() auto-transitions OPEN -> HALF_OPEN immediately
        assertState("Auto-transitions to HALF_OPEN", CircuitBreaker.State.HALF_OPEN, cb.getState());
        assertEq("Trip recorded", 1, cb.getTotalTrips());

        // Cooldown = 0ms, so next check goes HALF_OPEN
        assertTrue("HALF_OPEN allows probe", cb.allowRequest());

        // Send 5 probes, 4 succeed
        cb.recordSuccess();
        cb.recordSuccess();
        cb.recordSuccess();
        cb.recordSuccess();
        cb.recordFailure(); // 4 success, 1 fail

        assertState("Recovers to CLOSED", CircuitBreaker.State.CLOSED, cb.getState());
        assertEq("Recovery count", 1, cb.getTotalRecoveries());
    }

    static void testForceOpen() {
        CircuitBreaker cb = new CircuitBreaker(0.60, 10_000, 15_000, 5, 4);
        assertState("Starts CLOSED", CircuitBreaker.State.CLOSED, cb.getState());
        cb.forceOpen();
        assertState("Forced to OPEN", CircuitBreaker.State.OPEN, cb.getState());
    }

    static void testStateValues() {
        assertEq("CLOSED = 0.0", 0.0, CircuitBreaker.State.CLOSED.getValue(), 0.001);
        assertEq("HALF_OPEN = 0.5", 0.5, CircuitBreaker.State.HALF_OPEN.getValue(), 0.001);
        assertEq("OPEN = 1.0", 1.0, CircuitBreaker.State.OPEN.getValue(), 0.001);
    }

    static void assertState(String name, CircuitBreaker.State expected, CircuitBreaker.State actual) {
        if (expected == actual) { System.out.printf("  PASS: %s (%s)%n", name, actual); passed++; }
        else { System.out.printf("  FAIL: %s (expected=%s, actual=%s)%n", name, expected, actual); failed++; }
    }

    static void assertEq(String name, double expected, double actual, double tol) {
        if (Math.abs(expected - actual) <= tol) { System.out.printf("  PASS: %s%n", name); passed++; }
        else { System.out.printf("  FAIL: %s (expected=%.3f, actual=%.3f)%n", name, expected, actual); failed++; }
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
