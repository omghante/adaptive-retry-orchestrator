#!/bin/bash
set -e
echo "Building CORTEX..."
rm -rf out && mkdir out
javac -d out --release 21 $(find src -name "*.java")
echo "Running all 4 simulation scenarios..."
java -cp out cortex.SimulationRunner
