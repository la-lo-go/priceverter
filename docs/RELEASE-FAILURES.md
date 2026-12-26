# Release build: failure list

This list comes before the code (project rule). Each item maps to `app/build.gradle.kts`, `app/proguard-rules.pro` or `scripts/release-smoke.ps1`.

| # | Failure | Expected behavior |
|---|---|---|
| 1 | R8 removes the ML Kit registrar classes or the component discovery metadata. The recognizer cannot start. | The library consumer rules keep them. If a crash shows, add a keep rule in `proguard-rules.pro`. The smoke test checks the logcat. |
| 2 | R8 removes or renames the ML Kit models. The bundled models are in `assets` or in native libraries. | The APK keeps the model files. The release check lists the model files and their sizes. |
| 3 | R8 removes the serializers of kotlinx.serialization. The rates cache or the seed does not parse. | The plugin classes and the library consumer rules keep the serializers. If a crash shows, add a keep rule for the `$$serializer` classes. |
| 4 | R8 breaks CameraX. The camera does not bind at scan start. | The CameraX consumer rules keep the needed classes. The smoke test opens the scan screen and checks that the settings button shows. |
| 5 | R8 breaks DataStore (preferences, protobuf-lite). The settings do not load at launch. | The consumer rules keep the protobuf-lite fields. If a crash shows, add a keep rule for `GeneratedMessageLite`. |
| 6 | The debug-only class `AssetFrameSource` is in the release APK. The class is in `src/debug`. | The class is absent. The release check searches the dex files for the class name. The code loads it by reflection and falls back to `null`. R8 must not keep it, and the app must not need it. |
| 7 | Resource shrinking removes `assets/rates-seed.json`. Assets are not resources, so the shrinker must not touch them. | The APK has the file. The release check lists the file and its size. |
| 8 | The seed task needs the network and the build is offline. | The task uses the fallback seed. The build does not fail. |
| 9 | The release APK is not signed. The device refuses to install it. | The property `-PlocalReleaseSign=true` signs with the debug keystore for local checks. The upload key signs when its four values exist. The repository has no keystore and no password. |
| 10 | The signing property leaks to a real release. | The release workflow never sets `localReleaseSign`. Google Play rejects a bundle signed with a debug key. |
| 16 | One of the four upload key values is missing. Gradle signs with a half config and fails late. | Gradle creates the release signing config only when all four values exist. Else the build stays unsigned. |
| 17 | The tag and `versionName` differ. The GitHub release and the Play release have different versions. | The workflow stops before the build when the tag is not `v<versionName>`. |
| 18 | `versionCode` did not increase. Google Play rejects the bundle. | `publish.py` stops on the API error and discards the edit. The GitHub release already exists: delete it, fix the version, push a new tag. |
| 19 | The changelog file for the `versionCode` is missing or too long. | `publish.py` stops before it opens an edit. |
| 20 | A keystore or a Play key enters git. | `.gitignore` has `keystore.properties`, `*.jks` and `*.keystore`. The workflow writes the keys to the runner temp folder only. |
| 21 | A listing text is missing or over the Google Play limit. An image is missing. | `publish.py` stops before it opens an edit. |
| 22 | The listing in Play Console was changed by hand. The next release replaces it with the repository files. | The repository is the source of the listing. Change the files in `fastlane/`, not Play Console. `--skip-listing` publishes only the bundle. |
| 23 | A store screenshot shows a real brand or a real shop photo. Google Play can reject it, and the photo is not store material. | `generate.py` uses only the E2E screenshots of the synthetic test images (`01` to `15`). |
| 24 | A screenshot is not 1080 x 1920. Google Play does not use it in promotions, or rejects it. | `generate.py` always writes 1080 x 1920 with no alpha. |
| 25 | An E2E screenshot is missing in the run folder. | `generate.py` stops and names the file. It does not write a partial set. |
| 26 | The privacy policy or the Data safety form says "no data", but ML Kit sends diagnostic data to Google. Google Play can reject the app. | The policy names the ML Kit data. `docs/STORE.md` has the answers for the form. |
| 11 | A missing keep rule causes a crash only at launch or at scan, not at build time. | The smoke test installs the APK, launches it, opens the scan screen, and reads the logcat for `FATAL EXCEPTION`, `AndroidRuntime`, `ClassNotFoundException` and `NoSuchMethodException`. |
| 12 | The app process dies after the launch without a visible error. | The smoke test checks that the process is alive after the wait time. |
| 13 | The smoke test uses the wrong device (a physical device is also connected). | The script always passes `-s emulator-5554`. It stops when the emulator is absent. |
| 14 | The old install changes the result (old data, old permissions). | The script uninstalls the app before the install and after the check. |
| 15 | The camera permission dialog hides the scan screen. | The script grants `CAMERA` with `pm grant` before the launch. |

Verification: `scripts/release-smoke.ps1` writes `e2e-artifacts/release-<timestamp>/release-report.json` and a screenshot.
