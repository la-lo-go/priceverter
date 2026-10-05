# Expressive UI: failure list

This list comes BEFORE the code. Each item has a defined result. The E2E tests use this list.

Scope: favorite currencies in the picker, the start hint with an arrow (it replaces the start dialog), the shutter button that changes shape, the loading indicator, and the empty state of the photo.

## Favorite currencies (F)

| # | Failure | Result |
|---|---|---|
| F1 | A favorite code is not in the list of rates. | The picker does not show it. The code stays in the storage. No crash. |
| F2 | The storage write fails. | The star does not change. No crash. |
| F3 | The user taps the star many times fast. | Each tap changes the state one time. The list has no duplicate. |
| F4 | A favorite is the code of the other side. | The row shows in Favorites and is disabled. The star still works. |
| F5 | The search text is not empty. | The Favorites section is hidden. Each row still shows the star state. |
| F6 | There is no favorite. | The Favorites header is not shown. |
| F7 | A favorite is also recent or suggested. | The code shows one time, in Favorites. |
| F8 | The stored text has blank items, spaces or duplicates. | The reader ignores them. |
| F9 | TalkBack reads the star. | The star has a name: "Add to favorites" or "Remove from favorites". The target is 48 dp. |
| F10 | The user has more than 20 favorites. | The list scrolls. There is no limit. |
| F11 | Favorites are at the top of the picker, above "Detect automatically". | The Favorites section is the first item of the list, in the picker of the top bar and in the settings. |

## Start hint (I)

| # | Failure | Result |
|---|---|---|
| I1 | First start. | A small hint with an arrow shows under the top bar. No dialog opens. The camera and the shutter stay usable. |
| I2 | The user taps the hint. | The hint hides. The "seen" flag is saved. |
| I3 | The user opens a currency picker. | The hint hides. The "seen" flag is saved. |
| I4 | The user does nothing for 6 seconds. | The hint hides. The "seen" flag is saved. |
| I5 | The screen rotates or the process dies. | The hint state is saved. A saved "seen" flag stops the hint. |
| I6 | The font scale is large. | The text wraps. Nothing is clipped. |
| I7 | The test image extra `show_intro` is false. | The hint does not show. |
| I8 | TalkBack is on. | The hint is a polite live region. It reads the text, not the arrow. |
| I9 | The settings write fails. | The hint hides for this session. It can show again at the next start. |

## Shutter (S)

| # | Failure | Result |
|---|---|---|
| S1 | The user taps the shutter while it captures. | The tap does nothing. |
| S2 | The capture fails. | The shutter returns to its round shape. The error text shows. |
| S3 | The animation scale is 0. | The shape changes with no animation. The final shape is right. |
| S4 | There is no camera session. | Same result as before: no crash. |
| S5 | TalkBack reads the shutter. | The name "Take photo" and the test tag `shutter` stay. |

## Loading indicator (L)

| # | Failure | Result |
|---|---|---|
| L1 | The read ends. | The indicator disappears at the same frame as the result text. |
| L2 | TalkBack is on. | The indicator has no description. The text is the live region. |
| L3 | The animation scale is 0. | The indicator shows a still shape. |

## Empty state of the photo (E)

| # | Failure | Result |
|---|---|---|
| E1 | The photo has no price and there is no error. | The panel shows the picture and the text "No price found" (tag `panel_raw`), and a hint to draw around the price (tag `panel_suggest`). |
| E2 | The area read has no price (`focusMiss`). | The panel shows the hint to draw too. |
| E3 | There is an error. | The panel shows the error text in the same row (see P4). |
| E4 | The app reads or captures. | No empty state. The loading indicator shows. |
| E5 | The font scale is 1.5 or more. | The picture is hidden. The texts stay. |

## Auto icon (A)

| # | Failure | Result |
|---|---|---|
| A1 | The picker shows the "Auto" row. | The row has a sparkle icon at its start. The icon has no description: the row text is the name. |
| A2 | The currency of the prices comes from the detection. | The top bar shows the sparkle icon before the word "Detected". |
| A3 | The user chose the currency. | No icon in the top bar. |
| A4 | The font scale is 1.5 or more. | The top bar shows no caption and no icon. The code stays. |

## Stable panel (P)

| # | Failure | Result |
|---|---|---|
| P1 | The photo is read: "Reading price…", then the read of more tiles, then "No price found". | The text stays "Reading price…" with the loading indicator until the last read ends. There is no blank step and no "Looking for more prices…" line when there is no price. |
| P2 | The panel changes from reading to the result or to the empty state. | The panel row has a fixed minimum height and a fixed 56 dp picture slot. The panel does not change its height. |
| P3 | A price is shown and the app still reads more tiles. | The result stays. The small line "Looking for more prices…" shows under it. The slot shows the loading indicator. |
| P4 | There is an error. | The error text shows in the same row. The slot and the height stay. |

## Flash removed and screen margins (T)

| # | Failure | Result |
|---|---|---|
| T1 | The app has no flash button. | The bottom controls are the gallery, the shutter and the settings. The camera light is never on. The code for the light is removed. |
| T5 | The edge margin. | The top bar (top, left, right) and the photo tools use the same 16 dp margin. |

## Currency list (C)

| # | Failure | Result |
|---|---|---|
| C1 | Rows show different information (symbol, country, notes, check mark). | Every row has the same parts: flag, code, currency name on one line, star. No symbol, no country, no note text. |
| C2 | A row has a long currency name. | The name has one line and ends with an ellipsis. All rows have the same height. |
| C3 | The row is the code of the other side. | The row is dimmed and cannot be picked. TalkBack reads its role ("Home", "Prices") as the state. |
| C4 | The row is selected. | The row has the selected background. TalkBack reads "selected". |
| C5 | The list scrolls slowly. | The flag, the name and the search text of each code are built one time and kept. A row does not call `Currency` or `Locale` again. |
| C6 | The camera sends frames while the sheet is open. | The picker gets the same lists (same instances) at each frame, so it does not compose again. |
| C7 | The user types in the search field. | The result is computed one time for each text, not at each frame. Search by code, name, symbol and country still works. |

## Auto row and detected currency (D)

| # | Failure | Result |
|---|---|---|
| D1 | The source list opens. | The "Auto" row is the first row under the "All currencies" header. It is not above the favorites. |
| D2 | The user scrolls the list. | The "All currencies" header and the "Auto" row stay at the top of the list while the currencies move under them. |
| D3 | The search text is not empty. | The header and the "Auto" row are hidden. The result list is plain. |
| D4 | The source is on Auto and a currency is detected. | Only the "Auto" row is selected. The detected currency shows in "Suggested" and in the list with no selected mark. |
| D5 | The user chose the source. | That currency is selected. The "Auto" row is not. |
| D6 | The home list opens. | There is no "Auto" row. The home currency is selected. |
| D7 | There is no suggestion and no "Auto" row (home list, empty favorites). | The list shows the currencies with no header, as before. |
