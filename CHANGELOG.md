# Changelog

All notable changes to this project will be documented in this file.

## [1.0.0] - 2025-05-20

### Added

- Core CPS (Composite Pressure Score) engine with 5-signal weighted computation
- Adaptive weight tuning that self-adjusts every 30 seconds
- 3-method public API: `shouldRetry()`, `recordSuccess()`, `recordFailure()`
- Builder-pattern configuration via `CortexConfig`
- Circuit breaker with 3-state model (CLOSED / HALF_OPEN / OPEN)
- Sustained failure duration requirement to prevent false trips
- Token bucket with success-refill mechanics for self-regulating retry budgets
- Sliding window with per-second bucket rotation for O(1) metric tracking
- CPS-modulated adaptive backoff with full jitter
- Priority-based load shedding (continuous, proportional to CPS)
- Recovery storm prevention via natural CPS decay
- Fallback guarantee: CPS failure degrades to independent component checks
- 4 simulation scenarios: Black Friday, DNS Crash, Food Delivery, UPI Surge
- Side-by-side naive vs CORTEX comparison output
- Deterministic testing mode for reproducible results
- 163 tests across 5 test suites (all passing)
- Engineering documentation: 6 architecture docs, 7 algorithm docs, 3 benchmarks

### Design Decisions

- Local-only computation: zero external dependencies (no Redis, no ZooKeeper)
- Pure Java 21 with no frameworks or build tools required
- Sub-microsecond CPS computation overhead
- ASCII-only codebase (no Unicode characters)
