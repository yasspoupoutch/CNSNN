#!/usr/bin/env bash
# Codemagic workflow "ios-testflight": builds the signed IPA. Same method as
# .github/workflows/ios-testflight.yml: archive unsigned, ad hoc signature carrying the
# entitlements (App Group of the widget, Associated Domains), then export for the App Store with
# the certificate and profiles that Codemagic installed (ios_signing in codemagic.yaml).
# Codemagic then uploads build/ios/ipa/*.ipa to App Store Connect (publishing section).
set -euo pipefail
cd "$(dirname "$0")/../.."
root="$PWD/build/ios"; mkdir -p "$root/logs" "$root/ipa"

xcodebuild -version
python3 Scripts/verify_project.py

# Build number: one above the highest already sent to Apple (TestFlight or App Store).
latest=$(app-store-connect get-latest-testflight-build-number 6823569042 2>/dev/null || echo 0)
store=$(app-store-connect get-latest-app-store-build-number 6823569042 2>/dev/null || echo 0)
build=$(( (latest > store ? latest : store) + 1 ))
echo "Numéro de build : $build"

# Watched (25 Dec 2026, 1.7.2 never compiled on GitHub's Macs): each minute shows what the compiler is
# busy with, slow expressions are reported (and one stuck over 2 min becomes an error at its line), and
# the archive stops at 35 min (normally under 10) instead of using the whole 60 min of the build.
Scripts/ci_watch.sh "${ARCHIVE_LIMIT_MIN:-35}" "$root/logs/archive.log" xcodebuild archive \
  -project CNSNN.xcodeproj -scheme CNSNN -configuration Release \
  -destination 'generic/platform=iOS' \
  -archivePath "$root/CNSNN.xcarchive" \
  -derivedDataPath "$root/DerivedData" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY='' \
  CURRENT_PROJECT_VERSION="$build" ${VERSION:+MARKETING_VERSION="$VERSION"} \
  OTHER_SWIFT_FLAGS="\$(inherited) $(Scripts/ci_watch_flags.sh)" \
  || { tail -80 "$root/logs/archive.log"; exit 1; }
app="$root/CNSNN.xcarchive/Products/Applications/CNSNN.app"
test -d "$app/PlugIns/CNSNNWidget.appex" || { echo 'Widget absent de l archive.'; exit 1; }
if [ -d "$app/Frameworks" ]; then
  find "$app/Frameworks" -maxdepth 1 \( -name '*.framework' -o -name '*.dylib' \) -exec codesign --force --sign - --timestamp=none {} \;
fi
codesign --force --sign - --timestamp=none --entitlements Widget/CNSNNWidget.entitlements "$app/PlugIns/CNSNNWidget.appex"
codesign --force --sign - --timestamp=none --entitlements App/CNSNN.entitlements "$app"

# Profiles installed by Codemagic: UUID per bundle identifier.
profile_for() {
  for f in "$HOME/Library/MobileDevice/Provisioning Profiles"/*.mobileprovision; do
    plist=$(security cms -D -i "$f" 2>/dev/null) || continue
    appid=$(/usr/libexec/PlistBuddy -c 'Print :Entitlements:application-identifier' /dev/stdin <<<"$plist")
    if [ "${appid#*.}" = "$1" ]; then /usr/libexec/PlistBuddy -c 'Print :UUID' /dev/stdin <<<"$plist"; return; fi
  done
  echo "Aucun profil App Store pour $1 (Fetch profiles dans Codemagic ?)" >&2; exit 1
}
app_profile=$(profile_for com.poupoutch.cnsnn)
widget_profile=$(profile_for com.poupoutch.cnsnn.widget)
# Team ID read from the app's profile (no extra variable to set in Codemagic).
for f in "$HOME/Library/MobileDevice/Provisioning Profiles"/*.mobileprovision; do
  plist=$(security cms -D -i "$f" 2>/dev/null) || continue
  if [ "$(/usr/libexec/PlistBuddy -c 'Print :UUID' /dev/stdin <<<"$plist")" = "$app_profile" ]; then
    team_id=$(/usr/libexec/PlistBuddy -c 'Print :TeamIdentifier:0' /dev/stdin <<<"$plist")
  fi
done

cat > "$root/ExportOptions.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>method</key><string>app-store-connect</string>
  <key>destination</key><string>export</string>
  <key>teamID</key><string>$team_id</string>
  <key>signingStyle</key><string>manual</string>
  <key>signingCertificate</key><string>Apple Distribution</string>
  <key>provisioningProfiles</key><dict>
    <key>com.poupoutch.cnsnn</key><string>$app_profile</string>
    <key>com.poupoutch.cnsnn.widget</key><string>$widget_profile</string>
  </dict>
  <key>uploadSymbols</key><true/>
  <key>manageAppVersionAndBuildNumber</key><false/>
</dict></plist>
PLIST
xcodebuild -exportArchive \
  -archivePath "$root/CNSNN.xcarchive" \
  -exportOptionsPlist "$root/ExportOptions.plist" \
  -exportPath "$root/ipa" > "$root/logs/export.log" 2>&1 || { tail -80 "$root/logs/export.log"; exit 1; }
ls -l "$root/ipa"
