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

## Verified lock
`lock(id)` starts a check. It does not lock at once. The state is `lockState`: `NONE`, `VERIFYING`, `LOCKED`, `UNSURE`. `lockProgress` is the count of agreeing frames divided by 6. `locked` is true in all states except `NONE`, so rules 9, 14, 20 and 25 stay valid.

The check counts `update` calls. It does not read time. A frame agrees when the raw value (amount and currency) is the same as in the frame before, and the confidence level is MEDIUM or HIGH. 6 agreeing frames in a row give `LOCKED`.

| # | Failure | Effect if not handled | Rule |
|---|---|---|---|
| 26 | Lock on a value that flickers (`128`, `126`, `128`). | A wrong value gets locked. | The count needs 6 equal frames in a row. Flicker keeps the count low. |
| 27 | The value changes during the check. | The old frames count for the new value. | A different value sets the count to 1 (new value) or 0 (confidence LOW). |
| 28 | The track vanishes during the check (missed frame). | The check counts frames without data. | A missed frame sets the count to 0. It counts for the 30 frame limit. The track stays until `unlock` (rule 9). |
| 29 | Two locks. | Two checks run at one time. | One check only. `lock(otherId)` replaces the old check. `lock` on the id that is already held does nothing, so a double tap does not restart the check. |
| 30 | The check does not finish (timeout). | The user waits for a state that never comes. | After 30 frames, or when more than 4 of the last 10 frames differed (the window must be full), the state is `UNSURE`. The value is still shown and the lock is held. The UI suggests the shutter. 6 agreeing frames later, `UNSURE` becomes `LOCKED`. |
| 31 | A consistent wrong read (the OCR reads `128` for `126` in every frame). | The user trusts a wrong value. | Frames cannot detect this. All 6 frames agree and the state is `LOCKED`. The still capture is the second check. The UI must offer it. |
| 32 | `unlock` during the check. | Old counts stay for the next lock. | `unlock` clears the state, the count, the window and the fixed value. |
| 33 | Ids are reused. | A new price inherits the check of an old price. | Ids are never reused (rule 5). The check keeps the id. If the track is gone, no frame is counted. |
| 34 | Zero frames: `update` has no boxes. | The check crashes or counts a false frame. | It is a missed frame (rule 28). The state `LOCKED` does not change. |
| 35 | `LOCKED` and then the value flickers. | The locked value changes. | The fixed value is immune. `LOCKED` never goes back. Only `unlock` or `lock(otherId)` ends it. |

## How to check

Check these items in the E2E run of milestone 5. Feed a recorded sequence of detections. Save the tracker output as a JSON report in `e2e-artifacts/`.

## Looser filters and dots mode
Rule 19 changes: `displayable` shows 12 prices at most in live mode (`max = 12`) with `minStableFrames = 1`. The still photo shows all prices, 20 at most. The rank order does not change (rules 21, 22 and 25).

| # | Failure | Effect if not handled | Rule |
|---|---|---|---|
| 41 | Many dots overlap (12 prices in a small area). | The user cannot tap the right dot. | The dot is drawn on the top edge of the box, centered. A selected or locked dot is drawn last, so it stays on top. The user moves closer to separate the dots. |
| 42 | A dot is under a finger tap target. | The finger covers the number. | The dot is 14 dp, above the corner of the box. The touch target is 48 dp. The dot does not cover the digits. |
| 43 | A dot is over a number that is not a price. | The user taps a wrong dot. | The popup shows the raw read. The user sees the mistake. The dot is dim when the confidence is low. |
| 44 | A bare number with unknown currency has a dot. | The popup has no conversion. | The popup shows `raw ?`. A tap on the popup opens the currency picker. |
| 45 | A single frame (`minStableFrames = 1`) gives a false price. | A dot blinks. | The dot is small. The track must still match by IOU to stay. A false price lives at most 4 frames (rule 20 of the tracker). The locked state needs 6 agreeing frames. |
| 46 | The user selects a dot, then the track vanishes. | The popup floats over nothing. | The popup shows only when the selected id is in the displayed list. If not, it is hidden. |

## Price box and motion (Opus review 2)

This list comes before the code.

| # | Failure | Rule |
|---|---|---|
| M1 | The box of a price is the box of the full OCR line. The dot is not on the number when the line has other words ("特价 128元", "Price: 4,99 €"). | The box of a price is the union of the OCR elements that hold its text. If no element matches, use the part of the line box that matches the character position of the price. |
| M2 | Two prices on one line have the same box. The overlap filter keeps only one. | Each price has its own box (M1), so the two boxes do not overlap. |
| M3 | The raw text is in NFKC form and the OCR text is not (full-width digits, ￥). | Compare the NFKC form of the line and of each element. |
| M4 | The camera moves between two OCR frames (about 3 each second). The new box does not overlap the old box (IoU below the limit). The price gets a new id: the dot blinks and the open popup closes. | Match in two passes. Pass 1: IoU. Then measure the median shift of the matched tracks and move the other tracks by it. Pass 2: IoU again, then the center distance (less than the box height) when the value is the same. |
| M5 | No track matches in pass 1, so no shift is known. | Pass 2 also accepts a detection with the same value whose center is near the track center (less than 1.5 times the box height). |
| M6 | Box smoothing of 0.5 adds lag at a low frame rate. | Smoothing factor 0.7 toward the new box. |
| M7 | A missed track stays at its old place for 3 frames: a ghost dot. | A missed track moves with the median shift. Only a track seen in the last frame, or a held track, is drawn when it missed more than 1 frame. |
| M8 | A median of zero tracks or of one outlier. | No shift when no track matched. The median of one value is that value. |

## Lag, loss and value change (field feedback 5)

This list comes before the code. These rules replace M5, M6 and M7 and rules 3 and 4 where they are different.

| # | Failure | Rule |
|---|---|---|
| F5-1 | The camera moves fast. The dot comes late to the new place (lag). | The smoothing factor is 0.7 only for a small move (center move under half the box height). A larger move goes to the new box at once. |
| F5-2 | The camera moves fast. No box overlaps its old place, pass 1 matches nothing, and all prices get new ids. | The tracker keeps the last camera shift. Pass 1 compares each track moved by that shift. When pass 1 matches nothing, the missed tracks move by the last shift, and the shift then decays by half. |
| F5-3 | A price is lost for some frames (blur) and comes back with a new id. The dot blinks. | A track lives 6 missed frames (was 3). It is drawn for 3 missed frames (was 1). It moves with the camera shift while it is missed. |
| F5-4 | The same value comes back far from the old center after a fast move. | Pass 2 accepts the same value up to 3 box heights from the track center (was 1.5). |
| F5-5 | The value alternates between two reads (128, 126, 128, 126). | The vote uses 7 frames (was 5). The shown value changes only when a new value has more votes than the shown value. A tie keeps the shown value. |
| F5-6 | A ghost dot stays for 3 frames after the price leaves. | Accepted (about half a second). It moves with the camera, so it leaves the screen with the price. |

E2E verification: the static test images cannot move. `ScanE2ETest` checks that the live chips, the lock and the dots still work on them. Check the motion on a phone.
| F5-7 | The level (dot color) used the stable frame count. A new price was always red in live and green on the photo. | The level comes from the read quality only (SCAN-FAILURES P5-20). The verified lock still uses the full confidence. |
