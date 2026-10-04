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

## No Auto, suggestions and flags (Opus review 4)

This list comes before the code.

| # | Failure | Rule |
|---|---|---|
| A1 | "Auto" did not say which currency the app used. | There is no Auto row. The bar and the settings always show one real currency. When the user did not choose one, it is the currency of the network country, and the settings row says "from your location (country)". |
| A2 | Without a network country (Wi-Fi only, no SIM) there is no location currency. | Use the home currency. The bar then shows the same code on both sides, so the user sees that a choice is needed. |
| A3 | The user flies to a new country. The old source currency stays and bare numbers convert wrong. | When the network country changes, the chosen source is cleared, so the new location currency is used. A notice shows the new currency for 4 seconds. No notice on the first start. |
| A4 | The user searches by country name ("Japón", "Vietnam"). | The search also matches the country name of the code (first two letters), in the device language. |
| A5 | A code with no country (XAU, XDR, XOF) has no flag. | Show no flag. EUR shows the EU flag. |
| A6 | A long list makes the common currencies hard to find. | A "Suggested" group comes first when the search is empty: location currency, home currency, current choice. |

## Home row (field feedback 5)

This list comes before the code.

| # | Failure | Rule |
|---|---|---|
| H5-1 | The picker has no "Auto" row. The user does not see which row is the home currency set in Settings. | The home currency is the first suggested row, with the word "Home" in its text. It is the same code as in Settings. |
| H5-2 | The user picks the home currency as the source. | It is accepted. The price and the conversion are the same value. |
| H5-3 | The search is not empty. | The suggested rows hide. The home row in the full list keeps the word "Home". |
| H5-4 | The user does not see which row is the location currency. | The location row says "Location". A row that is home and location says "Home". |
