#!/usr/bin/env bash
# Make a non-debuggable sideload build with the local development certificate.
set -euo pipefail
cd "$(dirname "$0")/.."
signer="$ANDROID_HOME/build-tools/35.0.0/apksigner"
dir=app/build/outputs/apk/release
"$signer" sign --ks "${POCKET_TEST_STORE:-${ANDROID_USER_HOME:-$HOME/.android}/debug.keystore}" \
  --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android \
  --out "$dir/pocket-test.apk" "$dir/app-release-unsigned.apk"
"$signer" verify --verbose "$dir/pocket-test.apk"
