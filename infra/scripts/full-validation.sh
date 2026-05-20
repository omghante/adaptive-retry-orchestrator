#!/bin/bash
set -e
echo "Building CORTEX..."
rm -rf out && mkdir out
javac -d out --release 21 $(find src tests -name "*.java")
echo ""
echo "Running all tests + simulations..."
echo ""
java -cp out tests.SlidingWindowTest
java -cp out tests.CircuitBreakerTest
java -cp out tests.CPSEngineTest
java -cp out tests.AdaptiveBackoffTest
java -cp out tests.RecoveryFlowTest
echo ""
echo "Tests passed. Starting simulations..."
echo ""
java -cp out cortex.SimulationRunner
