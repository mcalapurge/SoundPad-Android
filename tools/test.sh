#!/bin/sh
# All checks: the sound engine on this computer, the music logic, then the whole app on the emulator.
# The emulator part reinstalls the app there, so projects saved on the emulator are lost.
set -e
cd "$(dirname "$0")/.."
mkdir -p build
c++ -std=c++17 -O3 -ffast-math -fno-finite-math-only tools/native/check.cpp -o build/check
build/check | grep -vE '^ok' || true
build/check > /dev/null
./gradlew --console=plain -q :app:testDebugUnitTest
ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}" ./gradlew --console=plain :app:connectedDebugAndroidTest
