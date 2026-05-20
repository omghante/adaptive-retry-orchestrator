package cortex.simulation;

import cortex.api.*;
import cortex.metrics.MetricsSnapshot;
import cortex.utils.RandomUtils;

/**
 * Failure Simulation Engine -- Core simulation logic.
 *
 * Defines the service model and provides naive vs CORTEX execution.
 * Scenario-specific configurations are in separate scenario classes.
 */
public final class FailureSimulator {

    public static final class ServiceState {
        public final double latencyMs;
        public final double failureProbability;
        public final String description;

        public ServiceState(double latencyMs, double failureProbability, String description) {
            this.latencyMs = latencyMs;
            this.failureProbability = failureProbability;
            this.description = description;
        }
    }

    public static final class Scenario {
        public final String name;
        public final String description;
        public final int durationSeconds;
        public final int normalRequestsPerSecond;
        public final ServiceState[] timeline;

        public Scenario(String name, String description, int durationSeconds,
                        int normalRequestsPerSecond, ServiceState[] timeline) {
            this.name = name;
            this.description = description;
            this.durationSeconds = durationSeconds;
            this.normalRequestsPerSecond = normalRequestsPerSecond;
            this.timeline = timeline;
        }
    }

    public static final class SimulationResult {
        public final String label;
        public final int totalRequests;
        public final int totalSuccesses;
        public final int totalFailures;
        public final int totalRetries;
        public final int totalRetriesBlocked;
        public final double peakTrafficAmplification;
        public final int systemDeathSecond;
        public final int recoverySecond;
        public final double[] cpsHistory;
        public final int[] trafficPerSecond;
        public final double[] successRatePerSecond;
        public final int[] retriesPerSecond;

        public SimulationResult(String label, int totalRequests, int totalSuccesses,
                         int totalFailures, int totalRetries, int totalRetriesBlocked,
                         double peakTrafficAmplification, int systemDeathSecond,
                         int recoverySecond, double[] cpsHistory,
                         int[] trafficPerSecond, double[] successRatePerSecond,
                         int[] retriesPerSecond) {
            this.label = label;
            this.totalRequests = totalRequests;
            this.totalSuccesses = totalSuccesses;
            this.totalFailures = totalFailures;
            this.totalRetries = totalRetries;
            this.totalRetriesBlocked = totalRetriesBlocked;
            this.peakTrafficAmplification = peakTrafficAmplification;
            this.systemDeathSecond = systemDeathSecond;
            this.recoverySecond = recoverySecond;
            this.cpsHistory = cpsHistory;
            this.trafficPerSecond = trafficPerSecond;
            this.successRatePerSecond = successRatePerSecond;
            this.retriesPerSecond = retriesPerSecond;
        }
    }

    private static final double SERVICE_CAPACITY_MULTIPLIER = 1.5;
    private static final int NAIVE_MAX_RETRIES = 3;

    public static SimulationResult runNaive(Scenario scenario) {
        int dur = scenario.durationSeconds;
        int base = scenario.normalRequestsPerSecond;
        int totalReq = 0, totalSuc = 0, totalFail = 0, totalRet = 0;
        double peakAmp = 1.0;
        int deathSec = -1, recoverySec = -1;
        boolean dead = false;
        int[] traffic = new int[dur];
        double[] successRate = new double[dur];
        int[] retries = new int[dur];
        double[] cps = new double[dur];
        int pending = 0;

        for (int s = 0; s < dur; s++) {
            ServiceState st = scenario.timeline[Math.min(s, scenario.timeline.length - 1)];
            int incoming = base + pending;
            traffic[s] = incoming;
            double maxCap = base * SERVICE_CAPACITY_MULTIPLIER;
            double overload = Math.max(1.0, (double) incoming / maxCap);
            double effFail = Math.min(1.0, st.failureProbability + (overload - 1.0) * 0.3);

            int suc = 0, fail = 0;
            for (int i = 0; i < incoming; i++) {
                totalReq++;
                if (RandomUtils.nextDouble() < effFail) { fail++; totalFail++; }
                else { suc++; totalSuc++; }
            }
            pending = Math.min(fail * NAIVE_MAX_RETRIES, base * 5);
            totalRet += pending;
            retries[s] = pending;
            double sr = incoming > 0 ? (double) suc / incoming : 0;
            successRate[s] = sr;
            peakAmp = Math.max(peakAmp, (double) incoming / base);
            if (sr < 0.05 && !dead) { if (deathSec == -1) deathSec = s; if (s - deathSec >= 3) dead = true; }
            if (dead && sr > 0.90 && recoverySec == -1) recoverySec = s;
        }
        return new SimulationResult("WITHOUT CORTEX (Naive Retry)", totalReq, totalSuc, totalFail,
            totalRet, 0, peakAmp, dead ? deathSec : -1, recoverySec, cps, traffic, successRate, retries);
    }

    public static SimulationResult runWithCortex(Scenario scenario) {
        int dur = scenario.durationSeconds;
        int base = scenario.normalRequestsPerSecond;

        CortexConfig config = CortexConfig.builder()
            .windowSize(10).tokenBucketCapacity(base / 4).tokenRefillRate(base / 20.0)
            .tokenSuccessBonus(3).backoffBaseDelay(500).backoffMaxDelay(15000)
            .circuitFailureThreshold(0.60).circuitSustainedDuration(3000).circuitCooldown(5000)
            .circuitProbeCount(5).circuitProbeSuccessThreshold(4)
            .maxQueueCapacity(base).maxRetryAttempts(3).adaptiveWeights(true)
            .deterministicMode(false).baselineP99(50).build();

        Cortex cortex = new Cortex(config);
        int totalReq = 0, totalSuc = 0, totalFail = 0, totalRet = 0, totalBlocked = 0;
        double peakAmp = 1.0;
        int deathSec = -1, recoverySec = -1;
        boolean dead = false;
        int[] traffic = new int[dur];
        double[] successRate = new double[dur];
        int[] retries = new int[dur];
        double[] cpsHist = new double[dur];
        int pending = 0;

        for (int s = 0; s < dur; s++) {
            ServiceState st = scenario.timeline[Math.min(s, scenario.timeline.length - 1)];
            int allowed = 0, blocked = 0;
            for (int r = 0; r < pending; r++) {
                int pri = RandomUtils.nextInt(1, 10);
                int att = RandomUtils.nextInt(0, 3);
                RetryDecision d = cortex.shouldRetry(pri, att, true);
                if (d.shouldRetry()) allowed++; else blocked++;
            }
            int incoming = base + allowed;
            traffic[s] = incoming;
            totalBlocked += blocked;
            double maxCap = base * SERVICE_CAPACITY_MULTIPLIER;
            double overload = Math.max(1.0, (double) incoming / maxCap);
            double effFail = Math.min(1.0, st.failureProbability + (overload - 1.0) * 0.3);

            int suc = 0, fail = 0;
            for (int i = 0; i < incoming; i++) {
                totalReq++;
                if (RandomUtils.nextDouble() < effFail) {
                    fail++; totalFail++;
                    long lat = (long)(st.latencyMs + RandomUtils.nextGaussian() * 50);
                    cortex.recordFailure(Math.max(1, lat));
                } else {
                    suc++; totalSuc++;
                    long lat = (long)(st.latencyMs * 0.5 + RandomUtils.nextGaussian() * 20);
                    cortex.recordSuccess(Math.max(1, lat));
                }
            }
            pending = fail;
            totalRet += allowed;
            retries[s] = allowed;
            MetricsSnapshot snap = cortex.getCurrentSnapshot();
            cpsHist[s] = snap != null ? snap.getCps() : 0.0;
            double sr = incoming > 0 ? (double) suc / incoming : 0;
            successRate[s] = sr;
            peakAmp = Math.max(peakAmp, (double) incoming / base);
            if (sr < 0.05 && !dead) { if (deathSec == -1) deathSec = s; if (s - deathSec >= 3) dead = true; }
            if (dead && sr > 0.90 && recoverySec == -1) recoverySec = s;
        }
        return new SimulationResult("WITH CORTEX", totalReq, totalSuc, totalFail, totalRet, totalBlocked,
            peakAmp, dead ? deathSec : -1, recoverySec, cpsHist, traffic, successRate, retries);
    }
}
