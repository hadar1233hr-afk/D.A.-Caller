#!/usr/bin/env bash
# Run only against the disposable emulator supplied by the CI action.
set -euo pipefail
adb shell wm size 480x854
adb shell wm density 240
# Match the reference/target device's native Android three-button navigation.
# API33 Google APIs images ship this SystemUI overlay; do not fake an app bar.
adb shell cmd overlay enable-exclusive --user 0 --category com.android.internal.systemui.navbar.threebutton
sleep 2
mkdir -p app/build
{
  adb shell wm size
  adb shell wm density
  adb shell getprop qemu.hw.mainkeys
  adb shell cmd overlay list --user 0
  adb shell settings get secure navigation_mode
} > app/build/ui-device-config.txt
adb shell rm -rf /sdcard/Download/DA-CALLER-snapshots /sdcard/Download/DA-CALLER-next-snapshots /sdcard/Download/DA-CALLER-assistant-snapshots
rm -rf app/build/ui-assistant-snapshots
mkdir -p app/build/ui-assistant-snapshots
# Only this host bridge may drive the disposable emulator's simulated modem.
# The native integration test communicates requests through bounded JSON files;
# it receives actual Android Telecom calls instead of injecting fixture state.
rm -f app/build/emulator-call-driver.ready.json
python3 -u scripts/emulator-call-driver.py app/build/emulator-call-driver.jsonl > app/build/emulator-call-driver.log 2>&1 &
call_driver_pid=$!
stop_call_driver() {
  kill "$call_driver_pid" 2>/dev/null || true
  wait "$call_driver_pid" 2>/dev/null || true
}
trap stop_call_driver EXIT
for call_driver_attempt in {1..50}; do
  if [ -f app/build/emulator-call-driver.ready.json ]; then break; fi
  if ! kill -0 "$call_driver_pid" 2>/dev/null; then
    cat app/build/emulator-call-driver.log >&2
    exit 1
  fi
  sleep .2
done
test -f app/build/emulator-call-driver.ready.json
test_status=0
# The four dedicated assistant cases run in addition to every original case.
# Keep a bounded run and leave room in the30-minute job for the restarted
# permission phase, diagnostics and artifact retention.
# AGP/UTP otherwise uninstalls BOTH APKs after the main suite, destroying the
# installation needed by the restarted permission and data-preservation probes.
timeout --signal=INT --kill-after=30s 20m ./gradlew --no-daemon -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true :app:connectedDebugAndroidTest || test_status=$?
mkdir -p app/build/ui-snapshots
if [ "$test_status" -ne 0 ]; then
  timeout 15s adb logcat -d -t 3000 > app/build/ui-snapshots/host-failure-logcat.txt 2>&1 || true
  timeout 15s adb shell dumpsys activity activities > app/build/ui-snapshots/host-failure-activities.txt 2>&1 || true
  timeout 15s adb shell dumpsys window windows > app/build/ui-snapshots/host-failure-windows.txt 2>&1 || true
  timeout 15s adb shell screencap -p /sdcard/Download/DA-CALLER-snapshots/host-failed.png || true
fi
# Keep failing renders for visual debugging, even if instrumentation failed.
adb pull /sdcard/Download/DA-CALLER-snapshots/ app/build/ui-snapshots/ || true
mkdir -p app/build/ui-modern-snapshots
adb pull /sdcard/Download/DA-CALLER-next-snapshots/ app/build/ui-modern-snapshots/ || true
adb pull /sdcard/Download/DA-CALLER-assistant-snapshots/ app/build/ui-assistant-snapshots/ || true
if [ "$test_status" -ne 0 ]; then exit "$test_status"; fi
# Require the exact main/test bytes and packaged runner still installed. Never
# reinstall here: that could hide cleanup or data loss between native phases.
python3 scripts/verify-native-retained-install.py --output app/build/ui-assistant-snapshots/retained-install
python3 scripts/verify-ui-matrix.py app/build/ui-snapshots
python3 scripts/verify-personalization-matrix.py app/build/ui-snapshots
python3 scripts/verify-call-integration-matrix.py app/build/ui-snapshots
python3 scripts/verify-island-matrix.py app/build/ui-snapshots
python3 scripts/verify-external-island-matrix.py app/build/ui-snapshots
python3 scripts/verify-followup-matrix.py app/build/ui-snapshots
python3 scripts/verify-callback-business-matrix.py app/build/ui-snapshots

# Additive current-feature proof; every original245-frame verifier above remains required.
python3 scripts/verify-modern-features-native.py app/build/ui-snapshots app/build/ui-modern-snapshots

# Revoking Android runtime flags can kill the instrumented application. Do it
# between processes, then run exactly the dedicated denied-permission case.
# Keep the runner's verbatim native statuses rather than manufacturing JUnit.
permission_status=0
python3 scripts/verify-local-assistant-native.py --run-runtime-phase app/build/ui-assistant-snapshots || permission_status=$?
adb pull /sdcard/Download/DA-CALLER-assistant-snapshots/ app/build/ui-assistant-snapshots/ || true
if [ "$permission_status" -ne 0 ]; then exit "$permission_status"; fi
python3 scripts/verify-local-assistant-native.py app/build/ui-snapshots app/build/ui-modern-snapshots app/build/ui-assistant-snapshots app/build/outputs/androidTest-results

# Separate explicit model-center phase; retain all44 main cases and all9 gates.
# The host saves/restores actual airplane/Wi-Fi/font settings, while native code
# reads real local fixture descriptors and captures honest storage/inspection UI.
python3 scripts/verify-model-center-native.py app/build app/build/ui-model-center --run-phase

# Separate real replacement install after all44 cases and denied/restoration.
# The exact baseline is retained; a version-only, same-key candidate builds in
# an isolated disposable worktree. No JUnit case or historical gate is removed.
python3 scripts/verify-upgrade-baseline-015.py \
  --baseline-apk app/build/outputs/apk/debug/app-debug.apk \
  --baseline-context app/build/signing-context.json \
  --output app/build/upgrade-baseline-015 \
  --apksigner "$ANDROID_HOME/build-tools/35.0.0/apksigner" \
  --aapt "$ANDROID_HOME/build-tools/35.0.0/aapt"
