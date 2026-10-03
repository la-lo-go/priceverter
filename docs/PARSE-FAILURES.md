# Price parser: ways it can fail

## Purpose
This list comes before the code, as the project rules require. Each item gives the failure, the result we must get, and the handling in `parse/PriceParser.kt`. The parser is pure Kotlin. It has no Android classes.

## API
`parsePrices(lines, ctx)` takes OCR text lines and a `ParseContext` (`country`, `sourceCurrency`). It returns a list of `PriceCandidate` (`amount`, `currency`, `ambiguous`, `raw`, `certainty`).

Certainty values: explicit symbol, word or code = 1.0. Currency from context = 0.6. Ambiguous or unknown = 0.3.

## Failure list
| # | Failure | Example | Required result |
|---|---|---|---|
| 1 | Thousands mark and decimal mark are swapped | `1.299,00` and `1,299.00` | Both give 1299.00. |
| 2 | One separator with 3 digits after it | `1.299`, `1,299` | Thousands mark. Amount is 1299. |
| 3 | One separator with 1 or 2 digits after it | `4,99`, `12.5` | Decimal mark. |
| 4 | Bad digit groups | `1.2.3`, `03.10.2026` | No candidate. |
| 5 | Same mark used as thousands and decimal | `1,299,00` | No candidate. |
| 6 | OCR reads a digit as a letter | `1O0`, `l28`, `S00` | Letters O, l, I, S become 0, 1, 1, 5 only inside a numeric token. A token with no real digit is not a number. |
| 7 | Letter fix changes a normal word | `Sale`, `Is`, `Item` | Words stay words. A numeric token cannot touch other letters. |
| 8 | `¥` is CNY or JPY | `¥500` | See rules 9 to 12. |
| 9 | Word `元` or `块` in the same line | `¥128 元` | CNY. `ambiguous` is false. |
| 10 | Word `円` in the same line | `¥1980 円` | JPY. `ambiguous` is false. |
| 11 | `¥` with no word, country or source currency is known | `¥500` | `currency` is null. `ambiguous` is true. Certainty 0.3. |
| 12 | `¥` with no word, but context is known | `¥128`, country CN | Currency from `country` (CN is CNY, JP is JPY), then from `sourceCurrency` (only CNY or JPY). `ambiguous` stays true, as in the test image manifest. Certainty 0.6. |
| 13 | Currency word without symbol | `128元`, `1980円`, `5000원` | CNY, JPY, KRW. Not ambiguous. |
| 14 | Currency code | `CNY 50`, `RMB 50`, `50 EUR` | Code gives the currency. `RMB` is CNY. Code cannot touch other letters (`EUROPE` is not a code). |
| 15 | Symbol before or after the number | `€4,99`, `12,50 €` | Both work. A symbol before the number wins over a symbol after it. |
| 16 | Full-width characters | `￥1,299`, `１２８` | Normalize with NFKC first. `￥` becomes `¥`. Full-width digits become ASCII digits. |
| 17 | Phone number | `+86 138 0013 8000` | No candidate. Digit groups have no currency mark. |
| 18 | Date | `2026-10-03`, `03.10.2026` | No candidate (no mark, bad groups). |
| 19 | Barcode | `5901234123457` | No candidate. Integer part is limited to 9 digits. |
| 20 | Weight or volume | `500g`, `1.5 kg`, `250 ml` | No candidate. A unit after the number rejects it. |
| 21 | Bare number with no currency mark | `12.50`, `1,299` | See the section Looser filters and dots mode (rule 35). Currency is `sourceCurrency`, or null. `ambiguous` is true. Certainty 0.3. |
| 22 | Empty list, empty line or blank line | `""` | Empty result. No exception. |
| 23 | Huge number | `¥99999999999999` | No candidate (more than 9 integer digits). |
| 24 | Many prices in one line | `¥500 ¥600` | One candidate for each number. |
| 25 | Trailing punctuation | `¥500.` | The final dot is not part of the number. |
| 26 | Country code in lower case or unknown | `cn`, `XX` | Case is ignored. An unknown country gives no currency. |
| 27 | Currency mark far from the number | `Total: € ... 5` | The mark must touch the number (only spaces between). Otherwise no mark. |
| 28 | Percent | `50%`, `Save 50% off` | No candidate. A `%` after the number rejects it. |
| 29 | Multiplier or quantity | `2x`, `x2`, `3 ×`, `12 pcs` | No candidate. A suffix `x`, `×`, `pc` or `pcs`, or a prefix `x` or `×`, rejects the number. |
| 30 | Size | `10 cm`, `3.5 mm`, `2 m`, `5 in` | No candidate. A length unit after the number rejects it (in addition to rule 20). |
| 31 | Model or item number | `No. 12`, `#12`, `Nr 7`, `ZX-500` | No candidate. A prefix `No.`, `Nr` or `#` rejects the number. A bare integer such as `500` among other tokens has no mark, so rule 21 rejects it. |
| 32 | Many numbers on a shelf | 30 tags in one frame | The parser keeps all marked prices. The display filter (`tracking/Display.kt`) shows 3 at most. See `TRACKING-FAILURES.md`. |
| 33 | Real price smaller than a decoy number | `¥128` small, `1,299` large with no mark | Only the number with a mark is sure. The decoy has no mark, so it has certainty 0.3 and ranks lower. |
| 34 | Tie between two candidates | `¥500` and `¥500` | The parser keeps both. The display filter breaks the tie with the stable order of the input. |

## Test image expectations
| File | Line | Result |
|---|---|---|
| `01_cn_yuan_128` | `¥128.00` | 128, CNY with country CN, ambiguous true. |
| `02_cn_yuan_word` | `128元` | 128, CNY, ambiguous false. |
| `03_cn_fullwidth_1299` | `￥1,299` | 1299, CNY with country CN, ambiguous true. |
| `04_jp_yen_1980` | `¥1,980` | 1980, JPY with country JP, ambiguous true. |
| `05_jp_en_1980` | `1980円` | 1980, JPY, ambiguous false. |
| `06_jp_yen_12800` | `¥12,800` | 12800, JPY with country JP, ambiguous true. |
| `07_eu_499` | `€4,99` | 4.99, EUR. |
| `08_eu_1250` | `12,50 €` | 12.50, EUR. |
| `09_eu_1299` | `1.299,00 €` | 1299.00, EUR. |
| `10_amb_yen_500` | `¥500` | 500, currency null, ambiguous true. |
| `11` to `14` | phone, date, barcode, weight | No candidate. |

## Known limits
- `$` always gives USD. The parser does not tell USD from other dollar currencies.
- A bare decimal number may be a non-price (example: a version number), even with `sourceCurrency` set. Certainty 0.3 lets the UI dim it.
- Thousands rule: `1.299` is always 1299, never 1.299.
- A symbol between two numbers in `128 ¥200` is taken by the first number as a suffix only if the second number has no own symbol before it. The second number wins when it has a symbol.

## Looser filters and dots mode
Rule 21 is now looser. A bare number with no currency mark is a candidate when one of these is true: it has a decimal part of 1 or 2 digits, it has a thousands mark, or it is the only token of its OCR line and has 1 to 6 digits. The currency is `sourceCurrency`. If `sourceCurrency` is null, the currency is null, `ambiguous` is true and the certainty is 0.3. The rules 17 to 20, 23, 28 to 31 stay valid.

| # | Failure | Example | Required result |
|---|---|---|---|
| 35 | Bare number with unknown currency. | `12.50`, `1,299`, a lone `88`, `4.99`, `sourceCurrency` null | Candidate. Currency null. `ambiguous` true. Certainty 0.3. The screen shows `raw ?`. A tap opens the currency picker. |
| 36 | Lone integer that is not a price. | `Aisle 7` (two tokens), `2026` alone | `Aisle 7` gives no candidate (two tokens in the line). A lone `2026` is a candidate with certainty 0.3. The rank puts it low. The user can ignore it. |
| 37 | Lone integer with more than 6 digits. | `1234567`, `5901234123457` | No candidate (more than 6 digits for a lone integer, more than 9 for any number). |
| 38 | Lone integer with a unit, percent, multiplier or prefix. | `88%`, `88 g`, `No. 88`, `x88` | No candidate. The noise rules run first. |
| 39 | Bare number inside a phone number or date. | `+86 138 0013 8000`, `03.10.2026` | No candidate. Bad groups or many tokens in the line. |
| 40 | Lone integer with a leading zero. | `007` | Candidate 7. The user can ignore it (certainty 0.3). |

## OCR reads "$" as "S" (Opus review)

| # | Failure found on the phone | Rule |
|---|---|---|
| 35 | OCR read the handwritten "$8000,00" as "S8o00,0". The S became the digit 5, so the price was 58000 (ten times too big, with the source currency). | An upper-case S that is not after a letter and is just before a digit is the symbol "$". |
