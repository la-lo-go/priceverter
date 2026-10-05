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
| D2 | The user scrolls the list. | The "All currencies" header and the "Auto" row scroll with the list. They do not stay at the top. |
| D3 | The search text is not empty. | The header and the "Auto" row are hidden. The result list is plain. |
| D4 | The source is on Auto and a currency is detected. | Only the "Auto" row is selected. The detected currency shows in "Suggested" and in the list with no selected mark. |
| D5 | The user chose the source. | That currency is selected. The "Auto" row is not. |
| D6 | The home list opens. | There is no "Auto" row. The home currency is selected. |
| D7 | There is no suggestion and no "Auto" row (home list, empty favorites). | The list shows the currencies with no header, as before. |

## Detection pauses while the picker is open (G)

| # | Failure | Result |
|---|---|---|
| G1 | The source is on Auto and a currency picker opens. | The app stops the detection: it takes no new camera frame. The detected currency and the chips do not change while the picker is open. |
| G2 | The picker closes (pick, Back, tap outside, swipe down). | The detection starts again with the next camera frame. |
| G3 | The user chose the source. | The detection does not pause. There is nothing to guess. |
| G4 | The screen rotates or the process restarts with the picker open. | The pause starts again when the screen composes, because the open picker is saved. |
| G5 | The picker opens on a photo. | There is no live detection to pause. Retake after the picker closed shows the live camera. |
| G6 | A frame is in OCR when the picker opens. | The frame ends and its result is dropped. The top bar does not change. |

## One pill and one picker (S)

| # | Failure | Result |
|---|---|---|
| S1 | The scan screen opens. | The top bar has one pill with the price code, an arrow and the home code ("CNY → EUR"), and the mode group. No swap button, no home button. |
| S2 | The user taps the pill. | One picker opens on the "Prices" side. |
| S3 | The user switches the side to "Home" in the picker. | The sheet stays open. The title, the selected row and the disabled row change. There is no "Auto" row on the home side. The detection stays paused. |
| S4 | The user switches back to "Prices". | The list shows the "Auto" row again. The text in the search field is kept. |
| S5 | The picker would make both sides the same code. | The row of the other side is disabled, as before. |
| S6 | The currency is detected. | The pill shows the sparkle icon. TalkBack says "detected on the tags". |
| S7 | The font scale is large or the codes are long. | The pill keeps one line and shrinks to its content. It does not cover the mode group. |
| S8 | The list has "Recent" and "Favorites". | They stay. The "Suggested" section is removed. "Auto" is the first row of "All currencies". The "All currencies" header shows when any other section or the "Auto" row shows. |
| S9 | The start hint shows. | Its arrow points to the pill. |
| S10 | The swap code. | It is removed (no `swap`, no `setPair`). A saved pair of currencies is not changed. |

## Side toggle shows the codes (U)

| # | Failure | Result |
|---|---|---|
| U1 | The picker opens. | Each side of the toggle shows its caption and its current code: "Prices CNY" and "Home EUR". |
| U2 | The currency of the prices is detected. | The "Prices" side shows the sparkle icon before its caption. |
| U3 | The user picks a code on one side. | The picker closes. The next time it opens, the side shows the new code. |
| U4 | TalkBack reads a side. | It reads the caption and the code ("Prices: CNY"). It does not read the icon. |
| U5 | The font scale is large. | The two sides keep the same height and the same width. The text does not clip. |

## Disabled row says why (V)

| # | Failure | Result |
|---|---|---|
| V1 | A code is already the currency of the other side. | The row is dimmed, and a small label next to the code says where it is used: "Used in Home" or "Used in Prices". The label is not dimmed. |
| V2 | The code is the selected one of this side (for example the home code on the Home side). | It has no label. It is the selected row. |
| V3 | The user taps the disabled row. | Nothing happens. The star still works. |
| V4 | TalkBack reads the disabled row. | It reads the code, the name and the state "Used in Home" or "Used in Prices". |
| V5 | The font scale is large. | The code and the label keep one line each. The name line ends with an ellipsis. Nothing overlaps. |

## Swap button in the side toggle (W)

| # | Failure | Result |
|---|---|---|
| W1 | The picker opens. | The side toggle has three connected buttons: Prices, a swap button and Home. The swap button has the swap icon and no text. |
| W2 | The user taps the swap button. | The code of the prices side becomes home, and the old home becomes the chosen currency of the prices (one saved edit, so no screen sees half a pair). The picker stays open and the codes in the toggle change. |
| W3 | The prices currency is detected (Auto). | The detected code becomes home. The old home becomes the chosen currency of the prices. Auto is off. |
| W4 | The user taps the swap button two times. | The two currencies come back to their first values (the prices currency is now a chosen one, not Auto). |
| W5 | The saved write fails. | Nothing changes. No crash. |
| W6 | TalkBack reads the button. | "Swap prices and home currency". The button is not a side: it is never selected. |
| W7 | The font scale is large. | The two sides keep the same width. The swap button keeps 56 dp. |

## Swap animation (X)

| # | Failure | Result |
|---|---|---|
| X1 | The user taps the swap button. | The swap icon turns 180 degrees. The two codes slide to each other's place and fade (about 300 ms). |
| X2 | The user taps two times fast. | Each tap turns the icon again. The codes end on the right values. No crash, no stuck frame. |
| X3 | The animation scale is 0. | There is no motion. The final codes show. |
| X4 | A code slides out of its button. | The code is cut at the edge of its button. It does not draw over the other buttons. |
| X5 | The user picks a side (no swap). | The codes do not move. Only the swap changes them with the slide. |

## Camera in standby while the picker is open (H)

Measured on the phone before the change: with the picker open, the app used about 225 % CPU and the camera provider about 100 %. CameraX still converted each 1920 x 1440 frame to RGBA, even when the app dropped it. A full unbind saved the CPU but the picture came back late.

| # | Failure | Result |
|---|---|---|
| H1 | A currency picker opens on the live camera. | The camera goes to standby: the preview keeps running, the frame analysis stops (no analyzer, no RGBA work). The CPU of the app drops. |
| H2 | The picker closes (pick, Back, tap outside, swipe down). | The analysis starts again with the next frame. The preview was never off, so there is no black frame and no flash. |
| H3 | The user taps the shutter just after the picker closes. | No crash. The capture works, because the camera is still bound. |
| H4 | The screen rotates or the process restarts with the picker open. | The analysis stays off until the picker closes. It starts one time. |
| H5 | The picker opens on a photo (still). | There is no live camera to put in standby. Nothing changes. |
| H6 | The user opens and closes the picker fast many times. | Each close sets the analyzer, each open clears it. No leak, no crash, no lost preview. |
| H7 | The detection pause (G). | It stays. With no analyzer there is no frame, so the pause is a second guard. |
| H8 | The standby saves too little CPU. | The measure after the change is written in the answer. If the saving is small, the next step is a lower preview frame rate in standby. |
