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
