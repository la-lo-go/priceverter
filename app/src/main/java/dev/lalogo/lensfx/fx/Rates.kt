package dev.lalogo.lensfx.fx

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

enum class RatesSource { NETWORK, CACHE, SEED }

data class Rates(
    val base: String,
    val date: String,
    val fetchedAtMillis: Long,
    val rates: Map<String, Double>,
    val source: RatesSource,
)

fun Rates.convert(amount: Double, from: String, to: String): Double? {
    if (from == to) return amount
    val f = rates[from] ?: return null
    val t = rates[to] ?: return null
    return amount / f * t
}

fun Rates.ageMillis(nowMillis: Long): Long = (nowMillis - fetchedAtMillis).coerceAtLeast(0)

internal const val BASE = "EUR"

/** Writes the cache format. Seed and cache use this format. */
internal fun Rates.toJson(): String = buildJsonObject {
    put("base", JsonPrimitive(base))
    put("date", JsonPrimitive(date))
    put("fetchedAtMillis", JsonPrimitive(fetchedAtMillis))
    put("rates", JsonObject(rates.mapValues { JsonPrimitive(it.value) }))
}.toString()

/**
 * Reads the cache format and both provider formats. Returns null when any check fails (see docs/FX-FAILURES.md 4 to 8).
 * The text has `fetchedAtMillis`, or the caller gives `fallbackFetchedAt`.
 */
internal fun parseRates(text: String, source: RatesSource, fallbackFetchedAt: Long): Rates? = runCatching {
    val o = Json.parseToJsonElement(text).jsonObject
    val rates = o.getValue("rates").jsonObject.mapValues { it.value.jsonPrimitive.double }
    val date = o["date"]?.jsonPrimitive?.content
        ?: ZonedDateTime.parse(o.getValue("time_last_update_utc").jsonPrimitive.content, DateTimeFormatter.RFC_1123_DATE_TIME).toLocalDate().toString()
    require((o["base"] ?: o["base_code"])?.jsonPrimitive?.content.let { it == null || it == BASE })
    require(rates.isNotEmpty() && rates.values.all { it.isFinite() && it > 0 })
    Rates(BASE, LocalDate.parse(date).toString(), o["fetchedAtMillis"]?.jsonPrimitive?.long ?: fallbackFetchedAt, rates + (BASE to 1.0), source)
}.getOrNull()
