package cortex.utils;

/**
 * Time Utilities -- Centralized time operations for CORTEX.
 *
 * All time-dependent operations go through this class to enable
 * deterministic testing and consistent time resolution.
 */
public final class TimeUtils {

    private static volatile long fixedTimeMs = -1;

    private TimeUtils() {}

    /**
     * Returns the current time in milliseconds.
     * In production: System.currentTimeMillis()
     * In test mode: returns the fixed time set by setFixedTime()
     */
    public static long nowMs() {
        return fixedTimeMs >= 0 ? fixedTimeMs : System.currentTimeMillis();
    }

    /**
     * Returns the current time in seconds.
     */
    public static long nowSeconds() {
        return nowMs() / 1000;
    }

    /**
     * Fixes time at a specific value for deterministic testing.
     */
    public static void setFixedTime(long timeMs) {
        fixedTimeMs = timeMs;
    }

    /**
     * Advances the fixed time by the specified duration.
     * Only works when fixed time is active.
     */
    public static void advanceTime(long deltaMs) {
        if (fixedTimeMs >= 0) {
            fixedTimeMs += deltaMs;
        }
    }

    /**
     * Resets to real system time.
     */
    public static void resetToSystemTime() {
        fixedTimeMs = -1;
    }

    /**
     * Returns true if time is currently fixed (test mode).
     */
    public static boolean isFixedTime() {
        return fixedTimeMs >= 0;
    }

    /**
     * Formats milliseconds into a human-readable duration string.
     */
    public static String formatDuration(long ms) {
        if (ms < 1000) return ms + "ms";
        if (ms < 60_000) return String.format("%.1fs", ms / 1000.0);
        if (ms < 3_600_000) return String.format("%.1fmin", ms / 60_000.0);
        return String.format("%.1fh", ms / 3_600_000.0);
    }
}
