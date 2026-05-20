# Architecture

## System Overview

CORTEX (COordinated Retry Throttling and EXecution) is a client-side retry orchestration engine that computes a Composite Pressure Score (CPS) to unify all retry decisions.

## Layer Architecture

```
+----------------------------------------------+
|                  API Layer                    |
|  Cortex.java  CortexConfig  RetryDecision    |
+----------------------+-----------------------+
                       v
+----------------------------------------------+
|               Core Layer (Brain)              |
|  CPSEngine  AdaptiveBackoff  PriorityManager |
|  RecoveryManager                              |
+----------------------+-----------------------+
                       v
+----------------------------------------------+
|           Signal Collection Layer             |
|  FailureTracker  LatencyTracker              |
|  QueueTracker  MetricsSnapshot               |
+----------------------+-----------------------+
                       v
+----------------------------------------------+
|          Resilience Primitives                |
|  CircuitBreaker  TokenBucket  SlidingWindow  |
+----------------------------------------------+
```

## Data Flow

1. Request fails -> application calls `cortex.shouldRetry(priority, attempt, retryable)`
2. CORTEX gathers 5 signals from resilience primitives
3. CPSEngine computes CPS = w1*F + w2*L + w3*Q + w4*B + w5*C
4. Decision pipeline evaluates: retryable -> max retries -> CPS -> priority -> budget -> delay
5. Returns `RetryDecision` with action, delay, CPS value, and human-readable reason
6. Application calls `recordSuccess()` or `recordFailure()` with latency

## CPS Formula

```
CPS = w1 * FailureRate
    + w2 * LatencyDeviation
    + w3 * QueuePressure
    + w4 * BudgetBurnRate
    + w5 * CircuitState
```

Default weights: [0.30, 0.25, 0.20, 0.15, 0.10]

Weights self-adjust every 30 seconds based on which signal best predicted failures.

## System States

| CPS Range   | State       | Behavior                                |
|:------------|:------------|:----------------------------------------|
| 0.00 - 0.25 | HEALTHY     | All retries allowed, normal delays      |
| 0.25 - 0.50 | DEGRADED    | Low-priority retries shed               |
| 0.50 - 0.75 | CRITICAL    | Most retries blocked, long delays       |
| 0.75 - 1.00 | EMERGENCY   | Circuit forced OPEN, all retries blocked|

## Thread Safety

- `Cortex.shouldRetry()` is synchronized
- `QueueTracker` uses AtomicInteger for lock-free counting
- `SlidingWindow` uses synchronized blocks for bucket rotation
- `TokenBucket` uses synchronized for refill calculation

## Fallback Guarantee

If CPS computation throws any exception, the system falls back to independent component checks (circuit breaker + token bucket evaluated separately). CORTEX's worst case equals Amazon's current standard approach.

## Design Constraints

- Zero external dependencies
- Local-only computation (no Redis, no ZooKeeper)
- Pure Java 21, no frameworks
- Sub-microsecond CPS computation overhead
- ~50KB memory per service instance
