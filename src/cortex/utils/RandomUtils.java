package cortex.utils;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Random Utilities -- Centralized randomness for CORTEX.
 *
 * Supports deterministic mode where all random operations return
 * predictable values for testing and reproducibility.
 */
public final class RandomUtils {

    private static volatile boolean deterministicMode = false;

    private RandomUtils() {}

    /**
     * Returns a random long in [0, bound).
     * In deterministic mode: returns bound / 2 (midpoint).
     */
    public static long nextLong(long bound) {
        if (bound <= 0) return 0;
        if (deterministicMode) return bound / 2;
        return ThreadLocalRandom.current().nextLong(bound);
    }

    /**
     * Returns a random double in [0.0, 1.0).
     * In deterministic mode: returns 0.5.
     */
    public static double nextDouble() {
        if (deterministicMode) return 0.5;
        return ThreadLocalRandom.current().nextDouble();
    }

    /**
     * Returns a random int in [0, bound).
     * In deterministic mode: returns bound / 2.
     */
    public static int nextInt(int bound) {
        if (bound <= 0) return 0;
        if (deterministicMode) return bound / 2;
        return ThreadLocalRandom.current().nextInt(bound);
    }

    /**
     * Returns a random int in [origin, bound).
     */
    public static int nextInt(int origin, int bound) {
        if (deterministicMode) return (origin + bound) / 2;
        return ThreadLocalRandom.current().nextInt(origin, bound);
    }

    /**
     * Returns a Gaussian-distributed random value with mean 0 and stdev 1.
     * In deterministic mode: returns 0.0.
     */
    public static double nextGaussian() {
        if (deterministicMode) return 0.0;
        return ThreadLocalRandom.current().nextGaussian();
    }

    /**
     * Enables deterministic mode for testing.
     */
    public static void enableDeterministicMode() {
        deterministicMode = true;
    }

    /**
     * Disables deterministic mode (uses real randomness).
     */
    public static void disableDeterministicMode() {
        deterministicMode = false;
    }

    /**
     * Returns whether deterministic mode is active.
     */
    public static boolean isDeterministicMode() {
        return deterministicMode;
    }
}
