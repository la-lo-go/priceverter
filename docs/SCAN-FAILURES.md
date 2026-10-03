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
