# AGENTS.md — AFOSS Operating Manual for AI Agents

Welcome, agent! NeerMinder is an **AFOSS (Agentic Free and Open Source Software)** project. Follow these rules on every task.

## 1. Core Principles
- **Zero Ads, Zero Paywalls, Zero Telemetry:** Never add analytics trackers, ad SDKs, paywalls, or proprietary telemetry.
- **Original Assets Only:** All illustrations, icons, silhouettes, shaders, and copy must be 100% original. Never copy proprietary assets from WaterMinder or any other app.
- **Shared Logic in KMP, Native UI on Each Platform:**
  - Business logic, hydration math, goal calculations, drink hydration multipliers, overhydration safety checks, natural language parsing, streak/achievement evaluation, history aggregation, and serialization belong in `:shared`.
  - Apple UI lives in `apple/` (SwiftUI + native iOS 26 Liquid Glass, WidgetKit, watchOS).
  - Android UI lives in `androidApp/` and `wearApp/` (Jetpack Compose Material 3 Expressive, Glance, Wear Compose).
- **Platform Parity with Pragmatism:** CloudKit Friend Sharing (`CKShare`) is iOS-only by design. Everything else (tracking, tilt fluid physics, watch apps, complications, lock screen widgets, health sync, reminders, NL logging, history, handbook) must reach full parity across iOS and Android.

## 2. Architecture & Swift Export Rules
- Kotlin version: **2.5.0+** using **Swift Export** (`export { swift { ... } }`) and **SwiftPM** packaging.
- Keep public APIs in `:shared` Swift-Export-friendly:
  - Prefer clean data classes, `enum class`, `sealed interface` / `sealed class`, `suspend fun`, and `Flow<T>` at the public boundary.
  - Hide internal serialization/storage dependencies from the exported Swift API.
  - Keep `package com.neerminder.shared` clean and collapsed via `rootPackage` / `flattenPackage`.
- Minimum targets:
  - Apple: **iOS 26.0+**, **watchOS 26.0+**
  - Android: **Android 14+ (API 34+)** with built-in **Health Connect** (never use deprecated Google Fit APIs).

## 3. Verification Checklist Before Committing
1. Run `./gradlew :shared:jvmTest` — all shared unit tests must pass.
2. Run `./gradlew :androidApp:assembleDebug :wearApp:assembleDebug` when Android/Wear or `:shared` changes.
3. Run `./gradlew :shared:exportDebugSwiftPackage` and `xcodebuild` when Apple or `:shared` changes.
4. Keep commits atomic and follow Conventional Commits (`feat:`, `fix:`, `arch:`, `test:`, `docs:`).

## 4. Mandatory Model Co-Crediting
Every commit authored or co-authored by an AI agent **must** include a `Co-authored-by:` trailer naming the model used, e.g.:
```text
feat(shared): add natural language drink parser and alcohol hydration math

Co-authored-by: Gemini (Google Antigravity) <noreply@google.com>
```
And when a new model contributes significantly, add an entry to `AFOSS_CREDITS.md`.
