# UI QA and simplicity review

## Scope
This document gives the result of a UI check of the current debug build. The check used the emulator `emulator-5554` (1080x2220, 440 dpi). Test images came from the debug extra `test_image`. The camera was not used.

Screenshots are in `e2e-artifacts/ui-qa-20261003-210350/`.

| File | State |
|---|---|
| `01_permission.png` | Permission screen, before grant |
| `02_scan_cn_word.png` | Scan, `128元` |
| `03_scan_eur.png` | Scan, `€4,99` |
| `04_scan_amb_yen.png` | Scan, ambiguous `¥500` |
| `05_scan_negative.png` | Scan, phone number (no price) |
| `06_frozen_locked.png` | Chip locked and frozen |
| `07_settings.png` | Settings |
| `08_picker.png` | Home currency picker |
| `09_offline_on.png` | Force offline on |
| `10_dark.png`, `13_dark_scan_offline.png` | Dark theme |
| `11_font2_settings.png`, `12_font2_scan.png` | Font scale 2.0 |
| `14_landscape_scan.png`, `15_landscape_settings.png` | Landscape |
| `16_offline_restored_off.png` | Setting restored |

The device is restored: font scale 1.0, night mode off, auto-rotate on, Force offline off. The app code is not changed.

Limit: the test mode shows a fixed portrait image. The real camera preview can differ (for example, the black bar at the top and the side bars in landscape).

## Screen verdicts

### Permission screen
- Clear: one title, two sentences, one button. The privacy sentence is good.
- Confusing: nothing.
- Noisy: nothing. The text block sits low on the screen, but this is acceptable.

### Scan screen
- Clear: the chip shows the converted price near the tag. The Freeze button is easy to find.
- Confusing:
  - The chip sits on the tag text and hides words (`pro Stück`, `每件`).
  - The chip shows `?` and the panel shows "low" confidence (15%, 17%) for a clean, clear tag. After lock the same tag shows 77% (high). The user cannot tell what the `?` means.
  - A tap on the chip locks it. The only sign is a color change. No text explains this.
  - The settings icon looks like a target, not a gear. It is dark blue on black or on the photo. It is hard to see.
- Noisy: the bottom panel shows six lines (Read, Currency, Confidence, Rate, Rate age, source) plus one note. The panel covers about 35% of the screen. The raw text under "Read:" repeats the tag text. In the negative image, "Camera ready" plus the source line and the note are shown with no price.

### Ambiguous yen
- The chip shows `¥500 ?`. The panel shows "Currency: unclear" and "Rate: none". No action is offered. The user must go to Settings, then Source currency. This takes four taps and the scan screen does not say so.

### Negative image (no price)
- Correct: no chip, no false price, no error. The text "Camera ready" is a good idle state.

### Frozen and locked
- Clear: the locked chip changes color, the `?` goes away and Resume replaces Freeze.
- Confusing: lock and freeze are two separate ideas. The user must tap two things to keep a price on screen.

### Settings screen
- Clear: four items, large touch targets, good labels. The switch state is easy to read.
- Confusing: "Source currency: Auto" gives no hint when to change it.
- Noisy: the Theme selector (System, Light, Dark) is not a core task. The rates note repeats the scan panel note. The large empty area below is not a fault.

### Currency picker
- Clear: search field, check mark on the current item, code and name together.
- Confusing: the list opens scrolled to the selected item (USD near the bottom). The list start is not visible. This is acceptable, but the user can think the list is cut.
- Noisy: nothing.

### Force offline on
- Clear: the switch and hint text are clear. The scan panel shows "Saved rates ... (offline)" and "Offline, rates 0 min old".
- Noisy: the offline state shows in three places in the panel (source line, offline line, rate age).

### Dark theme
- Settings: good contrast. Scan screen: panel is dark, chip is dark-tinted and readable. The gear icon stays low contrast on a bright photo.

### Font scale 2.0
- Settings: the "System" segment breaks inside the word ("Syste / m") and its height differs from the other segments.
- Scan: the panel grows, hides the chip and the tag, and the user must scroll the panel. The Freeze button stays visible.

### Landscape
- Scan: the panel covers the lower half. The chip is behind the panel. Only two panel lines are visible without scroll.
- Settings: works, with scroll. Theme is below the fold.

## Findings and severity

### Blocker
None. All three main tasks can be done.

### Major
| Id | Finding | Suggested fix |
|---|---|---|
| QA-01 | The chip covers tag text. | Put the chip above the price box, not below it. |
| QA-02 | The panel hides the chip and the tag in landscape and at font 2.0. | Cut the panel to two lines so it fits in 20% height. |
| QA-03 | Clear tags show "low" confidence and `?`. The meaning is not clear. | Remove the percent. Show `?` only when the currency is unclear. |
| QA-04 | Ambiguous yen has no action on the scan screen. | Tap on an unclear chip opens a CNY or JPY choice. |
| QA-05 | The settings icon is low contrast and looks like a target. | Use a white gear icon on a dark round background. |

### Minor
| Id | Finding | Suggested fix |
|---|---|---|
| QA-06 | The panel shows six data lines. | Merge into one line: `1 CNY = 0.1492 USD · live 2026-10-02`. |
| QA-07 | Offline state shows three times. | Show one line: `Offline · rates 2026-10-02`. |
| QA-08 | Lock and freeze are two controls for one goal. | Make a tap on a chip lock and freeze together. Remove the Freeze button or keep it as Resume only. |
| QA-09 | At font 2.0 the "System" theme label wraps in the word. | Remove the Theme selector and follow the system theme. |
| QA-10 | The "reference rates" note shows on two screens. | Show it on Settings only. |
| QA-11 | The "Camera ready" text and the "Read:" prefix add no value. | Show the price only. Show nothing when no price exists. |
| QA-12 | Picker opens at the selected item, near the list end. | Pin the current currency at the top of the list. |
| QA-13 | The Settings screen has no hint for Source currency. | Change the hint to "Auto reads the sign. Choose a currency if the sign is `¥`." |

## Simplicity

### Tap count (current build, camera ready)
| Task | Taps | Steps |
|---|---|---|
| Read a price | 0 | Point the camera. The chip shows the result. |
| Keep the price on screen | 2 | Tap chip, tap Freeze. |
| Change the home currency | 3 to 4 | Gear, Home currency, a currency (search optional), Back. The selection closes the picker, so Back is needed only to return. |
| Go offline | 3 | Gear, Force offline, Back. |
| Fix an ambiguous yen | 4 | Gear, Source currency, a currency, Back. |

### Target tap count after the fixes
| Task | Taps | Change |
|---|---|---|
| Read a price | 0 | No change. |
| Keep the price | 1 | QA-08. |
| Change the home currency | 2 | Tap the chip's currency text, choose. Or keep Settings and remove the Back tap by a system back gesture. |
| Go offline | 1 to 2 | Tap the source line in the panel to toggle, or keep Settings. |
| Fix an ambiguous yen | 2 | QA-04. |

### Elements to remove or merge
1. Remove the Confidence line and the percent (QA-03).
2. Merge Rate, Rate age and the source line into one line (QA-06, QA-07).
3. Remove "Read: " and the raw-text echo, or show the raw text as small chip text only (QA-11).
4. Remove the second copy of the reference-rates note (QA-10).
5. Merge Lock and Freeze (QA-08).
6. Remove the Theme selector (QA-09). The app follows the system theme.
7. Merge Source currency into the unclear-chip action (QA-04). Keep it in Settings as an advanced item only if needed.

### Result
The scan panel goes from seven text items to two (price line and one status line). The Settings screen goes from four controls to two or three (Home currency, Force offline, optional Source currency).

## Cycle 2

### Scope
This check ran on the build after the simplification, the icon change and the 12-hour rates rule. The device is `emulator-5554`. The screenshots are in `e2e-artifacts/ui-qa-20261003-222500/`. The set follows the list of cycle 1. The full E2E run before it passed (10 of 10 tests) and the release smoke test passed.

| File | State |
|---|---|
| `01_permission.png` | Permission screen |
| `02_scan_cn_word.png`, `03_scan_eur.png`, `04_scan_amb_yen.png` | Scan: `128元`, `€4,99`, ambiguous `¥500` |
| `05_scan_negative.png` | Scan: phone number (no price) |
| `06_frozen_locked.png` | One tap on the chip: locked and frozen, Resume shows |
| `07_settings.png`, `08_picker.png` | Settings, home currency picker |
| `09_offline_on.png`, `09b_scan_offline.png`, `16_offline_restored_off.png` | Force offline on, scan with offline on, restored |
| `10_dark_settings.png`, `13_dark_scan.png` | Dark theme |
| `11_font2_settings.png`, `12_font2_scan.png` | Font scale 2.0 |
| `14_landscape_scan.png`, `15_landscape_settings.png` | Landscape |
| `17_amb_yen_dialog.png`, `18_amb_yen_after_choice.png` | Choice dialog for `¥500`, result after CNY |

### Status of QA-01 to QA-09
| Id | Status | Evidence |
|---|---|---|
| QA-01 | Partly | The chip sits above the price box. It does not cover the price or the small text (`pro Stück`, `每件`) any more (`02`, `03`). It can still cover the first letters of the header word (`Angebot` in `03`). |
| QA-02 | Fixed | The panel is one line. At font 2.0 the chip stays visible and the panel does not cover it (`12`). In landscape the chip stays above the panel (`14`). |
| QA-03 | Fixed | No percent and no confidence word on screen. The `?` shows only for the unclear yen (`04`). The clear tags show no `?` (`02`, `03`). |
| QA-04 | Fixed | A tap on the `¥500 ?` chip opens "Which currency is this?" with CNY and JPY (`17`). The chip then shows `≈ $74.58` (`18`). |
| QA-05 | Fixed | A white vector gear on a dark round scrim. It is clear on a dark photo (`02`) and on a light photo (`03`). |
| QA-06 | Fixed | The panel has one line: `128元 · CNY` (`02`). |
| QA-07 | Fixed | The scan panel does not show the offline state. Settings shows `Rates updated just now · offline` (`09_offline_on`). |
| QA-08 | Fixed | One tap on the chip locks and freezes. Only a Resume button shows, and only while frozen (`06`). There is no Freeze button. |
| QA-09 | Fixed | The theme label is now `Auto`. It does not wrap at font 2.0 (`11`). The Theme selector is still there. |

Other items from cycle 1: QA-10 is Fixed (the reference note shows only in Settings, `07`). QA-11 is Partly fixed (the "Read:" prefix is gone, but "Camera ready" still shows when no price exists, `05`). QA-12 is Open (the picker still opens at the selected item, `08`). QA-13 is Open (Source currency still shows only `Auto`, `07`).

### New findings
No Blocker. No Major.
| Id | Severity | Finding |
|---|---|---|
| QA-14 | Minor | The check `resolvedAfterChoice` in `ScanE2ETest` reports `false` for the ambiguous yen, but the screen shows the converted price (`18`). The test check is wrong, not the app. |
| QA-15 | Minor | The scan icon scrim touches the black bar of the image area. This is cosmetic. |
| QA-16 | Minor | In test mode the first frame can take up to 8 seconds in landscape. The camera path was not checked. |
| QA-17 | Minor | The locked chip differs from the unlocked chip by a small color change only. The Resume button shows the state in text. |

### Tap counts
| Task | Before | Now | Steps |
|---|---|---|---|
| Read a price | 0 | 0 | Point the camera. |
| Change the home currency | 3 to 4 | 3 to 4 | Gear, Home currency, a currency. Back (or the system back gesture) returns to the camera. |
| Go offline | 3 | 3 | Gear, Force offline, Back. |
| Fix a yen | 4 | 2 | Tap the chip, choose CNY or JPY. |
| Keep a price on screen | 2 | 1 | Tap the chip. |

### Device state
The device is restored: font scale 1.0, night mode off, auto-rotate on, Force offline off. The app data is cleared.

### Remaining open items
QA-01 (partly), QA-11 (partly), QA-12, QA-13, QA-14. All are Minor.

## Update: top bar, verified lock, gallery
This part replaces the old Freeze and lock-and-freeze remarks above. The scan screen has a top bar (`source ▾ ⇄ home ▾` and the gear), a gallery button next to the shutter, and a verified lock on live chips (progress ring, then check mark, or warning mark and the hint `Not sure: take a photo`). A tap on a live chip no longer freezes the frame. Screenshots are in the E2E artifacts of `ScanE2ETest`: `topbar_before.png`, `topbar_after.png`, `lock_verifying.png`, `lock_locked.png`, `lock_unsure.png`, `lock_photo_agrees.png`, `gallery_picker_*.png`, `gallery_still_*.png`.
