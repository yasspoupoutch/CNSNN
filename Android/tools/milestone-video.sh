#!/usr/bin/env bash
# Temporary (26 Dec): films MilestoneVideoTest on an S9-sized screen into $1/palier.mp4.
set -euo pipefail
out=${1:?dossier}
mkdir -p "$out"
adb shell wm size 1080x2220
adb shell wm density 480
adb shell cmd overlay enable com.android.internal.systemui.navbar.threebutton || true
adb shell cmd uimode night yes
adb shell settings put global hide_error_dialogs 1
sleep 20
./gradlew --no-daemon :app:installDebug :app:installDebugAndroidTest
adb shell pm grant com.poupoutch.cnsnn android.permission.POST_NOTIFICATIONS || true
adb shell am instrument -w -e class com.poupoutch.cnsnn.MilestoneVideoTest -e milestoneVideo true \
  com.poupoutch.cnsnn.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/instrument.log"
mkdir -p "$out/frames"
adb logcat -d -t 3000 > "$out/frames/logcat.txt" || true
adb logcat -d | grep -E -A25 "PALIERVIDEO" > "$out/frames/logcat-app.txt" || true
cp "$out/instrument.log" "$out/frames/" || true
for name in $(adb shell run-as com.poupoutch.cnsnn ls files/frames | tr -d "\r"); do
  adb exec-out run-as com.poupoutch.cnsnn cat "files/frames/$name" > "$out/frames/$name"
done
ls -l "$out"
