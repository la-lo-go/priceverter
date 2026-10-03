# FX rates: failure list

This list comes BEFORE the code. Each item has a defined result. The E2E tests use this list.

Rule: `RatesRepository.load()` returns a failure only when the network, the cache, and the seed all fail.

Order of sources: NETWORK, then CACHE, then SEED.

| # | Failure | Result |
|---|---|---|
| 1 | Network is down | `fetch` throws. Use the cache, then the seed. |
| 2 | Connection or read timeout (10 s) | Same as 1. |
| 3 | HTTP error or status other than 200 | `fetch` throws. Frankfurter fails: try open.er-api. Both fail: same as 1. |
| 4 | Response is not valid JSON | Reject the text. Do not write the cache. Use the cache, then the seed. |
| 5 | JSON has a missing `rates` map | Reject. Same as 4. |
| 6 | A rate is missing, zero, negative, NaN, or infinite, or is not a number | Reject the full response. Do not keep a part of it. |
| 7 | Wrong base (not EUR) | Reject. |
| 8 | `rates` map is empty | Reject. |
| 9 | Cache file is missing | Use the seed. |
| 10 | Cache file is corrupted or truncated | Reject (same checks as 4 to 8). Use the seed. |
| 11 | Cache is very old (stale) | Still use it. `source` is CACHE. The UI shows the age from `ageMillis`. |
| 12 | Seed is missing from the assets (`seed()` returns null) | If network and cache failed too: `load()` returns a failure. |
| 13 | Seed is corrupted | Same as 12. |
| 14 | Unknown currency in `convert` | Return null. Never throw. |
| 15 | Same currency in `convert` | Return the amount without change. |
| 16 | Two `load()` calls at the same time | A mutex serializes them. The cache file has one writer at a time. |
| 17 | Process stops while the cache is written | Write to a temp file, then atomic rename. The old cache stays valid. A leftover temp file is overwritten at the next write. |
| 18 | Device clock goes backwards (`now` < `fetchedAtMillis`) | `ageMillis` never returns a negative value. It returns 0. |
| 19 | Cache write fails (disk full, no permission) | Ignore the error. Return the network rates anyway. |
| 20 | Amount is NaN or infinite in `convert` | The result follows the IEEE rules. The caller must not pass such values. |

## E2E coverage

| Scenario | Failures covered |
|---|---|
| Airplane mode, no cache | 1, 9, seed path |
| Airplane mode, with cache | 1, 11 |
| Injected `fetch` returns bad text | 4 to 8 |
| Injected corrupted cache file | 10 |
| Injected `seed` returns null and no cache | 12 |
| Injected clock before `fetchedAtMillis` | 18 |

## Refresh limit (added after user feedback)

The repository does not use the network when the cache is less than 12 hours old. The app then makes at most about two network calls each day.

| # | Failure | Rule |
|---|---|---|
| 21 | The cache age is exactly 12 hours. | The cache is stale. Try the network. |
| 22 | The device clock goes back, so the cache looks new for a long time. | `ageMillis` never returns a negative value, so the cache counts as fresh. The user can still see the age in Settings. Accepted risk. |
| 23 | The cache is fresh but the user changes the home currency. | Rates do not depend on the home currency, so no new call is needed. |
| 24 | The cache is fresh and the network is down. | No call is made. The cache is used. |

## General review (Opus review 4)

| # | Failure | Rule |
|---|---|---|
| 25 | Frankfurter has about 30 currencies (ECB list). TWD, VND, ARS and others had no rate, so no conversion. | Ask open.er-api first (about 160 currencies). Frankfurter is the fallback. The build seed uses the same order. |
| 26 | The rates load only when the process starts. An app left open for days never refreshes. | Load again each time the app comes to the front. The 12-hour rule stops extra network calls. |
| 27 | `convert` with the same currency failed when that currency had no rate. | The same currency returns the amount first. |
