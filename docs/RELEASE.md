# Release build

## Build
Run `./gradlew :app:assembleRelease`. R8 minify and resource shrink are on.
Without signing values, the APK is unsigned. A device cannot install it.

## Upload key
Gradle signs the release with the upload key when all four values exist.
The values come from the git-ignored `keystore.properties` file (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`).
Else they come from `LENSFX_KEYSTORE_FILE`, `LENSFX_KEYSTORE_PASSWORD`, `LENSFX_KEY_ALIAS` and `LENSFX_KEY_PASSWORD`.
Google Play App Signing keeps the app signing key. If you lose the upload key, ask Google Play to reset it.

## Local check signing
Add `-PlocalReleaseSign=true`. Gradle signs the APK with the debug keystore. Use it for local checks only.
This option wins over the upload key. Do not commit keystores or passwords.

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

## Publish
1. Increase `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Write `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (500 characters or less).
3. Commit, then push the tag `v<versionName>`.

The workflow `.github/workflows/release.yml` builds the signed bundle and APK.
It attaches both to a GitHub release. Then `tools/play/publish.py` publishes the store listing and uploads the bundle to the internal testing track as a draft.
Open Play Console to roll out the draft.

The workflow needs these repository secrets:
- `LENSFX_KEYSTORE_BASE64`: the upload keystore file in base64.
- `LENSFX_KEYSTORE_PASSWORD`, `LENSFX_KEY_ALIAS`, `LENSFX_KEY_PASSWORD`.
- `LENSFX_PLAY_JSON_KEY`: the JSON key of the service account with release access to the app.

To check an upload locally, run `uv run tools/play/publish.py`. Without `--upload`, it discards the edit.
Use `--skip-bundle` to publish the listing only, and `--skip-listing` to publish the bundle only.
The listing files, the forms and the path to production are in `docs/STORE.md`.
The Play API cannot create an app. Create the app in Play Console and upload the first bundle by hand.
