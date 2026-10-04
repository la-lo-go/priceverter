# Real shop photos: failure list

This list comes before the code (project rule). The photos are from shops in Japan. They are in `app/src/debug/assets/testimages/16_real_*` to `21_real_*`. `real.json` gives, for each photo, the prices that the app must find (`mustFind`) and the numbers that must not become prices (`noise`). `tools/add_real_images.py` makes the files: it applies the EXIF rotation and scales the longest side to 2048 px, like a camera still.

E2E verification: `RealImagesE2ETest` opens each photo, reads the prices live and on the photo in the three modes, and writes `report-real.json` with these values for each photo: prices found, `mustFind` hits, noise hits, and prices with the correct currency. It saves a screenshot of each mode, live and on the photo.

## Failures to expect

| # | Photo | Failure | Rule |
|---|---|---|---|
| R1 | All | The tags use `¥` with no `円`. The network country is not JP or CN (the user tests at home, or the photo comes from the gallery). The currency is unclear, so no price converts. | Script context. Japanese kana (hiragana or katakana) in the frame make `¥` JPY. Han characters with no kana make `¥` CNY. The script comes before the network country, because the tag is stronger proof than the place. |
| R2 | Rolex, cameras | A bare number near marked prices (the tax-free price `961,000` under `¥ 1,057,100`) takes the default source currency (USD), not the currency of the shop. | Frame currency. When the user did not choose a source, the most frequent currency of the marked prices in the frame is the currency of the bare numbers in that frame. A source that the user chose stays first. |
| R3 | Fuji lens | Specs become prices: `F2.8` gives `2.8`. | A bare number with one decimal digit is not a price. A bare price needs two decimal digits, a thousands mark, or no decimal mark at all (lone token). Units (`mm`, `cm`, `g`) are already noise (parser rule). |
| R4 | Omega | The tray is turned about 60 degrees. | Measured: the OCR reads the printed lines at 60 degrees (`¥55.000`, `¥78.000`). The handwritten tags stay hard. No rotation step (YAGNI). |
| R5 | Cameras | About 45 tags. The photo shows 20 prices at most (`STILL_MAX`). | The photo shows 60 prices at most. Live mode keeps 12, ranked by certainty, size and center (Display rules). |
| R6 | Cameras | Megapixels `2430万画素` and barcodes `2120184261629`. | Noise. `万` follows the number, so it is not a lone token, and it has no currency mark. A barcode has too many digits for a price. No change. |
| R7 | Pokémon | The date `2025年10月号`. | Noise. `年` follows the number. No change. |
| R8 | Seiko | Glass reflections and blur. Some tags are cut. | Accepted. The user moves or uses the area read on the photo. |
| R9 | Rolex | Two prices on one label (tax-in and tax-free). Two patches on one label. | Accepted. They are two real prices. In Replace mode each patch covers only its own number. |

## Failures found in the OCR lines (measured before the code)

The first E2E run found 11 of 89 `mustFind` prices on the photo, and only 1 price as yen. The OCR lines (`ocr_lines_of_real_photos`, `report-real-ocr.json`) show why.

| # | OCR line | Failure | Rule |
|---|---|---|---|
| R10 | `V8,000`, `W10,000`, `Y52,800`, `K7.000` | The OCR reads `¥` as a Latin letter. The letter before the digits stops the number, so the price is lost. | Yen context: the script is JP or CN, or the network country is JP or CN, or the source is JPY or CNY. In a yen context, one of `Y V W K` (upper or lower case) just before a digit, and not after a letter or a digit, is `¥`. |
| R11 | `V4,000es`, `W2.000e`, `4.00OFrl` | Letters stick to the end of the number. The number is lost. | A number followed by a letter is kept only when it has a thousands group (`4,000`, `2.000`). A unit after it is still noise (`410g`). |
| R12 | `S47410 S40208` (a barcode) | The rule "S is $" makes dollar prices from a barcode. | In a yen context, `S` before a digit stays `S`. |
| R13 | `581. 000` | A space after the thousands mark splits the number. | A mark, one space and exactly three digits join into one number. |
| R14 | Cameras: 15 lines; Rolex: 6 lines | The tag text is 11 to 18 px high on a 2048 px photo. The OCR does not see it. | Tiles. On the photo, the app also reads 3 x 3 tiles (25% overlap, so a tag on a tile edge is whole in one tile), each scaled up like an area read (P5-5). Tile reads and the full read merge by box overlap. |
| R15 | `189,200.` with no mark, under a Japanese tag | A bare price gets the default source (USD). The top bar says USD. | Frame currency (R2), else the currency of the script country (R1). The top bar shows that currency with the caption "Detected" while no source is chosen. It never shows home. |
| R17 | An area read (P5-4) has only digits and no kana. | An area read takes the context (script, frame currency) of the whole photo. |
| R18 | The tile reads with the three models take 10 to 21 s (measured, 9 tiles). The user waits on "Reading price". | The tiles use the Latin model only (4 to 5 s). The yen context comes from the full read (R10). The tiles scale to 2400 px, where the OCR reads `¥` more often than at 1600 px. The photo shows the full read first. The tiles run after it, and the panel says "Looking for more prices…" until they end. Retake cancels them. |
| R19 | `450. 600`: the OCR reads `¥` as `4` before the digits. | Accepted. The app cannot tell `¥50,600` from `450,600`. The area read (P5-4) can read it again. |
| R20 | Cameras, Rolex: the full read at 2048 px finds no kana (the text is too small), and the tiles use the Latin model. No script, so `¥` and bare numbers get no yen. | The center tile is also read with all models, so the script comes from it. When the photo still has no script and no marked currency, the currency detected live before the shutter is used. |
| R21 | Nine 2400 px tiles at the same time take 31 s and much memory. | The tiles are read one after the other (measured 4 to 5 s). |
| R22 | Rolex: `16233` (a model number) alone on a line becomes a bare price. | In a frame with 3 or more marked prices, a lone bare number with no thousands mark and no decimals is not a price. |
| R23 | After the tiles, the photo prices go through the tracker 5 times on the main thread. With 500 or more reads this takes many seconds and the screen stops. | A photo has one read. Each detection becomes a price with the full stable count, with no tracker. This work runs off the main thread. |
| R24 | Fuji: a tile cuts `¥189,200` into `¥189,2`. The cut read has a mark, so it wins over the whole read, and the photo shows `1,06 €`. Rolex: `2,926,000` becomes `29,000`. | A tile line that touches an inner edge of its tile (within 2% of the tile size) is dropped. With 25% overlap the same text is whole in the next tile. |
| R25 | `¥52,80` (a cut `¥52,800`) becomes 52.80 yen. | A currency with no minor unit (JPY, KRW, VND...) never has decimals. Such a read is dropped. |
| R26 | Cameras live: one `S168. 900` becomes `$168.900`, and the top bar says "Detected USD". | A frame currency needs 2 marked prices or more. The script (R1) still decides with no marks. |
| R27 | Replace mode, cameras and Rolex photos: the price text is 6 to 10 dp high. 8 sp text does not fit, so the patch is an empty box over the price: worse than nothing. | A patch under 12 dp high is drawn as a dot. The original price stays visible. Zoom in (P5-2) and the patch shows. |
| R28 | Replace mode: the outline makes the patch look like a sticker on the tag. | No outline. The patch edges fade into the photo (a soft edge of 30% of the patch height). The selected patch on the photo has a small primary dot on its top end corner. |
| R29 | Replace mode: the conversion is longer than the original (`1.061,88 €` over `¥189,200`). The text shrinks until it cannot be read. | Amounts of 100 or more have no decimals (`≈` is an estimate). The patch grows wider, up to 2 times the price box, so the text has the size of the original price (60% of the patch height). Only then the text shrinks. |
| R30 | Fuji: the ring around `¥189,200` has white, red and black. The median of each channel is gray, so the patch is a dirty gray box. | The background is the most frequent color of the ring (each channel in 8 steps), as the mean of that group: the white of the tag. |
| R35 | Shelf photo at Low sensitivity: a tile reads `€4,2` (a cut `€4,25`). | A price with one decimal digit is a cut read, with or without a mark. It is dropped (R3 for all prices). |
| R16 | `2.8`, `35.2` | A spec or a cut price becomes a bare price (R3). | R3. |

## Results

The E2E report gives the numbers before and after the rules above. See the section "Measured" at the end of this file.

## Measured

`RealImagesE2ETest.real_shop_photos` on a Samsung SM-S928B. 89 `mustFind` prices in 6 photos. "Yen" is the number of prices read as JPY.

| Round | Rules added | Live: must-find | Photo: must-find | Photo: yen / found |
|---|---|---|---|---|
| Before | none | 6 / 89 | 11 / 89 | 1 / 27 |
| 1 | R1 to R3, R10 to R13, R15 | 15 / 89 | 22 / 89 | 81 / 82 |
| 2 | R14 tiles (all models, at the same time) | 15 / 89 | 68 / 89 | 60 / 170 |
| 3 | R20 to R22 (a photo reached the 30 s limit) | 6 / 89 | 51 / 89 | 14 / 124 |
| 4 | R17, R18 Latin tiles, R23 no tracker on the photo | 15 / 89 | 67 / 89 | 159 / 162 |
| 5 | R24 to R29 | 15 / 89 | 69 / 89 | 150 / 153 |

Photo times after round 4: first result in 1 to 2 s, tiles in 2 to 4.5 s more.

What the screenshots show (round 5):

- Replace mode is good where the price text is 12 dp or more on the screen (Fuji tag, Pokémon cells): the patch has the tag color, fades into it, and the conversion fits.
- Dense photos (cameras, Rolex) show the prices as dots until the user zooms in (R27). Cards mode is not usable there: the cards cover each other. Dot labels cover each other too.
- Live mode reads 15 of 89: the live frame has less detail than the photo and has no tiles. For dense shelves the photo is the tool.
- Handwritten tags (Omega) stay hard: 3 of 7.

## Follow-up (field feedback 10)

This list comes before the code.

| # | Failure | Rule |
|---|---|---|
| R31 | The camera still is scaled to 2048 px. Tag text on a dense shelf is 11 to 18 px, too small even in a scaled-up tile. | The still keeps its JPEG. A tile (and an area read, P5-4) is decoded from the JPEG at full resolution (`BitmapRegionDecoder`), turned like the screen, then read. A gallery photo or a debug image has no JPEG: the tile is scaled up from the 2048 px photo, as before. |
| R32 | A full-resolution tile maps back to the photo with the wrong place (rotation, center crop, sample size). | The photo box goes to the decoder in this order: undo the center crop, undo the turn (90, 180, 270), then multiply by the sample size. The OCR boxes come back with the scale of the region. |
| R33 | The decoder holds native memory after Retake. | Retake, a new photo and the end of the screen close it. |
| R34 | "Photo reading: Fast" must skip the tiles. | Fast: the full read only (1 to 2 s), no "Looking for more prices". Detailed (default): full read, then tiles. |
