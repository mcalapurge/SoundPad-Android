#!/bin/sh
# Saves a picture of the emulator: tools/shot.sh out.png
S="${ANDROID_SERIAL:-emulator-5554}"; "${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb" -s "$S" exec-out screencap -p > "$1"
