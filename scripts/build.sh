#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
./gradlew clean testDebugUnitTest lintDebug assembleDebug
mkdir -p dist
out="dist/remotewave-gecko-0.1.0-$(date +%Y%m%d-%H%M).apk"
cp app/build/outputs/apk/debug/app-debug.apk "$out"
echo "APK: $PWD/$out"
if command -v open >/dev/null 2>&1; then open -R "$out" || true; fi
