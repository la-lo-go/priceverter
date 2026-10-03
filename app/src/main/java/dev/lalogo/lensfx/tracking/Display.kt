package dev.lalogo.lensfx.tracking

import kotlin.math.hypot

/** Noise filter for the screen. Boxes may be pixels or normalized: all values are relative to the extent of the list. */
fun List<TrackedPrice>.displayable(max: Int = 12, minStableFrames: Int = 1): List<TrackedPrice> {
    val kept = filter { it.locked || it.stableFrames >= minStableFrames }
    if (kept.isEmpty()) return kept
    val l = kept.minOf { it.box.left }
    val t = kept.minOf { it.box.top }
    val w = kept.maxOf { it.box.right } - l
    val h = kept.maxOf { it.box.bottom } - t
    val diag = hypot(w, h).takeIf { it > 0f } ?: 1f
    fun area(p: TrackedPrice) = (p.box.right - p.box.left) * (p.box.bottom - p.box.top) / ((w * h).takeIf { it > 0f } ?: 1f)
    fun dist(p: TrackedPrice) = hypot((p.box.left + p.box.right) / 2 - (l + w / 2), (p.box.top + p.box.bottom) / 2 - (t + h / 2)) / diag
    return kept.sortedWith(compareByDescending<TrackedPrice> { it.locked }.thenByDescending { it.candidate.certainty }.thenByDescending(::area).thenBy(::dist)).take(max)
}
