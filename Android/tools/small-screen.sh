#!/usr/bin/env bash
# The app on a small phone, like a Galaxy S9 (1080 × 2220 at 480 dpi = 360 × 740 dp, three-button bar,
# on-screen keyboard), then SmallScreenTest: the pictures and the margins land in $1.
# Other screens: $2 = size in pixels, $3 = density, e.g. "1200x1920 320" (7-inch tablet, 600 × 960 dp)
# or "2560x1600 320" (10-inch tablet sideways, 1280 × 800 dp).
set -euo pipefail
out=${1:?dossier de sortie}
size=${2:-1080x2220}
density=${3:-480}
mkdir -p "$out"
adb shell wm size "$size"
adb shell wm density "$density"
adb shell cmd overlay enable com.android.internal.systemui.navbar.threebutton || true
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell cmd uimode night yes
# A slow emulator can show "Pixel Launcher isn't responding" over the app and steal the keyboard: no such dialogs.
adb shell settings put global hide_error_dialogs 1
sleep 20
# Installed and run by hand: Gradle's connected tests uninstall the app, and its files with it.
./gradlew --no-daemon :app:installDebug :app:installDebugAndroidTest
# The notifications request after a challenge would open the system dialog over the app.
adb shell pm grant com.poupoutch.cnsnn android.permission.POST_NOTIFICATIONS || true
# Bigger system text, like Yasin's S9 (the Sprint hint was cut there, 6 Dec).
adb shell settings put system font_scale 1.15
adb shell am instrument -w -e class com.poupoutch.cnsnn.SmallScreenTest -e smallScreen true \
  com.poupoutch.cnsnn.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/instrument.log"
adb logcat -d -t 4000 '*:W' > "$out/logcat.log" || true
# Then the longest expressions, on the profile SmallScreenTest just made.
adb shell am instrument -w -e class com.poupoutch.cnsnn.LongWordsTest -e smallScreen true \
  com.poupoutch.cnsnn.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/instrument-mots-longs.log"
# Then the Défi games (Grille du jour, mot mystère, Phrase), on the same profile, with bigger system text
# (Yasin's S9, 6 Dec: the clues wrapped and the grid shrank).
adb shell settings put system font_scale 1.15
adb shell am instrument -w -e class com.poupoutch.cnsnn.DefiSmallScreenTest -e smallScreen true \
  com.poupoutch.cnsnn.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/instrument-defi.log"
adb shell settings put system font_scale 1.0
# Then the Mot d'or screen (Valider above the three-button bar, Ingrid7, 6 Dec 2026).
adb shell am instrument -w -e class com.poupoutch.cnsnn.GoldSmallScreenTest -e smallScreen true \
  com.poupoutch.cnsnn.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/instrument-mot-dor.log"
# Then the new Profil and the weekly result (1.7.1, build 57 feedback).
adb shell am instrument -w -e class com.poupoutch.cnsnn.ProfileSmallScreenTest -e smallScreen true \
  com.poupoutch.cnsnn.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/instrument-profil.log"
# Then the badge coin, "Survie débloquée" and the tutorial (1.7.1, build 59 feedback).
adb shell am instrument -w -e class com.poupoutch.cnsnn.MomentsSmallScreenTest -e smallScreen true \
  com.poupoutch.cnsnn.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/instrument-moments.log"
for name in $(adb shell run-as com.poupoutch.cnsnn ls files/shots 2>/dev/null | tr -d "\r" || true); do
  adb exec-out run-as com.poupoutch.cnsnn cat "files/shots/$name" > "$out/$name"
done
ls -l "$out"
cat "$out/mesures.txt" || true
cat "$out/mesures-defi.txt" || true
cat "$out/mesures-mot-dor.txt" || true
grep -q '^OK (1 test)' "$out/instrument.log" || { echo "::error::Un élément est caché sur petit écran (voir instrument.log et zz-echec.png)."; exit 1; }
grep -q '^OK (1 test)' "$out/instrument-defi.log" || { echo "::error::Grille ou Phrase du jour : un élément est caché sur petit écran (voir instrument-defi.log et zz-defi-echec.png)."; exit 1; }
grep -q '^OK (1 test)' "$out/instrument-mot-dor.log" || { echo "::error::Mot d’or : Valider caché sous la barre (voir instrument-mot-dor.log et zz-mot-dor-echec.png)."; exit 1; }
grep -q '^OK (1 test)' "$out/instrument-mots-longs.log" || { echo "::error::Une expression longue est coupée sur petit écran (voir instrument-mots-longs.log)."; exit 1; }
