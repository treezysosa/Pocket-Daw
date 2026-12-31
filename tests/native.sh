#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
flags=(-std=c++17 -Wall -Wextra -Werror -Iengine/native)
g++ "${flags[@]}" -pthread -O2 engine/native/stream_test.cpp -o "$out/stream"
"$out/stream"
g++ "${flags[@]}" -O2 engine/native/export_test.cpp -o "$out/export"
"$out/export"
g++ "${flags[@]}" -O2 engine/native/master_test.cpp -o "$out/master"
"$out/master"
g++ "${flags[@]}" -O2 engine/native/sdk_test.cpp -o "$out/sdk"
"$out/sdk"
g++ "${flags[@]}" -O2 engine/native/live_test.cpp -o "$out/live"
"$out/live"
g++ -std=c++17 -O2 engine/native/stretch_test.cpp -o "$out/stretch"
"$out/stretch"
g++ "${flags[@]}" -O2 engine/native/capture_test.cpp -o "$out/capture"
"$out/capture"
g++ "${flags[@]}" -O2 engine/native/mixer_test.cpp -o "$out/mixer"
"$out/mixer"
g++ "${flags[@]}" -O2 engine/native/effects_test.cpp -o "$out/effects"
"$out/effects"
g++ "${flags[@]}" engine/native/test.cpp -o "$out/test"
"$out/test"
g++ "${flags[@]}" engine/native/instrument_test.cpp -o "$out/instrument"
"$out/instrument"
g++ "${flags[@]}" -shared -fPIC -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" \
    app/src/main/cpp/bridge.cpp -o "$out/libpocket.so"
javac -d "$out" tests/NativeEngine.java
java -Djava.library.path="$out" -cp "$out" studio.pocket.NativeEngine
