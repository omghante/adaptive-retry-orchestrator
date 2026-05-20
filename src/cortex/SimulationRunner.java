package cortex;

import cortex.simulation.*;
import cortex.simulation.FailureSimulator.*;
import cortex.utils.ConsoleLogger;

/**
 * Simulation Runner -- Executes all failure scenarios and outputs comparison results.
 *
 * Usage:
 *   javac -d out --release 21 $(find src -name "*.java")
 *   java -cp out cortex.SimulationRunner
 */
public final class SimulationRunner {

    private static final String RESET  = "\033[0m";
    private static final String BOLD   = "\033[1m";
    private static final String DIM    = "\033[2m";
    private static final String RED    = "\033[31m";
    private static final String GREEN  = "\033[32m";
    private static final String YELLOW = "\033[33m";
    private static final String CYAN   = "\033[36m";

    public static void main(String[] args) {
        ConsoleLogger.printBanner();

        Scenario[] scenarios = {
            BlackFridayScenario.create(),
            RecoveryStormScenario.create(),
            FoodDeliveryScenario.create(),
            UpiSurgeScenario.create()
        };

        for (Scenario scenario : scenarios) {
            runAndCompare(scenario);
        }

        ConsoleLogger.printSummary();
    }

    private static void runAndCompare(Scenario scenario) {
        System.out.println();
        ConsoleLogger.printHeader(scenario.name);
        System.out.println(DIM + "  " + scenario.description.replace("\n", "\n  ") + RESET);
        System.out.println();

        System.out.printf("%s  Running WITHOUT CORTEX (naive retry)...%s%n", DIM, RESET);
        SimulationResult naive = FailureSimulator.runNaive(scenario);

        System.out.printf("%s  Running WITH CORTEX...%s%n%n", DIM, RESET);
        SimulationResult cortex = FailureSimulator.runWithCortex(scenario);

        printTimeline(scenario, naive, cortex);
        printComparison(naive, cortex);
    }

    private static void printTimeline(Scenario scenario, SimulationResult naive, SimulationResult cortex) {
        System.out.printf("  %s%-6s  |  %-30s  |  %-30s%s%n",
            BOLD, "TIME", "WITHOUT CORTEX", "WITH CORTEX", RESET);
        ConsoleLogger.printDivider('-', 76);

        int dur = scenario.durationSeconds;
        int step = Math.max(1, dur / 15);

        for (int sec = 0; sec < dur; sec += step) {
            int nI = Math.min(sec, naive.trafficPerSecond.length - 1);
            int cI = Math.min(sec, cortex.trafficPerSecond.length - 1);

            double nSuc = naive.successRatePerSecond[nI] * 100;
            double cSuc = cortex.successRatePerSecond[cI] * 100;
            double nAmp = (double) naive.trafficPerSecond[nI] / scenario.normalRequestsPerSecond;
            double cAmp = (double) cortex.trafficPerSecond[cI] / scenario.normalRequestsPerSecond;

            String nCol = nSuc > 80 ? GREEN : nSuc > 30 ? YELLOW : RED;
            String cCol = cSuc > 80 ? GREEN : cSuc > 30 ? YELLOW : RED;

            String state = scenario.timeline[Math.min(sec, scenario.timeline.length - 1)].description;

            System.out.printf("  %4ds   |  %s%5.1f%% success  %4.1fx traffic%s  |  %s%5.1f%% success  %4.1fx traffic%s",
                sec, nCol, nSuc, nAmp, RESET, cCol, cSuc, cAmp, RESET);

            if (cortex.cpsHistory[cI] > 0.01)
                System.out.printf("  CPS=%.2f", cortex.cpsHistory[cI]);

            System.out.printf("  %s[%s]%s%n", DIM, state, RESET);
        }
        System.out.println();
    }

    private static void printComparison(SimulationResult naive, SimulationResult cortex) {
        ConsoleLogger.printSubHeader("COMPARISON METRICS");

        metric("Total Requests",
            String.format("%,d", naive.totalRequests),
            String.format("%,d", cortex.totalRequests),
            cortex.totalRequests < naive.totalRequests);

        metric("Total Successes",
            String.format("%,d", naive.totalSuccesses),
            String.format("%,d", cortex.totalSuccesses),
            cortex.totalSuccesses > naive.totalSuccesses);

        metric("Total Failures",
            String.format("%,d", naive.totalFailures),
            String.format("%,d", cortex.totalFailures),
            cortex.totalFailures < naive.totalFailures);

        metric("Total Retries Sent",
            String.format("%,d", naive.totalRetries),
            String.format("%,d", cortex.totalRetries),
            cortex.totalRetries < naive.totalRetries);

        metric("Retries Blocked",
            "0 (no blocking)",
            String.format("%,d", cortex.totalRetriesBlocked),
            cortex.totalRetriesBlocked > 0);

        long prevented = naive.totalRetries - cortex.totalRetries;
        metric("Unnecessary Retries Prevented", "N/A",
            String.format("%,d", Math.max(0, prevented)), prevented > 0);

        metric("Peak Traffic Amplification",
            String.format("%.2fx", naive.peakTrafficAmplification),
            String.format("%.2fx", cortex.peakTrafficAmplification),
            cortex.peakTrafficAmplification < naive.peakTrafficAmplification);

        metric("System Death",
            naive.systemDeathSecond >= 0 ? RED + "DEAD at " + naive.systemDeathSecond + "s" + RESET : GREEN + "Survived" + RESET,
            cortex.systemDeathSecond >= 0 ? RED + "DEAD at " + cortex.systemDeathSecond + "s" + RESET : GREEN + "Survived" + RESET,
            cortex.systemDeathSecond < 0 && naive.systemDeathSecond >= 0);

        String nRec = naive.recoverySecond >= 0 ? naive.recoverySecond + "s"
            : naive.systemDeathSecond >= 0 ? RED + "NEVER" + RESET : "N/A";
        String cRec = cortex.recoverySecond >= 0 ? cortex.recoverySecond + "s"
            : cortex.systemDeathSecond >= 0 ? RED + "NEVER" + RESET : "N/A";
        metric("Recovery Time", nRec, cRec,
            cortex.recoverySecond >= 0 && (naive.recoverySecond < 0 || cortex.recoverySecond < naive.recoverySecond));

        double nRate = naive.totalRequests > 0 ? (double) naive.totalSuccesses / naive.totalRequests * 100 : 0;
        double cRate = cortex.totalRequests > 0 ? (double) cortex.totalSuccesses / cortex.totalRequests * 100 : 0;
        metric("Overall Success Rate", String.format("%.1f%%", nRate), String.format("%.1f%%", cRate), cRate > nRate);

        System.out.println();
    }

    private static void metric(String name, String naive, String cortex, boolean cortexBetter) {
        String ind = cortexBetter ? GREEN + " <<" + RESET : "";
        System.out.printf("  %-30s  %-25s  %-25s%s%n", name, naive, cortex, ind);
    }
}
