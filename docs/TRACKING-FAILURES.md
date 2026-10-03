# Tracking failure list

This list comes before the code of `tracking/PriceTracker`. Each item has a cause, an effect, and a rule that the code must follow.

The tracker works on frame count. It does not use a clock.

| # | Failure | Effect if not handled | Rule |
|---|---|---|---|
| 1 | Box jitter. OCR boxes move a few pixels each frame. | The chip shakes on the screen. | Smooth each box with an exponential filter. |
| 2 | Two prices swap boxes. Two boxes cross or touch. | A chip shows the value of the other price. | Match by IoU. Match the best pairs first. Use each box one time only. |
| 3 | A price disappears for a few frames. Blur, glare, or hand shake. | The chip blinks off and on. | Keep a track for 3 missed frames. Then drop it. |
| 4 | Value flicker. OCR noise reads `128` and then `126` and then `128`. | The chip value changes at each frame. | Vote on the last 5 frames. The most frequent value wins. A tie goes to the newest value. |
| 5 | A new price enters the frame. | No track matches the box. | Start a new track with a new id. Ids are never reused. |
| 6 | Many prices in one frame. | Slow matching or wrong matches. | Use greedy matching on pairs above the IoU threshold only. Cost is tracks times boxes. |
| 7 | A frame has no boxes. | The tracker crashes or drops all tracks at once. | Count it as a missed frame for all tracks. Return the live tracks. |
| 8 | The value changes on the same box. The shop changes the display, or the OCR reads a new number. | The old value stays too long, or the confidence stays high for a new value. | The vote decides the value. The stable frame count goes back to 1 when the raw value changes. |
| 9 | A locked price leaves the frame. | The lock is lost and the panel is empty. | Keep a locked track after missed frames, with its fixed value, until `unlock`. |
| 10 | A box has zero size, negative size, or NaN. | Division by zero in IoU. NaN spreads in the smoothed box. | Ignore such detections before matching. |
| 11 | Frame order. Frames arrive late or in a burst. | The smoothing and the miss count are wrong. | The tracker counts calls to `update`. The caller must send frames in order. The tracker does not read time. |
| 12 | OCR confidence is missing (`null`). | Confidence is zero or the app crashes. | Use 0.8 as the default. |
| 13 | `lock` with an unknown id. | A wrong track is locked, or the app crashes. | Ignore the call. |
| 14 | `lock` on a second track. | Two tracks are locked. | Only one lock exists. The new lock replaces the old lock. |
| 15 | Confidence input is out of range (certainty above 1, NaN). | Confidence is out of 0..1. | Clamp the result to 0..1. Treat NaN as 0. |
| 16 | Two boxes of the same price overlap (OCR gives one price twice). | Two chips for one price. | Not handled. Out of scope (YAGNI). The overlay shows both chips. |

## Noise reduction
The display filter is `List<TrackedPrice>.displayable(max, minStableFrames)` in `tracking/Display.kt`. It is a pure function. It does not change the tracker.

| # | Failure | Effect if not handled | Rule |
|---|---|---|---|
| 17 | A bare number with no currency mark reaches the tracker. | The screen shows sizes, quantities and codes. | The parser rejects it. See `PARSE-FAILURES.md` rules 21 and 28 to 31. |
| 18 | Size, model number, quantity or percent (`50%`, `2x`, `10 cm`, `3.5 mm`, `No. 12`) read as a price. | A chip shows a non-price. | The parser rejects it. The filter does not see it. |
| 19 | Many prices on a shelf. | The screen is full of chips. | Show 3 chips at most (`max`). |
| 20 | A price appears for one frame only (OCR noise). | A chip blinks on and off. | Show only a track with `stableFrames` of 2 or more. A locked track always passes. |
| 21 | The real price is smaller than a decoy number. | A big decoy hides the real price. | Certainty ranks first. A price with a currency mark (certainty 1.0) ranks above a bare number (0.3), also when the bare number is larger. |
| 22 | Same certainty and same area (tie). | The chips swap places at each frame. | Then the box nearer to the center ranks first. Then the input order stays (stable sort). |
| 23 | Boxes are in pixels in one run and normalized in another run. | The area and distance have no common scale. | Use values relative to the bounding extent of the list. |
| 24 | The list is empty, or has one box. | Division by zero in the relative values. | Return the list as is. A zero extent gives relative value 0. |
| 25 | A locked price has low rank. | The locked chip is cut. | A locked track ranks first. |

## How to check

Check these items in the E2E run of milestone 5. Feed a recorded sequence of detections. Save the tracker output as a JSON report in `e2e-artifacts/`.
