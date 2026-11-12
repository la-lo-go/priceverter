package dev.lalogo.lensfx.calc

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/*
 * The calculator engine (docs/CALC-FAILURES.md K, S, F). The amount is a plain text with a point as decimal sign and these signs:
 * `+ - * /` (operators) and `E` (×10ˣ). A `-` is part of a number only at the start or after `E`.
 */

private const val MAX_LEN = 40
private const val TOTAL_DIGITS = 12
private const val OPS = "+-*/"
private const val POWER_FROM = 1e7
private const val SUPER = "⁰¹²³⁴⁵⁶⁷⁸⁹"

/**
 * The typed amount, on the bottom line when [bottom]. The memory of the last swap: [after] is the amount the swap wrote, [before] the amount it
 * replaced (S2).
 */
data class CalcEntry(val expr: String = "", val after: String? = null, val before: String? = null, val bottom: Boolean = false) {
    /** An edit clears the swap memory, so a later amount that is equal by chance does not bring back an old one (S2). */
    fun key(k: Char) = CalcEntry(type(expr, k), bottom = bottom)

    fun delete() = CalcEntry(expr.dropLast(1), bottom = bottom)

    fun clear() = CalcEntry(bottom = bottom)

    /** "=": the amount becomes its value, for example "12×3" becomes "36". No operator or an error: no change (K19, K20). */
    fun total(): CalcEntry {
        val v = evaluate(expr)?.takeIf { hasOps(expr) } ?: return this
        return CalcEntry(amountOf(BigDecimal.valueOf(v).round(MathContext(TOTAL_DIGITS))), bottom = bottom)
    }

    /** The old result, rounded to [digits], becomes the amount. Two swaps with no edit give the first amount again (S1, S2, S4). */
    fun swap(result: Double?, digits: Int): CalcEntry {
        if (result == null || expr.isEmpty()) return this
        val next = if (after == expr && before != null) before else amountOf(result, digits)
        return CalcEntry(next, next, expr, bottom)
    }

    /** A tap on the other line: the user types there now, from the value it showed (T1 to T4). */
    fun moveTo(bottomLine: Boolean, result: Double?, digits: Int) = if (bottomLine == bottom) this else swap(result, digits).copy(bottom = bottomLine)
}

/**
 * [v] as a typed amount: plain text, or with ×10ˣ when the plain text is longer than 40 characters, so the keys still work (K11, D2).
 * `BigDecimal.valueOf` keeps the decimal value of a double: 9.595 rounds to 9.60, not 9.59.
 */
fun amountOf(v: BigDecimal): String = v.stripTrailingZeros().let { b -> b.toPlainString().takeIf { it.length <= MAX_LEN } ?: b.round(MathContext(TOTAL_DIGITS)).toString().replace("E+", "E") }

/** [v] rounded to [digits] decimals, as a typed amount. */
fun amountOf(v: Double, digits: Int) = amountOf(BigDecimal.valueOf(v).setScale(digits, RoundingMode.HALF_UP))

/** The binary operator at [i]: `+ * /`, or a `-` after a digit or a point. */
private fun String.isOp(i: Int) = this[i] in OPS && (this[i] != '-' || (i > 0 && (this[i - 1].isDigit() || this[i - 1] == '.')))

/** The number that the amount ends with, for example "-1.5E-3". */
private fun lastNumber(e: String) = e.substring((e.indices.lastOrNull { e.isOp(it) } ?: -1) + 1)

/** The part of the last number after its `E`. */
private fun lastPart(e: String) = lastNumber(e).substringAfter('E')

/** The amount after the key [k] (K1 to K11). A key that is not allowed returns the same amount. */
fun type(e: String, k: Char): String = when {
    e.length >= MAX_LEN -> e
    k.isDigit() -> digit(e, k)
    k == '.' -> point(e)
    k == 'E' -> exponent(e)
    k in OPS -> operator(e, k)
    else -> e
}

/** A digit replaces a single 0 (K1). */
private fun digit(e: String, k: Char) = if (lastPart(e).trimStart('-') == "0") e.dropLast(1) + k else e + k

/** One point per number, none in an exponent; "0." when no digit is before it (K2, K3). */
private fun point(e: String): String {
    val p = lastPart(e)
    if ('.' in p || 'E' in lastNumber(e)) return e
    return e + if (p.trimStart('-').isEmpty()) "0." else "."
}

/** ×10ˣ: only after a digit, one per number (K6, K7). */
private fun exponent(e: String) = lastNumber(e).let { n -> if (n.none { it.isDigit() } || 'E' in n) e else e + 'E' }

private fun operator(e: String, k: Char): String {
    val last = e.lastOrNull() ?: return if (k == '-') "-" else e
    return when {
        last == 'E' && k == '-' -> e + k
        last == 'E' -> operator(e.dropLast(1), k)
        e.isOp(e.lastIndex) -> e.dropLast(1) + k
        last == '-' -> e
        else -> e + k
    }
}

/** The value of the amount. An end that is not complete is dropped (K14). Null for a division by zero or an overflow (K15). */
fun evaluate(e: String): Double? {
    val t = e.trimEnd { it in OPS || it == 'E' }
    if (t.isEmpty()) return 0.0
    return runCatching { Parser(t).sum() }.getOrNull()?.takeIf { it.isFinite() }
}

/** sum = term (± term)*, term = number (×÷ number)*. */
private class Parser(private val s: String) {
    private var i = 0

    fun sum(): Double {
        var v = term()
        while (i < s.length) v = if (s[i++] == '+') v + term() else v - term()
        return v
    }

    private fun term(): Double {
        var v = number()
        while (i < s.length && s[i] in "*/") v = if (s[i++] == '*') v * number() else v / number()
        return v
    }

    private fun number(): Double {
        val start = i
        if (s[i] == '-') i++
        while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
        if (i < s.length && s[i] == 'E') { i++; if (s[i] == '-') i++; while (i < s.length && s[i].isDigit()) i++ }
        return s.substring(start, i).toDouble()
    }
}

private fun sup(text: String) = text.map { c -> if (c == '-') '⁻' else SUPER[c - '0'] }.joinToString("")

/** Digits with a group separator every 3 digits. */
private fun group(digits: String, sym: DecimalFormatSymbols) = digits.reversed().chunked(3).joinToString(sym.groupingSeparator.toString()).reversed()

/** The amount as the user sees it: local signs, groups in whole numbers and the exponent as superscript (K16). */
fun display(e: String, sym: DecimalFormatSymbols = DecimalFormatSymbols.getInstance()): String =
    Regex("E(-?\\d*)|\\.(\\d*)|\\d+|.").findAll(e).joinToString("") { m ->
        val t = m.value
        when {
            t[0] == 'E' -> "×10" + sup(m.groupValues[1])
            t[0] == '.' -> sym.decimalSeparator + m.groupValues[2]
            t[0].isDigit() -> group(t, sym)
            else -> mapOf('*' to "×", '/' to "÷", '-' to "−")[t[0]] ?: t
        }
    }

/** True when the amount has an operator, so the line "= value" helps. */
fun hasOps(e: String) = e.indices.any { e.isOp(it) }

/** [v] with [minFrac] to [maxFrac] decimals. With [powers], from 10 000 000 up it shows as "1.5×10⁷" (F1, F2, F7). */
fun format(v: Double, minFrac: Int, maxFrac: Int, powers: Boolean): String {
    val a = abs(v)
    return (if (v < 0) "−" else "") + if (powers && a >= POWER_FROM) power(a) else decimal(a, minFrac, maxFrac)
}

private fun decimal(a: Double, minFrac: Int, maxFrac: Int) = NumberFormat.getNumberInstance().apply { minimumFractionDigits = minFrac; maximumFractionDigits = maxFrac }.format(a)

private fun power(a: Double): String {
    if (a == 0.0) return "0"
    var e = floor(log10(a)).toInt()
    var m = BigDecimal(a / 10.0.pow(e)).setScale(3, RoundingMode.HALF_UP)
    // 9.9996 rounds to 10.000: move one place.
    if (m >= BigDecimal.TEN) { m = m.movePointLeft(1); e++ }
    return decimal(m.toDouble(), 0, 3) + "×10" + sup(e.toString())
}
