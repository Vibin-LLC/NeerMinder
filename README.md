<div align="center">
  <img src="./docs/images/app-icon.png" alt="NeerMinder App Icon" width="116" height="116" />

  <h1>NeerMinder</h1>

  <p><strong>A free, open-source, ad-free, paywall-free hydration companion for iOS, iPadOS, watchOS, Android, and Wear OS.</strong></p>

  <p>
    <a href="https://apps.apple.com/app/water-tracker-by-neerminder/id6853008201"><img src="./docs/images/badge-app-store.svg" alt="Download on the App Store" height="48" /></a>
    &nbsp;
    <a href="https://play.google.com/store/apps/details?id=llc.vibin.neerminder"><img src="./docs/images/badge-google-play.svg" alt="Get it on Google Play" height="48" /></a>
  </p>

  <p>
    <a href="https://neerminder.vibin.llc"><img src="https://img.shields.io/badge/Website-neerminder.vibin.llc-147DF0?style=for-the-badge&logo=safari&logoColor=white" alt="NeerMinder Website" /></a>
    <a href="./LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-10B981?style=for-the-badge" alt="GNU GPLv3 License" /></a>
  </p>

  <p>
    <em>Neer</em> (நீர் / नीर) means <strong>water</strong>. Everyone deserves a calm, native, science-backed hydration tracker without subscriptions, banner ads, or paywalled basic features.
  </p>
</div>

---

## 📱 Screenshots

### iOS, iPadOS & Apple Watch
<table>
  <tr>
    <td align="center"><img src="./docs/images/ios-today.webp" alt="NeerMinder iOS Today & Apple Watch" width="220" /></td>
    <td align="center"><img src="./docs/images/ios-voice.webp" alt="NeerMinder Natural Language Voice Logging" width="220" /></td>
    <td align="center"><img src="./docs/images/ios-drinks.webp" alt="NeerMinder 30+ Drink Types & Hydration Math" width="220" /></td>
  </tr>
  <tr>
    <td align="center"><img src="./docs/images/ios-history.webp" alt="NeerMinder Hydration History & Analytics" width="220" /></td>
    <td align="center"><img src="./docs/images/ios-sharing.webp" alt="NeerMinder End-to-End Encrypted Friend Sharing" width="220" /></td>
    <td align="center"><img src="./docs/images/ios-characters.webp" alt="NeerMinder Original Characters & Vessels" width="220" /></td>
  </tr>
</table>

### Android & Wear OS
<table>
  <tr>
    <td align="center"><img src="./docs/images/android-today.webp" alt="NeerMinder Android Today & Wear OS" width="220" /></td>
    <td align="center"><img src="./docs/images/android-voice.webp" alt="NeerMinder Android Voice & Text Logging" width="220" /></td>
    <td align="center"><img src="./docs/images/android-drinks.webp" alt="NeerMinder Android Drink Types" width="220" /></td>
  </tr>
  <tr>
    <td align="center"><img src="./docs/images/android-history.webp" alt="NeerMinder Android History Analytics" width="220" /></td>
    <td align="center"><img src="./docs/images/android-reminders.webp" alt="NeerMinder Android Smart Reminders" width="220" /></td>
    <td align="center"><img src="./docs/images/android-characters.webp" alt="NeerMinder Android Characters & Customization" width="220" /></td>
  </tr>
</table>

---

## ✨ Highlights

- **Zero Ads. Zero Paywalls. Forever GPLv3.** Every drink type, custom day reset time, history stat, streak, reminder mode, widget, and watch complication is unlocked for everyone.
- **Shared Kotlin Multiplatform Core + 100% Native UI:**
  - **Shared KMP (Kotlin 2.5.0 + Swift Export & SwiftPM):** Domain models, hydration-factor engine (water, coffee, tea, milk, alcohol, custom drinks), dynamic goal calculator, overhydration guard, on-device natural language parser, streaks & achievements, analytics, and JSON/CSV + WaterMinder CSV importer.
  - **Apple (iOS 26+ / iPadOS 26+ / watchOS 26+):** Native SwiftUI with **Liquid Glass**, CoreMotion tilt-slosh liquid physics, CoreHaptics, Apple Health bidirectional sync, CloudKit Private Sync & **End-to-End Encrypted Friend Sharing (`CKShare`)**, App Intents / Siri / Shortcuts, Home/Lock/Control Center/StandBy widgets, Live Activities, iMessage sticker pack, and standalone Apple Watch app + Complications.
  - **Android (Android 14+ / Wear OS):** Native Jetpack Compose with **Material 3**, tilt-slosh fluid physics, tactile haptics, **Android Health Connect** bidirectional sync (covering Google Health & Samsung Health), Jetpack Glance Home widgets, Quick Settings Tile, App Shortcuts, and standalone Wear OS app + Tile + Complications.
- **Optional Cross-Platform Google Drive Sync:** Sync your hydration history seamlessly between iOS and Android inside your own private Google Drive `appDataFolder`.
- **100% Original Artwork:** Custom illustrated characters, silhouettes, playful water drop mascot, lotus vessel, bottle, and ring modes — never copied from proprietary apps.
- **Privacy First:** Your hydration data stays on your device (and your personal iCloud / Health / Google Drive if enabled). No analytics SDKs, no tracking, no third-party servers.

---

## 🏗 Project Structure

```text
NeerMinder/
├── shared/                 # Kotlin Multiplatform shared core (Kotlin 2.5.0 + Swift Export / SwiftPM)
├── androidApp/             # Native Android app (Jetpack Compose Material 3 + Glance + Health Connect)
├── wearApp/                # Native Wear OS app (Wear Compose M3 + Tile + Complications)
├── apple/                  # Native Apple apps (SwiftUI Liquid Glass + WidgetKit + watchOS)
│   ├── NeerMinder/         # iOS & iPadOS app (Liquid Glass, CoreMotion, HealthKit, CloudKit, App Intents)
│   ├── NeerMinderWidgets/  # Home, Lock Screen, Control Center, Live Activities
│   ├── NeerMinderWatch/    # Standalone watchOS app + Complications + Smart Stack
│   └── NeerMinderStickers/ # Original NeerMoji iMessage Sticker Pack
├── website/                # Static site source & minifier for https://neerminder.vibin.llc
├── docs/images/            # Optimized app icon & showcase screenshots
├── AGENTS.md               # Guide for AI agents working in this repo (AFOSS)
├── CONTRIBUTING.md         # Human + Agent contribution workflow & co-crediting rules
├── AFOSS_CREDITS.md        # Human and AI model contributor ledger
└── LICENSE                 # GNU General Public License v3.0
```

---

## 🚀 Building Locally

### Prerequisites
- **JDK 17+** (Gradle 9.9.4)
- **Android SDK** (API 36+)
- **Xcode 26+** (for iOS 26 / watchOS 26 Liquid Glass & Swift Export)
- **XcodeGen** (optional, for regenerating `apple/NeerMinder.xcodeproj` from `apple/project.yml`)

### Commands
```bash
# Run shared KMP unit tests
./gradlew :shared:jvmTest

# Export KMP shared module as a local Swift Package (Swift Export + SwiftPM)
./gradlew :shared:exportDebugSwiftPackage

# Build Android phone & Wear OS apps
./gradlew :androidApp:assembleDebug :wearApp:assembleDebug

# Build iOS app via Xcode
xcodebuild -project apple/NeerMinder.xcodeproj -scheme NeerMinder -destination 'generic/platform=iOS Simulator' build

# Build minified website for neerminder.vibin.llc
node website/build.mjs
```

---

## 🤝 AFOSS (Agentic Free & Open Source Software)

NeerMinder is an experiment in **AFOSS (Agentic Free and Open Source Software)** — built transparently through collaboration between humans and AI coding agents, with every contributing model co-credited in Git history and [`AFOSS_CREDITS.md`](./AFOSS_CREDITS.md).

- Read [`CONTRIBUTING.md`](./CONTRIBUTING.md) for PR standards and model co-crediting.
- Point your coding agent at [`AGENTS.md`](./AGENTS.md) before starting work.

## 📄 License

Copyright © 2026 [Vibin LLC](https://vibin.llc/?ref=neerminder) & NeerMinder Contributors.
Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [`LICENSE`](./LICENSE).
