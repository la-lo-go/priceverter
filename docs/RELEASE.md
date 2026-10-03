# Release build

## Build
Run `./gradlew :app:assembleRelease`. R8 minify and resource shrink are on.
Without a signing option, the APK is unsigned. A device cannot install it.

## Local check signing
Add `-PlocalReleaseSign=true`. Gradle signs the APK with the debug keystore. Use it for local checks only.
The project has no real signing config. Do not commit keystores or passwords.

## Keep rules
File: `app/proguard-rules.pro`.
- ML Kit: keep `com.google.mlkit.**` and `com.google.android.gms.internal.mlkit_**`.
  Reason: the registrars load by reflection. The internal logging fails with a null field when R8 changes the classes.
- Other libraries (CameraX, DataStore, kotlinx.serialization) use their own consumer rules.

## Smoke test
Run `scripts/release-smoke.ps1`. The emulator `emulator-5554` must run.
The script builds the APK, installs it, grants CAMERA, launches the app, and waits.
It checks: seed and ML Kit models in the APK, debug class absent, process alive, no crash in the logcat,
no ML Kit component warning, no error text in the panel, scan screen shown. It uninstalls the app at the end.
Output: `e2e-artifacts/release-<timestamp>/release-report.json`, `release.png`, `ui.xml`, `logcat.txt`.
The failure list is in `docs/RELEASE-FAILURES.md`.
