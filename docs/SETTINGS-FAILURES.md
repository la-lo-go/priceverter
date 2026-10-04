# Settings: failure list

This list comes before the code (project rule). Each item maps to `SettingsRepository`, `AppContainer`, `ScanViewModel`, `SettingsScreen` or `LensFxTheme`.

| # | Failure or edge case | Expected behavior |
|---|---|---|
| 1 | The DataStore file is corrupted or unreadable. | A `ReplaceFileCorruptionHandler` replaces the file with empty preferences. A read error that remains is caught in the flow and the flow emits the defaults. The app does not crash. |
| 2 | First run (no stored values). | Home currency is the currency of the device locale, or EUR when the locale has no currency. Source currency is Auto. Force offline is off. Theme is System. |
| 3 | A stored currency code is not in the rates. | The setting stays as stored. Chips show the raw value and `?`. The picker list adds the stored code, so the user can see it. |
| 4 | Force offline is on and a network exists. | The fetch function throws at once. No network call is made. The repository uses the cache, then the seed. Settings shows the rate age and `offline`. |
| 5 | The user changes force offline while the app runs. | `AppContainer` reloads the rates when the flag changes. The rates state and the Settings row update. |
| 6 | Force offline is turned off and the network is down. | The reload falls back to the cache, then the seed. The Settings row keeps the cache or seed source text. |
| 7 | The user changes the theme. | The activity does not restart. Compose recomposes with the new colors. The system bar icons follow the theme. |
| 8 | The user presses back in the settings screen. | The scan screen shows again. The scan state is not lost (the `ScanViewModel` lives in the activity). |
| 9 | The user presses back on the scan screen. | The system handles back (the app closes). |
| 10 | The source currency picker. | Only the source picker has the `Auto` row. `Auto` is stored as null. The home picker never returns null. |
| 11 | Home currency equals source currency. | Allowed. The conversion returns the same amount. |
| 12 | The user changes the home currency while the screen is frozen. | The chips convert again at once. The scan state reacts to the settings flow. |
| 13 | The device rotates (settings screen or picker open). | The open screen and the picker state survive (`rememberSaveable`). |
| 14 | The settings flow has not emitted yet. | The UI uses the first-run defaults until the first value arrives. |
| 15 | A write to the DataStore fails. | The error is caught. The old value stays. The app does not crash. |
| 16 | The rates are not loaded when the settings screen opens. | The picker lists only the current value. The list fills when the rates arrive. |

E2E verification: `SettingsE2ETest` resets the app data, opens the settings, changes the home currency to USD with the picker, goes back and checks the chip description. It turns force offline on and checks the `Offline` label. It sets the theme to Dark. It writes `report-settings.json` and screenshots. A mismatch goes to the report. It does not fail the test. The test asserts only that a result was produced.

## Settings redesign

This list comes before the redesign code. Each item maps to `SettingsScreen`, `CurrencyPicker` or `LensFxTheme`.

| # | Failure or edge case | Expected behavior |
|---|---|---|
| 17 | Dynamic color is not available (Android 11 or older). | `minSdk` is 35. Dynamic color is always available. The app has no dynamic color switch and no fallback seed palette. A fallback adds code that no device can run (YAGNI). Add both if `minSdk` goes below 31. |
| 18 | The help text of a row is long and the font scale is 2.0. | Help text wraps to more lines. The row grows in height. No text is cut. The switch stays visible at the end of the row. |
| 19 | A theme label wraps at font scale 2.0. | Labels are short (`Auto`, `Light`, `Dark`) and use one line with `maxLines = 1`. The label never breaks inside a word. |
| 20 | The user opens a link row and no browser or mail app exists. | The app has no link rows. About has only the version line, the Privacy row and a library list. No intent leaves the app. |
| 21 | The privacy text file is missing or unreadable. | The read is wrapped in `runCatching`. The dialog shows a short fallback sentence. The app does not crash. |
| 22 | The version string is missing (`PackageInfo` fails). | The version line shows `?` as the version. The app does not crash. |
| 23 | The Privacy dialog is open and the device rotates. | The dialog state survives (`rememberSaveable`). Long text scrolls inside the dialog. |
| 24 | The screen is wider than 760 dp (tablet, landscape). | The content is centered and limited to 760 dp. The top bar stays full width. |
| 25 | The currency picker is open at font scale 2.0. | Rows grow in height. The selected row keeps a visible mark that does not depend on color alone (check icon and bold text). |
| 26 | A stored currency code has no `Currency` data. | The row shows the raw code. The supporting text shows the raw code. No crash. |
| 27 | The rates are not loaded when the settings screen shows the rates status. | The row shows `Rates not loaded yet`. It updates when the rates arrive. |
| 28 | The rates age is under one minute, or the clock moved back. | `ageMillis` is never negative. The row shows `just now`. |
| 29 | Force offline is on, or the rates come from the built-in seed. | The row adds `offline` or `built-in rates` after the age. Fresh network or cache rates add no source text. |

E2E verification for the redesign: `SettingsE2ETest` reads the `rates_status` row (not the scan panel) after force offline is on. It saves screenshots of settings in light, dark and font scale 2.0, and checks that the `Auto` theme segment is not taller than wide.

## Detection (field feedback 5)

This list comes before the code. Two new settings: the sensitivity (one control: Low, Medium, High) and the minimum price.

| # | Failure | Rule |
|---|---|---|
| D5-1 | Small numbers (1, 2, 5) show as prices. | The user sets a minimum price. A read with an amount under the minimum is dropped before the tracker. The amount is the amount on the tag, in the source currency. |
| D5-2 | The minimum text is empty, not a number, negative, or uses a comma. | A comma is read as a decimal point. Empty, not a number, or zero clears the minimum. A negative value is not accepted (the field is not saved). |
| D5-3 | The minimum is set and the user marks an area on the photo. | The minimum does not apply to the marked area (SCAN-FAILURES P5-16). |
| D5-4 | The user wants fewer false prices, or more prices. | One control sets two values. Low: 3 stable frames, read quality 0.45 or more. Medium (default): 2 stable frames, quality 0.2 or more. High: 1 stable frame, any quality. The read quality is the OCR confidence (0.8 when unknown) times the parser certainty. |
| D5-5 | A locked price falls under the sensitivity. | A locked price always shows. |
| D5-6 | The photo uses the same sensitivity as live and shows no price. | The photo uses the quality of the next higher sensitivity. The photo has no stable frame count. |
| D5-7 | A stored sensitivity name is not known (old or broken data). | It reads as Medium. |
| D5-8 | A stored minimum is not a number. | It reads as no minimum. |

## Rounding and photo reading (field feedback 10)

| # | Failure | Rule |
|---|---|---|
| S10-1 | A stored rounding or photo reading name is not known. | It reads as the default (From 100, Detailed). |
| S10-2 | The user changes the rounding while a photo shows. | The prices on the photo are made again with the new rounding. The photo is not read again. |
| S10-3 | The user changes the photo reading while a photo shows. | It applies to the next photo. |
