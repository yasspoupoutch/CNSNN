#!/usr/bin/env bash
# Runs in `publishing: scripts:`, so after every build, even a failed one (Codemagic runs publishing scripts
# unless the build is cancelled or times out). Posts the steps reached and the end of the test logs as a
# comment on GitHub issue #141, where Claude reads them: no screenshot or log to send by hand.
# Needs GITHUB_REPORT_TOKEN (fine-grained token, this repository only, Issues: read and write) in the
# Codemagic group "firebase". Without it, it prints the report here and stops; it never fails the build.
set -uo pipefail
root="${CM_BUILD_DIR:-.}/build/ci"
out="$(mktemp)"
{
  echo "### Build #${BUILD_NUMBER:-?} · ${CM_BRANCH:-?} · ${CM_COMMIT:0:7}"
  echo
  if [ -f "$root/etapes.txt" ]; then echo "Étapes réussies :"; sed 's/^/- /' "$root/etapes.txt"; else echo "Aucune étape réussie."; fi
  echo
  [ -f "$HOME/BUILD_OK" ] && echo "**Résultat : réussie**" || echo "**Résultat : échec** (la première étape absente de la liste a échoué)"
  for log in "$root"/logs/*.log; do
    [ -f "$log" ] || continue
    name="$(basename "$log")"
    case "$name" in xcode-version.log|packages.log|simulator-boot.log) continue ;; esac
    echo; echo "<details><summary>$name</summary>"; echo; echo '```'
    reasons="$(grep -E "error: |XCTAssert|failed -|Failed to|timed out|FAILED|e: file|BUILD FAILED|Exception" "$log" | sed -E 's#^.*/(Tests|App|Core|Android)/#\1/#' | tail -30)"
    [ -n "$reasons" ] && { echo "Raisons :"; echo "$reasons"; echo "---"; }
    tail -25 "$log"
    echo '```'; echo "</details>"
  done
} > "$out" 2>&1
body="$(head -c 60000 "$out")"
if [ -z "${GITHUB_REPORT_TOKEN:-}" ]; then
  echo "Pas de GITHUB_REPORT_TOKEN : rapport affiché ici seulement."; echo "$body"; exit 0
fi
BODY="$body" node -e 'process.stdout.write(JSON.stringify({body: process.env.BODY}))' > "$out.json"
if curl -fsS -o /dev/null -X POST -H "Authorization: Bearer $GITHUB_REPORT_TOKEN" -H "Accept: application/vnd.github+json" \
     https://api.github.com/repos/yasspoupoutch/CNSNN/issues/141/comments --data @"$out.json"; then
  echo "Rapport posté sur l'issue #141."
else
  echo "Rapport non posté (jeton refusé ?). Le voici :"; echo "$body"
fi
exit 0
