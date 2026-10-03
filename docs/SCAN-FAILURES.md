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
