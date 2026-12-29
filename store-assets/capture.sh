#!/usr/bin/env bash
# Captures crisp raw screenshots of NeerMinder from iPhone 6.9" and iPad Pro 13" iOS Simulators.
# Re-run anytime UI changes, then run `node store-assets/render.mjs` to regenerate all App Store frames!
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
RAW_DIR="$ROOT_DIR/store-assets/raw"
mkdir -p "$RAW_DIR/iphone" "$RAW_DIR/ipad"

IPHONE_UDID="${IPHONE_UDID:-6E46A595-D58F-4D68-8930-820ED0141CF8}" # iPhone 18 Pro Max (6.9")
IPAD_UDID="${IPAD_UDID:-0AD0E4AC-582B-47FA-912F-B65C77CA9072}"     # iPad Pro 13-inch (M5)
BUNDLE_ID="llc.vibin.neerminder"
SIM_DERIVED="$ROOT_DIR/apple/build/DerivedDataSim"

if [[ "${SKIP_BUILD:-0}" != "1" ]]; then
  echo "==> Building NeerMinder for iOS Simulator..."
  xcodebuild \
    -project "$ROOT_DIR/apple/NeerMinder.xcodeproj" \
    -scheme NeerMinder \
    -configuration Debug \
    -destination "platform=iOS Simulator,id=$IPHONE_UDID" \
    -derivedDataPath "$SIM_DERIVED" \
    CODE_SIGNING_ALLOWED=NO \
    build | tail -n 15
fi

APP_PATH="$SIM_DERIVED/Build/Products/Debug-iphonesimulator/NeerMinder.app"

capture_device() {
  local udid="$1"
  local out_dir="$2"
  shift 2
  local screens=("$@")

  echo "==> Booting simulator $udid..."
  xcrun simctl boot "$udid" 2>/dev/null || true
  xcrun simctl bootstatus "$udid" -b
  xcrun simctl install "$udid" "$APP_PATH"

  # Launch briefly once so App Group container is created, then seed demo data
  xcrun simctl launch "$udid" "$BUNDLE_ID" --screenshot-screen=today >/dev/null
  sleep 2
  xcrun simctl terminate "$udid" "$BUNDLE_ID" 2>/dev/null || true
  node "$ROOT_DIR/store-assets/seed_demo_data.mjs" "$udid"

  for screen in "${screens[@]}"; do
    echo "   📸 Capturing $screen -> $out_dir/${screen}.png"
    xcrun simctl terminate "$udid" "$BUNDLE_ID" 2>/dev/null || true
    sleep 0.4
    xcrun simctl launch "$udid" "$BUNDLE_ID" "--screenshot-screen=${screen}" >/dev/null
    sleep 4.2
    xcrun simctl io "$udid" screenshot --type=png "$out_dir/${screen}.png" >/dev/null
  done

  xcrun simctl terminate "$udid" "$BUNDLE_ID" 2>/dev/null || true
  xcrun simctl shutdown "$udid" 2>/dev/null || true
}

if [[ "${SKIP_IPHONE:-0}" != "1" ]]; then
  capture_device "$IPHONE_UDID" "$RAW_DIR/iphone" today history voice other_drinks sharing characters tipjar settings
fi
if [[ "${SKIP_IPAD:-0}" != "1" ]]; then
  capture_device "$IPAD_UDID" "$RAW_DIR/ipad" today history other_drinks settings
fi

echo "✅ Raw screenshots captured in $RAW_DIR"
