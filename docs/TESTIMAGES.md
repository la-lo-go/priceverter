# Test images for price tag scans

## Purpose
This set feeds static images to the analyzer in the debug build. E2E tests use it to check the parser and the currency detector. It has no real photos. A script draws all images.

## Files
| Item | Path |
|---|---|
| Images (PNG, 1080x1920) | `app/src/debug/assets/testimages/` |
| Expected values | `app/src/debug/assets/testimages/manifest.json` |
| Generator script | `tools/gen_testimages.py` |

The images are in the debug source set only. The release build does not include them.

## How to make the images again
1. Install Python 3 and Pillow.
2. Run `python tools/gen_testimages.py` from the project folder.

The script uses fixed random seeds. Each run makes the same images and the same `manifest.json`. The script uses Windows fonts (`msyh`, `YuGoth`, `arial`, `georgia`, `trebuc`, `cour`). Run it on Windows.

Each image shows one label on a shelf-like background. The label has a small perspective change, a small rotation, a shadow, a light blur and sensor noise.

## Manifest fields
| Field | Meaning |
|---|---|
| `file` | Image file name. |
| `expectedCurrency` | `CNY`, `JPY`, `EUR`, or `null`. `null` means no currency can be known from the image. |
| `expectedAmount` | Number on the tag as a plain number, or `null` when the image has no price. |
| `ambiguous` | `true` when the label alone does not decide the currency. The parser must use the country or the settings, or lower the confidence. |

The field `note` gives a short reason. A test must not use it.

For an ambiguous image with a known `expectedCurrency`, the tag is a real CNY or JPY tag. The label has a `¥` sign and local text, but no currency word. The correct result needs the country context. For an ambiguous image with `expectedCurrency` `null`, no context exists. The parser must show the doubt.

## Image list
| File | Label text | Currency | Amount | Ambiguous |
|---|---|---|---|---|
| `01_cn_yuan_128.png` | `¥128.00` (red, Chinese text) | CNY | 128 | yes |
| `02_cn_yuan_word.png` | `128元` (yellow) | CNY | 128 | no |
| `03_cn_fullwidth_1299.png` | `￥1,299` (white, full-width sign) | CNY | 1299 | yes |
| `04_jp_yen_1980.png` | `¥1,980` (yellow, Japanese text) | JPY | 1980 | yes |
| `05_jp_en_1980.png` | `1980円` (white) | JPY | 1980 | no |
| `06_jp_yen_12800.png` | `¥12,800` (red, Japanese text) | JPY | 12800 | yes |
| `07_eu_499.png` | `€4,99` (yellow) | EUR | 4.99 | no |
| `08_eu_1250.png` | `12,50 €` (white) | EUR | 12.5 | no |
| `09_eu_1299.png` | `1.299,00 €` (red) | EUR | 1299 | no |
| `10_amb_yen_500.png` | `¥500` (no other text) | null | 500 | yes |
| `11_neg_phone.png` | `+86 138 0013 8000` | null | null | no |
| `12_neg_date.png` | `2026-10-03` | null | null | no |
| `13_neg_barcode.png` | Barcode and `5901234123457` | null | null | no |
| `14_neg_weight.png` | `500g` | null | null | no |

## Ways the set can fail
This list comes first, as the project rules require. The script handles each item.
1. A font file is missing on the PC. The script stops with an error. It does not use a fallback font. A fallback font could draw empty boxes for Chinese or Japanese text.
2. The output folder does not exist. The script makes it.
3. Pillow is missing. The script stops at the import.
4. The images change between runs. The script uses fixed seeds to prevent this.
5. The text is too small or too blurry for OCR. The main text is large, and the script makes it smaller only to fit the label. The blur is small.
6. A negative image looks like a price to a human. The negative images have no currency sign and no currency word. Digit groups are phone, date, barcode and weight formats.
7. The manifest and the images do not match. The script writes both from the same list in one run.

## Known limits
- The images are synthetic. They do not test glare, motion blur or curved labels.
- The ambiguous images need country context. Milestone 3 must define how the E2E test sets the country.
