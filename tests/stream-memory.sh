#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
g++ -std=c++17 -O2 -Iengine/native tests/stream_memory.cpp -o "$out/compare"
truncate -s 48M "$out/fixture"
for mode in resident streaming; do
    printf "%s " "$mode"
    "$out/compare" "$out/fixture" "$mode"
done
