# Scan pipeline: failure list

This list comes before the code (project rule). Each item maps to a part of `ScanViewModel`, `CameraFrames` or `ScanScreen`.

| # | Failure | Expected behavior |
|---|---|---|
| 1 | The camera does not bind (camera in use, driver error). | Catch the error. Show the error text in the panel. The app does not crash. |
| 2 | The device has no camera. | Same as item 1. The panel shows the error text. |
| 3 | Frames arrive faster than OCR. | `ImageAnalysis` keeps only the latest frame. The analyzer drops a frame when the last accepted frame is less than 140 ms old. Target is 6 to 8 fps. |
| 4 | OCR throws on one frame. | Catch the error. Keep the last result. Process the next frame. |
| 5 | The rates are not loaded yet. | Chips show the raw value (no conversion). The panel shows no rate text. Conversion starts when the rates arrive. |
| 6 | The rates have no entry for the detected currency. | The chip shows the raw value and `?`. The panel shows no rate text. |
| 7 | The currency is unknown (ambiguous symbol, no hint). | The chip shows the raw value and `?`. The panel shows the word "unclear". |
| 8 | The frame is rotated (phone in portrait or landscape). | The analyzer converts the frame to a bitmap and applies `rotationDegrees` before OCR. Boxes are in the rotated frame. |
| 9 | The app goes to the background, then returns. | CameraX is bound to the lifecycle. It unbinds on stop and binds on start. The tracker keeps its state. |
| 10 | The analyzer or the recognizer is not closed. | The analysis executor shuts down when the screen leaves. `AppContainer` owns the recognizer. The recognizer closes when the process ends. |
| 11 | The user freezes while OCR runs. | Freeze sets a flag. The result of the frame in flight is dropped. The last frame and the last chips stay on the screen. |
| 12 | The user locks a price that is gone from the frame. | The tracker keeps a locked track. The chip stays. Unlock is by a second tap on the chip. |
| 13 | The home currency has a different number of decimals or symbol. | The formatter uses `java.util.Currency` and `NumberFormat` for the home currency. It shows the symbol and the locale decimals. |
| 14 | The rate is old or from the seed. | The scan panel shows nothing about the rate. Settings shows the age and the source (`offline`, `built-in rates`). |
| 15 | The test image fails to load (debug only). | The panel shows the error text. |
| 16 | The test image extra is set, but the camera permission is missing. | The permission gate shows first. The pipeline starts after the grant. |

E2E verification: `ScanE2ETest` runs the same pipeline on three test images (CN `元` tag, EUR tag, ambiguous `¥` tag). It checks that the chip and the panel texts exist, and it writes `report-scan.json` and screenshots. A mismatch of the expected text goes to the report. It does not fail the test.

## Scan simplification

This section lists the new failure cases of the scan screen changes. It comes before the code. The panel shows one line only: the raw read and the detected currency. The panel does not show rate, rate age or offline state. Settings shows the rates status.

| # | Failure | Expected behavior |
|---|---|---|
| S1 | The price box is near the top edge, and the chip does not fit above it. | The chip goes below the box. |
| S2 | The price box is near a side edge or the bottom edge. | The code clamps the chip inside the screen. No part of the chip is off-screen. |
| S3 | A chip overlaps another chip. | The locked chip is drawn last, so it stays on top and can be tapped. Other overlaps are accepted. |
| S4 | The chip hides the tag text. | The chip sits above the box. It hides the tag only when the box is at the top edge (S1). |
| S5 | The user taps a chip with an unclear currency, and then dismisses the choice dialog. | Nothing changes. The setting is not written. The chip stays with `?`. The frame stays live. |
| S6 | The user chooses CNY or JPY in the dialog. | The code writes the source currency one time through the settings repository. The next frames use it, and the chip shows the converted price. Settings shows the same value. |
| S7 | The choice is written, but the sign shows a different currency later (for example `$`). | The explicit symbol has priority over the source currency. The parser does not change. |
| S8 | Tap on a chip locks and freezes at the same time. The two states can differ (locked but live, or frozen but not locked). | One action sets both states. One action clears both states. Resume clears both. The Resume control shows only when the frame is frozen. |
| S9 | The user taps the chip again while the frame is frozen. | The code unlocks and resumes live. |
| S10 | The rates are missing or have no entry for the currency. | The chip shows the raw value and `?`. The panel shows no rate text. |
| S11 | A LOW confidence read has a clear currency and a rate. | The chip shows the price with no `?`. The chip is a little dimmer. The TalkBack text keeps the confidence word. |

E2E verification: `ScanE2ETest` and `A11yE2ETest` check the chip, the one-line panel, the tap on the chip (lock and freeze), the Resume control, and the choice dialog for the ambiguous yen image.

## Shutter and camera quality

This section lists the failure cases of the shutter. It comes before the code. Live mode shows the preview and a maximum of three chips. Live mode has no lock and no text panel. The shutter takes one still. The still stays on the screen. OCR runs on the still. The Retake control goes back to live. The states are: `live` (no still), `reading` (still is shown, OCR runs), `still` (OCR is done). One state machine is used for the camera and for the debug `test_image` mode.

| # | Failure | Expected behavior |
|---|---|---|
| H1 | The capture fails (camera error) or does not finish. | A time limit of 10 seconds stops the wait. The panel shows the error text. The screen stays live. The shutter works again. |
| H2 | The still has a rotation (EXIF or sensor orientation). | The code reads `rotationDegrees` from the image info and rotates the bitmap before OCR and display. Boxes are in the rotated still. |
| H3 | OCR on the high-resolution still is slow. | The still shows at once. The panel shows "Reading price". The chips show when OCR ends. The shutter is hidden and Retake is shown, so the user can cancel. |
| H4 | The user taps the shutter while an analysis frame is in OCR. | The result of that frame is dropped, because the screen is not live. The still is not changed by it. |
| H5 | The user taps Retake while the OCR of the still runs. | The code cancels the OCR job. The screen is live. Old chips are removed. A late result cannot change the live screen. |
| H6 | The user taps the shutter two times. | The second tap is ignored (the shutter is disabled while a capture runs, and hidden while a still shows). |
| H7 | Low light or no focus. | `CAPTURE_MODE_MAXIMIZE_QUALITY` waits for the focus and exposure to settle before the capture. A blurred still gives no chip. The panel shows "No price found". The user taps Retake. |
| H8 | The pinch zoom goes over the limit of the lens. | The camera controller keeps the ratio between the minimum and the maximum zoom of the camera. |
| H9 | The user taps to focus outside the preview image (in the black bars). | The preview view ignores the tap. Nothing changes. |
| H10 | The camera is unbound by the lifecycle (background, screen off). | The controller is bound to the lifecycle owner. It unbinds on stop and binds on start. The still, the chips and the selected chip stay in the state. |
| H11 | A 12 MP bitmap uses too much memory (about 48 MB, and more with the rotated copy). | The JPEG is decoded with `inSampleSize`, so the longest side is at most 2048 px. The same bitmap is shown and used for OCR. The full image is never kept. |
| H12 | Debug `test_image`: the shutter must freeze the injected image. | The injected image is the live feed. The shutter uses it as the still (no camera is used). The state machine, OCR and chips are the same. |
| H13 | The user chooses CNY or JPY for an unclear yen on the still. | The code writes the source currency one time. The code parses the saved OCR lines again. The chip shows the converted price. The selection stays. |
| H14 | The still has no price. | No chip. The panel shows "No price found". Retake is shown. |
| H15 | The still has more than three prices. | The `displayable` function keeps the best three. The first one is selected. A frame count is not used on a still (the count is set as satisfied). |
| H16 | The camera cannot start (no camera, camera in use). | The panel shows the error text. The shutter is shown, but the capture fails with H1. |

### Choices: CameraX features

The CameraX version is 1.6.2. It is the newest stable version in the Google Maven index (1.7.0 is alpha only).

| Feature | Decision | Reason |
|---|---|---|
| `LifecycleCameraController` with `PreviewView.controller` | Adopted | It replaces the manual binding. It gives preview, `ImageCapture` and `ImageAnalysis`, the lifecycle binding, tap-to-focus and pinch-to-zoom with one setting each. Less code. |
| `ImageCapture` mode | `CAPTURE_MODE_MAXIMIZE_QUALITY` | The tap is a deliberate action. Waiting a short time for the focus and exposure is better than a blurred price. The still is cut to 2048 px, so the lower latency mode gives no gain in size, but it can give a less sharp image. |
| `ResolutionSelector` | Adopted | Capture: 4:3, target 4000x3000, fallback to the closest lower size. Analysis: 4:3, target 1920x1440, same fallback. Preview: 4:3. All use cases have the same field of view, so the chips match the preview. |
| Continuous autofocus | Adopted | It is the default of the controller. |
| Tap-to-focus | Adopted | Built into the controller (`isTapToFocusEnabled`). |
| Pinch-to-zoom | Adopted | Built into the controller (`isPinchToZoomEnabled`). |
| Torch toggle | Skipped | It needs a new button, string and accessibility work. The user did not ask for it (YAGNI). |
| Preview stabilization | Skipped | It changes the field of view and cannot be checked on the emulator. It does not change the still. |
| `SessionConfig` and feature groups | Skipped | There is no gain for one preview, one capture and one analysis stream. |
| `camera-viewfinder-compose` (`CameraXViewfinder`) | Skipped | `PreviewView` with the controller already gives focus and zoom gestures. The Compose viewfinder needs manual gesture and coordinate code. |

E2E verification: `ScanE2ETest` taps `shutter` on each test image, checks the still chips and the panel, selects a chip, taps `retake`, and checks the yen choice. A second test takes a real still with the emulator virtual scene camera. It writes the screenshot and `report-scan.json`. `A11yE2ETest` checks the shutter, the still chips and Retake.

## Top bar, verified lock, gallery

This section lists the failure cases of three changes. It comes before the code. The three changes are: (1) the top bar `source ▾ ⇄ home ▾`, (2) the verified lock in live mode, (3) the gallery import. The lock logic is in `PriceTracker` (`lockState`, `lockProgress`). This section covers the screen part and the photo check only.

### Top bar

| # | Failure | Expected behavior |
|---|---|---|
| T1 | Source is Auto and no chip shows. | The source side shows the word `Auto`. The swap does nothing. No value is written. |
| T2 | Source is Auto and a chip shows with a clear currency. | The source side shows the code of the selected chip (live: the first chip). The swap writes home = that code and source = the old home. |
| T3 | Source is Auto and the chip currency is unclear. | Same as T1. The unclear chip has no currency. |
| T4 | Source equals home. | The swap writes the same two values. Nothing changes on the screen. |
| T5 | The user swaps two times fast. | Each tap reads the settings at the time of the tap. The two writes of one tap run in order. Two taps before the first write ends can give the same result as one tap. The stored values stay a valid pair. |
| T6 | The detected currency changes between the tap and the write. | The code reads the chip currency in the tap handler. The write uses this value. |
| T7 | A write to the DataStore fails. | The repository catches the error. The old value stays. The bar shows the old values. No crash. |
| T8 | The picker is open and the device rotates. | The picker state survives (`rememberSaveable`). The picker is closed after a choice or a dismiss. |
| T9 | The user dismisses the picker. | Nothing is written. |
| T10 | The rates are not loaded. | The picker lists only the current value (same as Settings). The swap still works, because it writes codes only. |
| T11 | The bar is over a bright camera image, or font scale is 2.0. | The bar has a dark scrim and white text (AA contrast). Each target is at least 48 dp. Text uses one line. The bar stays inside the screen. |
| T12 | A stored code has no `Currency` data. | The bar shows the raw code. No crash. |

### Verified lock

| # | Failure | Expected behavior |
|---|---|---|
| L1 | The user taps a chip in live mode. | The screen calls `tracker.lock(id)`. The chip shows progress (`Verifying…` and a thin ring from `lockProgress`). |
| L2 | The tracker reaches LOCKED. | The chip shows a check mark and a solid color. The TalkBack state is `Locked`. |
| L3 | The tracker reaches UNSURE. | The chip shows a warning mark. The TalkBack state is `Not sure`. One line near the shutter says `Not sure: take a photo`. |
| L4 | The user taps a verifying, locked or unsure chip. | The code calls `tracker.unlock()`. The chip goes back to the normal style. The hint line goes away. |
| L5 | The locked price leaves the frame. | The tracker keeps the locked track. The chip stays (item 12). |
| L6 | The locked or verifying chip overlaps other chips. | It is drawn last, so it stays on top and can be tapped. `displayable` also sorts it first. |
| L7 | The state is UNSURE and the locked chip stays. | The hint line shows while any chip is UNSURE and the screen is live. The shutter works. |
| L8 | The user takes a photo while a chip is VERIFYING or UNSURE. | No value is locked. The still has no check. The still works as before. |
| L9 | The user takes a photo while a chip is LOCKED, and a still candidate has the same amount and currency. | The still selects that candidate. The panel shows `Confirmed by photo`. |
| L10 | The still has no candidate with the same amount and currency. | The still selects the best photo candidate. The panel shows `Photo differs: X` (X is the photo raw read). The photo is the second check. |
| L11 | The still has no price at all. | `No price found`. No check text. The user taps Retake. |
| L12 | The currency of the still read is unclear (for example `¥500`). | The candidate has no currency, so it does not equal the locked value. The result is `Photo differs`. |
| L13 | The user changes the source currency on the still (H13). | The still is parsed again. The check result stays the one made after the first OCR. |
| L14 | The user taps Retake. | The check result is removed. The lock in the tracker stays (the live chip is still locked). |
| L15 | The user taps a still chip. | The still chips select only. No lock call is made on a still. |
| L16 | The check text and the TalkBack live region. | The panel is a polite live region. It announces the check text with the raw read. |

### Gallery

| # | Failure | Expected behavior |
|---|---|---|
| G1 | The user cancels the picker. | The result is null. Nothing changes. The screen stays live. |
| G2 | The file cannot be decoded (not an image, corrupt, no more access). | The decode throws. The state machine shows the error text in the panel. The screen stays live. The gallery button works again. |
| G3 | The image is huge (for example 12000 x 9000 px). | The decoder uses a sample size, so the longest side is at most 2048 px. An `OutOfMemoryError` is turned into the error `Image too large`. No crash. |
| G4 | The image has an EXIF rotation. | `ImageDecoder` applies the rotation. Boxes are in the upright bitmap. |
| G5 | The image has no price. | The still shows. The panel shows `No price found`. Retake is shown. |
| G6 | The user taps the gallery button while a capture runs. | The button is disabled while `capturing` is true. The button is hidden while a still shows. |
| G7 | The decode is slow. | The same time limit of 10 seconds applies (H1). The still shows only after the decode. The panel shows the error text on a time-out. |
| G8 | The process dies while the picker is open. | The launcher is registered with a saved key. The new activity gets the result and starts the same path on the new `ScanViewModel`. The state starts live. The old chips are not restored. |
| G9 | The user picks an image, then taps Retake while OCR runs. | Same as H5. |
| G10 | The picker is not available (no photo picker on the device). | `PickVisualMedia` falls back to the system document picker. No storage permission is needed. |
| G11 | The image is animated or has an alpha channel. | The decoder returns the first frame as a software bitmap. OCR runs on it. |
| G12 | The user picks the same image twice. | Each pick runs the full path again. |
| G13 | A price is LOCKED live, and the user picks a gallery image. | The gallery image is a different picture. The photo check is not made (no `Confirmed by photo` and no `Photo differs`). |

E2E verification: `ScanE2ETest` checks the top bar swap on the CN image, the live lock flow on the injected image (verifying, then LOCKED), the `Confirmed by photo` mark after the shutter, and the gallery flow with the Photo Picker (UiAutomator). `GalleryE2ETest` is not needed unless the picker automation is too brittle.

## Looser filters and dots mode
The setting `displayMode` is `NUMBERS` (default) or `DOTS`. It is in the DataStore. The button `mode_toggle` (48 dp, near the gallery button) changes it. The content description names the target mode (`Show dots` or `Show numbers`). The still photo uses the same mode.

Rule for dots in live mode. A tap on a dot selects it and shows ONE popup with the conversion and the raw read. It also starts the verified lock (same call as the chip tap). A tap on the popup unlocks if a check runs, and hides the popup. A tap on the empty screen hides the popup. A tap on another dot moves the popup and moves the lock. The popup of a locked dot shows the lock mark. On a still photo, a tap on a dot only selects it (no lock, L15).

| # | Failure | Expected behavior |
|---|---|---|
| D1 | Many dots overlap. | Each dot has its own tap target. The last one drawn is on top. The selected dot is drawn last. |
| D2 | A dot is under a finger. | The dot is 14 dp on the top edge of the box, centered. The 48 dp target is centered on the dot. The digits stay visible. |
| D3 | A dot is over a number that is not a price. | The popup shows the raw read. The user taps elsewhere to hide it. |
| D4 | A dot has a bare number with unknown currency. | The tap opens the currency picker. The choice is saved as the source currency. The dots resolve again and the popup shows the conversion. |
| D5 | The user taps a dot and no rate exists. | The popup shows `raw ?`. A tap on the popup opens the currency picker only if the currency is unknown. Otherwise the popup stays as a plain text. |
| D6 | The user changes the mode while a lock is VERIFYING. | The lock stays in the tracker. The dot of the locked price shows the progress ring and the mark. The mode change does not call `unlock`. |
| D7 | The mode is saved, but the setting store is not readable. | `settings` falls back to the defaults. The mode is `NUMBERS`. The setter ignores a write error. No crash. |
| D8 | Dots on a still photo. | The dots use the same positions as chips. A tap selects the dot and shows the popup. The panel shows the raw read of the selected dot. |
| D9 | The popup goes outside of the screen. | The popup is clamped to the screen like a chip. |
| D10 | TalkBack. | A dot has the description `Price 128 yuan, tap to convert` and the lock state. The popup is a polite live region. |
| D11 | The user turns the screen into NUMBERS while a popup shows. | The popup is removed. The chips show. The selected id does not change. |
| D12 | Live tap on a price with unknown currency. | The tap opens the currency picker (no lock). This is the same for chips and dots. The yen dialog is removed. The picker is the only mechanism. |

## Opus review (code review on the real phone)

| # | Failure found | Rule now |
|---|---|---|
| R1 | A dot tap started a lock. A held track was never removed, so its dot, popup and "Not sure" hint stayed after the price left the camera. | A held track is removed after 10 missed frames. The lock goes with it. A dot tap only shows the conversion. Dots do not lock. |
| R2 | The preview used FIT_CENTER. The camera picture used about 60% of the screen. | The preview uses FILL_CENTER. The overlay, the still and the debug image use the same center crop. |
| R3 | A price box outside the visible crop was clamped to the screen edge. | A price whose box center is outside the screen is not drawn. |
| R4 | Each analysis frame became two full bitmaps, also when the OCR was busy and dropped it. | The bitmap is made only for a frame that the pipeline takes. |
| R5 | The three OCR models ran one after the other. | They run in parallel. |
| R6 | The OCR models loaded on the main thread at the first frame. | The container loads them on a background thread at start. OCR and parsing run off the main thread. |
| R7 | Two equal prices at two places (two "€4,99" tags) became one line. | Lines are not merged by text. Reads of one place are merged by box overlap. |
| R8 | In the dark the user had no light. | A light button shows when the camera has a flash unit. |
| R9 | With no price, the screen gave no help. | The hint "Point at a price tag" shows. |

## Rotation (Opus review 3)

| # | Failure found on the phone | Rule now |
|---|---|---|
| O1 | The controller sets the rotation of the still and of the analysis frames from the motion sensor. When the phone points down (a table, a low shelf), the sensor jumps between 90 and 270 degrees. The still showed turned, and the live frames were turned against the preview, so the boxes did not match the picture. Log on the phone: two stills in the same hold gave `rotationDegrees=90 exif=6` and `rotationDegrees=270 exif=8`. | Turn the live frame and the still with the screen rotation (`getSensorRotationDegrees(display.rotation)`), the same rotation as the preview. The use-case value is only a fallback before the camera is ready. |
| O2 | Text held sideways to the screen. | It shows sideways, like in the preview, and the OCR may not read it. Accepted: the user holds the phone upright to the tag. |

## General review (Opus review 4)

This list comes before the code.

| # | Failure | Rule |
|---|---|---|
| G-R1 | The tracker runs on a background thread (OCR) and on the main thread (lock, unlock) at the same time. Its track list can break. | All tracker calls go through one lock. |
| G-R2 | `tracker.update` ran inside `MutableStateFlow.update { }`. That block can run again when two threads write the state, so one frame counted two times. | Compute the items first, then write the state. |
| G-R3 | The camera frame and the still hold more than the screen shows (the preview crops the sides). The OCR reads prices that the user cannot see, and the panel can show one of them. | Crop the frame and the still to the aspect of the preview, at the center, like FILL_CENTER. The image then shows with Fit and fills the screen. |
| G-R4 | The light shows "on" after the app goes to the background, but the camera turned it off. | The light goes off when the screen stops. |
| G-R5 | The SIM country is the home country when the user travels (roaming). | Use the country of the mobile network first, then the SIM country. Read it each time. |

## Photo tools (field feedback 5)

This list comes before the code. The user can zoom the photo, tap a point, or draw a line around an area. The app then reads that area again at a larger size. These tools work also when the photo already has prices.

| # | Failure | Rule |
|---|---|---|
| P5-1 | The user pushes Back on the photo. The app closes. | Back on the photo (or while the photo is read) is the same as Retake. The screen goes live. |
| P5-2 | The user cannot zoom the photo. Two near prices are hard to see and to tap. | Two fingers zoom (1x to 5x) and move the photo. The dots and the chips move with the photo. They keep their size, so they separate when the user zooms in. |
| P5-3 | The zoom moves the photo out of the screen. | The photo always covers the screen. The offset is clamped. |
| P5-4 | The photo OCR reads no price, or not the price that the user wants. | A tap on the photo (not on a dot or a chip) reads again an area of 220 x 110 dp around the finger. A one-finger line around an area reads again the box of that line. |
| P5-5 | The area is small, so the OCR cannot read the small text. | The app crops the area from the full photo and scales it up (longest side 1600 px, scale 1x to 4x) before the OCR. |
| P5-6 | The area is partly or fully outside the photo. Its size is zero. | The area is clamped to the photo. An area under 8 px on one side is ignored. |
| P5-7 | The user zoomed in before the tap. | The tap area is in screen dp, so it covers a smaller part of the photo. The user zooms in to mark a smaller area. |
| P5-8 | The new read finds a price that the first read also found. | A new read wins over the first read at the same place (overlap). |
| P5-9 | The new read finds no price. | The old prices stay. The panel shows "No price in this area". |
| P5-10 | The new read finds a price. | The price closest to the area center is selected. The panel shows it. |
| P5-11 | The user taps Retake or Back while the area is read. | The read is cancelled. A late result does not change the live screen. |
| P5-12 | The user marks a second area while the first is read. | The second mark is ignored until the first read ends. |
| P5-13 | A one-finger move to draw the line also moves the photo. | One finger draws. Two fingers zoom and move. A move under the touch slop is a tap. |
| P5-14 | The user taps a dot or a chip. | The dot or the chip takes the tap. The area read does not start. |
| P5-15 | The user does not see which area the app reads. | The line shows while the finger draws. The read area shows as a frame until the read ends. |
| P5-16 | A new read gives a price under the minimum price. | The minimum price does not apply to a marked area. The user asked for that area. |
| P5-17 | The photo read is too strict. A weak read is not shown. | The photo uses the next higher sensitivity than live (see SETTINGS-FAILURES, Detection). |

### Active dot on the photo

| # | Failure | Rule |
|---|---|---|
| P5-18 | Two dots are near. The user cannot see which dot is active. | One dot component for live and for the photo. A normal dot is 12 dp: the level color with a thin white edge. The active dot (popup open, locked, or selected on the photo) is 24 dp with a thick white edge and a shadow, and is drawn last. When a dot is active, the other dots are dim. No rings of other colors. TalkBack reads "Selected" or "Not selected" on the photo. |
| P5-20 | A dot is red in live and green on the photo for the same price. The color seems random. | The color shows the read quality only (OCR confidence times parser certainty). It does not use the stable frame count, so live and photo give the same color for the same read. |
| P5-19 | Two dots are near. Their 48 dp touch targets overlap, and the top dot takes the taps of the other dot. | The touch target of a dot is not larger than the distance to the nearest dot (minimum 22 dp, maximum 48 dp). Targets do not overlap. Accepted: two near dots have a target under 48 dp. The user can zoom in to make them separate. |

E2E verification: `ScanE2ETest.photo_tools` takes a photo, pushes Back, takes a photo again, zooms with two fingers, draws a line around the center area and taps a point. It checks the panel, the "Selected" dot state, and writes `report-photo-tools.json` and screenshots.

## Top bar and currency sheet (field feedback 6)

This list comes before the code. It changes the top bar (T1 to T12 stay true) and the currency sheet (PICKER-FAILURES).

| # | Failure | Rule |
|---|---|---|
| B6-1 | The sheet height follows the list. When the search gives fewer rows, the sheet moves down. | The sheet has a fixed full height. The title and the search field stay at the top. |
| B6-2 | The search text changes and the list stays scrolled in the middle. | The list goes to the top when the search text changes. |
| B6-3 | The keyboard covers the last rows. | The sheet pads for the keyboard. The list ends above the keyboard. |
| B6-4 | The sheet does not say which side the user changes. | The sheet has a title: "Currency of the prices" or "Home currency". |
| B6-5 | The search has no clear control. | A clear button (48 dp) shows when the search has text. |
| B6-6 | The bar shows two codes with no meaning. | Each side shows a caption ("Prices", "Home"), the flag and the code. At font scale 1.5 or more, the caption and the flag are not shown, so the bar stays inside the screen. |
| B6-7 | The source equals home (at home, or no location). The swap does nothing and the user does not see why. | The middle shows "=" and it is not a button. The price side has an amber outline and the caption "Choose". TalkBack says that the source is the same as home and asks the user to choose. |
| B6-8 | The swap changes the codes at once. The user does not see what changed. | The swap icon turns 180 degrees. The two codes slide across, each to the other side. A change from the sheet fades. |
| B6-9 | The swap writes home and source in two writes. Between them, both sides show the same code and B6-7 flashes. | One DataStore edit writes the two values. |
| B6-10 | The mode button shows only the icon of the other mode. The user does not see that two modes exist or which one is on. | A switch with two segments shows the two modes (numbers, dots). The mode in use is filled white. Each segment is a 48 dp target with the selected state for TalkBack. |
| B6-11 | The codes change from the DataStore some milliseconds after the tap. The animation can start with the old codes. | The bar keeps the time of the last swap tap. A code change less than 1 second after it slides. Other changes fade. |

E2E verification: `ScanE2ETest.top_bar_swap` reads the "=" state, chooses CNY in the sheet, swaps, and saves screenshots during and after the swap. `ScanE2ETest.dots_mode` uses the two mode segments.

### Dot labels and dots under chips (field feedback 6)

| # | Failure | Rule |
|---|---|---|
| D6-1 | In dots mode the user does not see which number a dot reads until a tap. | Each dot shows its raw read under it, very small (10 sp, white on a dark pill). The label does not take taps. The label of the dot with the open popup is hidden, because the popup shows the raw read. |
| D6-6 | The label under a dot shows a number. The user thinks that it is the converted price. | The label shows the amount read and the code of its currency ("51.700 JPY"). With no known currency it shows the raw read and `?`. |
| D6-2 | Two near dots have labels that overlap. | Accepted. The active dot is drawn last. On the photo the user zooms in to separate them. |
| D6-3 | A label is near the screen edge. | The label is clamped inside the screen, like the dot. |
| D6-4 | In numbers mode the user does not see which place a chip tracks. | The same dot component shows at the center of the price box (not active, no touch target). The chip stays above the box and is drawn on top of the dot. |
| D6-5 | The user does not want the dots in numbers mode. | A settings switch "Dots under chips" hides them. It is on by default. |

## In-place prices, like Google Lens (field feedback 7)

This list comes before the code. Numbers mode no longer draws a chip above the price. It paints over the price text and writes the converted price in the same place. These rules replace S1 to S4 (chip place) for numbers mode.

| # | Failure | Rule |
|---|---|---|
| L7-1 | Chips above many prices pile up and cover other prices. | The converted price covers only the box of the price text (plus 12% of the box height on each side). It never takes more space than the original price. |
| L7-2 | The patch color does not match the tag. The patch looks like a sticker. | The background is the median color of a ring of pixels just outside the price box, in the frame (live) or the photo. |
| L7-3 | The text color does not match the tag. | The text color is the pixel inside the box that is farthest from the background. |
| L7-4 | The sampled colors give low contrast (blur, glare, a box on an edge). | When the contrast ratio is under 4.5, the text is black or white, whichever has more contrast with the background. |
| L7-5 | The box is outside the bitmap, or has zero size, or the bitmap cannot be read. | The sampling is clamped to the bitmap. Any error gives no colors. Then the patch uses the surface color of the theme. |
| L7-6 | The converted text is longer than the original ("128元" becomes "16,90 €"). | The text size goes down in steps until the text fits the box on one line. The minimum size is 8 sp. |
| L7-7 | The box is very small (far tag). The patch is under 48 dp. | The touch target is at least 48 dp, centered on the box. The visible patch keeps the box size. |
| L7-8 | The currency is unclear or no rate exists. | The patch shows the raw read and `?`. A tap opens the currency picker (D12). |
| L7-9 | The user must see the lock state on a small patch. | Verifying: a small progress ring at the top end corner. Locked: a 2 dp outline in the tertiary color and a ✓ badge. Not sure: an outline in the error color and a ⚠ badge. Selected on the photo: a 3 dp outline in the primary color. |
| L7-10 | The live box moves between OCR frames, so the patch is late on the old place for a moment. | Accepted. The tracker snaps a large move at once (F5-1). The patch uses the colors of the newest frame. |
| L7-11 | The "quality dot" setting (D6-5) has no chip to sit under. | The dot (6 dp, level color) sits on the top start corner of the patch. The setting can hide it. |
| L7-13 | The photo panel covers the lower prices of the photo. The user cannot see or tap them. | On the photo, the image and its prices fit in the space above the panel. The panel height is measured. |
| L7-12 | A photo has many different prices (a shelf). | Each price has its own patch on its own box. Patches do not overlap when the price boxes do not overlap. E2E: `ScanE2ETest.many_prices` on `15_eu_shelf_8.png` (8 tags). |

## Top bar without equal sides (field feedback 7)

These rules replace B6-6 and B6-7 and PICKER-FAILURES A2.

| # | Failure | Rule |
|---|---|---|
| E7-1 | The user picks for one side the code of the other side. The two sides are equal and nothing converts. | In the sheet, the code of the other side is disabled (dim, no tap). The row keeps its note ("Home" or "Prices"). |
| E7-2 | No source is chosen and the location currency equals home (at home), or no location is known. | The app has no source. The price side shows "Choose" in place of a code. The swap is disabled. Bare numbers use the location currency (parser rule 38). A stored source that equals home is read as no source. |
| E7-3 | The flags take space in the bar. | The bar shows no flags. The sheet keeps the flags. |
| E7-4 | The mode switch is a custom control. | The mode switch, the photo sensitivity and the settings sensitivity use one Material 3 connected toggle group. |

## Sensitivity on the photo (field feedback 7)

| # | Failure | Rule |
|---|---|---|
| Q7-1 | The photo misses a weak price, or shows noise. The user must leave the photo to change the sensitivity. | The photo panel has the sensitivity group. A change is written to the settings and the photo prices are filtered again at once. The photo is not read again. |
| Q7-2 | The change comes while an area is read again. | The area read continues. Its result uses the new sensitivity. |

## Three modes, settings button, flash, first start (field feedback 8)

This list comes before the code. These rules replace E7-2 (no source) and L7-11 (quality dot on the patch).

| # | Failure | Rule |
|---|---|---|
| M8-1 | The user wants the chips above the price (as before) and also the in-place prices. | Three modes: Cards (chips above the price), Replace (in-place prices, L7), Dots. The top bar group has three segments. A new install starts in Replace. A stored `NUMBERS` is Cards. |
| M8-2 | In Replace mode the quality dot on the corner is extra. | No dot. The patch has a 2 dp outline in the level color. The selected patch on the photo has a 4 dp outline and a shadow. |
| M8-3 | In Cards mode the user does not see the place that a card reads. | A dot shows at the center of the price box, under the card (D6-4). The setting "Dots under cards" applies to Cards mode only. |
| M8-4 | The mode group is near the settings button. Taps hit the wrong control. | The settings button goes to the bottom row, at the end. The top bar has only the currency pair and the mode group. The mode group sits on one dark pill, so all segments show on any picture. |
| M8-5 | The flash button does not show. `hasTorch` was read before the camera was bound, and nothing drew the bar again. | The session observes the torch state of the controller. The flash unit flag is a Compose state, set when the camera is bound. |
| M8-6 | On first start the price side shows "Choose". The user expects a value. | The source always has a value: the chosen source, else the location currency (when it is not home), else USD (EUR when home is USD). The swap is always on. |
| M8-7 | On first start the user does not know what the two sides mean. | A dialog shows one time: prices in the source currency show in the home currency, and the source comes from the location. Buttons: "Change price currency" (opens the sheet) and "OK". Both close it for good. Debug test images skip it, unless the intent has `show_intro`. |
| M8-9 | On the photo, the live camera shows behind the panel and at the sides of a fitted photo (gallery). | On the photo, a black layer covers the full screen under the photo, the panel and the bars. |
| M8-10 | In Replace mode the text touches the outline, and a thick outline hides the tag. | The patch pads the price box by 25% of its height on each side, and the text has 6 dp of space on the sides and 2 dp at the top and bottom. The outline is 1.5 dp (selected: 2.5 dp). |
| M8-11 | Green, amber and red dots and outlines have no meaning for the user. A legend text is not wanted. | No level colors on the screen. A dot is the primary color of the theme with a white edge. The Replace outline is the text color at 35% (selected: the primary color, 2.5 dp). TalkBack still says the confidence word. This replaces the color part of M8-2, P5-18, P5-20 and F5-7. |
| M8-8 | The dialog flashes at each start, because the default settings say "not seen" before the store is read. | The screen gets the flag from the settings that `MainActivity` reads before the first frame. |

## Crowded screens and the original (field feedback 10)

This list comes before the code.

| # | Failure | Rule |
|---|---|---|
| C10-1 | Cards mode on a dense shelf: cards cover each other and cannot be read. | Cards are placed one by one, in rank order (selected, locked, then the display rank). A card that would cover a placed card shows as a dot on its price. It has the same tap and TalkBack text. Zoom in and the card shows. |
| C10-2 | Dots mode: the labels under the dots cover each other. | Labels are placed in the same order. A label that would cover a placed label is not drawn. The dot stays. Zoom in and the label shows. |
| C10-3 | The user wants to compare the conversion with the original tag. | On the photo, hold one finger still (long-press time): the patches, cards, dots and marks hide while the finger stays down. On release they show again. A hold does not read an area and does not select. |
| C10-4 | A hold that starts on a patch or a card. | The same: the overlay hides. The patch under the finger does not get a tap on release. |
| C10-5 | Converted prices with cents are long. | Setting "Round converted prices": Never, From 100 (default, R29), Always. It applies to patches, cards, the dot popup and the photo panel. TalkBack keeps two decimals. |
| C10-6 | The user chose a price currency and wants the detected one back. | The price currency sheet has a first row "Detect automatically". It clears the chosen source. The bar then shows the detected currency ("Detected"), or the default. |
| C10-7 | The cards are too big for a dense shelf. | Setting "Card size": Compact, Small, Normal (default). Small: 12 sp text, 32 dp high. Accepted: a Small card is a touch target under 48 dp, by the choice of the user. |
| C10-8 | The user likes the small labels of the dots, but wants the conversion. | Compact cards work like dots (a dot on the price, a tap shows the popup), and the small label under the dot shows the conversion ("≈ 16,90 €"), not the read. The label rule C10-2 applies. |

## Dots with the home price, no cards (field feedback 11)

This list comes before the code. It replaces M8-1 (three modes), M8-3, C10-1, C10-7 and C10-8, and the label text of D6-1 and D6-6.

| # | Failure | Rule |
|---|---|---|
| N11-1 | Cards mode adds nothing that dots with a price label do not give, and cards cover the shelf. | Two modes: Replace and Dots. No cards. A stored `NUMBERS` mode reads as Replace. The "Dots under cards" and "Card size" settings are removed. |
| N11-2 | The label under a dot shows the read price, so the user still must tap to see the home price. | The label shows the home price ("≈ 16,90 €"). With no conversion it shows the raw read and `?`. A tap shows the popup with the conversion and the raw read. The label rule C10-2 applies. |
| N11-3 | The user wants to see the read price too. | Setting "Show the read price on dots", off by default: the label shows the home price first, then the read price in brackets ("≈ 16,90 € (128 CNY)"). |

## Photo tools and opening photos (field feedback 12)

This list comes before the code. It changes P5-13 (one finger draws).

| # | Failure | Rule |
|---|---|---|
| T12-1 | One finger always draws a line, so the user cannot move a zoomed photo with one finger. | A pencil button on the photo panel turns drawing on and off (off at each new photo). Pencil off: one finger moves the photo. Pencil on: one finger draws the line around an area. A tap reads an area in both. Two fingers always zoom and move. |
| T12-2 | Another app (gallery, files, chat) cannot send a photo to the app. | The app accepts `SEND` and `VIEW` of `image/*`. The photo opens as a gallery photo (no photo check). A new photo from another app replaces the photo on the screen. |
| T12-3 | On a photo, the user must Retake before choosing a new photo. | The photo panel has a gallery button. A new photo replaces the photo on the screen. |
| T12-4 | The mode icons have no text. | A long press on a mode button shows a tooltip with its name. |
| T12-5 | The sensitivity group on the photo has no title. | The title "Sensitivity" is above it. |
| T12-6 | The panel help text ("Tap or draw around…") takes space. | No help text. Only "Looking for more prices…" while the tiles are read. |
| T12-7 | The user must search the same currencies again and again. | The sheet shows "Recent": the last 5 currencies that the user picked in a sheet. A detected currency or a swap does not count. |
| T12-8 | The "Detect automatically" row touches the search field, and its name and text are long. | 8 dp of space above it. Name "Auto", text "Uses the currency on the price tags". |
| T12-9 | The sheet is full height. Its rounded top corners under the status bar show the camera. | The sheet has square corners. The status bar has the sheet color, and the drag handle is below the status bar. |
