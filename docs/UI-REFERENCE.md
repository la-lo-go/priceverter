# UI Reference: PassAndroid (PassTick)

This document records what LensFX can borrow from the sibling app PassAndroid (module `android`, brand PassTick).
Source path: `C:\dev\PassAndroid`. All file names below are under `android/src/main/java/org/ligi/passandroid/`.
No code is copied. This is a read-only study.

## 1. Inventory

### Screens

- Home list (`ui/compose/PassHomeScreen.kt`): top bar with menu and search, three sort chips (Newest, Nearest, Type), sections (Today, Other passes), cards, one floating action button.
- Pass detail (`PassDetailScreen.kt`): artwork, code, field list, grouped action buttons.
- Edit pass, create pass, export image, import review, timeline, customization, licenses (`ui/compose/`).
- Settings and sub-settings: code, categories, home cards, pass view (`SettingsScreen.kt`, `CodeSettingsScreen.kt`, `LayoutSettingsScreens.kt`, `CategorySettingsScreen.kt`).
- Dialogs and sheets: import source sheet, bug report dialog, color picker, empty-trash confirmation.

### Settings (one scrolling list, eight groups)

| Group | Controls |
|---|---|
| Theme | Three radio rows (System, Light, Dark); switch for dynamic colors (shown on Android 12 and later); accent swatch row; color style swatch row; AMOLED switch (shown only in dark mode) |
| Home | Three switches with one-line help text |
| Customize pass list | Four navigation rows with icons |
| Privacy | Five switches; some have help text |
| Calendar | One switch |
| Reminders | Switch, check boxes, radio rows; rows go gray when the master switch is off |
| Data | Export all, restore from backup |
| About | Privacy policy, source code and license, third-party licenses, report a bug (dialog), version line |

### Navigation

- Navigation 3 with typed keys: `navigation/AppDestination.kt` (one sealed interface, one `@Serializable` object or class per screen).
- One Activity (`MainActivity.kt`).
- Each screen takes an immutable state and one `onAction` callback.

### Look and feel

- Theme: `MaterialExpressiveTheme` with expressive motion (`ui/theme/PassTheme.kt`).
- Shapes: 12, 20, 28, 36 dp (small to largeIncreased).
- Colors: wallpaper colors when dynamic colors are on; if not, a scheme made from one seed color (`ui/theme/ColorSchemes.kt`).
- Settings lists are padded 16 dp on the sides and 20 dp between groups. The list is limited to 760 dp wide.
- Group title: headlineSmall, semibold. Sub-header: labelLarge. Row: Material list item on a surfaceContainer card.
- Wording: short, literal English. Verb or noun phrase. Help text is one sentence, no final period.
- Accessibility: swatches have content descriptions and a radio role; loading and action buttons have content descriptions; disabled rows use 38 percent alpha; test tags on lists.
- Privacy: the app has no INTERNET permission. A plain-text privacy policy lists each permission and why the app needs it.
- Store assets: `fastlane/metadata/android/en-US/images/phoneScreenshots/` (captioned, rotated device frames) and raw screenshots in `build/screenshots-raw/` (day, night, theme variants, settings).

## 2. Pattern table

| Pattern | Where in PassAndroid (file) | Fit for LensFX (yes/no/why) |
|---|---|---|
| Grouped settings: title above, rounded cards below, first and last row rounded | `ui/compose/SettingsScreen.kt` (`SettingsGroup`) | Yes. Gives clear groups with little code. |
| Switch row with help text under the label | `SettingsScreen.kt` (`SettingSwitch`) | Yes. Use for "Force offline". |
| Row opens a sub-screen or sheet, with leading icon | `SettingsScreen.kt` (`PassListSetting`) | Yes. Use for home currency and source currency; show current value as help text. |
| Theme as three radio rows (System, Light, Dark) | `SettingsScreen.kt` (`ThemeSetting`) | Yes, but use a segmented button row. It is shorter than three rows. |
| Dynamic color switch, only on Android 12 and later | `SettingsScreen.kt`, `ui/theme/PassTheme.kt` | Yes. Small. Default on. |
| Seed accent swatches, color style row, custom color picker | `SettingsScreen.kt`, `ui/theme/ColorSchemes.kt` | No. Too many controls and an extra library. YAGNI. |
| AMOLED black switch (dark only) | `SettingsScreen.kt`, `ColorSchemes.kt` | No for now. Camera screen is already dark. |
| Sort chips at top of home list | `PassHomeScreen.kt` | No. LensFX has no list. Its chip pattern is already in the scan screen. |
| Expressive shapes and motion scheme | `ui/theme/PassTheme.kt` | Maybe later. Preview API; pin the version first. Not needed now. |
| Central shape set (12, 20, 28, 36 dp) | `ui/theme/PassTheme.kt` | Yes. One shape set gives the bottom panel and sheet the same look. |
| Max content width 760 dp on settings | `SettingsScreen.kt` | Yes. One modifier; helps tablets and foldables. |
| Master switch disables child rows (38 percent alpha) | `SettingsScreen.kt` (reminders) | Yes. Use if "Force offline" gets child options. Not now. |
| Navigation 3 typed keys | `navigation/AppDestination.kt` | Yes if LensFX has more than two screens. Scan and Settings only: a simple state flag is enough. |
| About group: privacy policy, source, licenses, version | `SettingsScreen.kt`, `LicensesScreen.kt` | Yes. Add privacy and version; licenses as a simple list. |
| Third-party licenses screen with expandable text | `ui/compose/LicensesScreen.kt` | Yes, in small form: name and license ID only. |
| Bug report dialog (GitHub or email) | `SettingsScreen.kt` (`BugReportDialog`) | No. One link row is enough. |
| Plain-text privacy policy listing each permission | `privacy_policy.txt` | Yes. LensFX has one permission (camera). Write one short file. |
| Content descriptions and radio role on custom controls | `SettingsScreen.kt` (`SelectionSwatch`) | Yes. Use the same for chips and the currency list. |
| Test tags on lists | `SettingsScreen.kt` | Yes. Helps E2E tests. |
| Biometric lock, blur, screenshot block | `SettingsScreen.kt` (Privacy) | No. LensFX holds no private data. |
| Reminders, calendar, backup | `SettingsScreen.kt` | No. Out of scope. |
| Captioned store screenshots, day and night | `fastlane/.../phoneScreenshots/` | Yes. Use for the E2E artifact and the store page. |
| Empty-trash confirmation dialog | `PassHomeScreen.kt` | No. LensFX has no destructive action. |
| Loading indicator with content description | `PassHomeScreen.kt` | Yes. Use while the OCR model loads. |

## 3. Prioritized changes for LensFX (at most 8)

1. Group the settings in titled cards: Currency (home, source), Scanning (force offline), Appearance (theme), About. One small group composable.
2. Show the current value as help text on the currency rows (for example "Home currency: EUR"). Row opens the existing currency picker sheet.
3. Put "Force offline" in a switch row with one help sentence, for example "Do not use the network for rates".
4. Replace the theme control with one segmented row (System, Light, Dark). Add a "Dynamic colors" switch only on Android 12 and later.
5. Add an About group: privacy policy row, third-party licenses row, version line (small gray text, centered).
6. Add content descriptions and Role.RadioButton to chips and currency rows. Add test tags to the settings list and the picker. Use them in E2E tests.
7. Define one shape set (12, 20, 28 dp) in the theme. Use it for the bottom panel, chips and picker sheet. Limit settings width to 760 dp.
8. Write a short `privacy_policy.txt`: no accounts, no analytics, one permission (camera), works offline. Save day and night E2E screenshots of scan and settings as the store and test artifact.

Each item needs a failure list first (see CLAUDE.md rule on isolated systems). Add new failure cases to `docs/SETTINGS-FAILURES.md`.

## App icon (field feedback 9)

This list comes before the drawing. The icon is flat, in two colors, like the work of José María Cruz Novillo: the `≈` sign that the app writes before a converted price, in gold on black. There is no circle.

| # | Failure | Rule |
|---|---|---|
| I9-1 | Gradients, a shadow, a rim and corner marks make the icon busy and dated. | Two colors only: gold #FFC20E on black #121212. No gradient, no shadow, no outline. Two shapes: the field and the two waves. |
| I9-2 | The launcher mask cuts the symbol (circle, squircle, teardrop). The symbol looks small next to other apps. | The waves are 36 dp wide, well inside the 66 dp safe zone. A larger sign looks too big on the phone. |
| I9-3 | At 48 dp the waves blur into one line. | Each wave is 7 dp thick, and the gap between the two waves is 6 dp. |
| I9-4 | The themed icon (Android 13+) has one ink. | The monochrome layer is the two waves only, the same as the foreground. |

Preview: `docs/app-icon-preview.png` (circle and squircle masks, themed icon, 48 dp).
