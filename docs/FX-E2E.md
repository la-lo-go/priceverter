# Exchange rates: E2E scenarios

## Purpose
This list comes before the test code, as the project rules require. Each scenario gives one failure (or the normal case), how the test injects it, and the result we must get. The failure list of the rates code is in `docs/FX-FAILURES.md`.

## Method
- Test class: `app/src/androidTest/java/dev/lalogo/lensfx/FxE2ETest.kt`.
- The test calls `RatesRepository` directly. It uses a new cache file in the app cache folder for each scenario.
- A fake `fetch` and a fake `now` inject the failures in scenarios 1 to 7 (including 3b). The fake `now` is a variable that the test moves forward.
- Scenarios 8 and 9 use the DEFAULT `fetch` (real network).
- A mismatch does not fail the test. The test fails only if a scenario gives no result.

## Scenarios
| # | Name | Injection | Required result |
|---|---|---|---|
| 1 | network_ok | Fake `fetch` returns valid JSON. Empty cache. | `source` is NETWORK. The cache file exists. |
| 2 | fetch_throws_uses_cache | Load once with a good fetch. Then `fetch` throws. The fake clock moves forward 1 hour, then 3 hours. | `source` is CACHE. `ageMillis` grows with the fake clock. |
| 3 | bad_json_uses_cache | Load once with a good fetch. The fake clock moves 13 hours forward (the cache is stale). Then `fetch` returns text that is not valid rates JSON. | `source` is CACHE. The cache file is not damaged. |
| 3b | fresh_cache_skips_network | Load once with a good fetch. Then load again with a `fetch` that counts calls. The fake clock stays at 0, then moves 13 hours forward. | While the cache is younger than 12 hours: `source` is CACHE and `fetch` is not called. After 13 hours: `source` is NETWORK and `fetch` is called once. |
| 4 | no_cache_uses_seed | No cache file. `fetch` throws. The seed is the real `rates-seed.json` asset of the app (read with the target context). | `source` is SEED. |
| 5 | no_cache_no_seed | No cache file. The seed gives `null`. `fetch` throws. | The result is a failure. |
| 6 | corrupt_cache_uses_seed | The cache file has broken text. `fetch` throws. The seed is the real asset. | `source` is SEED. |
| 7 | convert_sanity | Rates from scenario 1 and from the seed asset. | CNY to EUR and JPY to EUR give a result in a sane range. An unknown currency gives `null`. |
| 8 | airplane_mode | Real airplane mode on the emulator. DEFAULT `fetch`. A cache exists from a fake load, or the seed is used. | `source` is CACHE or SEED, never NETWORK. The test turns airplane mode off in a `finally` block. |
| 9 | real_network | Default `fetch`. Airplane mode off. Skip, and record status `skipped`, if the emulator has no internet. | The old cache is 13 hours old, so the first load gives NETWORK. A second load gives the same fresh rates with no new network call (12-hour rule). |

## Sane ranges for scenario 7
The test does not compare to exact market rates. It checks that 100 CNY is 5 to 30 EUR and 10000 JPY is 30 to 200 EUR.

## Artifact
- File: `report-fx.json`. It has `summary`, `passed`, `total` and `results`. Each result has `name`, `status` (`pass`, `fail`, `skipped`) and `detail`.
- On the device: `/data/local/tmp/lensfx-e2e-fx`. The script `scripts/e2e.ps1` pulls this folder to `e2e-artifacts/<time>/`.
- This folder name is not the same as the folder names of the other E2E tests. So no test deletes the files of another test.

## Airplane mode
- The test sends `cmd connectivity airplane-mode enable` with UiAutomator. If the command fails, the test uses `settings put global airplane_mode_on 1` and the broadcast `android.intent.action.AIRPLANE_MODE`.
- The test waits until the network is gone (a short real connect to the rates host fails).
- The `finally` block always disables airplane mode and waits for the network.
