.PHONY: build test clean simulate all

# Compile all source files
build:
	@rm -rf out && mkdir out
	@javac -d out --release 21 $$(find src -name "*.java")
	@echo "Build successful."

# Compile with tests
build-test:
	@rm -rf out && mkdir out
	@javac -d out --release 21 $$(find src tests -name "*.java")
	@echo "Build (with tests) successful."

# Run all tests
test: build-test
	@echo ""
	@java -cp out tests.SlidingWindowTest
	@echo ""
	@java -cp out tests.CircuitBreakerTest
	@echo ""
	@java -cp out tests.CPSEngineTest
	@echo ""
	@java -cp out tests.AdaptiveBackoffTest
	@echo ""
	@java -cp out tests.RecoveryFlowTest
	@echo ""
	@java -cp out tests.FrequencySketchTest

# Run all 4 failure simulations
simulate: build
	@java -cp out cortex.SimulationRunner

# Clean build artifacts
clean:
	@rm -rf out
	@echo "Cleaned."

# Build, test, and simulate
all: test simulate
