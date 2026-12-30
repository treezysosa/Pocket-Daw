#!/usr/bin/env bash
# Run locally from a clone with Phase 21 history. Wall time is informational.
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
git archive "${1:-3738cc429c42e92b415798d9d8d2a2451632ba89}" engine/native | tar xf - -C "$out"
for version in before after; do
    include=engine/native
    if [[ $version == before ]]; then include="$out/engine/native"; fi
    g++ -std=c++17 -O2 -ffp-contract=off -I"$include" tests/mixer_bench.cpp -o "$out/$version"
    "$out/$version" dump > "$out/$version.bin"
    echo "$version"
    "$out/$version"
done
cmp "$out/before.bin" "$out/after.bin"
echo "PCM, stems and meter values match."
