# Currency picker: failure list

This list comes BEFORE the code. Each item has a defined result. The E2E tests use this list.

API: `CurrencyPicker(selected, options, allowAuto, onSelect, onDismiss)`, `currencyLabel(code)`, `filterCurrencies(options, query)`.

| # | Failure | Result |
|---|---|---|
| 1 | `options` is empty. | The list shows only the `Auto` item (when `allowAuto` is true). Otherwise the list shows the text "No currency found". |
| 2 | The search has no match. | The list shows the text "No currency found". The search field stays active. |
| 3 | The user searches by code (`cny`). | `filterCurrencies` matches the code. |
| 4 | The user searches by name (`yuan`). | `filterCurrencies` matches the name from `java.util.Currency`. |
| 5 | The user searches by symbol (`€`). | `filterCurrencies` matches the symbol. |
| 6 | The case is different (`CnY`) or the text has accents (`peso mexicano`, `Yén`). | `filterCurrencies` removes case and accents from the query and from the data before it compares. |
| 7 | The device locale is not English. | The name comes from `Currency.displayName` in the default locale. The label follows the device locale. |
| 8 | A code is not known to `java.util.Currency` (example: `XXZ`, `XBT`, lowercase). | `currencyLabel` returns the code. `filterCurrencies` matches the code only. No crash. |
| 9 | The query is empty or has only spaces. | `filterCurrencies` returns all options with the same order. |
| 10 | The list has more than 150 items. | The list uses `LazyColumn`. Only the visible items compose. |
| 11 | The screen rotates. | The query uses `rememberSaveable`. The query stays. The sheet stays open because the caller keeps the state. |
| 12 | The user presses Back, taps outside the sheet, or swipes it down. | `onDismiss` is called one time. `onSelect` is not called. |
| 13 | The selected item is far down the list. | The list opens scrolled to the selected item. |
| 14 | `selected` is not in `options`. | No item has the mark. No crash. |
| 15 | `allowAuto` is true and `selected` is null. | The `Auto` item has the mark. |
| 16 | `allowAuto` is false and `selected` is null. | No item has the mark. |
| 17 | The user taps `Auto`. | `onSelect(null)` is called, then the picker closes by the caller. |
| 18 | The query is not empty. | The `Auto` item is hidden. `Auto` is not a currency and does not match a search. |
| 19 | TalkBack reads an item. | The item reads the label, and "selected" when it has the mark. The mark has no own description. |
| 20 | `options` has duplicate codes. | The list shows each code one time. The key of the item is the code. |
