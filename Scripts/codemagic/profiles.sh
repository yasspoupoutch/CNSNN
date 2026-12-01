#!/usr/bin/env bash
# One-off (Codemagic workflow "ios-profils"): creates the App Store provisioning profiles of the
# app and of the widget for the newest Apple Distribution certificate, the one generated in the
# Codemagic web page (Code signing identities > iOS certificates > Generate certificate).
# Afterwards, "Fetch profiles" in Codemagic imports them, and ios-testflight can sign.
# The App Store Connect key comes from the Codemagic integration (APP_STORE_CONNECT_* variables).
set -euo pipefail

cert_id=$(app-store-connect certificates list --type DISTRIBUTION --json | python3 -c '
import json, sys
certs = json.load(sys.stdin)
certs.sort(key=lambda c: c["attributes"]["expirationDate"], reverse=True)
for c in certs:
    print(c["attributes"]["expirationDate"], c["attributes"].get("name"), c["id"], file=sys.stderr)
print(certs[0]["id"])')
echo "Certificat utilisé : $cert_id"

for bundle in com.poupoutch.cnsnn com.poupoutch.cnsnn.widget; do
  bundle_res=$(app-store-connect bundle-ids list --bundle-id-identifier "$bundle" --strict-match-identifier --platform IOS --json \
    | python3 -c 'import json,sys; print(json.load(sys.stdin)[0]["id"])')
  app-store-connect profiles create "$bundle_res" --type IOS_APP_STORE --certificate-ids "$cert_id" \
    --name "CNSNN Codemagic App Store $bundle $(date +%Y%m%d%H%M)"
done
echo "Profils créés. Dans Codemagic : Code signing identities > iOS provisioning profiles > Fetch profiles."
