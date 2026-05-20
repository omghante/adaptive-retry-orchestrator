#!/bin/bash
set -e
echo "Building CORTEX..."
rm -rf out && mkdir out
javac -d out --release 21 $(find src tests -name "*.java")
echo ""
echo "Running all test suites..."
echo ""
java -cp out tests.SlidingWindowTest
echo ""
java -cp out tests.CircuitBreakerTest
echo ""
java -cp out tests.CPSEngineTest
echo ""
java -cp out tests.AdaptiveBackoffTest
echo ""
java -cp out tests.RecoveryFlowTest
echo ""
echo "All tests completed."
