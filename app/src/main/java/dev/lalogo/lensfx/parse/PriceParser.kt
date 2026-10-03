package dev.lalogo.lensfx.parse

import java.math.BigDecimal
import java.text.Normalizer
import java.util.Currency
import java.util.Locale

data class ParseContext(val country: String? = null, val sourceCurrency: String? = null)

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

private val NUM = Regex("(?<![A-Za-z0-9.,])[\\dOolIS][\\dOolIS.,]*+(?![A-Za-z])")
private val PRE = Regex("(?<![A-Za-z])($MARK)(?![A-Za-z])\\s*$", RegexOption.IGNORE_CASE)
private val POST = Regex("^\\s*($MARK)(?![A-Za-z])", RegexOption.IGNORE_CASE)
private val UNIT = Regex("^\\s*(?:%|[x×]|kg|g|mg|ml|l|cl|oz|lb|cm|mm|m|in|pcs|pc)(?![A-Za-z])", RegexOption.IGNORE_CASE)
private val NOISE_PRE = Regex("(?:(?<![A-Za-z])(?:no|nr)\\.?|#|(?<![A-Za-z])[x×])\\s*$", RegexOption.IGNORE_CASE)
private val SEP = Regex("[.,]")
private val FIX = mapOf('O' to '0', 'o' to '0', 'l' to '1', 'I' to '1', 'S' to '5')
private val COUNTRY_YEN = mapOf("CN" to "CNY", "JP" to "JPY")

fun parsePrices(lines: List<String>, ctx: ParseContext = ParseContext()): List<PriceCandidate> =
    lines.flatMap { parseLine(Normalizer.normalize(it, Normalizer.Form.NFKC).replace(DOLLAR_AS_S) { "\$" }.replace(SPACE_GROUP, "$1"), ctx) }
        .let { all -> all.filterNot { it.currency == null && all.any { m -> m.currency != null && m.amount.compareTo(it.amount) == 0 } } }

private fun parseLine(line: String, ctx: ParseContext): List<PriceCandidate> {
    val nums = NUM.findAll(line).map { it.range.first to it.value.trimEnd('.', ',') }.toList()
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

/** Bare number: a decimal part, a thousands mark, or the only token of the line with at most 6 digits. The currency is the source currency, else the currency of the network country (failure 38), else null. */
private fun bare(amount: BigDecimal, tok: String, raw: String, line: String, ctx: ParseContext) =
    amount.takeIf { it.scale() > 0 || SEP.containsMatchIn(tok) || (line.trim() == tok && tok.length <= LONE_DIGITS) }
        ?.let { PriceCandidate(it, ctx.sourceCurrency ?: currencyOfCountry(ctx.country), true, raw, 0.3f) }

private fun amountOf(tok: String, before: String, after: String) =
    tok.takeIf { t -> t.any { it.isDigit() } && !UNIT.containsMatchIn(after) && !NOISE_PRE.containsMatchIn(before) }?.let { parseAmount(it.map { c -> FIX[c] ?: c }.joinToString("")) }

private fun yen(line: String, ctx: ParseContext): Triple<String?, Boolean, Float> {
    val inferred = ctx.country?.let { COUNTRY_YEN[it.uppercase()] } ?: ctx.sourceCurrency?.uppercase()?.takeIf { it in COUNTRY_YEN.values }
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
