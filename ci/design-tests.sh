#!/usr/bin/env bash
set -uo pipefail
suite="${BMD_SUITE:-baseline}"
mkdir -p "device-screenshots/$suite"
adb shell wm size 720x1600
adb shell wm density 320
adb logcat -c
# Some language-only shards validate layouts without taking screenshots.
# Create the collection directory so an empty, successful shard is still pullable.
adb shell mkdir -p /data/local/tmp/bmd-screenshots
adb logcat -v threadtime > "device-screenshots/$suite/logcat.txt" 2>&1 &
log_pid=$!
# Full-sensor camera follows acceleration, not a UIAutomator user-rotation lock.
# Test requests are fixed filenames written by the instrumentation shell.
adb shell rm -f /data/local/tmp/bmd-rotate-landscape /data/local/tmp/bmd-rotate-portrait
adb emu sensor set acceleration 0:9.8:0
(
  while true; do
    if adb shell test -f /data/local/tmp/bmd-rotate-landscape; then
      adb emu sensor set acceleration 9.8:0:0
      adb shell rm -f /data/local/tmp/bmd-rotate-landscape
    fi
    if adb shell test -f /data/local/tmp/bmd-rotate-portrait; then
      adb emu sensor set acceleration 0:9.8:0
      adb shell rm -f /data/local/tmp/bmd-rotate-portrait
    fi
    sleep 1
  done
) > device-screenshots/rotation-sensor.txt 2>&1 &
sensor_pid=$!
status=0
classes="${BMD_ANDROID_CLASSES:-com.bmd.scanner.DesignValidationTest,com.bmd.scanner.CameraControlsTest,com.bmd.scanner.NativeBulkTest,com.bmd.scanner.GuidedBoxTest,com.bmd.scanner.ThemeIntegrationTest,com.bmd.scanner.ScanWizardTest,com.bmd.scanner.MetalRenderingTest}"
# Check translated header bounds before the slower portal/theme walkthroughs.
# The complete suite still runs and supplies the final evidence on success.
if [ "$suite" = "portal-menus" ]; then
  timeout 5m gradle --no-daemon --stacktrace -Dorg.gradle.jvmargs="-Xmx2048m -Dfile.encoding=UTF-8" :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class="com.bmd.scanner.CustomerPortalTest#menuTitlesFitTheirMeasuredBoundsInEveryLanguage" || status=$?
fi
if [ "$status" -eq 0 ]; then
  timeout 45m gradle --no-daemon --stacktrace -Dorg.gradle.jvmargs="-Xmx2048m -Dfile.encoding=UTF-8" :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class="$classes" || status=$?
fi
kill "$sensor_pid" 2>/dev/null || true
kill "$log_pid" 2>/dev/null || true
pull_status=0
timeout 180s adb pull /data/local/tmp/bmd-screenshots/. device-screenshots/ || pull_status=$?
if [ "$pull_status" -ne 0 ]; then
  echo "Android screenshot collection failed: $pull_status"
  if [ "$status" -eq 0 ]; then status=$pull_status; fi
fi
grep -E "BMD-real|BMD-bulk|BMD-box" "device-screenshots/$suite/logcat.txt" | tail -n 80 || true
if [ "$status" -ne 0 ]; then
  find app/build/outputs/androidTest-results -name '*.xml' -exec cat {} +
  sudo dmesg | tail -n 40 || true
  free -m
  ps -eo pid,rss,comm --sort=-rss | head -n 12
  tail -n 120 "device-screenshots/$suite/logcat.txt" || true
  grep -E 'BMD|FATAL|AssertionError' "device-screenshots/$suite/logcat.txt" | tail -n 100 || true
fi
if [ "$suite" = "order-workflow" ] && [ "$status" -eq 0 ]; then
  if [ ! -s device-screenshots/workflow-pc-order.zip ]; then
    echo "The Android order export must be preserved before test-app cleanup"
    status=1
  fi
fi
cp -R app/build/outputs/androidTest-results "device-screenshots/$suite/results" 2>/dev/null || true
exit "$status"


