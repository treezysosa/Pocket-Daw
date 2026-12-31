#!/usr/bin/env bash
# Exercise native DSP with bounds, lifetime and undefined behavior checks enabled.
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
for name in stream mixer export capture effects instrument live stretch master sdk; do
    echo "Checking $name"
    g++ -pthread -std=c++17 -O1 -g -fno-omit-frame-pointer -no-pie \
        -fsanitize=address,shift,signed-integer-overflow,bounds,float-cast-overflow -fno-sanitize-recover=all \
        "engine/native/${name}_test.cpp" -o "$out/check"
    "$out/check"
done
