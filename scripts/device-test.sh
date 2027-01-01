#!/usr/bin/env bash
set -o pipefail
gradle testDebugUnitTest connectedDebugAndroidTest --stacktrace 2>&1 | tee device.log
status=$?
mkdir -p shots
adb pull /sdcard/Pictures/RajuShots shots || true
# The small screenshots also go into the log, so the screens can be reviewed from there.
find shots -name '*.jpg' | sort | while read -r f; do
  base64 -w 1000 "$f" | sed "s/^/IMG:$(basename "$f" .jpg):/"
done
if [ "$status" -ne 0 ]; then
  echo "----- test failures -----"
  adb logcat -d | grep -E -A20 'TestRunner: (failed|----- begin exception)|FATAL EXCEPTION' | head -n 120
fi
exit $status
