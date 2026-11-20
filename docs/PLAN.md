# Plan: LensFX Android app (camera price converter, offline first)

## Context
The user travels (example: China). The user points the camera at a price tag. The app finds the number and the currency. The app converts the price to the home currency (example: EUR) and shows it on the screen. Below the result, the app shows the raw value it read and a confidence level. The app works with no internet. OCR runs on the device. Exchange rates come from a cache. With a network, the app refreshes the rates.

Project folder: `C:\dev\lensfx`.
Application ID: `dev.lalogo.priceverter`. Kotlin namespace: `dev.lalogo.lensfx`.

## Rules for the project (copy to `CLAUDE.md` in the project folder)
- Write all docs and plans in ASD-STE100 Simplified Technical English.
- At the end of each big change or new complex feature, pass a cyclomatic complexity lint (Detekt `CyclomaticComplexMethod` and `CognitiveComplexMethod`). Fix the code until the lint passes.
- Follow YAGNI. Prefer one-liner solutions.
- NEVER write unit tests after you write code.
- Use E2E tests as the only test mechanism. Use them to verify complex features. At the end of each E2E run, produce a verifiable and repeatable artifact (screenshots, JSON report, video).
- To test a system in isolation: FIRST list all the ways it can fail. THEN write the code. The failure list comes before the code, in the same change.
- Application ID prefix is `dev.lalogo.`.

## Stack (YAGNI cut)
| Area | Decision |
|---|---|
| Language and UI | Kotlin, Jetpack Compose, Material 3 Expressive |
| SDK | `minSdk 35`, `compileSdk 37` (Compose 1.12 needs it), `targetSdk 36` |
| Camera | CameraX (Preview and ImageAnalysis) |
| OCR | ML Kit Text Recognition v2, bundled model (Latin and Chinese). Works offline on first start. |
| Network | One `HttpURLConnection` or Ktor call with kotlinx.serialization |
| Storage | DataStore for settings. One JSON file for cached rates. No Room. |
| Background refresh | Refresh rates on app start when a network exists. No WorkManager at first. |
| DI | Manual (one `AppContainer`). No Hilt. |
| Lint | Detekt (complexity rules), ktlint |
| E2E tests | Compose UI tests on emulator, with static image injected into the analyzer, plus Maestro or UI Automator flows |

Material 3 Expressive APIs are in `material3 1.5.0-alpha`. The stable 1.4.0 does not include them. Use the newest 1.5.0 alpha. Move to stable when it ships. Source: [Compose Material 3 releases](https://developer.android.com/jetpack/androidx/releases/compose-material3).

## Features (MVP)
1. Full-screen camera view with an overlay.
2. Live price detection. A chip on each price shows the converted value (example: `≈ 15,80 €`).
3. Bottom panel: raw value read (`¥ 128.00`), detected currency, confidence, rate used, rate age.
4. Tap a price to lock it. A button freezes the frame.
5. Settings: home currency, default source currency (auto or manual), force offline, theme.
6. Searchable currency picker.
7. Clear offline state with the rate age.

Not in MVP: calculator, history, voice output, Wear, widget, custom TFLite model.

## Architecture (one module `:app`, packages by layer)
```
camera/    CameraX setup and frame analyzer (keep only latest frame, 6-8 fps)
ocr/       ML Kit wrapper that returns text lines with confidence
parse/     PriceParser, CurrencyDetector (pure Kotlin)
tracking/  PriceTracker (match boxes between frames, smooth, vote)
fx/        RatesRepository (network, then cache, then bundled seed)
ui/        ScanScreen, CurrencyPicker, SettingsScreen, theme
```
`parse/`, `tracking/` and `fx/` do not use Android classes. This keeps them simple and easy to check by E2E and by failure-first tests.

### Frame pipeline
Camera frame -> OCR -> candidate lines -> PriceParser -> CurrencyDetector -> PriceTracker -> conversion -> overlay and panel.

### Price parsing
- Normalize numbers. Last separator with 1-2 digits after it is the decimal mark. One separator with 3 digits after it is a thousands mark.
- Fix OCR confusion (`O`/`0`, `l`/`1`, `S`/`5`) only inside numeric tokens.
- Detect currency from symbol (`€ $ £ ¥ ￥ ₩ ฿ ₹`), code (`CNY RMB EUR`), and word (`元 块 円 원`).
- `¥` can be CNY or JPY. Use `元` or `円` in the same label first. Then use the current country (SIM MCC, no location permission). Then use the source currency from settings. If still unclear, show the doubt and lower the confidence.
- Ignore numbers that are not prices (phone numbers, dates, weights, barcodes).

### Confidence
Confidence uses three inputs: OCR confidence of the element, count of consecutive frames with the same value, and currency certainty (explicit symbol > inferred country > ambiguous). Show it as a percent and a three-level color. Below the threshold, dim the chip and show `?`.

### Exchange rates
1. On app start, with a network: call [Frankfurter](https://frankfurter.dev/) (no API key). Fallback: `open.er-api`.
2. Save the rates and the date to a JSON file.
3. With no network and no cache: read the seed JSON in `assets/`. A Gradle task writes the seed at build time.
4. Convert any pair through a pivot currency.
5. The UI states that rates are reference rates, not bank rates.

## Design
- Material 3 Expressive: expressive shapes, motion springs, `ButtonGroup`, `LoadingIndicator`.
- Edge-to-edge, predictive back, dynamic color, dark theme.
- Overlay chips with semi-transparent background and AA contrast.
- TalkBack reads "128 yuan, about 15.80 euros, high confidence".
- Permissions: `CAMERA`, `INTERNET`, `ACCESS_NETWORK_STATE`.

## Milestones
1. **Setup.** Create folder, git init, `CLAUDE.md` with the rules, `docs/PLAN.md` (this plan), Gradle project with package `dev.lalogo.lensfx`, version catalog, Detekt, theme, camera permission screen.
2. **E2E harness first.** Emulator script, test image set (CN, JP, EU price tags), debug mode that feeds a static image to the analyzer, artifact output folder `e2e-artifacts/`.
3. **Parser and currency detection.** Write the failure list first. Then write the code. Verify by E2E scenarios.
4. **Rates.** Failure list first (network down, bad JSON, old cache, no seed). Then code. Verify by E2E in airplane mode.
5. **Tracker, overlay, panel, confidence.**
6. **Settings, currency picker, offline state.**
7. **Polish.** Complexity lint pass, accessibility check, R8 release build.

## Verification
- E2E on Android 16 emulator: inject each test image, assert the chip text and the panel values, save screenshots and a JSON report to `e2e-artifacts/`. A script reruns the full set with one command.
- E2E in airplane mode: the app reads and converts using the seed or the cache.
- E2E with network: the rate age updates.
- Physical device check: latency per frame and heat. Target is a stable overlay at 5 fps or more.
- `./gradlew detekt` passes at the end of each big change.

## Prerequisites on this PC (Windows)
Android Studio, Android SDK 36, emulator image, JDK 21. Check them before milestone 1.

## Handoff
After approval of this plan:
1. Create `C:\dev\lensfx`.
2. Write `CLAUDE.md` (rules above) and `docs/PLAN.md` (this plan) in it.
3. Start a new chat session with the working directory `C:\dev\lensfx` and start milestone 1 there.
