package dev.lalogo.lensfx.tracking

import dev.lalogo.lensfx.parse.PriceCandidate

data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float)

data class Detection(val candidate: PriceCandidate, val box: Box, val ocrConfidence: Float?)

enum class Level { HIGH, MEDIUM, LOW }

enum class LockState { NONE, VERIFYING, LOCKED, UNSURE }

data class TrackedPrice(
    val id: Int,
    val candidate: PriceCandidate,
    val box: Box,
    val confidence: Float,
    val level: Level,
    val stableFrames: Int,
    val locked: Boolean,
    val lockState: LockState = LockState.NONE,
    val lockProgress: Float = 0f,
)

private const val IOU_MIN = 0.3f
private const val SMOOTH = 0.7f
private const val NEAR = 1.5f
private const val DRAW_MAX_MISSED = 1
private const val VOTE_FRAMES = 5
private const val MAX_MISSED = 3
private const val HELD_MAX_MISSED = 10
private const val DEFAULT_OCR = 0.8f
private const val STABLE_FULL = 5f
private const val HIGH_MIN = 0.75f
private const val MEDIUM_MIN = 0.5f
private const val VERIFY_FRAMES = 6
private const val VERIFY_TIMEOUT = 30
private const val DIFF_WINDOW = 10
private const val DIFF_MAX = 0.4f

fun confidenceOf(ocr: Float?, stableFrames: Int, certainty: Float): Float =
    ((ocr ?: DEFAULT_OCR) * minOf(1f, stableFrames / STABLE_FULL) * certainty).let { if (it.isNaN()) 0f else it.coerceIn(0f, 1f) }

private fun levelOf(confidence: Float) = when {
    confidence >= HIGH_MIN -> Level.HIGH
    confidence >= MEDIUM_MIN -> Level.MEDIUM
    else -> Level.LOW
}

private fun Box.valid() = listOf(left, top, right, bottom).none { it.isNaN() } && right > left && bottom > top

private fun Box.area() = (right - left) * (bottom - top)

/** Several OCR models can read the same text with different values. Keep one detection for each place: the one with a currency, then the most certain, then the best OCR confidence. */
fun List<Detection>.dedupeOverlapping(): List<Detection> =
    sortedWith(compareByDescending<Detection> { it.candidate.currency != null }.thenByDescending { it.candidate.certainty }.thenByDescending { it.ocrConfidence ?: 0f })
        .fold(emptyList()) { kept, d -> if (kept.any { overlaps(it.box, d.box) }) kept else kept + d }

private fun overlaps(a: Box, b: Box): Boolean {
    if (!a.valid() || !b.valid()) return false
    val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
    val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
    return w > 0 && h > 0 && w * h / minOf(a.area(), b.area()) > 0.6f
}

private fun iou(a: Box, b: Box): Float {
    val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
    val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
    val inter = if (w > 0 && h > 0) w * h else 0f
    return inter / (a.area() + b.area() - inter)
}

private fun Box.cx() = (left + right) / 2

private fun Box.cy() = (top + bottom) / 2

private fun Box.moved(dx: Float, dy: Float) = Box(left + dx, top + dy, right + dx, bottom + dy)

private fun List<Float>.median() = if (isEmpty()) 0f else sorted()[size / 2]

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

    fun strong() = levelOf(confidenceOf(ocr, stable, votes.last().certainty)) != Level.LOW

    fun winner(): PriceCandidate =
        votes.groupBy { it.key() }.values.maxWith(compareBy({ it.size }, { votes.lastIndexOf(it.last()) })).last()
}

/** Verified lock. Counts agreeing frames. See `TRACKING-FAILURES.md`, section Verified lock. */
private class Verify(val id: Int) {
    var state = LockState.VERIFYING
    var fixed: PriceCandidate? = null
    var streak = 0
    private var streakKey: Any? = null
    private var prev: Any? = null
    private var frames = 0
    private val diffs = ArrayDeque<Boolean>()

    val progress get() = if (state == LockState.LOCKED) 1f else streak / VERIFY_FRAMES.toFloat()

    fun step(raw: PriceCandidate?, strong: Boolean) {
        if (state == LockState.LOCKED) return
        frames++
        val k = raw?.key()
        if (k != null) diffs.addLast(prev != null && k != prev).also { prev = k }
        if (diffs.size > DIFF_WINDOW) diffs.removeFirst()
        streak = if (raw != null && strong) (if (k == streakKey) streak + 1 else 1) else 0
        streakKey = k
        when {
            streak >= VERIFY_FRAMES -> { state = LockState.LOCKED; fixed = raw }
            frames >= VERIFY_TIMEOUT || (diffs.size == DIFF_WINDOW && diffs.count { it } > DIFF_MAX * DIFF_WINDOW) -> state = LockState.UNSURE
        }
    }
}

class PriceTracker {
    private val tracks = mutableListOf<Track>()
    private var nextId = 1
    private var lock: Verify? = null

    /** Two passes (docs/TRACKING-FAILURES.md M4 to M8): IoU, then the camera shift moves the other tracks, then IoU or a near center with the same value. */
    fun update(detections: List<Detection>): List<TrackedPrice> {
        val valid = detections.filter { it.box.valid() }
        val first = greedy(tracks, valid) { t, d -> iou(t.box, d.box).takeIf { it >= IOU_MIN } }
        val dx = first.map { (t, d) -> d.box.cx() - t.box.cx() }.median()
        val dy = first.map { (t, d) -> d.box.cy() - t.box.cy() }.median()
        val rest = tracks.filter { it !in first.keys }.onEach { it.box = it.box.moved(dx, dy) }
        val matched = first + greedy(rest, valid.filter { it !in first.values }, ::nearScore)
        tracks.filter { it !in matched.keys }.forEach { it.missed++ }
        matched.forEach { (t, d) -> t.hit(d) }
        valid.filter { d -> d !in matched.values }.forEach { tracks += Track(nextId++, it) }
        lock?.let { v -> tracks.firstOrNull { it.id == v.id }?.let { t -> v.step(t.votes.last().takeIf { t.missed == 0 }, t.strong()) } }
        tracks.removeAll { it.missed > (if (it.id == lock?.id) HELD_MAX_MISSED else MAX_MISSED) }
        if (tracks.none { it.id == lock?.id }) lock = null
        return tracks.filter { it.missed <= DRAW_MAX_MISSED || it.id == lock?.id }.map(::view)
    }

    fun lock(id: Int) {
        if (tracks.none { it.id == id } || lock?.id == id) return
        lock = Verify(id)
    }

    fun unlock() { lock = null }

    /** Best pairs first. Each track and each detection is used one time. A null score is no pair. */
    private fun greedy(ts: List<Track>, ds: List<Detection>, score: (Track, Detection) -> Float?): Map<Track, Detection> =
        ts.flatMap { t -> ds.mapNotNull { d -> score(t, d)?.let { Triple(t, d, it) } } }
            .sortedByDescending { it.third }
            .fold(mutableMapOf()) { acc, (t, d, _) -> acc.also { if (t !in it && d !in it.values) it[t] = d } }

    /** IoU pairs score above 1. Otherwise the same value with a center nearer than 1.5 box heights scores 0..1 (M4, M5). */
    private fun nearScore(t: Track, d: Detection): Float? {
        val o = iou(t.box, d.box)
        if (o >= IOU_MIN) return 1f + o
        if (t.votes.last().key() != d.candidate.key()) return null
        val limit = NEAR * maxOf(t.box.bottom - t.box.top, d.box.bottom - d.box.top)
        val dist = kotlin.math.hypot(d.box.cx() - t.box.cx(), d.box.cy() - t.box.cy())
        return (1f - dist / limit).takeIf { it > 0f }
    }

    private fun view(t: Track): TrackedPrice {
        val v = lock?.takeIf { it.id == t.id }
        val c = v?.fixed ?: t.winner()
        val conf = confidenceOf(t.ocr, t.stable, c.certainty)
        return TrackedPrice(t.id, c, t.box, conf, levelOf(conf), t.stable, v != null, v?.state ?: LockState.NONE, v?.progress ?: 0f)
    }
}
