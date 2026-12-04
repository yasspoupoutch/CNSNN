#!/usr/bin/env bash
# Called by .github/workflows/repro-android.yml on a running emulator, against the Firebase emulators
# (never production). $1 = folder with 1.5.apk, 1.6.apk, 1.6.1.apk, 1.7.apk (Debug, same signing key),
# $2 = the 1.5 sources (for the Sprint cards). Prints what each version shows as annotations.
set -uo pipefail
apks=$1; src15=$2
pkg=com.poupoutch.cnsnn
ui() { python3 Android/tools/repro-ui.py "$@"; }
note() { echo "::notice title=$1::$2"; printf '### %s\n%s\n\n' "$1" "$2" >> "$GITHUB_STEP_SUMMARY"; }
screen() { ui texts | head -40 | tr '\n' '|'; }

launch() { adb shell am force-stop $pkg; adb logcat -c; adb shell am start -W -n $pkg/.MainActivity > /dev/null; }
alive() { sleep "${1:-12}"; adb shell pidof $pkg > /dev/null; }
crashes() { adb logcat -d -s AndroidRuntime:E | grep -c "FATAL EXCEPTION" || true; }
# Closes whatever stands between the app and its tabs (tutorial, questions, errors). Never in a game.
settle() { for _ in 1 2 3 4 5; do ui tap-any "Passer" "Non merci" "Compris" "J’accepte" "OK" > /dev/null || true; sleep 2; done; }
home() { ui tap-bottom "Jouer" > /dev/null || true; sleep 3; }
# Opens Stats and reports what the Classement shows (Aujourd'hui, then Semaine).
stats() {
  local label=$1 verdict="Classement OK" texts week
  ui tap-bottom "Stats" > /dev/null || true; sleep 15
  texts=$(ui texts)
  if echo "$texts" | grep -qi "indisponible\|Connectez-vous"; then verdict="CLASSEMENT BLOQUÉ"; fi
  ui tap "Semaine" > /dev/null || true; sleep 10
  week=$(ui texts)
  if echo "$week" | grep -qi "indisponible\|Connectez-vous"; then verdict="$verdict / SEMAINE BLOQUÉE"; fi
  note "$label : $verdict" "$(echo "$week" | head -30 | tr '\n' '|')"
  home
}

# Today's Mot du jour (Paris day) in the emulators: TOURNESOL.
day=$(TZ=Europe/Paris date +%F)
fs="http://127.0.0.1:8080/v1/projects/demo-cnsnn/databases/(default)/documents"
put() { curl -s -X PATCH -H "Authorization: Bearer owner" -H "Content-Type: application/json" "$fs/$1" -d "$2" > /dev/null; }
put "dailyPuzzles/$day" '{"fields":{"consonants":{"stringValue":"TRNSL"},"category":{"stringValue":"Général"},"difficulty":{"stringValue":"Moyen"}}}'
put "dailyHints/$day" '{"fields":{"hint":{"stringValue":"Une grande fleur jaune qui suit le soleil."}}}'
put "dailySecrets/$day" '{"fields":{"answer":{"stringValue":"TOURNESOL"},"word":{"stringValue":"Tournesol"},"hint":{"stringValue":"Une grande fleur jaune qui suit le soleil."},"category":{"stringValue":"Général"},"difficulty":{"stringValue":"Moyen"}}}'
# A tournament champion this week: what made 1.6 crash at launch.
week=$(python3 -c 'import datetime as d; t=d.date.today(); print(t - d.timedelta(days=t.weekday()))')
put "meta/champions" "{\"fields\":{\"tournamentWeek\":{\"stringValue\":\"$week\"},\"tournamentUid\":{\"stringValue\":\"someone-else\"},\"tournamentName\":{\"stringValue\":\"Noritchou\"},\"weekMonday\":{\"stringValue\":\"\"},\"weekUid\":{\"stringValue\":\"\"},\"weekName\":{\"stringValue\":\"\"}}}"
echo "Mot du jour du $day et champion du tournoi (semaine $week) posés dans les émulateurs"

# 1) 1.5: a new guest who plays Sprint twice and some Classique, and syncs.
adb install "$apks/1.5.apk" > /dev/null
launch; sleep 8; ui tap "est parti" > /dev/null || true; sleep 6; settle
note "1.5 accueil" "$(screen)"
for game in 1 2; do
  ui tap-top "Sprint" > /dev/null || ui tap "Sprint" > /dev/null || true; sleep 4
  ui tap-any "Lancer" "Commencer" "C’est parti" > /dev/null || true; sleep 3
  ui sprint "$src15" 100
  note "1.5 fin du Sprint $game" "$(screen)"
  adb shell input keyevent KEYCODE_BACK; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 2; home
done
stats "1.5"
launch; alive 10; settle; stats "1.5 relancée"

# 2) 1.6 over it: crashes at launch, several times, like on the players' phones.
adb install -r "$apks/1.6.apk" > /dev/null
total=0
for i in 1 2 3 4 5; do launch; alive 15; c=$(crashes); total=$((total + c)); echo "1.6 lancement $i : plantages=$c"; done
note "1.6" "Plantages sur 5 lancements : $total (attendu : 5)"

# 3) 1.6.1 over it: Classement, then today's Mot du jour.
adb install -r "$apks/1.6.1.apk" > /dev/null
launch; alive 15 || note "1.6.1" "fermée au lancement"; settle
note "1.6.1 accueil" "$(screen)"
stats "1.6.1 premier lancement"
launch; alive 12; settle; stats "1.6.1 deuxième lancement"
ui tap-top "Jouer" > /dev/null || true; sleep 8
daily=$(ui texts)
if echo "$daily" | grep -qi "indisponible\|connexion"; then
  note "1.6.1 MOT DU JOUR BLOQUÉ" "$(echo "$daily" | head -30 | tr '\n' '|')"
else
  ui type TOURNESOL; sleep 8
  note "1.6.1 mot du jour joué" "$(screen)"
fi
adb shell input keyevent KEYCODE_BACK; sleep 3; settle; home

# 4) 1.7 with the repair: three launches (the repair runs at the launch after 3 failures).
adb install -r "$apks/1.7.apk" > /dev/null
for i in 1 2 3; do launch; alive 15; settle; stats "1.7 lancement $i"; done
exit 0
