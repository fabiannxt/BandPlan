#!/bin/bash
# iPhone-App bauen (nur auf einem Mac, z. B. dem Mac von GitHub).
#   iosApp/build.sh sim          → für den Simulator bauen, starten, Bildschirmfoto (Absturz = Fehler)
#   iosApp/build.sh ipa VERSION CODE → unsignierte BandPlan.ipa für SideStore
set -euo pipefail
cd "$(dirname "$0")"
command -v xcodegen >/dev/null || brew install xcodegen
xcodegen --quiet

if [ "$1" = "sim" ]; then
  xcodebuild -project BandPlan.xcodeproj -scheme BandPlan -configuration Debug \
    -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' ARCHS=arm64 ONLY_ACTIVE_ARCH=NO \
    -derivedDataPath build/dd build | tail -n 30
  APP=build/dd/Build/Products/Debug-iphonesimulator/BandPlan.app
  UDID=$(xcrun simctl list devices available | grep -m1 -oE 'iPhone [^(]*\(([0-9A-F-]{36})\)' | grep -oE '[0-9A-F-]{36}')
  xcrun simctl boot "$UDID" || true
  xcrun simctl bootstatus "$UDID" -b
  xcrun simctl install "$UDID" "$APP"
  xcrun simctl launch "$UDID" io.github.fabiannxt.bandplan
  sleep 25
  mkdir -p build/shots
  xcrun simctl io "$UDID" screenshot build/shots/start.png
  # Erst komplett lesen, dann suchen (grep -q würde die Leitung früh schließen → falscher Fehler)
  RUNNING=$(xcrun simctl spawn "$UDID" launchctl list || true)
  if ! grep -q "io.github.fabiannxt.bandplan" <<<"$RUNNING"; then
    echo "FEHLER: iPhone-App läuft nicht (abgestürzt?)"
    ls ~/Library/Logs/DiagnosticReports/ 2>/dev/null | grep -i bandplan && \
      cat ~/Library/Logs/DiagnosticReports/BandPlan* 2>/dev/null | head -n 120
    exit 1
  fi
  echo "Simulator-Durchlauf in Ordnung"
elif [ "$1" = "ipa" ]; then
  # Übriggebliebene Java-Prozesse (Gradle/Kotlin) beenden: der Mac hat wenig Arbeitsspeicher
  (cd .. && ./gradlew --stop) >/dev/null 2>&1 || true
  pkill -f KotlinCompileDaemon || true
  # Ausgabe in eine Datei (sonst sieht man im Protokoll nichts, solange es läuft)
  mkdir -p build
  set +e
  xcodebuild -project BandPlan.xcodeproj -scheme BandPlan -configuration Release \
    -sdk iphoneos -destination 'generic/platform=iOS' ARCHS=arm64 \
    MARKETING_VERSION="$2" CURRENT_PROJECT_VERSION="$3" \
    -derivedDataPath build/dd build > build/xcode-ipa.log 2>&1
  rc=$?
  set -e
  grep -E "error:|warning: .*BandPlan|BUILD (SUCCEEDED|FAILED)|> Task .*link" build/xcode-ipa.log | tail -n 40 || true
  [ $rc -eq 0 ] || { tail -n 80 build/xcode-ipa.log; exit $rc; }
  rm -rf build/Payload && mkdir -p build/Payload
  cp -R build/dd/Build/Products/Release-iphoneos/BandPlan.app build/Payload/
  (cd build && rm -f BandPlan.ipa && zip -qry BandPlan.ipa Payload)
  ls -l build/BandPlan.ipa
fi
