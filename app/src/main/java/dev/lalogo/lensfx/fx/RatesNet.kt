package dev.lalogo.lensfx.fx

import java.net.HttpURLConnection
import java.net.URL

/** open.er-api first: about 160 currencies. Frankfurter (ECB, about 30) is the fallback (FX-FAILURES 25). */
private val URLS = listOf("https://open.er-api.com/v6/latest/EUR", "https://api.frankfurter.dev/v1/latest?base=EUR")
private const val TIMEOUT_MS = 10_000

private fun get(url: String): String = (URL(url).openConnection() as HttpURLConnection).run {
    connectTimeout = TIMEOUT_MS
    readTimeout = TIMEOUT_MS
    try {
        check(responseCode == HttpURLConnection.HTTP_OK) { "HTTP $responseCode" }
        inputStream.bufferedReader().use { it.readText() }
    } finally {
        disconnect()
    }
}

/** Blocking. Returns the first response that parses as valid rates (open.er-api, then Frankfurter). Throws when all fail. */
fun fetchRatesJson(): String = URLS.firstNotNullOfOrNull { runCatching { get(it) }.getOrNull()?.takeIf { t -> parseRates(t, RatesSource.NETWORK, 0) != null } }
    ?: error("No rates provider answered")
