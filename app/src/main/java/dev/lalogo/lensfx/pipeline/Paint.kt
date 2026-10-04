package dev.lalogo.lensfx.pipeline

import android.graphics.Bitmap
import dev.lalogo.lensfx.tracking.Box
import kotlin.math.abs
import kotlin.math.pow

/** Colors of a price on its tag (ARGB): [bg] around the text, [fg] of the text (docs/SCAN-FAILURES.md L7-2 to L7-5). */
data class Paint(val bg: Int, val fg: Int)

private const val RING = 0.15f
private const val EDGE = 16
private const val GRID_X = 12
private const val GRID_Y = 5
private const val TEXT_RANK = 0.9f
private const val MIN_CONTRAST = 4.5
private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
private val CHANNELS = listOf(16, 8, 0)

private fun lum(c: Int): Double {
    fun ch(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
    return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
}

private fun contrast(a: Int, b: Int) = (lum(a) to lum(b)).let { (x, y) -> (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }

private fun dist(a: Int, b: Int) = CHANNELS.sumOf { s -> abs((a shr s and 255) - (b shr s and 255)) }

/** The most frequent color (each channel in 8 steps), as the mean of that group. A median mixes the colors of a busy tag into gray (R30). */
private fun List<Int>.dominant(): Int {
    val best = groupBy { c -> CHANNELS.fold(0) { acc, s -> acc * 8 + ((c shr s and 255) shr 5) } }.values.maxBy { it.size }
    return CHANNELS.fold(BLACK) { acc, s -> acc or (best.map { it shr s and 255 }.average().toInt() shl s) }
}

private fun Bitmap.px(x: Float, y: Float): Int? = if (x >= 0 && y >= 0 && x < width && y < height) getPixel(x.toInt(), y.toInt()) else null

/**
 * Background: the most frequent color of a ring just outside [b]. Text: a pixel inside [b] far from the background (the 90th percentile, so one noise
 * pixel does not win). Low contrast gives black or white text. Null when the ring is outside the bitmap or a read fails.
 */
fun Bitmap.paintOf(b: Box): Paint? = runCatching {
    val pad = (b.bottom - b.top) * RING
    val (l, t, r, btm) = listOf(b.left - pad, b.top - pad, b.right + pad, b.bottom + pad)
    val ring = (0..EDGE).flatMap { k ->
        val x = l + (r - l) * k / EDGE
        val y = t + (btm - t) * k / EDGE
        listOfNotNull(px(x, t), px(x, btm), px(l, y), px(r, y))
    }
    val inside = (0 until GRID_X * GRID_Y).mapNotNull { k -> px(b.left + (b.right - b.left) * (k % GRID_X + 0.5f) / GRID_X, b.top + (b.bottom - b.top) * (k / GRID_X + 0.5f) / GRID_Y) }
    val bg = ring.takeIf { it.isNotEmpty() }?.dominant() ?: return null
    val text = inside.sortedBy { dist(it, bg) }.getOrNull((inside.size * TEXT_RANK).toInt().coerceAtMost(inside.lastIndex))
    val fg = text?.takeIf { contrast(it, bg) >= MIN_CONTRAST } ?: if (contrast(BLACK, bg) >= contrast(WHITE, bg)) BLACK else WHITE
    Paint(bg, fg)
}.getOrNull()
