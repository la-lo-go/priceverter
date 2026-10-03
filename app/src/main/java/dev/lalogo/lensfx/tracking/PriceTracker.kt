package dev.lalogo.lensfx.tracking

import dev.lalogo.lensfx.parse.PriceCandidate

data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float)

data class Detection(val candidate: PriceCandidate, val box: Box, val ocrConfidence: Float?)

enum class Level { HIGH, MEDIUM, LOW }

data class TrackedPrice(
    val id: Int,
    val candidate: PriceCandidate,
    val box: Box,
    val confidence: Float,
    val level: Level,
    val stableFrames: Int,
    val locked: Boolean,
)

private const val IOU_MIN = 0.3f
private const val SMOOTH = 0.5f
private const val VOTE_FRAMES = 5
private const val MAX_MISSED = 3
private const val DEFAULT_OCR = 0.8f
private const val STABLE_FULL = 5f
private const val HIGH_MIN = 0.75f
private const val MEDIUM_MIN = 0.5f

fun confidenceOf(ocr: Float?, stableFrames: Int, certainty: Float): Float =
    ((ocr ?: DEFAULT_OCR) * minOf(1f, stableFrames / STABLE_FULL) * certainty).let { if (it.isNaN()) 0f else it.coerceIn(0f, 1f) }

private fun levelOf(confidence: Float) = when {
    confidence >= HIGH_MIN -> Level.HIGH
    confidence >= MEDIUM_MIN -> Level.MEDIUM
    else -> Level.LOW
}

private fun Box.valid() = listOf(left, top, right, bottom).none { it.isNaN() } && right > left && bottom > top

private fun Box.area() = (right - left) * (bottom - top)

private fun iou(a: Box, b: Box): Float {
    val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
    val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
    val inter = if (w > 0 && h > 0) w * h else 0f
    return inter / (a.area() + b.area() - inter)
}

private fun smooth(old: Box, new: Box) = Box(
    old.left + SMOOTH * (new.left - old.left),
    old.top + SMOOTH * (new.top - old.top),
    old.right + SMOOTH * (new.right - old.right),
    old.bottom + SMOOTH * (new.bottom - old.bottom),
)

private fun PriceCandidate.key() = amount.stripTrailingZeros() to currency

private class Track(val id: Int, d: Detection) {
    var box = d.box
    var candidate = d.candidate
    var ocr = d.ocrConfidence
    var stable = 1
    var missed = 0
    val votes = ArrayDeque(listOf(d.candidate))

    fun hit(d: Detection) {
        box = smooth(box, d.box)
        ocr = d.ocrConfidence
        stable = if (d.candidate.key() == votes.last().key()) stable + 1 else 1
        votes.addLast(d.candidate)
        if (votes.size > VOTE_FRAMES) votes.removeFirst()
        missed = 0
    }

    fun winner(): PriceCandidate =
        votes.groupBy { it.key() }.values.maxWith(compareBy({ it.size }, { votes.lastIndexOf(it.last()) })).last()
}

class PriceTracker {
    private val tracks = mutableListOf<Track>()
    private var nextId = 1
    private var lockedId: Int? = null
    private var lockedValue: PriceCandidate? = null

    fun update(detections: List<Detection>): List<TrackedPrice> {
        val valid = detections.filter { it.box.valid() }
        val matched = match(valid)
        tracks.filter { it !in matched.keys }.forEach { it.missed++ }
        matched.forEach { (t, d) -> t.hit(d) }
        valid.filter { d -> d !in matched.values }.forEach { tracks += Track(nextId++, it) }
        tracks.removeAll { it.missed > MAX_MISSED && it.id != lockedId }
        return tracks.map(::view)
    }

    fun lock(id: Int) {
        val t = tracks.firstOrNull { it.id == id } ?: return
        lockedId = id
        lockedValue = t.winner()
    }

    fun unlock() {
        lockedId = null
        lockedValue = null
    }

    private fun match(ds: List<Detection>): Map<Track, Detection> =
        tracks.flatMap { t -> ds.map { d -> Triple(t, d, iou(t.box, d.box)) } }
            .filter { it.third >= IOU_MIN }
            .sortedByDescending { it.third }
            .let { pairs -> pairs.fold(mutableMapOf<Track, Detection>()) { acc, (t, d, _) -> acc.also { if (t !in it && d !in it.values) it[t] = d } } }

    private fun view(t: Track): TrackedPrice {
        val locked = t.id == lockedId
        val c = if (locked) lockedValue ?: t.winner() else t.winner()
        val conf = confidenceOf(t.ocr, t.stable, c.certainty)
        return TrackedPrice(t.id, c, t.box, conf, levelOf(conf), t.stable, locked)
    }
}
