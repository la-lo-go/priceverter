package dev.lalogo.lensfx.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import dev.lalogo.lensfx.calc.CalcEntry
import dev.lalogo.lensfx.calc.amountOf
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.lalogo.lensfx.LensFxApp
import dev.lalogo.lensfx.R
import dev.lalogo.lensfx.camera.CameraPreview
import dev.lalogo.lensfx.camera.CameraSession
import dev.lalogo.lensfx.camera.FrameSource
import dev.lalogo.lensfx.camera.decodeImage
import dev.lalogo.lensfx.camera.rememberCameraSession
import dev.lalogo.lensfx.data.DisplayMode
import dev.lalogo.lensfx.data.Rounding
import dev.lalogo.lensfx.data.Sensitivity
import dev.lalogo.lensfx.parse.PriceCandidate
import dev.lalogo.lensfx.parse.currencyOfCountry
import dev.lalogo.lensfx.pipeline.ScanItem
import dev.lalogo.lensfx.pipeline.ScanState
import dev.lalogo.lensfx.pipeline.ScanViewModel
import dev.lalogo.lensfx.tracking.Box as PriceBox
import dev.lalogo.lensfx.tracking.Level
import dev.lalogo.lensfx.tracking.LockState
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import java.util.Currency
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val CHIP_ALPHA = 0.92f
private const val PATCH_PAD = 0.35f
private const val PATCH_FADE = 0.2f
private const val PATCH_GROW = 2f

private const val PATCH_TEXT = 0.6f
private const val MIN_PATCH_SP = 8f
private val MIN_PATCH_H = 12.dp
private const val SOURCE = "source"
private const val HOME = "home"
private const val PRICE = "price"
private const val NOTICE_MS = 4_000L
private const val INTRO_MS = 6_000L
private val INTRO_TOP = 80.dp
private val PANEL_ROW_MIN = 96.dp
private val SIDE_HEIGHT = 60.dp
private val SWAP_WIDTH = 56.dp
private val SHUTTER_SIZE = 88.dp
private val SHUTTER_ROUND = 44.dp
private val SHUTTER_SQUARE = 26.dp
private val DOT_SIZE = 12.dp
private val DOT_ON = 24.dp
private const val DOT_DIM = 0.45f
private const val LABEL_SCRIM = 0.6f
private val DOT_TARGET_MIN = 22.dp
private val TAP_W = 220.dp
private val TAP_H = 110.dp
private val DRAW_PAD = 16.dp
private const val MAX_ZOOM = 5f
private val POPUP_GAP = 8.dp
/** A swipe up of a third of the screen, or a fling, opens the calculator (docs/CALC-FAILURES.md O1, O2). */
private const val CALC_OPEN_AT = 0.33f
private const val CALC_FLING = 1_000f
private const val HALF = 0.5f

/** A converted price. From [from] up it has no decimals (setting "Round converted prices", docs/SCAN-FAILURES.md C10-5, REAL-IMAGES R29). */
private fun money(value: Double, code: String, from: Double = Double.MAX_VALUE) =
    NumberFormat.getCurrencyInstance().apply { currency = Currency.getInstance(code); if (value >= from) maximumFractionDigits = 0 }.format(value)

/** The rounding of the settings, for every converted price on the screen. */
private val LocalRound = compositionLocalOf { Rounding.FROM_100.from }

@Composable
private fun name(code: String?) = code?.let { runCatching { Currency.getInstance(it).displayName }.getOrDefault(it) } ?: stringResource(R.string.unknown_currency)

@Composable
private fun Level.word() = stringResource(
    when (this) {
        Level.HIGH -> R.string.level_high
        Level.MEDIUM -> R.string.level_medium
        Level.LOW -> R.string.level_low
    },
)

/** The amount read and the code of its currency ("51.700 JPY"), so the user sees it is not the conversion; else the raw read and `?` (D6-6). */
private fun PriceCandidate.readLabel() = currency?.let { "${NumberFormat.getNumberInstance().format(amount)} $it" } ?: "$raw ?"

/** The chip shows `?` only when the currency is unclear or no rate exists. */
@Composable
private fun ScanItem.label(home: String) = converted?.let { "≈ ${money(it, home, LocalRound.current)}" } ?: "${price.candidate.raw} ?"

@Composable
private fun ScanItem.speech(home: String): String {
    val amount = price.candidate.amount.stripTrailingZeros().toPlainString()
    val level = price.level.word()
    return converted?.let { stringResource(R.string.speech_converted, amount, name(price.candidate.currency), "%.2f".format(it), name(home), level) }
        ?: stringResource(R.string.speech_unconverted, amount, name(price.candidate.currency), level)
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ScanScreen(frames: FrameSource? = null, intro: Boolean = false, shared: Uri? = null, calcOpen: Boolean = false, onCalcOpen: (Boolean) -> Unit = {}, onSettings: () -> Unit = {}) {
    val context = LocalContext.current
    val container = (context.applicationContext as LensFxApp).container
    val vm = viewModel { ScanViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    var popup by remember(settings.displayMode) { mutableStateOf<Int?>(null) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    // The launcher has a saved key, so a result after process death reaches the new view model (G8).
    // Back on the photo is Retake (docs/SCAN-FAILURES.md P5-1).
    BackHandler(state.still != null || state.capturing) { vm.retake() }
    var zoom by remember(state.still) { mutableStateOf(Zoom()) }
    var path by remember(state.still) { mutableStateOf(emptyList<Offset>()) }
    // Hold one finger still on the photo: the overlay hides, so the user sees the original tags (C10-3).
    var original by remember(state.still) { mutableStateOf(false) }
    // Pencil on: one finger draws around an area; off: one finger moves the photo (T12-1).
    var pencil by remember(state.still) { mutableStateOf(false) }
    // The photo fits above the panel, so the panel covers no price (L7-13).
    var panelPx by remember { mutableIntStateOf(0) }
    val photoBottom = with(LocalDensity.current) { (if (state.still != null) panelPx else 0).toDp() }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.importImage { decodeImage(context, it) } } }
    // A photo sent or opened from another app (T12-2).
    shared?.let { uri -> LaunchedEffect(uri) { vm.importImage { decodeImage(context, uri) } } }
    val session = if (frames == null) rememberCameraSession(vm::submit, vm::reportError) else null
    if (frames != null) LaunchedEffect(frames) { vm.startStatic(frames) }
    // The chosen source, else the currency detected on the tags, else the default (R15). Never home.
    val detected = state.detected?.takeIf { settings.sourceCurrency == null && it != settings.homeCurrency }
    val source = detected ?: container.sourceOf(settings)
    val notice by container.notice.collectAsStateWithLifecycle()
    // The new location currency shows for 4 seconds after a country change (PICKER-FAILURES A3).
    notice?.let { LaunchedEffect(it) { delay(NOTICE_MS); container.clearNotice() } }
    // First start: a hint with an arrow, not a dialog. A tap, a picker or 6 seconds hide it for good (docs/EXPRESSIVE-FAILURES.md I1 to I9).
    var introOpen by rememberSaveable { mutableStateOf(intro) }
    val closeIntro = { if (introOpen) { introOpen = false; vm.setIntroSeen() } }
    LaunchedEffect(picking) { if (picking != null) closeIntro() }
    // On Auto, the detection waits while a picker is open (G1 to G4).
    // The calculator follows the finger: 0 is closed, 1 is open (docs/CALC-FAILURES.md O1 to O7).
    val calc = remember { Animatable(if (calcOpen) 1f else 0f) }
    // While the finger moves, the position is a plain state, set at once for each move: no move is lost (O1, O8).
    var dragging by remember { mutableStateOf(false) }
    // The seller screen is open: no calculator swipe under it (W8).
    var selling by remember { mutableStateOf(false) }
    var dragTo by remember { mutableFloatStateOf(0f) }
    val calcAt = { if (dragging) dragTo else calc.value }
    val calcShown by remember { derivedStateOf { calcAt() > 0f } }
    // The open calculator covers the camera: the camera stops. It starts again as soon as the calculator moves (docs/CALC-FAILURES.md O1, O5).
    val calcFull by remember { derivedStateOf { calcAt() >= 1f } }
    // The detection waits while a picker is open on Auto (G1 to G4), and while the calculator shows (O1).
    val idle = (picking != null && settings.sourceCurrency == null) || calcShown
    LaunchedEffect(idle) { vm.pauseDetection(idle) }
    var entry by rememberSaveable(stateSaver = CalcEntrySaver) { mutableStateOf(CalcEntry()) }
    val scope = rememberCoroutineScope()
    val calcSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    // The open view is saved for the "last used" start (V3).
    val settle = { open: Boolean ->
        onCalcOpen(open)
        vm.setLastCalc(open)
        scope.launch {
            if (dragging) { calc.snapTo(dragTo); dragging = false }
            calc.animateTo(if (open) 1f else 0f, calcSpec)
        }
        Unit
    }
    BackHandler(calcOpen) { settle(false) }
    // A price to the calculator (docs/CALC-FAILURES.md P1 to P4, P10): its amount goes on the line of its currency.
    val bargain = { i: ScanItem ->
        val code = i.price.candidate.currency
        if (code != null && code != source && code != settings.homeCurrency) vm.setSource(code)
        // The prices line is the bottom line when the order is swapped; the home line is the other one.
        entry = CalcEntry(amountOf(i.price.candidate.amount), bottom = settings.calcSwapped != (code == settings.homeCurrency))
        popup = null
        settle(true)
    }
    CompositionLocalProvider(LocalRound provides settings.rounding.from) {
    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = Color.Black) {
        Box(
            Modifier.fillMaxSize().semantics { isTraversalGroup = true }.calcSwipe(
                (state.still == null || calcOpen || dragging) && picking == null && !selling, { calc.value },
                { at -> dragTo = at; dragging = true },
            ) { start, at, v -> dragTo = at; settle(swipeOpens(start, at, v)) },
        ) {
            if (session != null) CameraPreview(Modifier.fillMaxSize(), session, analyzing = picking == null && !calcShown, running = !calcFull)
            // The photo hides the live camera everywhere, also under the panel and beside a fitted photo (M8-9).
            if (state.still != null) Box(Modifier.fillMaxSize().background(Color.Black))
            val tools = if (state.still == null) Modifier else Modifier.photoGestures(state.still, { pencil }, { zoom }, { zoom = it }, { path = it }, { original = it }) { r, size ->
                val (s, dx, dy) = zoom.on(fit(size.width, size.height, state.frameWidth, state.frameHeight))
                if (s > 0f) vm.reread(PriceBox((r.left - dx) / s, (r.top - dy) / s, (r.right - dx) / s, (r.bottom - dy) / s))
            }
            Box(Modifier.fillMaxSize().padding(bottom = photoBottom).then(tools)) {
                (state.still ?: state.frame)?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.scale; scaleY = zoom.scale; translationX = zoom.x; translationY = zoom.y; transformOrigin = TransformOrigin(0f, 0f) }, contentScale = ContentScale.Fit) }
                if (!original) Marks(path, state.focus, state.frameWidth, state.frameHeight, zoom)
                val unclear = { id: Int -> state.items.firstOrNull { it.price.id == id }?.price?.candidate?.currency == null }
                val tap = { id: Int -> if (unclear(id)) { picking = PRICE; vm.select(id) } else if (state.still == null) vm.toggleLock(id) else vm.select(id) }
                if (original) Unit else if (settings.displayMode == DisplayMode.DOTS) Dots(
                    state.items, state.frameWidth, state.frameHeight, zoom, settings.homeCurrency, popup, state.selectedId.takeIf { state.still != null }, settings.dotRead,
                    { id -> vm.select(id); if (unclear(id)) picking = PRICE else popup = id.takeIf { it != popup } },
                    { popup = null }, bargain,
                ) else Replace(state.items, state.frameWidth, state.frameHeight, zoom, settings.homeCurrency, state.selectedId, state.still != null, tap, bargain)
            }
            val pickPhoto = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            BottomBar(state, vm, session, notice, source, onSettings, pickPhoto, { settle(true) }, bargain, Modifier.align(Alignment.BottomCenter).onSizeChanged { panelPx = it.height })
            // Photo tools float on the corner of the photo, above the panel (M3 Expressive).
            if (state.still != null) PhotoTools(pencil, { pencil = !pencil }, pickPhoto, vm::retake, Modifier.align(Alignment.BottomEnd).padding(bottom = photoBottom).safeDrawingPadding().padding(EDGE))
            if (introOpen) IntroHint(source, settings.homeCurrency, Modifier.align(Alignment.TopStart), closeIntro)
            TopBar(source, detected != null, settings.homeCurrency, { picking = SOURCE }, settings.displayMode, vm::setMode, Modifier.align(Alignment.TopCenter))
            if (calcShown) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = calcAt() }.background(Color.Black.copy(alpha = LABEL_SCRIM)))
                Calculator(
                    source, settings.homeCurrency, rates, settings, entry, { entry = it }, { prices -> picking = if (prices) SOURCE else HOME },
                    vm::setCalcSwapped, { settle(false) }, onSettings, { selling = it }, vm::addOffer, vm::newBargain, vm::setCalcBargain,
                    Modifier.fillMaxSize().graphicsLayer { translationY = (1 - calcAt()) * size.height },
                )
            }
        }
    }
    }
    picking?.let { which ->
        val current = if (which == HOME) settings.homeCurrency else source
        CurrencyPicker(
            title = stringResource(if (which == HOME) R.string.settings_home else R.string.picker_title_source),
            // On Auto the detected currency is not marked: only the "Auto" row is selected (docs/EXPRESSIVE-FAILURES.md D4).
            selected = current.takeIf { which == HOME || settings.sourceCurrency != null },
            options = remember(rates, current) { ((rates?.rates?.keys ?: emptySet()) + listOfNotNull(current)).sorted() },
            home = settings.homeCurrency,
            disabled = if (which == HOME) source else settings.homeCurrency,
            autoSelected = settings.sourceCurrency == null,
            onAuto = if (which == HOME) null else ({ picking = null; vm.setSource(null) }),
            recent = settings.recent,
            favorites = settings.favorites,
            onFavorite = vm::toggleFavorite,
            // The calculator picks one side: its swap is the calculator swap, not the camera swap (C2, C4).
            header = { if (!calcShown) SideToggle(which, source, settings.homeCurrency, detected != null, { picking = it }) { vm.swap(source) } },
            onSelect = { code -> picking = null; if (which == HOME) vm.setHome(code) else vm.setSource(code) },
            onDismiss = { picking = null },
        )
    }
}

/** TalkBack state of a live chip. Null when the chip is not locked. */
@Composable
private fun LockState?.word() = when (this) {
    LockState.VERIFYING -> stringResource(R.string.state_verifying)
    LockState.LOCKED -> stringResource(R.string.state_locked)
    LockState.UNSURE -> stringResource(R.string.state_unsure)
    else -> null
}

private fun LockState?.mark() = when (this) {
    LockState.LOCKED -> "✓"
    LockState.UNSURE -> "⚠"
    else -> null
}

/**
 * Scale and offset that map frame pixels to the screen. Camera frames and stills are already cropped to the screen aspect (G-R3), so they fill
 * the screen. A gallery image or a debug image is fitted (ContentScale.Fit), so the user sees all of it.
 */
private fun fit(w: Int, h: Int, fw: Int, fh: Int): Triple<Float, Float, Float> =
    (if (fw > 0 && fh > 0) minOf(w / fw.toFloat(), h / fh.toFloat()) else 0f).let { Triple(it, (w - fw * it) / 2, (h - fh * it) / 2) }

/** Photo zoom: screen = layout position x [scale] + ([x], [y]). Live mode has no zoom (docs/SCAN-FAILURES.md P5-2, P5-3). */
private data class Zoom(val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    /** The frame-to-screen map of [fit] after the zoom. */
    fun on(fit: Triple<Float, Float, Float>) = fit.let { (s, dx, dy) -> Triple(s * scale, dx * scale + x, dy * scale + y) }

    /** Pinch by [factor] around [c], then move by [pan]. The photo always covers the [w] x [h] screen. */
    fun by(factor: Float, pan: Offset, c: Offset, w: Float, h: Float): Zoom {
        val s = (scale * factor).coerceIn(1f, MAX_ZOOM)
        val nx = c.x + pan.x - s * (c.x - x) / scale
        val ny = c.y + pan.y - s * (c.y - y) / scale
        return Zoom(s, nx.coerceIn(w * (1 - s), 0f), ny.coerceIn(h * (1 - s), 0f))
    }
}

/**
 * Photo gestures (docs/SCAN-FAILURES.md P5-2 to P5-14). Two fingers zoom and move. One finger draws a line; at the end, the box of the line
 * (with a pad) is read again. A tap reads again a 220 x 110 dp area. A tap that a dot or a chip took is ignored. Areas are in screen pixels.
 */
private fun Modifier.photoGestures(key: Any?, pencil: () -> Boolean, zoom: () -> Zoom, onZoom: (Zoom) -> Unit, onDraw: (List<Offset>) -> Unit, onHold: (Boolean) -> Unit, onArea: (Rect, IntSize) -> Unit) = pointerInput(key) {
    awaitEachGesture {
        val g = PhotoGesture(awaitFirstDown(requireUnconsumed = false), pencil())
        while (next(g, onHold) { e -> onZoom(zoom().by(e.calculateZoom(), e.calculatePan(), e.calculateCentroid(), size.width.toFloat(), size.height.toFloat())) }) {
            g.drawn?.let(onDraw)
        }
        onDraw(emptyList())
        if (g.held) onHold(false) else g.area(DRAW_PAD.toPx(), Size(TAP_W.toPx(), TAP_H.toPx()))?.let { onArea(it, size) }
    }
}

/** Reads one event of [g]; false when the last finger is up. No event for the long-press time with a still finger starts a hold (C10-3). */
private suspend fun AwaitPointerEventScope.next(g: PhotoGesture, onHold: (Boolean) -> Unit, onZoom: (PointerEvent) -> Unit): Boolean {
    val e = if (g.held) awaitPointerEvent() else withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { awaitPointerEvent() }
    if (e == null) {
        if (g.hold()) onHold(true)
        return true
    }
    if (!g.held && g.step(e, viewConfiguration.touchSlop)) onZoom(e)
    return e.changes.any { it.pressed }
}

/** One photo gesture: the finger line, the use of two fingers, and a tap that a dot or a chip took (P5-13, P5-14). */
private class PhotoGesture(private val down: PointerInputChange, private val pencil: Boolean) {
    private val line = mutableListOf(down.position)
    private var multi = false
    private var drawing = false
    private var panning = false
    private var taken = down.isConsumed
    var held = false
        private set

    /** Starts a hold when the finger did not zoom or draw, and not on a price: a hold on a price opens the calculator (C10-3, docs/CALC-FAILURES.md P6). */
    fun hold(): Boolean = (!multi && !drawing && !panning && !taken).also { held = it }

    /** The line to show while one finger draws. */
    val drawn get() = line.toList().takeIf { drawing && !multi }

    /** Returns true for a zoom (two fingers) or a move of the photo (one finger, pencil off). The gesture takes the event when it zooms, moves or draws (T12-1). */
    fun step(e: PointerEvent, slop: Float): Boolean {
        taken = taken || e.changes.any { it.isConsumed }
        val zoom = e.changes.count { it.pressed } > 1
        multi = multi || zoom
        val one = e.changes.singleOrNull { it.pressed }?.takeIf { !multi }
        one?.let { follow(it, slop) }
        if (multi || drawing || panning) e.changes.forEach { it.consume() }
        return zoom || (panning && one != null)
    }

    /** One finger: past the touch slop it draws (pencil on) or moves the photo (pencil off). */
    private fun follow(one: PointerInputChange, slop: Float) {
        val moved = (one.position - down.position).getDistance() > slop
        if (pencil) drawing = drawing || moved else panning = panning || moved
        if (drawing) line += one.position
    }

    /** The area to read in screen pixels. Null for a zoom, or for a tap that a dot or a chip took. */
    fun area(pad: Float, tap: Size): Rect? = when {
        multi || panning -> null
        drawing -> Rect(line.minOf { it.x } - pad, line.minOf { it.y } - pad, line.maxOf { it.x } + pad, line.maxOf { it.y } + pad)
        taken -> null
        else -> Rect(down.position - Offset(tap.width / 2, tap.height / 2), tap)
    }
}

/** The line that the finger draws, and the frame of the area that is read (docs/SCAN-FAILURES.md P5-15). */
@Composable
private fun Marks(line: List<Offset>, focus: PriceBox?, fw: Int, fh: Int, zoom: Zoom) = Canvas(Modifier.fillMaxSize()) {
    if (line.size > 1) Path().apply { moveTo(line[0].x, line[0].y); line.drop(1).forEach { lineTo(it.x, it.y) } }.let {
        drawPath(it, Color.Black.copy(alpha = 0.6f), style = Stroke(6.dp.toPx()))
        drawPath(it, Color.White, style = Stroke(3.dp.toPx()))
    }
    val (s, dx, dy) = zoom.on(fit(size.width.toInt(), size.height.toInt(), fw, fh))
    focus?.let { b ->
        val tl = Offset(dx + b.left * s, dy + b.top * s)
        val sz = Size((b.right - b.left) * s, (b.bottom - b.top) * s)
        drawRoundRect(Color.White.copy(alpha = 0.15f), tl, sz, CornerRadius(12.dp.toPx()))
        drawRoundRect(Color.White, tl, sz, CornerRadius(12.dp.toPx()), style = Stroke(3.dp.toPx()))
    }
}

/**
 * The vertical swipe of the calculator (docs/CALC-FAILURES.md O1, O2, O8). The position comes from the down point to the last point, the up point
 * too: in a fast swipe most of the move comes with the up event, and a drag that ignores it opens nothing. [from] is the calculator position at
 * the start (0 closed, 1 open). [onMove] gets the new position; [onEnd] gets the start, the end position and the vertical speed in px/s.
 */
private fun Modifier.calcSwipe(enabled: Boolean, from: () -> Float, onMove: (Float) -> Unit, onEnd: (Float, Float, Float) -> Unit) = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val g = CalcSwipe(down, from(), viewConfiguration.touchSlop, size.height)
        while (awaitPointerEvent().changes.firstOrNull { it.id == down.id }?.let(g::take) == true) if (g.moving) onMove(g.at)
        g.end(onEnd)
    }
}

/** One swipe of the calculator: its start, its speed, and whether it moves. A vertical move past the touch slop starts it, also when it comes only with the up event. */
private class CalcSwipe(private val down: PointerInputChange, private val start: Float, private val slop: Float, private val height: Int) {
    private val speed = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
    var moving = false
        private set
    var at = start
        private set

    /** Takes one change of the finger. Returns true while the finger is down. */
    fun take(c: PointerInputChange): Boolean {
        speed.addPosition(c.uptimeMillis, c.position)
        val d = c.position - down.position
        moving = moving || (!c.isConsumed && abs(d.y) > slop && abs(d.y) > abs(d.x))
        if (moving) { c.consume(); at = (start - d.y / height).coerceIn(0f, 1f) }
        return c.pressed
    }

    fun end(onEnd: (Float, Float, Float) -> Unit) { if (moving) onEnd(start, at, speed.calculateVelocity().y) }
}

/**
 * True when the swipe leaves the calculator open (O1, O2, O8). A fling goes its way. Else a move of more than a third of the screen from the
 * [start] changes the state, and a shorter move goes back to the start.
 */
private fun swipeOpens(start: Float, at: Float, speed: Float) = when {
    speed < -CALC_FLING -> true
    speed > CALC_FLING -> false
    at - start > CALC_OPEN_AT -> true
    start - at > CALC_OPEN_AT -> false
    else -> start >= HALF
}

/** A tap does [onClick]; a hold sends the price to the calculator, with a haptic (docs/CALC-FAILURES.md P1, P5, P9). */
@Composable
private fun Modifier.bargainClick(label: String?, onHold: () -> Unit, onClick: () -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    return combinedClickable(onClickLabel = label, onLongClickLabel = stringResource(R.string.calc_bargain_action), onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onHold() }, onClick = onClick)
}

/** A drag handle: a short bar in a 96 x 48 dp target. A tap does the same as the swipe (O4, O10). */
@Composable
internal fun Handle(label: String, tag: String, color: Color, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.size(96.dp, MIN_TOUCH).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).testTag(tag).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { Box(Modifier.size(36.dp, 5.dp).clip(CircleShape).background(color)) }

/** Places the child with its center at ([x], [y]) (or its top at [y] when [top]), clamped inside the [w] x [h] screen. */
private fun Modifier.centerAt(x: Float, y: Float, w: Int, h: Int, top: Boolean = false, clamp: Boolean = true) = layout { m, c ->
    val p = m.measure(c)
    val px = (x - p.width / 2).roundToInt()
    val py = (if (top) y else y - p.height / 2).roundToInt()
    layout(p.width, p.height) { if (clamp) p.place(px.coerceIn(0, maxOf(0, w - p.width)), py.coerceIn(0, maxOf(0, h - p.height))) else p.place(px, py) }
}

/** A price whose box center is outside the visible crop is not drawn (it is not clamped to the edge). */
private fun ScanItem.visible(w: Int, h: Int, fit: Triple<Float, Float, Float>) = fit.let { (s, dx, dy) ->
    (dx + (price.box.left + price.box.right) / 2 * s) in 0f..w.toFloat() && (dy + (price.box.top + price.box.bottom) / 2 * s) in 0f..h.toFloat()
}

/**
 * Dots mode. A dot of 14 dp sits on the center of the price box (the number only, docs/TRACKING-FAILURES.md M1). Its target is 48 dp, or the
 * distance to the nearest dot when that is smaller (P5-19). A tap shows ONE popup with the conversion; a second tap, a tap on the popup or a
 * tap elsewhere hides it. Dots do not lock (docs/SCAN-FAILURES.md, Opus review). On the photo, the [selectedId] dot is large and ringed (P5-18).
 */
@Composable
private fun Dots(all: List<ScanItem>, fw: Int, fh: Int, zoom: Zoom, home: String, popupId: Int?, selectedId: Int?, showRead: Boolean, onDot: (Int) -> Unit, onHide: () -> Unit, onBargain: (ScanItem) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    val (scale, dx, dy) = zoom.on(fit(w, h, fw, fh))
    val items = all.filter { it.visible(w, h, Triple(scale, dx, dy)) }
    val density = LocalDensity.current
    val gap = with(density) { POPUP_GAP.roundToPx() }
    fun cx(i: ScanItem) = dx + (i.price.box.left + i.price.box.right) / 2 * scale
    fun cy(i: ScanItem) = dy + (i.price.box.top + i.price.box.bottom) / 2 * scale
    fun target(i: ScanItem) = with(density) { (items.filter { it !== i }.minOfOrNull { hypot(cx(it) - cx(i), cy(it) - cy(i)) } ?: Float.MAX_VALUE).toDp().coerceIn(DOT_TARGET_MIN, MIN_TOUCH) }
    if (popupId != null) Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onHide))
    fun on(i: ScanItem) = i.price.id == popupId || i.price.id == selectedId || i.price.lockState != LockState.NONE
    val anyOn = items.any(::on)
    items.withIndex().sortedBy { (_, i) -> on(i) }.forEach { (index, i) -> key(i.price.id) {
            val selected = i.price.id == selectedId
            val speech = stringResource(R.string.dot_speech, i.price.candidate.amount.stripTrailingZeros().toPlainString(), name(i.price.candidate.currency))
            val state = if (selectedId != null) stringResource(if (selected) R.string.state_selected else R.string.state_unselected) else i.price.lockState.word()
            val label = stringResource(R.string.dot_convert)
            Box(
                Modifier.layout { m, c ->
                    val p = m.measure(c)
                    layout(p.width, p.height) { p.place((cx(i) - p.width / 2).roundToInt().coerceIn(0, maxOf(0, w - p.width)), (cy(i) - p.height / 2).roundToInt().coerceIn(0, maxOf(0, h - p.height))) }
                }.size(target(i)).testTag("dot_$index")
                    .semantics(mergeDescendants = true) { contentDescription = speech; state?.let { stateDescription = it } }
                    .bargainClick(label, { onBargain(i) }) { onDot(i.price.id) },
                contentAlignment = Alignment.Center,
            ) { Dot(on(i), anyOn) }
        }
    }
    // The raw read under each dot, very small. Not for the dot with the open popup: the popup shows it (D6-1 to D6-3).
    // In rank order, a label that would cover a placed label is not drawn; zoom in to see it (C10-2).
    val measurer = rememberTextMeasurer()
    val taken = mutableListOf<Rect>()
    items.filter { it.price.id != popupId }.sortedByDescending(::on).forEach { i ->
        val r = with(density) { ((if (on(i)) DOT_ON else DOT_SIZE) / 2 + 2.dp).toPx() }
        // The home price; with the setting, the read price in brackets after it (N11-2, N11-3).
        val text = i.label(home) + (if (showRead && i.converted != null) " (${i.price.candidate.readLabel()})" else "")
        val sz = measurer.measure(text, TextStyle(fontSize = 10.sp, lineHeight = 12.sp)).size
        val lw = sz.width + with(density) { 6.dp.toPx() }
        val rect = Rect(cx(i) - lw / 2, cy(i) + r, cx(i) + lw / 2, cy(i) + r + sz.height)
        if (taken.any { it.overlaps(rect) }) return@forEach
        taken += rect
        Text(
            text, Modifier.centerAt(cx(i), cy(i) + r, w, h, top = true).clearAndSetSemantics {}.clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = LABEL_SCRIM)).padding(horizontal = 3.dp),
            color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1,
        )
    }
    items.firstOrNull { it.price.id == popupId }?.let { i ->
        val colors = MaterialTheme.colorScheme
        val locked = i.price.lockState == LockState.LOCKED
        val popupSpeech = i.speech(home)
        Surface(
            Modifier.layout { m, c ->
                val p = m.measure(c)
                // Above the price box (and above the 48 dp dot target), else below it. It never covers the number.
                val top = minOf(dy + i.price.box.top * scale, cy(i) - MIN_TOUCH.toPx() / 2).roundToInt()
                val bottom = maxOf(dy + i.price.box.bottom * scale, cy(i) + MIN_TOUCH.toPx() / 2).roundToInt()
                val y = if (top - gap - p.height >= 0) top - gap - p.height else bottom + gap
                layout(p.width, p.height) { p.place((cx(i) - p.width / 2).roundToInt().coerceIn(0, maxOf(0, w - p.width)), y.coerceIn(0, maxOf(0, h - p.height))) }
            }.testTag("dot_popup").semantics(mergeDescendants = true) { contentDescription = popupSpeech; liveRegion = LiveRegionMode.Polite }.clickable(onClick = onHide),
            shape = RoundedCornerShape(16.dp),
            color = (if (locked) colors.tertiaryContainer else colors.surfaceContainerHigh).copy(alpha = CHIP_ALPHA),
            contentColor = if (locked) colors.onTertiaryContainer else colors.onSurface,
        ) {
            Text(listOfNotNull(i.price.lockState.mark(), i.label(home), i.converted?.let { i.price.candidate.raw }).joinToString(" · "), Modifier.sizeIn(minHeight = MIN_TOUCH).padding(horizontal = 12.dp, vertical = 12.dp), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** One dot for live and photo (P5-18, M8-11): the primary color with a white edge, no level color. The active dot is large with a shadow; the others are dim while one is active. */
@Composable
private fun Dot(active: Boolean, anyActive: Boolean) = Box(
    Modifier.requiredSize(if (active) DOT_ON else DOT_SIZE).shadow(if (active) 6.dp else 0.dp, CircleShape).graphicsLayer { alpha = if (anyActive && !active) DOT_DIM else 1f }
        .clip(CircleShape).background(MaterialTheme.colorScheme.primary).border(if (active) 3.dp else 1.5.dp, Color.White, CircleShape),
)

/** The text written over the price: the converted price, or the raw read and `?` (L7-8). */
@Composable
private fun ScanItem.patchText(home: String) = converted?.let { money(it, home, LocalRound.current) } ?: "${price.candidate.raw} ?"

/** A patch in [color] whose edges fade into the photo over [f] px: no outline, no sticker look (R28). */
private fun Modifier.feathered(color: Color, f: Float) = drawBehind {
    val (w, h) = size.width to size.height
    val clear = color.copy(alpha = 0f)
    drawRect(color, Offset(f, f), Size(w - 2 * f, h - 2 * f))
    drawRect(Brush.horizontalGradient(listOf(clear, color), 0f, f), Offset(0f, f), Size(f, h - 2 * f))
    drawRect(Brush.horizontalGradient(listOf(color, clear), w - f, w), Offset(w - f, f), Size(f, h - 2 * f))
    drawRect(Brush.verticalGradient(listOf(clear, color), 0f, f), Offset(f, 0f), Size(w - 2 * f, f))
    drawRect(Brush.verticalGradient(listOf(color, clear), h - f, h), Offset(f, h - f), Size(w - 2 * f, f))
    listOf(Offset(f, f), Offset(w - f, f), Offset(f, h - f), Offset(w - f, h - f)).forEach { c ->
        drawRect(Brush.radialGradient(listOf(color, clear), c, f), Offset(if (c.x > f) w - f else 0f, if (c.y > f) h - f else 0f), Size(f, f))
    }
}

/** A small round mark on a corner of a patch: lock state (L7-9). */
@Composable
private fun Badge(text: String, color: Color, modifier: Modifier) = Box(modifier.size(16.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
    Text(text, Modifier.clearAndSetSemantics {}, color = Color.White, fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
}

/** TalkBack state and tap action of a card or a patch. */
private data class TapInfo(val state: String?, val action: String)

@Composable
private fun ScanItem.tapInfo(selectedId: Int?, still: Boolean): TapInfo {
    val lock = price.lockState.takeIf { !still }
    val state = if (still) stringResource(if (price.id == selectedId) R.string.state_selected else R.string.state_unselected) else lock.word()
    val action = when {
        still -> if (price.candidate.currency == null) R.string.chip_choose else R.string.chip_select
        lock == LockState.NONE -> R.string.chip_verify
        else -> R.string.chip_unlock
    }
    return TapInfo(state, stringResource(action))
}

/**
 * Replace mode, like Google Lens (docs/SCAN-FAILURES.md L7-1 to L7-12, M8-2): a patch in the tag color covers the price text, and the converted
 * price is written in the same place, sized to fit on one line. The outline has the level color. The touch target is at least 48 dp,
 * centered on the box. A verifying, locked, unsure or selected patch is drawn last.
 */
@Composable
private fun Replace(all: List<ScanItem>, fw: Int, fh: Int, zoom: Zoom, home: String, selectedId: Int?, still: Boolean, onTap: (Int) -> Unit, onBargain: (ScanItem) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    val (scale, dx, dy) = zoom.on(fit(w, h, fw, fh))
    val items = all.filter { it.visible(w, h, Triple(scale, dx, dy)) }
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // A key per price: a hold keeps its price when the live list changes order during the hold (docs/CALC-FAILURES.md P1).
    items.sortedBy { it.price.id == selectedId || it.price.lockState != LockState.NONE }.forEach { i -> key(i.price.id) {
            val t = i.tapInfo(selectedId, still)
            val lock = i.price.lockState.takeIf { !still }
            val selected = i.price.id == selectedId && still
            val speech = i.speech(home)
            val b = i.price.box
            val pad = (b.bottom - b.top) * PATCH_PAD
            val boxW = with(density) { ((b.right - b.left + 2 * pad) * scale).toDp() }
            val ph = with(density) { ((b.bottom - b.top + 2 * pad) * scale).toDp() }
            val maxSize = with(density) { (ph * PATCH_TEXT).toSp() }.let { if (it.value < MIN_PATCH_SP) MIN_PATCH_SP.sp else it }
            val text = i.patchText(home)
            // The patch grows wider (up to 2 times the box) so the text keeps the size of the original price (R29).
            val textW = with(density) { measurer.measure(text, TextStyle(fontSize = maxSize, fontWeight = FontWeight.Bold)).size.width.toDp() }
            val fade = ph * PATCH_FADE
            val pw = (textW + fade * 2).coerceIn(boxW, boxW * PATCH_GROW)
            // Too small for text: a dot keeps the original price visible. Zoom in and the patch shows (R27).
            val tiny = ph < MIN_PATCH_H
            Box(
                Modifier.centerAt(dx + (b.left + b.right) / 2 * scale, dy + (b.top + b.bottom) / 2 * scale, w, h, clamp = false)
                    .size(maxOf(pw, MIN_TOUCH), maxOf(ph, MIN_TOUCH)).testTag("chip_${i.price.id}")
                    .semantics(mergeDescendants = true) { contentDescription = speech; t.state?.let { stateDescription = it } }
                    .bargainClick(t.action, { onBargain(i) }) { onTap(i.price.id) },
                contentAlignment = Alignment.Center,
            ) {
                if (tiny) Dot(selected, false) else Box(Modifier.requiredSize(pw, ph)) {
                    Box(
                        Modifier.fillMaxSize().feathered(i.paint?.let { Color(it.bg) } ?: colors.surfaceContainerHigh, with(density) { fade.toPx() }),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text, Modifier.padding(horizontal = fade).clearAndSetSemantics {},
                            style = TextStyle(color = i.paint?.let { Color(it.fg) } ?: colors.onSurface, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                            maxLines = 1, softWrap = false,
                            autoSize = TextAutoSize.StepBased(minFontSize = MIN_PATCH_SP.sp, maxFontSize = maxSize, stepSize = 1.sp),
                        )
                    }
                    val corner = Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp)
                    if (selected) Box(corner.size(10.dp).clip(CircleShape).background(colors.primary).border(1.5.dp, Color.White, CircleShape))
                    when (lock) {
                        LockState.VERIFYING -> CircularProgressIndicator({ i.price.lockProgress }, corner.size(16.dp).clearAndSetSemantics {}, color = Color.White, strokeWidth = 2.dp, trackColor = Color.Black.copy(alpha = BAR_SCRIM))
                        LockState.LOCKED -> Badge("✓", colors.tertiary, corner)
                        LockState.UNSURE -> Badge("!", colors.error, corner)
                        else -> Unit
                    }
                }
            }
        }
    }
}

/** A short white text on a dark pill, readable on any camera picture. */
@Composable
private fun Hint(text: String, tag: String) = Text(
    text,
    Modifier.padding(8.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = BAR_SCRIM)).padding(horizontal = 12.dp, vertical = 6.dp).testTag(tag).semantics { liveRegion = LiveRegionMode.Polite },
    color = Color.White,
)

/** Round 48 dp tonal icon button (toggle when [toggle]). Round at rest, it morphs to its pressed shape when held (M3 Expressive). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RoundButton(icon: Int, description: String, tag: String, enabled: Boolean, on: Boolean, modifier: Modifier, toggle: Boolean = false, onClick: () -> Unit) {
    val m = modifier.size(MIN_TOUCH).testTag(tag).semantics { contentDescription = description }
    if (toggle) FilledIconToggleButton(on, { onClick() }, shapes = IconButtonDefaults.toggleableShapes(), modifier = m, enabled = enabled) { Icon(painterResource(icon), null, Modifier.clearAndSetSemantics {}) }
    else FilledTonalIconButton(onClick, IconButtonDefaults.shapes(), m, enabled) { Icon(painterResource(icon), null, Modifier.clearAndSetSemantics {}) }
}

/** The photo tools: a Material 3 connected button group in a row, like the sort selector of Passtick. Pencil (toggle), another photo, Retake. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PhotoTools(pencil: Boolean, onPencil: () -> Unit, onGallery: () -> Unit, onRetake: () -> Unit, modifier: Modifier) {
    val tools = listOf(
        Triple(R.drawable.ic_touch, stringResource(if (pencil) R.string.action_pencil_off else R.string.action_pencil_on), "pencil") to onPencil,
        Triple(R.drawable.ic_gallery, stringResource(R.string.action_other_photo), "photo_gallery") to onGallery,
        Triple(R.drawable.ic_close, stringResource(R.string.action_retake), "retake") to onRetake,
    )
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        tools.forEachIndexed { i, (t, click) ->
            val (icon, name, tag) = t
            ToggleButton(
                checked = i == 0 && pencil, onCheckedChange = { click() }, modifier = Modifier.height(MIN_TOUCH).testTag(tag).semantics { contentDescription = name },
                shapes = connectedShapes(i, tools.size), colors = overlayToggleColors(), contentPadding = PaddingValues(horizontal = 16.dp),
            ) { Icon(painterResource(icon), null, Modifier.clearAndSetSemantics {}) }
        }
    }
}

/** Live: gallery, shutter, light, the hints and an error text. Still: the raw read of the selected chip, the photo check and Retake. */
@Composable
private fun BottomBar(state: ScanState, vm: ScanViewModel, session: CameraSession?, notice: String?, sourceCode: String, onSettings: () -> Unit, onGallery: () -> Unit, onCalc: () -> Unit, onBargain: (ScanItem) -> Unit, modifier: Modifier) {
    if (state.still == null) Column(modifier.fillMaxWidth().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        state.error?.let { Text(stringResource(R.string.panel_error, it), Modifier.padding(8.dp).testTag("panel_error"), color = Color.White) }
        when {
            notice != null -> Hint(stringResource(R.string.notice_country, sourceCode, Locale.Builder().setRegion(notice).build().displayCountry), "notice_country")
            state.items.any { it.price.lockState == LockState.UNSURE } -> Hint(stringResource(R.string.hint_unsure), "hint_unsure")
            state.items.isEmpty() && state.error == null -> Hint(stringResource(R.string.hint_point), "hint_point")
        }
        val label = stringResource(R.string.action_take_photo)
        val galleryLabel = stringResource(R.string.action_gallery)
        Box(Modifier.fillMaxWidth()) {
            Shutter(state.capturing, label, Modifier.align(Alignment.Center)) { vm.shutter(session?.let { s -> { s.capture() } }) }
            RoundButton(R.drawable.ic_gallery, galleryLabel, "gallery", !state.capturing, false, Modifier.align(Alignment.CenterStart).padding(start = 32.dp), onClick = onGallery)
            RoundButton(R.drawable.ic_settings, stringResource(R.string.settings_title), "settings_button", true, false, Modifier.align(Alignment.CenterEnd).padding(end = 32.dp), onClick = onSettings)
        }
        // The handle: a swipe up from here, or a tap, opens the calculator (O4).
        val calcLabel = stringResource(R.string.calc_open)
        Handle(calcLabel, "calc_open", Color.White.copy(alpha = CHIP_ALPHA), Modifier.padding(top = 4.dp), onCalc)
    } else vm.settings.collectAsStateWithLifecycle().value.let { s -> Panel(state, s.homeCurrency, s.sensitivity, vm::setSensitivity, onBargain, modifier) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Panel(state: ScanState, home: String, sensitivity: Sensitivity, onSensitivity: (Sensitivity) -> Unit, onBargain: (ScanItem) -> Unit, modifier: Modifier) {
    val shown = state.items.firstOrNull { it.price.id == state.selectedId }
    val unclear = stringResource(R.string.currency_unclear)
    // The loading indicator shows while the app reads; the empty state shows when the photo has no price (docs/EXPRESSIVE-FAILURES.md L1, E1 to E5).
    // "Reading" lasts until the last read ends, so the text does not jump through blank steps (docs/EXPRESSIVE-FAILURES.md P1 to P4).
    val busy = state.error == null && (state.capturing || state.focus != null || (state.refining && shown == null))
    val empty = state.error == null && !busy && shown == null
    val compact = LocalDensity.current.fontScale >= COMPACT_FONT
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = PANEL_ROW_MIN).semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val text = state.error?.let { stringResource(R.string.panel_error, it) }
                ?: state.focus?.let { stringResource(R.string.scan_reading) }
                ?: stringResource(R.string.scan_no_area).takeIf { state.focusMiss }
                ?: shown?.let { stringResource(R.string.panel_read, it.price.candidate.raw, it.price.candidate.currency ?: unclear) }
                ?: stringResource(if (busy) R.string.scan_reading else R.string.scan_no_price)
            // One 56 dp slot for every state, so the row never changes its size.
            if (!compact) Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                if (busy || state.refining) LoadingIndicator(Modifier.size(48.dp).clearAndSetSemantics {}) else EmptyArt()
            }
            Column(Modifier.weight(1f)) {
                Text(text, Modifier.testTag("panel_raw"), style = MaterialTheme.typography.titleMedium)
                // The conversion of the shown price, large: the reason the user took the photo.
                shown?.converted?.takeIf { state.error == null }?.let { Text("≈ ${money(it, home, LocalRound.current)}", Modifier.testTag("panel_converted"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
                state.check?.let { Text(stringResource(if (it.agrees) R.string.check_agrees else R.string.check_differs, it.photoRaw), Modifier.testTag("panel_check"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                if (empty) Text(stringResource(R.string.panel_suggest), Modifier.testTag("panel_suggest"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // Only the tile status (T12-6).
                if (state.refining && !state.capturing && shown != null) Text(stringResource(R.string.photo_refining), Modifier.testTag("panel_hint"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // The shown price to the calculator, in the same row, so the panel keeps its height (P7).
            shown?.takeIf { state.error == null }?.let { s ->
                FilledTonalButton({ onBargain(s) }, Modifier.heightIn(min = MIN_TOUCH).testTag("panel_bargain"), contentPadding = PaddingValues(horizontal = 16.dp)) {
                    Icon(painterResource(R.drawable.ic_calculator), null, Modifier.size(18.dp).clearAndSetSemantics {})
                    Text(stringResource(R.string.calc_bargain), Modifier.padding(start = 8.dp))
                }
            }
        }
        // The sensitivity on the photo, with its title: a change filters the photo prices again at once (Q7-1, T12-5).
        Text(stringResource(R.string.settings_sensitivity), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SensitivityGroup(sensitivity, Modifier.fillMaxWidth(), onSensitivity)
        }
    }
}

/** The two sides of the picker with a swap button between them. Each side shows its caption and its current code (S3, S4, U1 to U5, W1 to W7). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SideToggle(side: String, source: String, home: String, detected: Boolean, onSide: (String) -> Unit, onSwap: () -> Unit) {
    val prices = stringResource(R.string.bar_caption_prices)
    val homeWord = stringResource(R.string.bar_caption_home)
    val swapLabel = stringResource(R.string.side_swap)
    val colors = surfaceToggleColors()
    // Each swap tap turns the icon half a turn and slides the codes to each other's place (X1, X2).
    var turns by remember { mutableIntStateOf(0) }
    val angle by animateFloatAsState(turns * 180f, label = "side_swap_turn")
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        listOf(SOURCE, null, HOME).forEachIndexed { i, which ->
            val name = if (which == HOME) homeWord else prices
            val code = if (which == HOME) home else source
            if (which == null) ToggleButton(
                false, { turns++; onSwap() }, Modifier.width(SWAP_WIDTH).height(SIDE_HEIGHT).testTag("side_swap").semantics { contentDescription = swapLabel },
                shapes = connectedShapes(i, 3), colors = colors, contentPadding = PaddingValues(0.dp),
            ) { Icon(painterResource(R.drawable.ic_swap), null, Modifier.rotate(angle).clearAndSetSemantics {}) }
            else ToggleButton(
                side == which, { onSide(which) }, Modifier.weight(1f).height(SIDE_HEIGHT).testTag("side_$which").semantics { role = Role.RadioButton; contentDescription = "$name: $code" },
                shapes = connectedShapes(i, 3), colors = colors, contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (which == SOURCE && detected) Icon(painterResource(R.drawable.ic_auto), null, Modifier.size(12.dp))
                        Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    // The prices code comes in from the right, the home code from the left: they cross (X1, X4, X5).
                    val dir = if (which == HOME) -1 else 1
                    AnimatedContent(
                        code, Modifier.clipToBounds(), label = "side_code",
                        transitionSpec = { (slideInHorizontally { it * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir } + fadeOut()) },
                    ) { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                }
            }
        }
    }
}

/** A price tag on a soft cookie shape: the picture of the empty photo (E1). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyArt() = Box(Modifier.size(56.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
    Icon(painterResource(R.drawable.ic_tag), null, Modifier.size(28.dp).clearAndSetSemantics {}, tint = MaterialTheme.colorScheme.onPrimaryContainer)
}

/** The shutter: a large Material 3 Expressive button. It morphs from a circle to a rounded square, turns and shows a loading indicator while it captures (S1 to S5). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Shutter(capturing: Boolean, label: String, modifier: Modifier, onClick: () -> Unit) {
    val bounce = spring<Float>(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)
    val corner by animateDpAsState(if (capturing) SHUTTER_SQUARE else SHUTTER_ROUND, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "shutter_shape")
    val turn by animateFloatAsState(if (capturing) 90f else 0f, bounce, label = "shutter_turn")
    LargeFloatingActionButton(
        { if (!capturing) onClick() },
        modifier.size(SHUTTER_SIZE).graphicsLayer { rotationZ = turn }.testTag("shutter").semantics { contentDescription = label },
        shape = RoundedCornerShape(corner), containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(Modifier.graphicsLayer { rotationZ = -turn }, contentAlignment = Alignment.Center) {
            if (capturing) LoadingIndicator(Modifier.size(48.dp).clearAndSetSemantics {}) else Icon(painterResource(R.drawable.ic_camera), null, Modifier.size(36.dp).clearAndSetSemantics {})
        }
    }
}

/** First start: an arrow under the top bar and a short text. A tap hides it; so does a picker, or 6 seconds (I1 to I9). */
@Composable
private fun IntroHint(source: String, home: String, modifier: Modifier, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { delay(INTRO_MS); onDismiss() }
    val color = MaterialTheme.colorScheme.tertiaryContainer
    Column(modifier.safeDrawingPadding().padding(top = INTRO_TOP, start = 36.dp, end = 16.dp)) {
        Icon(painterResource(R.drawable.ic_arrow_up), null, Modifier.padding(start = 20.dp).size(28.dp).clearAndSetSemantics {}, tint = color)
        Surface(onDismiss, Modifier.testTag("intro_hint").semantics { liveRegion = LiveRegionMode.Polite }, shape = RoundedCornerShape(20.dp), color = color, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
            Text(stringResource(R.string.intro_hint, source, home), Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
