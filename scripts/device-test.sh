#!/usr/bin/env bash
set -o pipefail
gradle testDebugUnitTest connectedDebugAndroidTest --stacktrace 2>&1 | tee device.log
status=$?
mkdir -p shots
adb pull /sdcard/Pictures/RajuShots shots || true
if [ "$status" -ne 0 ]; then
  echo "----- test failures -----"
  adb logcat -d | grep -E -A20 'TestRunner: (failed|----- begin exception)|FATAL EXCEPTION' | head -n 120
fi
exit $status
