package dev.lalogo.lensfx.parse

import java.math.BigDecimal
import java.text.Normalizer
import java.util.Currency
import java.util.Locale

/**
 * [script] is the country of the script of the frame (JP for kana, CN for Han with no kana), from [scriptCountry] (docs/REAL-IMAGES.md R1).
 * [marked] is true when the frame has 3 or more prices with a currency mark: then a lone bare number is not a price (R22).
 * [chosen] is true when the user fixed [sourceCurrency]: every price takes it, whatever the mark, script or country.
 */
data class ParseContext(val country: String? = null, val sourceCurrency: String? = null, val script: String? = null, val marked: Boolean = false, val chosen: Boolean = false)

data class PriceCandidate(
    val amount: BigDecimal,
    val currency: String?,
    val ambiguous: Boolean,
    val raw: String,
    val certainty: Float,
)

private const val LONE_DIGITS = 6
/** Symbols and words with one currency (failure 39). "¥" is handled apart (CNY or JPY). Ambiguous ones ("kr", "Rs") are not here (failure 41). */
private val SYMBOLS = mapOf(
    "R$" to "BRL", "HK$" to "HKD", "NT$" to "TWD", "S$" to "SGD", "A$" to "AUD", "C$" to "CAD", "US$" to "USD",
    "€" to "EUR", "$" to "USD", "£" to "GBP", "₩" to "KRW", "฿" to "THB", "₹" to "INR", "₫" to "VND", "₱" to "PHP", "₺" to "TRY",
    "₪" to "ILS", "₴" to "UAH", "₽" to "RUB", "zł" to "PLN", "Kč" to "CZK", "Rp" to "IDR", "RM" to "MYR",
    "元" to "CNY", "块" to "CNY", "円" to "JPY", "원" to "KRW", "RMB" to "CNY",
)

/** Travel ISO codes that are a mark next to a number. Not all ISO codes: "TOP 10" or "ALL 50%" must stay noise (failure 40). */
private val CODES = listOf(
    "CNY", "EUR", "JPY", "USD", "GBP", "KRW", "THB", "VND", "TWD", "HKD", "SGD", "MYR", "IDR", "PHP", "INR", "AUD", "NZD", "CAD", "CHF",
    "SEK", "NOK", "DKK", "ISK", "PLN", "CZK", "HUF", "TRY", "MXN", "BRL", "ARS", "CLP", "COP", "PEN", "ZAR", "AED", "ILS", "EGP", "MAD",
)

/** Longer marks first, so "R$" wins over "$" and "HK$" over "$". */
private val MARK = (SYMBOLS.keys + CODES + "¥").sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
/** OCR reads "$" as "S" (failure 35): an upper-case S not after a letter, just before a digit. */
private val DOLLAR_AS_S = Regex("(?<![A-Za-z])S(?=\\d)")

/** Thousands mark as a space ("1 299,00") or an apostrophe ("1'299.00") (failures 36, 37). The first group has 1 to 3 digits; the next has exactly 3. */
private val SPACE_GROUP = Regex("(?<![\\d.,])(\\d{1,3})[ '’](?=\\d{3}(?:[.,]\\d{1,2})?(?![\\d.,]))")

/** A number. When a letter follows it, [parseLine] keeps it only with a thousands group (docs/REAL-IMAGES.md R11). */
private val NUM = Regex("(?<![A-Za-z0-9.,])[\\dOolIS][\\dOolIS.,]*+")
private val GROUPED = Regex("\\d{1,3}(?:[.,]\\d{3})+")
/** OCR reads "¥" as a Latin letter in a yen context: "V8,000", "W10,000", "Y52,800", "K7.000" (R10). */
private val YEN_GLYPH = Regex("(?<![A-Za-z0-9])[YVWKvwy](?=\\d)")
/** "581. 000": a space after the thousands mark (R13). */
private val MARK_SPACE = Regex("(\\d)([.,]) (\\d{3})(?!\\d)")
private val KANA = Regex("[\\u3040-\\u30FF]")
private val HAN = Regex("[\\u4E00-\\u9FFF]")
private val PRE = Regex("(?<![A-Za-z])($MARK)(?![A-Za-z])\\s*$", RegexOption.IGNORE_CASE)
private val POST = Regex("^\\s*($MARK)(?![A-Za-z])", RegexOption.IGNORE_CASE)
private val UNIT = Regex("^\\s*(?:%|[x×]|kg|g|mg|ml|l|cl|oz|lb|cm|mm|m|in|pcs|pc)(?![A-Za-z])", RegexOption.IGNORE_CASE)
private val NOISE_PRE = Regex("(?:(?<![A-Za-z])(?:no|nr)\\.?|#|(?<![A-Za-z])[x×])\\s*$", RegexOption.IGNORE_CASE)
private val SEP = Regex("[.,]")
private val FIX = mapOf('O' to '0', 'o' to '0', 'l' to '1', 'I' to '1', 'S' to '5')
private val COUNTRY_YEN = mapOf("CN" to "CNY", "JP" to "JPY")

/** Kana in any text is JP; Han with no kana is CN; else null (R1). */
fun scriptCountry(texts: List<String>): String? = when {
    texts.any(KANA::containsMatchIn) -> "JP"
    texts.any(HAN::containsMatchIn) -> "CN"
    else -> null
}

/** A fixed source decides alone. Else the script, the network country or the source says that "¥" is the likely mark (R10, R12). */
private fun ParseContext.yenContext() = if (chosen) sourceCurrency?.uppercase() in COUNTRY_YEN.values else listOfNotNull(script, country?.uppercase()).any { it in COUNTRY_YEN } || sourceCurrency?.uppercase() in COUNTRY_YEN.values

/** NFKC, joined thousands, then the glyph fix: "¥" from a letter in a yen context, else "$" from "S" (failure 35, R10, R12, R13). */
private fun normalize(text: String, ctx: ParseContext): String {
    val t = Normalizer.normalize(text, Normalizer.Form.NFKC).replace(MARK_SPACE, "$1$2$3")
    return (if (ctx.yenContext()) t.replace(YEN_GLYPH, "¥") else t.replace(DOLLAR_AS_S) { "\$" }).replace(SPACE_GROUP, "$1")
}

private fun String.fixed() = map { c -> FIX[c] ?: c }.joinToString("")

private fun Char.latin() = this in 'A'..'Z' || this in 'a'..'z'

fun parsePrices(lines: List<String>, ctx: ParseContext = ParseContext()): List<PriceCandidate> =
    lines.flatMap { parseLine(normalize(it, ctx), ctx) }
        .map { if (ctx.chosen) it.copy(currency = ctx.sourceCurrency, ambiguous = false) else it }
        .let { all -> all.filterNot { it.currency == null && all.any { m -> m.currency != null && m.amount.compareTo(it.amount) == 0 } } }
        // One decimal digit is a cut read ("€4,2" of "€4,25", R35). A currency with no minor unit never has decimals: "¥52,80" is a cut "¥52,800" (R25).
        .filterNot { it.amount.scale() == 1 }
        .filterNot { c -> c.amount.stripTrailingZeros().scale() > 0 && c.currency?.let { runCatching { Currency.getInstance(it).defaultFractionDigits }.getOrNull() } == 0 }

private fun parseLine(line: String, ctx: ParseContext): List<PriceCandidate> {
    val nums = NUM.findAll(line).map { it.range.first to it.value.trimEnd('.', ',') }
        .filter { (start, tok) -> line.getOrNull(start + tok.length)?.latin() != true || GROUPED.matches(tok.fixed()) }.toList()
    return nums.mapIndexedNotNull { i, (start, tok) ->
        val end = start + tok.length
        val before = line.substring(if (i == 0) 0 else nums[i - 1].let { it.first + it.second.length }, start)
        val after = line.substring(end, nums.getOrNull(i + 1)?.first ?: line.length)
        candidate(line, tok, before, after, ctx)
    }
}

private fun candidate(line: String, tok: String, before: String, after: String, ctx: ParseContext): PriceCandidate? {
    val amount = amountOf(tok, before, after) ?: return null
    val pre = PRE.find(before)
    val post = POST.find(after)
    val raw = pre?.let { before.substring(it.range.first) + tok } ?: post?.let { tok + after.substring(0, it.range.last + 1) } ?: tok
    val mark = (pre ?: post)?.groupValues?.get(1)?.uppercase()
    return when {
        mark == null -> bare(amount, tok, raw, line, ctx)
        mark == "¥" -> yen(line, ctx).let { (cur, amb, cert) -> PriceCandidate(amount, cur, amb, raw, cert) }
        else -> PriceCandidate(amount, SYMBOLS.entries.firstOrNull { it.key.equals(mark, ignoreCase = true) }?.value ?: mark, false, raw, 1f)
    }
}

/** Currency of a country (ISO alpha-2), or null. */
fun currencyOfCountry(country: String?): String? = country?.let { runCatching { Currency.getInstance(Locale.Builder().setRegion(it).build()).currencyCode }.getOrNull() }

/**
 * Bare number: two decimals, a thousands mark, or the only token of the line with at most 6 digits. One decimal digit ("2.8") is never a
 * bare price (R3). The currency is the source currency, else the currency of the network country (failure 38), else null.
 */
private fun bare(amount: BigDecimal, tok: String, raw: String, line: String, ctx: ParseContext) =
    amount.takeIf { it.scale() != 1 && (it.scale() == 2 || SEP.containsMatchIn(tok) || (!ctx.marked && line.trim() == tok && tok.length <= LONE_DIGITS)) }
        ?.let { PriceCandidate(it, ctx.sourceCurrency ?: currencyOfCountry(ctx.country), true, raw, 0.3f) }

private fun amountOf(tok: String, before: String, after: String) =
    tok.takeIf { t -> t.any { it.isDigit() } && !UNIT.containsMatchIn(after) && !NOISE_PRE.containsMatchIn(before) }?.let { parseAmount(it.fixed()) }

private fun yen(line: String, ctx: ParseContext): Triple<String?, Boolean, Float> {
    // The script of the tag comes before the network country (R1).
    val inferred = listOfNotNull(ctx.script, ctx.country?.uppercase()).firstNotNullOfOrNull { COUNTRY_YEN[it] } ?: ctx.sourceCurrency?.uppercase()?.takeIf { it in COUNTRY_YEN.values }
    return when {
        line.any { it == '元' || it == '块' } -> Triple("CNY", false, 1f)
        '円' in line -> Triple("JPY", false, 1f)
        else -> Triple(inferred, true, if (inferred == null) 0.3f else 0.6f)
    }
}

private fun parseAmount(s: String): BigDecimal? {
    val parts = s.split(SEP)
    val seps = s.filter { it == '.' || it == ',' }
    val dec = parts.size > 1 && parts.last().length in 1..2
    val ints = if (dec) parts.dropLast(1) else parts
    val groupSeps = if (dec) seps.dropLast(1) else seps
    val valid = validGroups(ints) && groupSeps.toSet().size <= 1 && !(dec && seps.last() in groupSeps)
    return if (valid) BigDecimal(ints.joinToString("") + if (dec) "." + parts.last() else "") else null
}

private fun validGroups(ints: List<String>) =
    ints.drop(1).all { it.length == 3 } && ints[0].length in 1..(if (ints.size > 1) 3 else 9)
