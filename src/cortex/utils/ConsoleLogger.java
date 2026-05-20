package cortex.utils;

import cortex.model.CPSState;

/**
 * Console Logger -- Structured terminal output for CORTEX.
 *
 * Provides color-coded, formatted logging for simulation output,
 * decision explanations, and system state transitions.
 */
public final class ConsoleLogger {

    private static final String RESET  = "\033[0m";
    private static final String BOLD   = "\033[1m";
    private static final String DIM    = "\033[2m";
    private static final String RED    = "\033[31m";
    private static final String GREEN  = "\033[32m";
    private static final String YELLOW = "\033[33m";
    private static final String BLUE   = "\033[34m";
    private static final String CYAN   = "\033[36m";
    private static final String WHITE  = "\033[37m";

    private final String componentName;

    public ConsoleLogger(String componentName) {
        this.componentName = componentName;
    }

    public void info(String message) {
        System.out.printf("%s[%s]%s %s%n", DIM, componentName, RESET, message);
    }

    public void warn(String message) {
        System.out.printf("%s[%s] WARN:%s %s%s%n", YELLOW, componentName, RESET, YELLOW, message + RESET);
    }

    public void error(String message) {
        System.out.printf("%s[%s] ERROR:%s %s%s%n", RED, componentName, RESET, RED, message + RESET);
    }

    public void success(String message) {
        System.out.printf("%s[%s]%s %s%s%n", GREEN, componentName, RESET, GREEN, message + RESET);
    }

    public void state(CPSState state, double cps) {
        String color = stateColor(state);
        System.out.printf("%s[%s] %s%s (CPS=%.4f)%s%n",
            color, componentName, BOLD, state.name(), cps, RESET);
    }

    // --- Static Formatting Utilities ---

    public static String colorForState(CPSState state) {
        return stateColor(state);
    }

    public static String colorForSuccessRate(double rate) {
        if (rate > 0.80) return GREEN;
        if (rate > 0.30) return YELLOW;
        return RED;
    }

    public static void printDivider(char c, int width) {
        System.out.println("  " + String.valueOf(c).repeat(width));
    }

    public static void printHeader(String title) {
        printDivider('=', 76);
        System.out.printf("  %s%s%s%n", BOLD + CYAN, title, RESET);
        printDivider('=', 76);
    }

    public static void printSubHeader(String title) {
        printDivider('-', 76);
        System.out.printf("  %s%s%s%n", BOLD, title, RESET);
        printDivider('-', 76);
    }

    public static void printBanner() {
        System.out.println();
        printDivider('=', 76);
        System.out.printf("%s", BOLD + CYAN);
        System.out.println("    ____  ___  ____ _____ _______  __");
        System.out.println("   / __ |/ _ \\|  _ |_   _| ____\\ \\/ /");
        System.out.println("  | |  | | | | |_) | | | |  _|  \\  / ");
        System.out.println("  | |__| |_| |  _ <  | | | |___ /  \\ ");
        System.out.println("   \\____\\___/|_| \\_\\ |_| |_____/_/\\_\\");
        System.out.printf("%s", RESET);
        System.out.println();
        System.out.printf("  %sCOordinated Retry Throttling and EXecution%s%n", BOLD, RESET);
        System.out.printf("  %sAdaptive Retry Storm Prevention Engine%s%n", DIM, RESET);
        System.out.println();
        System.out.printf("  %sAlgorithm: Composite Pressure Score (CPS)%s%n", DIM, RESET);
        System.out.printf("  %sCPS = w1*F + w2*L + w3*Q + w4*B + w5*C%s%n", DIM, RESET);
        System.out.printf("  %sUnified decision function with adaptive weights%s%n", DIM, RESET);
        printDivider('=', 76);
    }

    public static void printSummary() {
        System.out.println();
        printDivider('=', 76);
        System.out.printf("  %sCORTEX Summary%s%n", BOLD, RESET);
        printDivider('-', 76);
        System.out.println("  CORTEX prevents retry storms by computing a Composite Pressure Score");
        System.out.println("  that unifies 5 signals into ONE decision function.");
        System.out.println();
        System.out.println("  Key innovation: All retry components (token bucket, circuit breaker,");
        System.out.println("  backoff, priority) work TOGETHER through CPS, not independently.");
        System.out.println();
        System.out.println("  Guarantee: CORTEX worst case = Amazon's current approach.");
        System.out.println("  If CPS fails, system falls back to independent component checks.");
        printDivider('=', 76);
        System.out.println();
    }

    public static String red(String s)    { return RED + s + RESET; }
    public static String green(String s)  { return GREEN + s + RESET; }
    public static String yellow(String s) { return YELLOW + s + RESET; }
    public static String cyan(String s)   { return CYAN + s + RESET; }
    public static String bold(String s)   { return BOLD + s + RESET; }
    public static String dim(String s)    { return DIM + s + RESET; }

    private static String stateColor(CPSState state) {
        return switch (state) {
            case HEALTHY   -> GREEN;
            case DEGRADED  -> YELLOW;
            case CRITICAL  -> RED;
            case EMERGENCY -> BOLD + RED;
        };
    }
}
