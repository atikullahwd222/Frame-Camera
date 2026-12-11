#!/bin/zsh
set -eu
cd "${0:A:h}"
sdk="$HOME/Library/Android/sdk"
avd=Pixel_7_Root
serial=emulator-5564
if ! "$sdk/platform-tools/adb" -s "$serial" emu avd name 2>/dev/null | tr -d '\r' | grep -Fxq "$avd"; then
  "$sdk/emulator/emulator" -avd "$avd" -port 5564 -grpc 8556 -grpc-use-token -camera-back environment -camera-front environment -no-snapshot-load >"${TMPDIR:-/tmp}/framecamera-emulator.log" 2>&1 &
fi
"$sdk/platform-tools/adb" -s "$serial" wait-for-device
"$sdk/platform-tools/adb" -s "$serial" root
"$sdk/platform-tools/adb" -s "$serial" wait-for-device
until [[ "$("$sdk/platform-tools/adb" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; do sleep 1; done
"$sdk/platform-tools/adb" -s "$serial" shell settings put system accelerometer_rotation 1
exec /usr/bin/python3 bridge.py
