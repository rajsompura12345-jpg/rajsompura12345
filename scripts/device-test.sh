#!/usr/bin/env bash
set -o pipefail
gradle testDebugUnitTest connectedDebugAndroidTest --stacktrace 2>&1 | tee device.log
status=$?
mkdir -p shots
adb pull /sdcard/Pictures/RajuShots shots || true
# Small copies of the screenshots go into the log, so the screens can be reviewed from there.
sudo apt-get install -y -qq imagemagick > /dev/null 2>&1 || true
find shots -name '*.png' | sort | while read -r f; do
  n=$(basename "$f" .png)
  convert "$f" -resize 480x480 -quality 60 "/tmp/$n.jpg" && base64 -w 1000 "/tmp/$n.jpg" | sed "s/^/IMG:$n:/"
done
if [ "$status" -ne 0 ]; then
  echo "----- test failures -----"
  adb logcat -d | grep -E -A20 'TestRunner: (failed|----- begin exception)|FATAL EXCEPTION' | head -n 120
fi
exit $status
