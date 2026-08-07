#!/usr/bin/env bash
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$SCRIPT_DIR"

echo "===================================================="
echo "  CORTEX — Running Simulated Data Correctness Suite"
echo "===================================================="

mkdir -p out
javac -d out --release 21 $(find src tests -name "*.java")
java -cp out tests.SimulatedDataTest
