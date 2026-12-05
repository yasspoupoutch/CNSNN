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

# Mots du jour in the emulators: today, and this week's earlier days (to catch up, as players do).
fs="http://127.0.0.1:8080/v1/projects/demo-cnsnn/databases/(default)/documents"
put() { curl -s -X PATCH -H "Authorization: Bearer owner" -H "Content-Type: application/json" "$fs/$1" -d "$2" > /dev/null; }
seed() { # day word consonants hint [answer]
  put "dailyPuzzles/$1" "{\"fields\":{\"consonants\":{\"stringValue\":\"$3\"},\"category\":{\"stringValue\":\"Général\"},\"difficulty\":{\"stringValue\":\"Moyen\"}}}"
  put "dailyHints/$1" "{\"fields\":{\"hint\":{\"stringValue\":\"$4\"}}}"
  put "dailySecrets/$1" "{\"fields\":{\"answer\":{\"stringValue\":\"${5:-$2}\"},\"word\":{\"stringValue\":\"$2\"},\"hint\":{\"stringValue\":\"$4\"},\"category\":{\"stringValue\":\"Général\"},\"difficulty\":{\"stringValue\":\"Moyen\"}}}"
}
day=$(TZ=Europe/Paris date +%F)
seed "$day" TOURNESOL TRNSL "Une grande fleur jaune qui suit le soleil."
# The 1.6.1 catch-up (the 4th open day, Thursday when run on a Saturday) is ŒIL, like on 4 December.
words=(PARAPLUIE ŒIL ELEPHANT BOUGIE CAROTTE GIRAFE)
cons=(PRPL L LPHNT BG CRTT GRF)
answers=(PARAPLUIE OEIL ELEPHANT BOUGIE CAROTTE GIRAFE)
hints=("On l’ouvre quand il pleut." "On l’utilise pour voir." "Le plus gros animal terrestre." "On la souffle sur le gâteau." "Le lapin l’adore." "Elle a un très long cou.")
for back in 1 2 3 4 5 6; do
  d=$(TZ=Europe/Paris date -d "$day -$back day" +%F)
  [ "$(date -d "$d" +%u)" -ge "$(date -d "$day" +%u)" ] && break   # this week only
  i=$((back - 1)); seed "$d" "${words[$i]}" "${cons[$i]}" "${hints[$i]}" "${answers[$i]}"; echo "$d ${words[$i]}" >> "$RUNNER_TEMP/days.txt"
done
# A tournament champion this week: what made 1.6 crash at launch.
week=$(python3 -c 'import datetime as d; t=d.date.today(); print(t - d.timedelta(days=t.weekday()))')
put "meta/champions" "{\"fields\":{\"tournamentWeek\":{\"stringValue\":\"$week\"},\"tournamentUid\":{\"stringValue\":\"someone-else\"},\"tournamentName\":{\"stringValue\":\"Noritchou\"},\"weekMonday\":{\"stringValue\":\"\"},\"weekUid\":{\"stringValue\":\"\"},\"weekName\":{\"stringValue\":\"\"}}}"
echo "Mot du jour du $day et champion du tournoi (semaine $week) posés dans les émulateurs"

# Plays a catch-up day: taps the first day "à rattraper" in the week strip, then types its word.
catchup() {
  ui tap "rattraper avec" > /dev/null || return 1; sleep 3
  local title; title=$(ui texts | grep -m1 "Rattraper le mot du" || true)
  ui tap-top "Jouer" > /dev/null || return 1; sleep 6
  local hint; hint=$(ui texts | grep -m1 "«" | tr -d '«»' | sed 's/^ *//; s/ *$//')
  local word; word=$(python3 - "$hint" <<'PY'
import sys
words = {"On l’ouvre quand il pleut.": "PARAPLUIE", "On l’utilise pour voir.": "OEIL", "Le plus gros animal terrestre.": "ELEPHANT",
         "On la souffle sur le gâteau.": "BOUGIE", "Le lapin l’adore.": "CAROTTE", "Elle a un très long cou.": "GIRAFE"}
print(words.get(sys.argv[1].strip(), ""))
PY
)
  echo "$title -> $word"
  [ -n "$word" ] && ui type "$word"; sleep 8
  echo "$(screen)"
  adb shell input keyevent KEYCODE_BACK; sleep 3; settle; home
}

# 1) 1.5: a new guest with real stats: today's Mot du jour, three caught-up days, Classique, two Sprints.
adb install "$apks/1.5.apk" > /dev/null
launch; sleep 8; ui tap "est parti" > /dev/null || true; sleep 6; settle
note "1.5 accueil" "$(screen)"
# The player is "Ingrid7" on the server (profile and reserved pseudo), like the real one.
uid=$(curl -s -H "Authorization: Bearer owner" "http://127.0.0.1:9099/emulator/v1/projects/demo-cnsnn/accounts" | python3 -c 'import json,sys; print(json.load(sys.stdin)["userInfo"][0]["localId"])' 2>/dev/null || true)
if [ -n "$uid" ]; then
  put "users/$uid?updateMask.fieldPaths=username" '{"fields":{"username":{"stringValue":"Ingrid7"}}}'
  put "usernames/ingrid7" "{\"fields\":{\"uid\":{\"stringValue\":\"$uid\"}}}"
  launch; sleep 10; settle
fi
note "1.5 pseudo" "uid=$uid $(screen)"
ui tap-top "Jouer" > /dev/null || true; sleep 6
ui type TOURNESOL; sleep 8
note "1.5 mot du jour" "$(screen)"
adb shell input keyevent KEYCODE_BACK; sleep 3; settle; home
for n in 1 2 3; do note "1.5 rattrapage $n" "$(catchup)"; done
ui tap-top "Classique" > /dev/null || true; sleep 3; ui tap "Lancer une partie" > /dev/null || true; sleep 3
ui sprint "$src15" 60
adb shell input keyevent KEYCODE_BACK; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 2; settle; home
for game in 1 2; do
  ui tap-top "Sprint" > /dev/null || ui tap "Sprint" > /dev/null || true; sleep 4
  ui tap-any "Lancer" "Commencer" > /dev/null || true; sleep 3
  ui sprint "$src15" 100
  note "1.5 fin du Sprint $game" "$(screen)"
  adb shell input keyevent KEYCODE_BACK; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 2; settle; home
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
# The Mot du jour on 1.6.1, still on the old rules (the morning of 4 December): ŒIL, to catch up.
out=$(catchup)
if echo "$out" | grep -qi "indisponible\|connexion"; then note "1.6.1 MOT DU JOUR BLOQUÉ" "$out"; else note "1.6.1 mot du jour (rattrapage, ŒIL)" "$out"; fi
stats "1.6.1 après ŒIL (anciennes règles)"
# 4 December, 15h31: the 1.7 rules go online (the emulator reloads the file).
cp "$RUNNER_TEMP/rules-1.7" Firebase/firestore.rules; sleep 15
grep -q "validLook" Firebase/firestore.rules && note "Règles" "Passage aux règles 1.7 (celles en ligne depuis le 4/12 15h31)"
stats "1.6.1 juste après les nouvelles règles"
launch; alive 12; settle; stats "1.6.1 relancée après ŒIL"

# 4) 1.7 with the repair: three launches (the repair runs at the launch after 3 failures).
adb install -r "$apks/1.7.apk" > /dev/null
for i in 1 2 3; do launch; alive 15; settle; stats "1.7 lancement $i"; done
out=$(catchup); note "1.7 mot du jour (rattrapage)" "$out"
exit 0
