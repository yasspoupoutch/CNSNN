#!/usr/bin/env bash
# Runs a long build (xcodebuild) while showing, every minute, what the compiler is busy with, and stops
# it after a time limit instead of letting the CI job burn its minutes in silence.
#   Scripts/ci_watch.sh <limit-minutes> <log-file> <command> [args…]
# The command's whole output goes to <log-file>. Each minute: elapsed time, the last build step started
# and the Swift compiler processes still running (module, files, CPU time). At the end (or at the limit):
# the slowest expressions and functions reported by -warn-long-* and the last lines of the log.
# Exit status: the command's, or 124 when the limit was reached.
# Why (25 Dec 2026): the 1.7.2 iPhone builds ran 37 to 90 min on GitHub's Macs with nothing in the log
# (output piped to `tail`), so nobody could tell a slow Mac from an expression the compiler chokes on.
# macOS ships bash 3.2: nothing newer is used here.
set -uo pipefail

limit_min="$1"; log="$2"; shift 2
mkdir -p "$(dirname "$log")"
: > "$log"

"$@" > "$log" 2>&1 &
pid=$!
start=$(date +%s)
limit=$(( limit_min * 60 ))
timed_out=0

busy() {
  # One line per Swift compiler process: CPU time, module, and the files it compiles first (non-WMO) or
  # their count (WMO, Release). Under 1 min of CPU each, they are just passing.
  ps -Ao time=,command= 2>/dev/null | grep '[s]wift-frontend' | while read -r cpu cmd; do
    module=$(printf '%s\n' "$cmd" | sed -n 's/.*-module-name \([^ ]*\).*/\1/p')
    primary=$(printf '%s\n' "$cmd" | grep -o -- '-primary-file [^ ]*' | sed 's#.*/##' | head -4 | tr '\n' ' ')
    count=$(printf '%s\n' "$cmd" | tr ' ' '\n' | grep -c '\.swift$')
    echo "    cpu $cpu  module ${module:-?}  ${primary:-$count fichiers swift}"
  done
}

while kill -0 "$pid" 2>/dev/null; do
  # A minute, in short naps so the end of the command is noticed at once.
  i=0
  while [ "$i" -lt 12 ] && kill -0 "$pid" 2>/dev/null; do sleep 5; i=$(( i + 1 )); done
  kill -0 "$pid" 2>/dev/null || break
  now=$(( $(date +%s) - start ))
  step=$(grep -E '^(SwiftCompile|CompileSwift|SwiftDriver|SwiftEmitModule|CompileC|Ld|ProcessInfoPlistFile|CodeSign) ' "$log" | tail -1 | cut -c1-200)
  echo "[$(( now / 60 )) min] $(grep -cE '^(SwiftCompile|CompileSwift|CompileC) ' "$log") fichiers compilés; dernière étape : ${step:-…}"
  busy
  if [ "$now" -ge "$limit" ]; then
    echo "::error::Compilation arrêtée après $limit_min min (limite de Scripts/ci_watch.sh). Ce qui tournait encore :"
    busy
    timed_out=1
    kill "$pid" 2>/dev/null
    pkill -TERM -f swift-frontend 2>/dev/null
    sleep 5
    kill -9 "$pid" 2>/dev/null
    break
  fi
done
wait "$pid" 2>/dev/null
status=$?
[ "$timed_out" = 1 ] && status=124

echo "--- Expressions et fonctions lentes à type-checker (les 20 pires) ---"
grep -oE '[^ ]+\.swift:[0-9]+:[0-9]+: warning: .* took [0-9]+ms to type-check' "$log" | sed 's#^.*/##' | sort -u \
  | awk '{ for (i = 1; i <= NF; i++) if ($i == "took") { ms = $(i + 1); sub(/ms/, "", ms) } print ms "\t" $0 }' \
  | sort -rn | head -20 | cut -f2 || true
echo "--- Erreurs ---"
grep -E 'error:' "$log" | sort -u | head -30 || true
echo "--- Fin du journal ($log) ---"
tail -25 "$log"
echo "Durée : $(( ($(date +%s) - start) / 60 )) min, statut $status"
exit "$status"
