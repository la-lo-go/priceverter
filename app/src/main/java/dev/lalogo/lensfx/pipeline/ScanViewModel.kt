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

/** A tracked price and its value in the home currency (null when the rate or the currency is missing). */
data class ScanItem(val price: TrackedPrice, val converted: Double?)

data class ScanState(
    val frame: Bitmap? = null,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val items: List<ScanItem> = emptyList(),
    val frozen: Boolean = false,
    val error: String? = null,
)

/** Runs frame -> OCR -> parse -> track -> convert. See docs/SCAN-FAILURES.md. */
class ScanViewModel(private val container: AppContainer) : ViewModel() {
    private val tracker = PriceTracker()
    private val busy = AtomicBoolean(false)
    private val _state = MutableStateFlow(ScanState())
    private var lastFrame: Bitmap? = null
    private var staticJob: Job? = null

    val state: StateFlow<ScanState> = _state
    val rates: StateFlow<Rates?> = container.rates
    val settings: StateFlow<Settings> = container.settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, container.settingsRepository.defaults)

    init {
        // Convert the shown chips again when the home currency or the rates change (also while frozen).
        viewModelScope.launch { combine(settings, rates, ::Pair).collect { _state.update { s -> s.copy(items = s.items.map { i -> i.copy(converted = convert(i.price)) }) } } }
    }

    /** Camera path. Drops the frame when the last frame is still in OCR or the screen is frozen (item 3, 11). */
    fun submit(frame: Bitmap) {
        if (_state.value.frozen || !busy.compareAndSet(false, true)) return
        viewModelScope.launch { process(frame) }
    }

    /** Debug path. Loads one frame and runs the same pipeline on it again and again (item 15). */
    fun startStatic(source: FrameSource) {
        if (staticJob != null) return
        staticJob = viewModelScope.launch {
            runCatching { source.next() }.onFailure { e -> _state.update { it.copy(error = e.message ?: e.toString()) } }.onSuccess { bmp ->
                _state.update { it.copy(frame = bmp) }
                while (true) {
                    if (!_state.value.frozen && busy.compareAndSet(false, true)) process(bmp)
                    delay(STATIC_FRAME_DELAY_MS)
                }
            }
        }
    }

    private suspend fun process(frame: Bitmap) {
        try {
            lastFrame = frame
            val ctx = ParseContext(country = container.country, sourceCurrency = settings.value.sourceCurrency)
            val detections = container.recognizer.recognizeDetections(frame).flatMap { l -> parsePrices(listOf(l.text), ctx).map { Detection(it, l.box, l.confidence) } }
            if (!_state.value.frozen) _state.update { it.copy(frameWidth = frame.width, frameHeight = frame.height, items = tracker.update(detections).map { ScanItem(it, convert(it)) }, error = null) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = e.message ?: e.toString()) }
        } finally {
            busy.set(false)
        }
    }

    private fun convert(p: TrackedPrice) = p.candidate.currency?.let { container.rates.value?.convert(p.candidate.amount.toDouble(), it, settings.value.homeCurrency) }

    fun reportError(message: String) = _state.update { it.copy(error = message) }

    /** Tap on a chip: lock and freeze together, or resume when the chip is already locked (QA-08). */
    fun tap(id: Int) {
        val locked = _state.value.items.firstOrNull { it.price.id == id }?.price?.locked == true
        if (locked) resume() else { tracker.lock(id); _state.update { s -> s.copy(frozen = true, frame = lastFrame ?: s.frame, items = s.items.map { i -> i.copy(price = i.price.copy(locked = i.price.id == id)) }) } }
    }

    /** Unlock and go live again. The static debug path keeps its one frame. */
    fun resume() {
        tracker.unlock()
        _state.update { s -> s.copy(frozen = false, frame = s.frame.takeIf { staticJob != null }, items = s.items.map { i -> i.copy(price = i.price.copy(locked = false)) }) }
    }

    /** Unclear currency choice from the scan screen (QA-04). */
    fun setSource(code: String) { viewModelScope.launch { container.settingsRepository.setSource(code) } }
}
