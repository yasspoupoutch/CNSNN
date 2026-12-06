#!/usr/bin/env bash
# Every @rpath framework the app loads must be inside the app (6 Dec 2026: TestFlight build 46 closed at launch,
# FBSDKCoreKit linked but not copied). Usage: check_embedded_frameworks.sh path/to/CNSNN.app
set -euo pipefail
app=${1:?CNSNN.app}
missing=0
for lib in $(otool -L "$app/CNSNN" | awk '/@rpath\//{print $1}'); do
  rel=${lib#@rpath/}
  if [ -f "$app/Frameworks/$rel" ]; then echo "OK $rel"; else echo "::error::$rel est utilisé par l’app mais absent de Frameworks : l’app se fermerait au lancement."; missing=1; fi
done
exit $missing
