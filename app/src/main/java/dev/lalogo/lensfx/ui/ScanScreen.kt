package dev.lalogo.lensfx.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import dev.lalogo.lensfx.parse.currencyOfCountry
import dev.lalogo.lensfx.pipeline.ScanItem
import dev.lalogo.lensfx.pipeline.ScanState
import dev.lalogo.lensfx.pipeline.ScanViewModel
import dev.lalogo.lensfx.tracking.Level
import dev.lalogo.lensfx.tracking.LockState
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import java.util.Currency
import kotlin.math.roundToInt

private const val CHIP_ALPHA = 0.92f
private const val CHIP_ALPHA_LOW = 0.8f
private const val SOURCE = "source"
private const val HOME = "home"
private const val PRICE = "price"
private const val NOTICE_MS = 4_000L
private val DOT_SIZE = 14.dp
private val POPUP_GAP = 8.dp
private val DOT_COLORS = mapOf(Level.HIGH to Color(0xFF2E7D32), Level.MEDIUM to Color(0xFFF9A825), Level.LOW to Color(0xFFC62828))

private fun money(value: Double, code: String) = NumberFormat.getCurrencyInstance().apply { currency = Currency.getInstance(code) }.format(value)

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

/** The chip shows `?` only when the currency is unclear or no rate exists. */
private fun ScanItem.label(home: String) = converted?.let { "≈ ${money(it, home)}" } ?: "${price.candidate.raw} ?"

@Composable
private fun ScanItem.speech(home: String): String {
    val amount = price.candidate.amount.stripTrailingZeros().toPlainString()
    val level = price.level.word()
    return converted?.let { stringResource(R.string.speech_converted, amount, name(price.candidate.currency), "%.2f".format(it), name(home), level) }
        ?: stringResource(R.string.speech_unconverted, amount, name(price.candidate.currency), level)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ScanScreen(frames: FrameSource? = null, onSettings: () -> Unit = {}) {
    val context = LocalContext.current
    val container = (context.applicationContext as LensFxApp).container
    val vm = viewModel { ScanViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    var popup by remember(settings.displayMode) { mutableStateOf<Int?>(null) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    // The launcher has a saved key, so a result after process death reaches the new view model (G8).
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.importImage { decodeImage(context, it) } } }
    val session = if (frames == null) rememberCameraSession(vm::submit, vm::reportError) else null
    if (frames != null) LaunchedEffect(frames) { vm.startStatic(frames) }
    val source = container.sourceOf(settings)
    val notice by container.notice.collectAsStateWithLifecycle()
    // The new location currency shows for 4 seconds after a country change (PICKER-FAILURES A3).
    notice?.let { LaunchedEffect(it) { delay(NOTICE_MS); container.clearNotice() } }
    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = Color.Black) {
        Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
            if (session != null) CameraPreview(Modifier.fillMaxSize(), session)
            if (state.still != null) Box(Modifier.fillMaxSize().background(Color.Black))
            (state.still ?: state.frame)?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            val unclear = { id: Int -> state.items.firstOrNull { it.price.id == id }?.price?.candidate?.currency == null }
            val tap = { id: Int -> if (unclear(id)) { picking = PRICE; vm.select(id) } else if (state.still == null) vm.toggleLock(id) else vm.select(id) }
            if (settings.displayMode == DisplayMode.DOTS) Dots(
                state.items, state.frameWidth, state.frameHeight, settings.homeCurrency, popup,
                { id -> vm.select(id); if (unclear(id)) picking = PRICE else popup = id.takeIf { it != popup } },
                { popup = null },
            ) else Chips(state.items, state.frameWidth, state.frameHeight, settings.homeCurrency, state.selectedId, state.still != null, tap)
            BottomBar(state, vm, session, notice, source, { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.align(Alignment.BottomCenter))
            TopBar(source, settings.homeCurrency, { picking = SOURCE }, vm::swap, { picking = HOME }, onSettings, settings.displayMode, { vm.setMode(if (settings.displayMode == DisplayMode.DOTS) DisplayMode.NUMBERS else DisplayMode.DOTS) }, Modifier.align(Alignment.TopCenter))
        }
    }
    picking?.let { which ->
        val current = if (which == HOME) settings.homeCurrency else source
        CurrencyPicker(
            selected = current,
            options = ((rates?.rates?.keys ?: emptySet()) + current).sorted(),
            suggested = listOfNotNull(currencyOfCountry(container.country), settings.homeCurrency, source),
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

/** A price whose box center is outside the visible crop is not drawn (it is not clamped to the edge). */
private fun ScanItem.visible(w: Int, h: Int, fit: Triple<Float, Float, Float>) = fit.let { (s, dx, dy) ->
    (dx + (price.box.left + price.box.right) / 2 * s) in 0f..w.toFloat() && (dy + (price.box.top + price.box.bottom) / 2 * s) in 0f..h.toFloat()
}

/** Dots mode. A dot of 14 dp sits on the center of the price box (the number only, docs/TRACKING-FAILURES.md M1). Its target is 48 dp. A tap shows ONE popup with the conversion; a second tap, a tap on the popup or a tap elsewhere hides it. Dots do not lock (docs/SCAN-FAILURES.md, Opus review). */
@Composable
private fun Dots(all: List<ScanItem>, fw: Int, fh: Int, home: String, popupId: Int?, onDot: (Int) -> Unit, onHide: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    val (scale, dx, dy) = fit(w, h, fw, fh)
    val items = all.filter { it.visible(w, h, Triple(scale, dx, dy)) }
    val gap = with(LocalDensity.current) { POPUP_GAP.roundToPx() }
    fun cx(i: ScanItem) = dx + (i.price.box.left + i.price.box.right) / 2 * scale
    fun cy(i: ScanItem) = dy + (i.price.box.top + i.price.box.bottom) / 2 * scale
    if (popupId != null) Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onHide))
    items.withIndex().sortedBy { (_, i) -> i.price.id == popupId || i.price.lockState != LockState.NONE }.forEach { (index, i) ->
        val on = i.price.id == popupId || i.price.lockState != LockState.NONE
        val speech = stringResource(R.string.dot_speech, i.price.candidate.amount.stripTrailingZeros().toPlainString(), name(i.price.candidate.currency))
        val state = i.price.lockState.word()
        val label = stringResource(R.string.dot_convert)
        Box(
            Modifier.layout { m, c ->
                val p = m.measure(c)
                layout(p.width, p.height) { p.place((cx(i) - p.width / 2).roundToInt().coerceIn(0, maxOf(0, w - p.width)), (cy(i) - p.height / 2).roundToInt().coerceIn(0, maxOf(0, h - p.height))) }
            }.size(MIN_TOUCH).testTag("dot_$index")
                .semantics(mergeDescendants = true) { contentDescription = speech; state?.let { stateDescription = it } }
                .clickable(onClickLabel = label) { onDot(i.price.id) },
            contentAlignment = Alignment.Center,
        ) {
            if (i.price.lockState == LockState.VERIFYING) CircularProgressIndicator({ i.price.lockProgress }, Modifier.size(28.dp).clearAndSetSemantics {}, color = Color.White, strokeWidth = 2.dp)
            Box(Modifier.size(if (on) DOT_SIZE + 4.dp else DOT_SIZE).border(1.dp, Color.Black, CircleShape).padding(1.dp).border(2.dp, Color.White, CircleShape).padding(2.dp).clip(CircleShape).background(DOT_COLORS.getValue(i.price.level)))
        }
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

/** The chip sits above the price box. It goes below only when there is no room at the top. It stays inside the screen. A verifying, locked or unsure chip is drawn last. */
@Composable
private fun Chips(all: List<ScanItem>, fw: Int, fh: Int, home: String, selectedId: Int?, still: Boolean, onTap: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    val (scale, dx, dy) = fit(w, h, fw, fh)
    val items = all.filter { it.visible(w, h, Triple(scale, dx, dy)) }
    val colors = MaterialTheme.colorScheme
    items.sortedBy { it.price.id == selectedId || it.price.lockState != LockState.NONE }.forEach { i ->
        val lock = i.price.lockState.takeIf { !still }
        val selected = i.price.id == selectedId && still
        val speech = i.speech(home)
        val state = if (still) stringResource(if (selected) R.string.state_selected else R.string.state_unselected) else lock.word()
        val action = when {
            still -> if (i.price.candidate.currency == null) R.string.chip_choose else R.string.chip_select
            lock == LockState.NONE -> R.string.chip_verify
            else -> R.string.chip_unlock
        }
        val label = stringResource(action)
        val (container, content) = when {
            lock == LockState.LOCKED -> colors.tertiaryContainer to colors.onTertiaryContainer
            lock == LockState.UNSURE -> colors.errorContainer to colors.onErrorContainer
            selected -> colors.primaryContainer to colors.onPrimaryContainer
            else -> colors.surfaceContainerHigh to colors.onSurface
        }
        val solid = lock == LockState.LOCKED || lock == LockState.UNSURE
        Surface(
            Modifier.layout { m, c ->
                val p = m.measure(c)
                val above = dy + i.price.box.top * scale - p.height
                val y = (if (above < 0) dy + i.price.box.bottom * scale else above).roundToInt().coerceIn(0, maxOf(0, h - p.height))
                val x = (dx + i.price.box.left * scale).roundToInt().coerceIn(0, maxOf(0, w - p.width))
                layout(p.width, p.height) { p.place(x, y) }
            }.testTag("chip_${i.price.id}")
                .semantics(mergeDescendants = true) { contentDescription = speech; state?.let { stateDescription = it } }
                .clickable(onClickLabel = label) { onTap(i.price.id) },
            shape = RoundedCornerShape(16.dp),
            color = container.copy(alpha = if (solid) 1f else if (i.price.level == Level.LOW) CHIP_ALPHA_LOW else CHIP_ALPHA),
            contentColor = content,
            border = if (solid) BorderStroke(2.dp, content) else null,
        ) {
            Row(Modifier.sizeIn(minWidth = MIN_TOUCH, minHeight = MIN_TOUCH).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                if (lock == LockState.VERIFYING) CircularProgressIndicator({ i.price.lockProgress }, Modifier.size(18.dp).clearAndSetSemantics {}, strokeWidth = 2.dp)
                lock.mark()?.let { Text(it, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                Text(i.label(home), style = MaterialTheme.typography.titleMedium)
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

/** Round 48 dp button on a dark scrim for the bottom row. */
@Composable
private fun RoundButton(icon: Int, description: String, tag: String, enabled: Boolean, on: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.size(MIN_TOUCH).clip(CircleShape).background(if (on) Color.White else Color.Black.copy(alpha = BAR_SCRIM))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).testTag(tag).semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
) { Icon(painterResource(icon), null, Modifier.clearAndSetSemantics {}, tint = if (on) Color.Black else Color.White) }

/** Live: gallery, shutter, light, the hints and an error text. Still: the raw read of the selected chip, the photo check and Retake. */
@Composable
private fun BottomBar(state: ScanState, vm: ScanViewModel, session: CameraSession?, notice: String?, sourceCode: String, onGallery: () -> Unit, modifier: Modifier) {
    // The light goes off when the photo is taken (T-L2): the still does not need it.
    LaunchedEffect(state.still != null) { if (state.still != null) session?.torch(false) }
    if (state.still == null) Column(modifier.fillMaxWidth().safeDrawingPadding().padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        state.error?.let { Text(stringResource(R.string.panel_error, it), Modifier.padding(8.dp).testTag("panel_error"), color = Color.White) }
        when {
            notice != null -> Hint(stringResource(R.string.notice_country, sourceCode, Locale.Builder().setRegion(notice).build().displayCountry), "notice_country")
            state.items.any { it.price.lockState == LockState.UNSURE } -> Hint(stringResource(R.string.hint_unsure), "hint_unsure")
            state.items.isEmpty() && state.error == null -> Hint(stringResource(R.string.hint_point), "hint_point")
        }
        val label = stringResource(R.string.action_take_photo)
        val galleryLabel = stringResource(R.string.action_gallery)
        Box(Modifier.fillMaxWidth()) {
            Box(
                Modifier.align(Alignment.Center).size(80.dp).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape).background(Color.White)
                    .clickable(enabled = !state.capturing, role = Role.Button) { vm.shutter(session?.let { s -> { s.capture() } }) }.testTag("shutter").semantics { contentDescription = label },
            )
            RoundButton(R.drawable.ic_gallery, galleryLabel, "gallery", !state.capturing, false, Modifier.align(Alignment.CenterStart).padding(start = 32.dp), onGallery)
            if (session?.hasTorch == true) RoundButton(
                R.drawable.ic_flash, stringResource(if (session.torchOn) R.string.action_torch_off else R.string.action_torch_on), "torch", true, session.torchOn, Modifier.align(Alignment.CenterEnd).padding(end = 32.dp),
            ) { session.torch(!session.torchOn) }
        }
    } else Panel(state, vm.settings.collectAsStateWithLifecycle().value.homeCurrency, vm::retake, modifier)
}

@Composable
private fun Panel(state: ScanState, home: String, onRetake: () -> Unit, modifier: Modifier) {
    val shown = state.items.firstOrNull { it.price.id == state.selectedId }
    val unclear = stringResource(R.string.currency_unclear)
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().safeDrawingPadding().padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val text = state.error?.let { stringResource(R.string.panel_error, it) }
                ?: shown?.let { stringResource(R.string.panel_read, it.price.candidate.raw, it.price.candidate.currency ?: unclear) }
                ?: stringResource(if (state.capturing) R.string.scan_reading else R.string.scan_no_price)
            Column(Modifier.weight(1f)) {
                Text(text, Modifier.testTag("panel_raw"), style = MaterialTheme.typography.titleMedium)
                // The conversion of the shown price, large: the reason the user took the photo.
                shown?.converted?.takeIf { state.error == null }?.let { Text("≈ ${money(it, home)}", Modifier.testTag("panel_converted"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
                state.check?.let { Text(stringResource(if (it.agrees) R.string.check_agrees else R.string.check_differs, it.photoRaw), Modifier.testTag("panel_check"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            }
            Button(onRetake, Modifier.testTag("retake")) { Text(stringResource(R.string.action_retake)) }
        }
    }
}
