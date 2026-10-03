package dev.lalogo.lensfx.pipeline

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lalogo.lensfx.AppContainer
import dev.lalogo.lensfx.camera.FrameSource
import dev.lalogo.lensfx.data.Settings
import dev.lalogo.lensfx.fx.Rates
import dev.lalogo.lensfx.fx.convert
import dev.lalogo.lensfx.parse.ParseContext
import dev.lalogo.lensfx.parse.parsePrices
import dev.lalogo.lensfx.tracking.Detection
import dev.lalogo.lensfx.tracking.PriceTracker
import dev.lalogo.lensfx.tracking.TrackedPrice
import dev.lalogo.lensfx.tracking.displayable
import dev.lalogo.lensfx.ocr.OcrLine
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
import java.util.concurrent.atomic.AtomicBoolean

private const val STATIC_FRAME_DELAY_MS = 140L
private const val CAPTURE_TIMEOUT_MS = 10_000L
private const val STILL_STABLE = 5

/** A tracked price and its value in the home currency (null when the rate or the currency is missing). */
data class ScanItem(val price: TrackedPrice, val converted: Double?)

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
)

/** Runs frame -> OCR -> parse -> track -> convert for the live chips, and one still -> OCR -> parse -> convert for the shutter. */
class ScanViewModel(private val container: AppContainer) : ViewModel() {
    private val tracker = PriceTracker()
    private val busy = AtomicBoolean(false)
    private val _state = MutableStateFlow(ScanState())
    private var stillLines: List<OcrLine> = emptyList()
    private var stillJob: Job? = null
    private var staticJob: Job? = null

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

    /** Camera path. Drops the frame when the last frame is still in OCR or the screen is not live (item 3, H4). */
    fun submit(frame: Bitmap) {
        if (!live() || !busy.compareAndSet(false, true)) return
        viewModelScope.launch { process(frame) }
    }

    /** Debug path. Loads one frame and runs the same pipeline on it again and again (item 15). */
    fun startStatic(source: FrameSource) {
        if (staticJob != null) return
        staticJob = viewModelScope.launch {
            runCatching { source.next() }.onFailure { e -> _state.update { it.copy(error = e.message ?: e.toString()) } }.onSuccess { bmp ->
                _state.update { it.copy(frame = bmp) }
                while (true) {
                    if (live() && busy.compareAndSet(false, true)) process(bmp)
                    delay(STATIC_FRAME_DELAY_MS)
                }
            }
        }
    }

    private fun detections(lines: List<OcrLine>): List<Detection> {
        val ctx = ParseContext(country = container.country, sourceCurrency = settings.value.sourceCurrency)
        return lines.flatMap { l -> parsePrices(listOf(l.text), ctx).map { Detection(it, l.box, l.confidence) } }
    }

    private suspend fun process(frame: Bitmap) {
        try {
            val found = detections(container.recognizer.recognizeDetections(frame))
            if (live()) _state.update { it.copy(frameWidth = frame.width, frameHeight = frame.height, items = tracker.update(found).displayable().map { p -> ScanItem(p, convert(p)) }, error = null) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = e.message ?: e.toString()) }
        } finally {
            busy.set(false)
        }
    }

    /** One result becomes tracked prices (stable count set as satisfied), then the same display filter as live. */
    private fun stillItems(): List<ScanItem> = PriceTracker().run { detections(stillLines).let { d -> repeat(STILL_STABLE - 1) { update(d) }; update(d) } }.displayable().map { ScanItem(it, convert(it)) }

    private fun ScanState.withItems(list: List<ScanItem>) = copy(items = list, selectedId = selectedId.takeIf { id -> list.any { it.price.id == id } } ?: list.firstOrNull()?.price?.id)

    /** Shutter. [capture] is the camera still. Without it the injected debug frame is the still (H12). */
    fun shutter(capture: (suspend () -> Bitmap)? = null) {
        if (_state.value.let { it.capturing || it.still != null }) return
        _state.update { it.copy(capturing = true, error = null) }
        stillJob = viewModelScope.launch {
            try {
                val bmp = withTimeout(CAPTURE_TIMEOUT_MS) { capture?.invoke() ?: checkNotNull(_state.value.frame) { "No image to freeze" } }
                _state.update { it.copy(still = bmp, frameWidth = bmp.width, frameHeight = bmp.height, items = emptyList(), selectedId = null) }
                stillLines = container.recognizer.recognizeDetections(bmp)
                _state.update { it.copy(capturing = false).withItems(stillItems()) }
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
        _state.update { it.copy(still = null, capturing = false, items = emptyList(), selectedId = null, error = null) }
    }

    /** Unclear currency choice from the scan screen (QA-04). */
    fun setSource(code: String) { viewModelScope.launch { container.settingsRepository.setSource(code) } }
}
