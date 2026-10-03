# Settings: failure list

This list comes before the code (project rule). Each item maps to `SettingsRepository`, `AppContainer`, `ScanViewModel`, `SettingsScreen` or `LensFxTheme`.

| # | Failure or edge case | Expected behavior |
|---|---|---|
| 1 | The DataStore file is corrupted or unreadable. | A `ReplaceFileCorruptionHandler` replaces the file with empty preferences. A read error that remains is caught in the flow and the flow emits the defaults. The app does not crash. |
| 2 | First run (no stored values). | Home currency is the currency of the device locale, or EUR when the locale has no currency. Source currency is Auto. Force offline is off. Theme is System. |
| 3 | A stored currency code is not in the rates. | The setting stays as stored. Chips show the raw value and `?`. The picker list adds the stored code, so the user can see it. |
| 4 | Force offline is on and a network exists. | The fetch function throws at once. No network call is made. The repository uses the cache, then the seed. The panel shows `Offline` and the rate age. |
| 5 | The user changes force offline while the app runs. | `AppContainer` reloads the rates when the flag changes. The rates state and the panel update. |
| 6 | Force offline is turned off and the network is down. | The reload falls back to the cache, then the seed. The panel stays `Offline`. |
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
