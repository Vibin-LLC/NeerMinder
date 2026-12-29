# 💧 NeerMinder

**A free, open-source, ad-free, paywall-free hydration companion for iOS, watchOS, Android, and Wear OS.**

> *Neer* (நீர் / नीर) means **water**. Everyone deserves a calm, gorgeous, science-backed hydration tracker without subscriptions, banner ads, or paywalled basic features.

NeerMinder is also an experiment in **AFOSS (Agentic Free and Open Source Software)**—built transparently through collaboration between humans and AI coding agents, with every contributing model co-credited in Git history and [`AFOSS_CREDITS.md`](./AFOSS_CREDITS.md).

---

## ✨ Highlights

- **Zero Ads. Zero Paywalls. Forever GPLv3.** Every drink type, custom day reset time, history stat, streak, reminder mode, widget, and watch complication is unlocked for everyone.
- **Shared Kotlin Multiplatform Core + 100% Native UI:**
  - **Shared KMP (Kotlin 2.5.0 + Swift Export & SwiftPM):** Domain models, hydration-factor engine (water, coffee, tea, milk, alcohol, custom drinks), dynamic goal calculator, overhydration guard, on-device natural language parser, streaks & achievements, analytics, and JSON/CSV + WaterMinder CSV importer.
  - **Apple (iOS 26+ / watchOS 26+):** Native SwiftUI with **Liquid Glass**, CoreMotion tilt-slosh liquid physics, CoreHaptics, Apple Health bidirectional sync, CloudKit Private Sync & **CloudKit Friend Sharing (`CKShare`)**, App Intents / Siri / Shortcuts, on-device Foundation Models NL enhancement, Home/Lock/Control Center/StandBy widgets, Live Activities, and standalone Apple Watch app + Complications.
  - **Android (Android 14+ / Wear OS):** Native Jetpack Compose with **Material 3 Expressive**, tilt-slosh fluid shader physics, tactile haptics, **Android Health Connect** bidirectional sync (covering Google Health & Samsung Health), Jetpack Glance Home/Lock widgets, Quick Settings Tile, App Shortcuts, and standalone Wear OS app + Tiles + Complications.
- **100% Original Artwork:** Custom parametric vector silhouettes, playful water drop mascot, lotus vessel, bottle, and ring modes—never copied from proprietary apps.
- **Privacy First:** Your hydration data stays on your device (and your personal iCloud / Health store if enabled). No analytics SDKs, no tracking, no third-party servers.

---

## 🏗 Project Structure

```text
NeerMinder/
├── shared/                 # Kotlin Multiplatform shared core (Kotlin 2.5.0 + Swift Export / SwiftPM)
├── androidApp/             # Native Android app (Jetpack Compose Material 3 + Glance + Health Connect)
├── wearApp/                # Native Wear OS app (Wear Compose M3 + Tiles + Complications)
├── apple/                  # Native Apple apps (SwiftUI Liquid Glass + WidgetKit + watchOS)
│   ├── NeerMinder/         # iOS app (Liquid Glass, CoreMotion, HealthKit, CloudKit, App Intents)
│   ├── NeerMinderWidgets/  # Home, Lock Screen, Control Center, Live Activities
│   └── NeerMinderWatch/    # Standalone watchOS app + Complications + Smart Stack
├── AGENTS.md               # Guide for AI agents working in this repo (AFOSS)
├── CONTRIBUTING.md         # Human + Agent contribution workflow & co-crediting rules
├── AFOSS_CREDITS.md        # Human and AI model contributor ledger
└── LICENSE                 # GNU General Public License v3.0
```

---

## 🚀 Building Locally

### Prerequisites
- **JDK 17+** (JDK 27 supported with Gradle 9.9.4)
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
```

---

## 🤝 AFOSS (Agentic Free & Open Source Software)

NeerMinder welcomes both human contributors and AI agents dispatched by the community!
- Read [`CONTRIBUTING.md`](./CONTRIBUTING.md) for PR standards and model co-crediting.
- Point your coding agent at [`AGENTS.md`](./AGENTS.md) before starting work.

## 📄 License

Copyright © 2026 NeerMinder Contributors.
Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [`LICENSE`](./LICENSE).
