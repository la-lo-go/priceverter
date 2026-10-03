package dev.lalogo.lensfx.pipeline

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lalogo.lensfx.AppContainer
import dev.lalogo.lensfx.camera.FrameSource
import dev.lalogo.lensfx.data.DisplayMode
import dev.lalogo.lensfx.data.Settings
import dev.lalogo.lensfx.fx.Rates
import dev.lalogo.lensfx.fx.convert
import dev.lalogo.lensfx.parse.ParseContext
import dev.lalogo.lensfx.parse.parsePrices
import dev.lalogo.lensfx.parse.PriceCandidate
import dev.lalogo.lensfx.tracking.Box
import dev.lalogo.lensfx.tracking.Detection
import dev.lalogo.lensfx.tracking.LockState
import dev.lalogo.lensfx.tracking.PriceTracker
import dev.lalogo.lensfx.tracking.TrackedPrice
import dev.lalogo.lensfx.tracking.dedupeOverlapping
import dev.lalogo.lensfx.tracking.displayable
import dev.lalogo.lensfx.ocr.OcrLine
import dev.lalogo.lensfx.ocr.boxOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

private const val STATIC_FRAME_DELAY_MS = 140L
private const val CAPTURE_TIMEOUT_MS = 10_000L
private const val STILL_STABLE = 5
private const val STILL_MAX = 20

/** A tracked price and its value in the home currency (null when the rate or the currency is missing). */
data class ScanItem(val price: TrackedPrice, val converted: Double?)

/** The still against the live locked value. [agrees] is true when a still candidate has the same amount and currency. [photoRaw] is the top still read. */
data class PhotoCheck(val agrees: Boolean, val photoRaw: String)

/** `still == null` is live. `still != null && capturing` is reading. `still != null && !capturing` is done (docs/SCAN-FAILURES.md H1 to H16). */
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
)

/** Runs frame -> OCR -> parse -> track -> convert for the live chips, and one still -> OCR -> parse -> convert for the shutter. */
class ScanViewModel(private val container: AppContainer) : ViewModel() {
    private val tracker = PriceTracker()
    private val busy = AtomicBoolean(false)
    private val _state = MutableStateFlow(ScanState())
    private var stillLines: List<OcrLine> = emptyList()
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
                _state.update { s -> if (s.still != null) s.withItems(stillItems()) else s.copy(items = s.items.map { i -> i.copy(converted = convert(i.price)) }) }
            }
        }
    }

    private fun live() = _state.value.let { it.still == null && !it.capturing }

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

    private fun detections(lines: List<OcrLine>): List<Detection> {
        val ctx = ParseContext(country = container.country, sourceCurrency = container.sourceOf(settings.value))
        return lines.flatMap { l -> parsePrices(listOf(l.text), ctx).map { Detection(it, l.boxOf(it.raw), l.confidence) } }
            .dedupeOverlapping()
    }

    private suspend fun process(frame: Bitmap) {
        try {
            val found = detections(container.recognizer.recognizeDetections(frame))
            if (!live()) return
            // The tracker changes state, so it runs one time, outside the update block (that block can run again) (G-R1, G-R2).
            val items = synchronized(tracker) { tracker.update(found) }.displayable().map { p -> ScanItem(p, convert(p)) }
            _state.update { it.copy(frameWidth = frame.width, frameHeight = frame.height, items = items, error = null) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = e.message ?: e.toString()) }
        } finally {
            busy.set(false)
        }
    }

    /** One result becomes tracked prices (stable count set as satisfied), then the same display filter as live. */
    private fun ownStillItems(): List<ScanItem> = PriceTracker().run { detections(stillLines).let { d -> repeat(STILL_STABLE - 1) { update(d) }; update(d) } }.displayable(max = STILL_MAX).map { ScanItem(it, convert(it)) }

    /** The still prices, or, when the still OCR reads none, the live prices read just before the shutter (P1). */
    private fun stillItems(): List<ScanItem> = ownStillItems().ifEmpty { fallback.map { ScanItem(it.price, convert(it.price)) } }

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
    fun importImage(load: suspend () -> Bitmap) = shutter(load, verify = false)

    /** Shutter. [capture] is the camera still. Without it the injected debug frame is the still (H12). */
    fun shutter(capture: (suspend () -> Bitmap)? = null, verify: Boolean = true) {
        if (_state.value.let { it.capturing || it.still != null }) return
        lockedRef = _state.value.items.firstOrNull { verify && it.price.lockState == LockState.LOCKED }?.price?.candidate
        val live = _state.value.let { s -> Triple(if (verify) s.items else emptyList(), s.frameWidth, s.frameHeight) }
        _state.update { it.copy(capturing = true, error = null, check = null) }
        stillJob = viewModelScope.launch {
            try {
                val bmp = withTimeout(CAPTURE_TIMEOUT_MS) { capture?.invoke() ?: checkNotNull(_state.value.frame) { "No image to freeze" } }
                _state.update { it.copy(still = bmp, frameWidth = bmp.width, frameHeight = bmp.height, items = emptyList(), selectedId = null) }
                stillLines = withContext(Dispatchers.Default) { container.recognizer.recognizeDetections(bmp) }
                fallback = live.first.scaled(live.second, live.third, bmp.width, bmp.height)
                // The photo check needs a read of the photo itself, not the live fallback (L9).
                val ref = lockedRef.also { lockedRef = null }.takeIf { ownStillItems().isNotEmpty() }
                stillItems().let { list -> _state.update { it.copy(capturing = false).checked(list, ref) } }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (e is kotlinx.coroutines.TimeoutCancellationException) fail("Capture timed out") else throw e
            } catch (e: Exception) {
                fail(e.message ?: e.toString())
            }
        }
    }

    private fun fail(message: String) = _state.update { it.copy(capturing = false, error = message) }

    private fun convert(p: TrackedPrice) = p.candidate.currency?.let { container.rates.value?.convert(p.candidate.amount.toDouble(), it, settings.value.homeCurrency) }

    fun reportError(message: String) = _state.update { it.copy(error = message) }

    /** Tap on a chip of the still. */
    fun select(id: Int) = _state.update { it.copy(selectedId = id) }

    /** Retake: drop the still, cancel its OCR and go live again (H5). */
    fun retake() {
        stillJob?.cancel()
        stillLines = emptyList()
        fallback = emptyList()
        _state.update { it.copy(still = null, capturing = false, items = emptyList(), selectedId = null, error = null, check = null) }
    }

    /** Tap on a live chip: start the verified lock, or unlock when it is verifying, locked or unsure (L1, L4). */
    fun toggleLock(id: Int) = synchronized(tracker) {
        if (_state.value.items.firstOrNull { it.price.id == id }?.price?.lockState.let { it == null || it == LockState.NONE }) tracker.lock(id) else tracker.unlock()
    }

    fun setMode(mode: DisplayMode) { viewModelScope.launch { container.settingsRepository.setDisplayMode(mode) } }

    /** Source currency from the scan screen: the unclear choice (QA-04) and the top bar. */
    fun setSource(code: String) { viewModelScope.launch { container.settingsRepository.setSource(code) } }

    fun setHome(code: String) { viewModelScope.launch { container.settingsRepository.setHome(code) } }

    /** Top bar swap (T1 to T6): the source in use becomes home, and home becomes the chosen source. */
    fun swap() {
        val s = settings.value
        val src = container.sourceOf(s)
        viewModelScope.launch { container.settingsRepository.setHome(src); container.settingsRepository.setSource(s.homeCurrency) }
    }
}
