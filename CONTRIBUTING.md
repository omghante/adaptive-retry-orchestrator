# Contributing to CORTEX

Thank you for your interest in contributing to CORTEX!

## Getting Started

### Prerequisites

- Java 21 or higher
- No build tool required (compiles with `javac` directly)

### Building

```bash
# Clean build
rm -rf out && mkdir out
javac -d out --release 21 $(find src -name "*.java")

# Build with tests
javac -d out --release 21 $(find src tests -name "*.java")
```

### Running Tests

```bash
java -cp out tests.SlidingWindowTest
java -cp out tests.CircuitBreakerTest
java -cp out tests.CPSEngineTest
java -cp out tests.AdaptiveBackoffTest
java -cp out tests.RecoveryFlowTest
```

### Running Simulations

```bash
java -cp out cortex.SimulationRunner
```

## Project Structure

- `src/cortex/api/` -- Public SDK layer (3-method API)
- `src/cortex/core/` -- Intelligence layer (CPS engine, backoff, priority)
- `src/cortex/resilience/` -- Primitives (circuit breaker, token bucket, sliding window)
- `src/cortex/metrics/` -- Signal collection and tracking
- `src/cortex/model/` -- Domain models and enums
- `src/cortex/simulation/` -- Failure scenario engine
- `src/cortex/utils/` -- Shared utilities
- `tests/` -- Test suites
- `docs/` -- Engineering documentation

## Code Style

- Use Java 21 features (pattern matching, switch expressions, records where appropriate)
- All public classes must have Javadoc comments
- No external dependencies -- everything runs with pure JDK
- Thread safety must be documented in class-level Javadoc
- Use `--` instead of em-dashes in comments
- Use `->` instead of arrow characters in comments

## Making Changes

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/your-feature`)
3. Make your changes
4. Run all 5 test suites and verify 163/163 pass
5. Run the simulation to verify no regression
6. Submit a pull request

## Areas for Contribution

- Additional failure scenarios in `src/cortex/simulation/`
- Stress tests under heavy thread contention
- Performance benchmarks with JMH
- Maven/Gradle build configuration
- Additional signal implementations for CPS

## Reporting Issues

Please include:
- Java version (`java --version`)
- Operating system
- Steps to reproduce
- Expected vs actual behavior
- Relevant test output or simulation logs
