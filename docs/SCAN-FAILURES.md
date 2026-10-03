# Scan pipeline: failure list

This list comes before the code (project rule). Each item maps to a part of `ScanViewModel`, `CameraFrames` or `ScanScreen`.

| # | Failure | Expected behavior |
|---|---|---|
| 1 | The camera does not bind (camera in use, driver error). | Catch the error. Show the error text in the panel. The app does not crash. |
| 2 | The device has no camera. | Same as item 1. The panel shows the error text. |
| 3 | Frames arrive faster than OCR. | `ImageAnalysis` keeps only the latest frame. The analyzer drops a frame when the last accepted frame is less than 140 ms old. Target is 6 to 8 fps. |
| 4 | OCR throws on one frame. | Catch the error. Keep the last result. Process the next frame. |
| 5 | The rates are not loaded yet. | Chips show the raw value (no conversion). The panel shows "Loading rates". Conversion starts when the rates arrive. |
| 6 | The rates have no entry for the detected currency. | The chip shows the raw value and `?`. The panel shows "No rate for this currency". |
| 7 | The currency is unknown (ambiguous symbol, no hint). | The chip shows the raw value and `?`. The panel shows "Currency unclear". |
| 8 | The frame is rotated (phone in portrait or landscape). | The analyzer converts the frame to a bitmap and applies `rotationDegrees` before OCR. Boxes are in the rotated frame. |
| 9 | The app goes to the background, then returns. | CameraX is bound to the lifecycle. It unbinds on stop and binds on start. The tracker keeps its state. |
| 10 | The analyzer or the recognizer is not closed. | The analysis executor shuts down when the screen leaves. `AppContainer` owns the recognizer. The recognizer closes when the process ends. |
| 11 | The user freezes while OCR runs. | Freeze sets a flag. The result of the frame in flight is dropped. The last frame and the last chips stay on the screen. |
| 12 | The user locks a price that is gone from the frame. | The tracker keeps a locked track. The chip stays. Unlock is by a second tap on the chip. |
| 13 | The home currency has a different number of decimals or symbol. | The formatter uses `java.util.Currency` and `NumberFormat` for the home currency. It shows the symbol and the locale decimals. |
| 14 | The rate is old or from the seed. | The panel shows the source (network, cache, seed), the age, and the offline state. |
| 15 | The test image fails to load (debug only). | The panel shows the error text. |
| 16 | The test image extra is set, but the camera permission is missing. | The permission gate shows first. The pipeline starts after the grant. |

E2E verification: `ScanE2ETest` runs the same pipeline on three test images (CN `元` tag, EUR tag, ambiguous `¥` tag). It checks that the chip and the panel texts exist, and it writes `report-scan.json` and screenshots. A mismatch of the expected text goes to the report. It does not fail the test.
