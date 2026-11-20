package dev.lalogo.lensfx.pipeline

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lalogo.lensfx.AppContainer
import dev.lalogo.lensfx.camera.FrameSource
import dev.lalogo.lensfx.camera.Still
import dev.lalogo.lensfx.data.DisplayMode
import dev.lalogo.lensfx.data.PhotoRead
import dev.lalogo.lensfx.data.Sensitivity
import dev.lalogo.lensfx.data.Settings
import dev.lalogo.lensfx.fx.Rates
import dev.lalogo.lensfx.fx.convert
import dev.lalogo.lensfx.parse.ParseContext
import dev.lalogo.lensfx.parse.currencyOfCountry
import dev.lalogo.lensfx.parse.scriptCountry
import dev.lalogo.lensfx.parse.parsePrices
import dev.lalogo.lensfx.parse.PriceCandidate
import dev.lalogo.lensfx.tracking.Box
import dev.lalogo.lensfx.tracking.Detection
import dev.lalogo.lensfx.tracking.LockState
import dev.lalogo.lensfx.tracking.PriceTracker
import dev.lalogo.lensfx.tracking.TrackedPrice
import dev.lalogo.lensfx.tracking.dedupeOverlapping
import dev.lalogo.lensfx.tracking.displayable
import dev.lalogo.lensfx.tracking.overlaps
import dev.lalogo.lensfx.tracking.quality
import dev.lalogo.lensfx.tracking.still
import dev.lalogo.lensfx.ocr.OcrLine
import dev.lalogo.lensfx.ocr.boxOf
import dev.lalogo.lensfx.ocr.fromCrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val STATIC_FRAME_DELAY_MS = 140L
private const val CAPTURE_TIMEOUT_MS = 10_000L
private const val STILL_MAX = 60
private const val TILES = 3
private const val TILE_OVERLAP = 0.25f
private const val MARKED = 0.6f
private const val MARKED_MIN = 3
private const val FRAME_MIN = 2
private const val TILE_EDGE = 0.02f
private const val ZOOM_SIDE = 1600f
private const val TILE_SIDE = 2400f
private const val MIN_FULL_SCALE = 0.5f
private const val ZOOM_MAX = 4f
private const val MIN_AREA_PX = 8f

/** A tracked price, its value in the home currency (null when the rate or the currency is missing) and the colors of its tag (L7-2). */
data class ScanItem(val price: TrackedPrice, val converted: Double?, val paint: Paint? = null)

/** The still against the live locked value. [agrees] is true when a still candidate has the same amount and currency. [photoRaw] is the top still read. */
data class PhotoCheck(val agrees: Boolean, val photoRaw: String)

/**
 * `still == null` is live. `still != null && capturing` is reading. `still != null && !capturing` is done (docs/SCAN-FAILURES.md H1 to H16).
 * [focus] is the photo area that is read again (P5-15). [focusMiss] is true when that read found no price (P5-9). [detected] is the
 * currency of the last frame or photo that had one (docs/REAL-IMAGES.md R15). [refining] is true while the photo tiles are read (R18).
 */
data class ScanState(
    val frame: Bitmap? = null,
    val still: Bitmap? = null,
    val capturing: Boolean = false,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val items: List<ScanItem> = emptyList(),
    val selectedId: Int? = null,
    val error: String? = null,
    val check: PhotoCheck? = null,
    val focus: Box? = null,
    val focusMiss: Boolean = false,
    val detected: String? = null,
    val refining: Boolean = false,
)

/** Runs frame -> OCR -> parse -> track -> convert for the live chips, and one still -> OCR -> parse -> convert for the shutter. */
class ScanViewModel(private val container: AppContainer) : ViewModel() {
    private val tracker = PriceTracker()
    private val busy = AtomicBoolean(false)
    private val _state = MutableStateFlow(ScanState())
    private var stillLines: List<OcrLine> = emptyList()
    private var zoomLines: List<OcrLine> = emptyList()
    private var tileLines: List<OcrLine> = emptyList()
    private var tileJob: Job? = null
    /** The still with its JPEG for full-resolution reads (R31). Closed on Retake, on a new photo and when the screen ends (R33). */
    private var photo: Still? = null
    @Volatile private var detected: String? = null
    private var stillJob: Job? = null
    private var lockedRef: PriceCandidate? = null
    private var staticJob: Job? = null
    private var fallback: List<ScanItem> = emptyList()

    val state: StateFlow<ScanState> = _state
    val rates: StateFlow<Rates?> = container.rates
    val settings: StateFlow<Settings> = container.settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, container.settingsRepository.defaults)

    init {
        // Convert the shown chips again when the home currency, the source currency or the rates change. A still is parsed again (H13).
        viewModelScope.launch {
            combine(settings, rates, ::Pair).collect {
                // The photo prices are made off the main thread (R23).
                val list = if (_state.value.still != null) withContext(Dispatchers.Default) { stillItems() } else null
                _state.update { s -> if (s.still != null && list != null) s.withItems(list) else s.copy(items = s.items.map { i -> i.copy(converted = convert(i.price)) }) }
            }
        }
    }

    /** True while a currency picker is open on Auto: the app takes no new frame, so the detected currency does not change under the user (docs/EXPRESSIVE-FAILURES.md G1 to G6). */
    @Volatile private var paused = false

    fun pauseDetection(on: Boolean) { paused = on }

    private fun live() = _state.value.let { it.still == null && !it.capturing } && !paused

    /** Camera path. Drops the frame when the last frame is still in OCR or the screen is not live (item 3, H4). The bitmap is made only for a frame that is taken. */
    fun submit(frame: () -> Bitmap) {
        if (!live() || !busy.compareAndSet(false, true)) return
        val bmp = runCatching(frame).getOrElse { busy.set(false); return }
        viewModelScope.launch(Dispatchers.Default) { process(bmp) }
    }

    /** Debug path. Loads one frame and runs the same pipeline on it again and again (item 15). */
    fun startStatic(source: FrameSource) {
        if (staticJob != null) return
        staticJob = viewModelScope.launch {
            runCatching { source.next() }.onFailure { e -> _state.update { it.copy(error = e.message ?: e.toString()) } }.onSuccess { bmp ->
                _state.update { it.copy(frame = bmp) }
                while (true) {
                    if (live() && busy.compareAndSet(false, true)) withContext(Dispatchers.Default) { process(bmp) }
                    delay(STATIC_FRAME_DELAY_MS)
                }
            }
        }
    }

    /** Reads under [minQuality] or under [minAmount] are dropped (docs/SETTINGS-FAILURES.md D5-1, D5-4). */
    private fun parse(lines: List<OcrLine>, ctx: ParseContext) = lines.flatMap { l -> parsePrices(listOf(l.text), ctx).map { Detection(it, l.boxOf(it.raw), l.confidence) } }

    /**
     * Two passes (docs/REAL-IMAGES.md R1, R2, R15). Pass 1 finds the script and the most frequent marked currency of the frame. Pass 2 gives
     * that currency to the bare numbers, unless the user chose a source. Without one, the script country currency, else the default source.
     */
    private fun context(lines: List<OcrLine>): ParseContext {
        val s = settings.value
        val base = ParseContext(country = container.country, sourceCurrency = s.sourceCurrency, script = scriptCountry(lines.map { it.text }))
        val first = parse(lines, base)
        // The live detection is the last fallback: a photo with tiny text can have no script and no mark (R20).
        // One misread mark ("S" as "$") must not decide: 2 marked prices or more (R26).
        val frame = first.mapNotNull { d -> d.candidate.currency?.takeIf { d.candidate.certainty >= MARKED } }.groupingBy { it }.eachCount().filterValues { it >= FRAME_MIN }.maxByOrNull { it.value }?.key
            ?: currencyOfCountry(base.script) ?: detected
        frame?.takeIf { it != s.homeCurrency }?.let { detected = it }
        val marked = first.count { d -> d.candidate.raw.any { c -> !c.isDigit() && c !in ".," } } >= MARKED_MIN
        return base.copy(sourceCurrency = s.sourceCurrency ?: frame ?: container.sourceOf(s), marked = marked, chosen = s.sourceCurrency != null)
    }

    private fun detections(lines: List<OcrLine>, minQuality: Float = 0f, minAmount: BigDecimal? = null, ctx: ParseContext = context(lines)): List<Detection> {
        return parse(lines, ctx)
            .filter { it.quality() >= minQuality && (minAmount == null || it.candidate.amount >= minAmount) }
            .dedupeOverlapping()
    }

    private suspend fun process(frame: Bitmap) {
        try {
            val s = settings.value
            val found = detections(container.recognizer.recognizeDetections(frame), s.sensitivity.minQuality, s.minAmount)
            if (!live()) return
            // The tracker changes state, so it runs one time, outside the update block (that block can run again) (G-R1, G-R2).
            val items = synchronized(tracker) { tracker.update(found) }.displayable(minStableFrames = s.sensitivity.stableFrames).map { p -> ScanItem(p, convert(p), frame.paintOf(p.box)) }
            _state.update { it.copy(frameWidth = frame.width, frameHeight = frame.height, items = items, error = null, detected = detected) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = e.message ?: e.toString()) }
        } finally {
            busy.set(false)
        }
    }

    /**
     * Each detection becomes a price with the full stable count, with no tracker (R23), then the same display filter as live. The photo uses the next higher
     * sensitivity (D5-6). Reads of a marked area win over the first read at the same place, and they have no filter (P5-8, P5-16).
     */
    private fun ownStillItems(): List<ScanItem> {
        // An area read has little text: it takes the context of the whole photo (R1, R2).
        val ctx = context(stillLines + tileLines + zoomLines)
        val zoom = detections(zoomLines, ctx = ctx)
        val base = settings.value.let { s -> detections(stillLines + tileLines, s.sensitivity.still.minQuality, s.minAmount, ctx) }.filterNot { b -> zoom.any { overlaps(it.box, b.box) } }
        val d = zoom + base
        val still = _state.value.still
        return d.mapIndexed { i, x -> x.still(i + 1) }.displayable(max = STILL_MAX).map { ScanItem(it, convert(it), still?.paintOf(it.box)) }
    }

    /** The still prices, or, when the still OCR reads none, the live prices read just before the shutter (P1). */
    private fun stillItems(): List<ScanItem> = ownStillItems().ifEmpty { fallback.map { ScanItem(it.price, convert(it.price), _state.value.still?.paintOf(it.price.box)) } }

    /** Live boxes scaled from the live frame to the still. Both are 4:3 with the same field of view. */
    private fun List<ScanItem>.scaled(fw: Int, fh: Int, w: Int, h: Int) = if (fw <= 0 || fh <= 0) emptyList() else map { i ->
        val b = i.price.box
        i.copy(price = i.price.copy(box = Box(b.left * w / fw, b.top * h / fh, b.right * w / fw, b.bottom * h / fh)))
    }

    private fun ScanState.withItems(list: List<ScanItem>) = copy(items = list, selectedId = selectedId.takeIf { id -> list.any { it.price.id == id } } ?: list.firstOrNull()?.price?.id)

    /** Photo check (L9, L10): the still must hold the locked live value. The check is made one time, before the user changes the source (L13). */
    private fun ScanState.checked(list: List<ScanItem>, ref: PriceCandidate?): ScanState {
        if (ref == null) return withItems(list)
        val hit = list.firstOrNull { it.price.candidate.let { c -> c.currency == ref.currency && c.amount.compareTo(ref.amount) == 0 } }
        return copy(check = list.firstOrNull()?.let { PhotoCheck(hit != null, it.price.candidate.raw) }).withItems(list).let { s -> hit?.let { s.copy(selectedId = it.price.id) } ?: s }
    }

    /** Gallery image: the same still path, but a different picture, so the locked live value is not checked (G-check). */
    fun importImage(load: suspend () -> Bitmap) {
        // A new photo from the gallery or another app replaces the photo on the screen (docs/SCAN-FAILURES.md T12-2, T12-3).
        if (_state.value.still != null) retake()
        shutter({ Still(load()) }, verify = false)
    }

    /** Shutter. [capture] is the camera still. Without it the injected debug frame is the still (H12). */
    fun shutter(capture: (suspend () -> Still)? = null, verify: Boolean = true) {
        if (_state.value.let { it.capturing || it.still != null }) return
        lockedRef = _state.value.items.firstOrNull { verify && it.price.lockState == LockState.LOCKED }?.price?.candidate
        val live = _state.value.let { s -> Triple(if (verify) s.items else emptyList(), s.frameWidth, s.frameHeight) }
        _state.update { it.copy(capturing = true, error = null, check = null, focus = null, focusMiss = false) }
        stillJob = viewModelScope.launch {
            try {
                val bmp = keep(withTimeout(CAPTURE_TIMEOUT_MS) { capture?.invoke() ?: Still(checkNotNull(_state.value.frame) { "No image to freeze" }) })
                readStill(bmp, live)
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (e is kotlinx.coroutines.TimeoutCancellationException) fail("Capture timed out") else throw e
            } catch (e: Exception) {
                fail(e.message ?: e.toString())
            }
        }
    }

    private fun Box.cx() = (left + right) / 2

    private fun Box.cy() = (top + bottom) / 2

    private fun Box.centerIn(a: Box) = cx() in a.left..a.right && cy() in a.top..a.bottom

    private fun fail(message: String) = _state.update { it.copy(capturing = false, error = message) }

    /** The home price, with the bank or card fee. A price already in the home currency has no fee (docs/CALC-FAILURES.md E2, E8). */
    private fun convert(p: TrackedPrice) = p.candidate.currency?.let { code ->
        container.rates.value?.convert(p.candidate.amount.toDouble(), code, settings.value.homeCurrency)?.let { if (code == settings.value.homeCurrency) it else it * settings.value.feeFactor }
    }

    fun reportError(message: String) = _state.update { it.copy(error = message) }

    /** Tap on a chip of the still. */
    fun select(id: Int) = _state.update { it.copy(selectedId = id, focusMiss = false) }

    /** Reads [area] (photo pixels) again: crop, scale up, OCR (docs/SCAN-FAILURES.md P5-4 to P5-12). Ignored while a read runs. */
    fun reread(area: Box) {
        val still = _state.value.takeIf { !it.capturing }?.still ?: return
        val a = Box(area.left.coerceAtLeast(0f), area.top.coerceAtLeast(0f), area.right.coerceAtMost(still.width.toFloat()), area.bottom.coerceAtMost(still.height.toFloat()))
        if (a.right - a.left < MIN_AREA_PX || a.bottom - a.top < MIN_AREA_PX) return
        _state.update { it.copy(capturing = true, focus = a, focusMiss = false, error = null) }
        stillJob = viewModelScope.launch {
            try {
                val lines = withContext(Dispatchers.Default) { readArea(still, a) }
                zoomLines = zoomLines.filterNot { overlaps(it.box, a) } + lines
                val list = withContext(Dispatchers.Default) { stillItems() }
                val hit = list.filter { it.price.box.centerIn(a) }.minByOrNull { hypot(it.price.box.cx() - a.cx(), it.price.box.cy() - a.cy()) }
                _state.update { s -> s.copy(capturing = false, focus = null, focusMiss = hit == null).withItems(list).let { n -> hit?.let { n.copy(selectedId = it.price.id) } ?: n } }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(focus = null) }
                fail(e.message ?: e.toString())
            }
        }
    }

    /** 3 x 3 tiles (25% overlap), scaled to 2400 px, read one after the other with the Latin model; the center tile also with all models for the script (R14, R18, R20, R21). */
    private suspend fun readTiles(bmp: Bitmap): List<OcrLine> = coroutineScope {
        val tw = bmp.width / TILES.toFloat()
        val th = bmp.height / TILES.toFloat()
        val tiles = (0 until TILES * TILES).map { k ->
            val (i, j) = k % TILES to k / TILES
            Box(maxOf(0f, (i - TILE_OVERLAP) * tw), maxOf(0f, (j - TILE_OVERLAP) * th), minOf(bmp.width.toFloat(), (i + 1 + TILE_OVERLAP) * tw), minOf(bmp.height.toFloat(), (j + 1 + TILE_OVERLAP) * th))
        }
        withContext(Dispatchers.Default) { tiles.flatMap { b -> readArea(bmp, b, TILE_SIDE, latinOnly = b != tiles[tiles.size / 2]).filterNot { it.box.cutBy(b, bmp.width, bmp.height) } } }
    }

    /** The first read of the photo, the photo check, then the tiles (H3, L9, R18, R34). */
    private suspend fun readStill(bmp: Bitmap, live: Triple<List<ScanItem>, Int, Int>) {
        _state.update { it.copy(still = bmp, frameWidth = bmp.width, frameHeight = bmp.height, items = emptyList(), selectedId = null) }
        stillLines = withContext(Dispatchers.Default) { container.recognizer.recognizeDetections(bmp) }
        fallback = live.first.scaled(live.second, live.third, bmp.width, bmp.height)
        // The photo check needs a read of the photo itself, not the live fallback (L9).
        val ref = lockedRef.also { lockedRef = null }.takeIf { withContext(Dispatchers.Default) { ownStillItems() }.isNotEmpty() }
        val detailed = settings.value.photoRead == PhotoRead.DETAILED
        withContext(Dispatchers.Default) { stillItems() }.let { list -> _state.update { it.copy(capturing = false, detected = detected, refining = detailed).checked(list, ref) } }
        // The tiles come after the first result, so the user does not wait for them (R18). Fast reading has no tiles (R34).
        if (detailed) startTiles(bmp)
    }

    /** Keeps the new still (and closes the old one, R33). Returns the photo bitmap. */
    private fun keep(shot: Still): Bitmap {
        photo?.close()
        photo = shot
        return shot.bitmap
    }

    private fun startTiles(bmp: Bitmap) {
        tileJob = viewModelScope.launch {
            tileLines = readTiles(bmp)
            val list = withContext(Dispatchers.Default) { stillItems() }
            _state.update { it.copy(refining = false, detected = detected).withItems(list) }
        }
    }

    /** A line that touches an inner edge of its tile can be cut. The next tile holds it whole (R24). */
    private fun Box.cutBy(tile: Box, w: Int, h: Int): Boolean {
        val mx = (tile.right - tile.left) * TILE_EDGE
        val my = (tile.bottom - tile.top) * TILE_EDGE
        return (tile.left > 0 && left < tile.left + mx) || (tile.right < w && right > tile.right - mx) ||
            (tile.top > 0 && top < tile.top + my) || (tile.bottom < h && bottom > tile.bottom - my)
    }

    /**
     * Reads [a] (photo pixels) scaled to [side]. A camera photo gives the part at full resolution from its JPEG (R31, R32); else the part of
     * the 2048 px photo is scaled up. The boxes come back in photo pixels.
     */
    private suspend fun readArea(still: Bitmap, a: Box, side: Float = ZOOM_SIDE, latinOnly: Boolean = false): List<OcrLine> {
        photo?.region(a)?.let { part ->
            val k = (side / maxOf(part.width, part.height)).coerceIn(MIN_FULL_SCALE, ZOOM_MAX)
            val big = Bitmap.createScaledBitmap(part, (part.width * k).roundToInt(), (part.height * k).roundToInt(), true)
            val total = k * part.width / (a.right - a.left)
            return container.recognizer.recognizeDetections(big, latinOnly).map { it.fromCrop(total, a.left, a.top) }
        }
        val x = a.left.toInt()
        val y = a.top.toInt()
        val crop = Bitmap.createBitmap(still, x, y, (a.right - a.left).toInt(), (a.bottom - a.top).toInt())
        val k = (side / maxOf(crop.width, crop.height)).coerceIn(1f, ZOOM_MAX)
        val big = Bitmap.createScaledBitmap(crop, (crop.width * k).roundToInt(), (crop.height * k).roundToInt(), true)
        return container.recognizer.recognizeDetections(big, latinOnly).map { it.fromCrop(k, x.toFloat(), y.toFloat()) }
    }

    override fun onCleared() { photo?.close() }

    /** Retake: drop the still, cancel its OCR and go live again (H5). */
    fun retake() {
        stillJob?.cancel()
        tileJob?.cancel()
        photo?.close()
        photo = null
        stillLines = emptyList()
        zoomLines = emptyList()
        tileLines = emptyList()
        fallback = emptyList()
        _state.update { it.copy(still = null, capturing = false, items = emptyList(), selectedId = null, error = null, check = null, focus = null, focusMiss = false, refining = false) }
    }

    /** Tap on a live chip: start the verified lock, or unlock when it is verifying, locked or unsure (L1, L4). */
    fun toggleLock(id: Int) = synchronized(tracker) {
        if (_state.value.items.firstOrNull { it.price.id == id }?.price?.lockState.let { it == null || it == LockState.NONE }) tracker.lock(id) else tracker.unlock()
    }

    /** From Settings and from the photo panel. On the photo, the prices are filtered again at once by the settings collector (Q7-1). */
    fun setSensitivity(value: Sensitivity) { viewModelScope.launch { container.settingsRepository.setSensitivity(value) } }

    fun setIntroSeen() { viewModelScope.launch { container.settingsRepository.setIntroSeen() } }

    fun setMode(mode: DisplayMode) { viewModelScope.launch { container.settingsRepository.setDisplayMode(mode) } }

    /** Source currency from the scan screen: the unclear choice (QA-04) and the top bar. */
    /** Null clears the chosen source: the detected currency is used again (C10-6). */
    fun setSource(code: String?) { viewModelScope.launch { container.settingsRepository.setSource(code) } }

    fun toggleFavorite(code: String) { viewModelScope.launch { container.settingsRepository.toggleFavorite(code) } }

    /** The side toggle swap (W2, W3): [shown] is the prices currency in use (chosen, detected or default); it becomes home, and home becomes the chosen currency. */
    fun swap(shown: String) {
        val home = settings.value.homeCurrency
        viewModelScope.launch { container.settingsRepository.setPair(shown, home) }
    }

    fun setCalcSwapped(on: Boolean) { viewModelScope.launch { container.settingsRepository.setCalcSwapped(on) } }

    fun addOffer(currency: String, amount: Double) { viewModelScope.launch { container.settingsRepository.addOffer(currency, amount) } }

    fun setCalcBargain(on: Boolean) { viewModelScope.launch { container.settingsRepository.setCalcBargain(on) } }

    fun newBargain() { viewModelScope.launch { container.settingsRepository.newBargain() } }

    fun setLastCalc(on: Boolean) { viewModelScope.launch { container.settingsRepository.setLastCalc(on) } }

    fun setHome(code: String) { viewModelScope.launch { container.settingsRepository.setHome(code) } }
}
