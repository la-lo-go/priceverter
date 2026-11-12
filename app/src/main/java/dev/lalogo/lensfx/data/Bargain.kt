package dev.lalogo.lensfx.data

/**
 * One bargain (docs/CALC-FAILURES.md H1 to H11): the offers in the prices [currency], in the order the user saved them. Stored as text,
 * "CNY|1731400000000|300.0,180.0,250.0"; bargains are joined with ";".
 */
data class Bargain(val currency: String, val started: Long, val offers: List<Double>) {
    fun encode() = "$currency|$started|${offers.joinToString(",")}"

    companion object {
        /** Null for a broken text: no offer, or a value that is not a finite number (H10). */
        fun decode(text: String) = runCatching {
            val (code, started, offers) = text.split('|')
            Bargain(code, started.toLong(), offers.split(',').filter { it.isNotBlank() }.map(String::toDouble))
        }.getOrNull()?.takeIf { b -> b.currency.length == CODE_LENGTH && b.offers.isNotEmpty() && b.offers.all { it.isFinite() } }

        fun decodeAll(text: String?) = text?.split(';')?.mapNotNull(::decode).orEmpty()
    }
}

private const val CODE_LENGTH = 3
