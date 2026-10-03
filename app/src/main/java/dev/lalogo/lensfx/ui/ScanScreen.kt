package dev.lalogo.lensfx.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.lalogo.lensfx.LensFxApp
import dev.lalogo.lensfx.R
import dev.lalogo.lensfx.camera.CameraPreview
import dev.lalogo.lensfx.camera.FrameSource
import dev.lalogo.lensfx.pipeline.ScanItem
import dev.lalogo.lensfx.pipeline.ScanViewModel
import dev.lalogo.lensfx.tracking.Level
import java.text.NumberFormat
import java.util.Currency
import kotlin.math.roundToInt

private const val CHIP_ALPHA = 0.92f
private const val CHIP_ALPHA_LOW = 0.8f
private const val SCRIM_ALPHA = 0.55f
private val MIN_TOUCH = 48.dp
private val YEN = listOf("CNY", "JPY")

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
    val container = (LocalContext.current.applicationContext as LensFxApp).container
    val vm = viewModel { ScanViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    if (frames != null) LaunchedEffect(frames) { vm.startStatic(frames) }
    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = Color.Black) {
        Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
            if (frames == null) CameraPreview(Modifier.fillMaxSize(), vm::submit, vm::reportError)
            state.frame?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            Chips(state.items, state.frameWidth, state.frameHeight, settings.homeCurrency) { id ->
                if (state.items.firstOrNull { it.price.id == id }?.price?.candidate?.currency == null) choosing = true else vm.tap(id)
            }
            Panel(state.items, state.error, state.frozen, vm::resume, Modifier.align(Alignment.BottomCenter))
            val settingsLabel = stringResource(R.string.settings_title)
            Box(
                Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(4.dp).sizeIn(minWidth = MIN_TOUCH, minHeight = MIN_TOUCH).clip(CircleShape)
                    .background(Color.Black.copy(alpha = SCRIM_ALPHA)).clickable(onClick = onSettings).testTag("settings_button")
                    .semantics { contentDescription = settingsLabel; traversalIndex = -1f },
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_settings), null, Modifier.clearAndSetSemantics {}, tint = Color.White) }
        }
    }
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(stringResource(R.string.choose_currency)) },
        confirmButton = { Row(Modifier.semantics { testTagsAsResourceId = true }) { YEN.forEach { c -> TextButton({ vm.setSource(c); choosing = false }, Modifier.testTag("choose_$c")) { Text(c) } } } },
    )
}

/** The chip sits above the price box. It goes below only when there is no room at the top. It stays inside the screen. */
@Composable
private fun Chips(items: List<ScanItem>, fw: Int, fh: Int, home: String, onTap: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    val scale = if (fw > 0 && fh > 0) minOf(w / fw.toFloat(), h / fh.toFloat()) else 0f
    val dx = (w - fw * scale) / 2
    val dy = (h - fh * scale) / 2
    items.sortedBy { it.price.locked }.forEach { i ->
        val speech = i.speech(home)
        val lockState = stringResource(if (i.price.locked) R.string.state_locked else R.string.state_unlocked)
        val label = stringResource(if (i.price.candidate.currency == null) R.string.chip_choose else if (i.price.locked) R.string.chip_unlock else R.string.chip_lock)
        val container = if (i.price.locked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
        Surface(
            Modifier.layout { m, c ->
                val p = m.measure(c)
                val above = dy + i.price.box.top * scale - p.height
                val y = (if (above < 0) dy + i.price.box.bottom * scale else above).roundToInt().coerceIn(0, maxOf(0, h - p.height))
                val x = (dx + i.price.box.left * scale).roundToInt().coerceIn(0, maxOf(0, w - p.width))
                layout(p.width, p.height) { p.place(x, y) }
            }.testTag("chip_${i.price.id}")
                .semantics(mergeDescendants = true) { contentDescription = speech; stateDescription = lockState }
                .clickable(onClickLabel = label) { onTap(i.price.id) },
            shape = RoundedCornerShape(16.dp),
            color = container.copy(alpha = if (i.price.level == Level.LOW) CHIP_ALPHA_LOW else CHIP_ALPHA),
            contentColor = if (i.price.locked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        ) {
            Box(Modifier.sizeIn(minWidth = MIN_TOUCH, minHeight = MIN_TOUCH).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Text(i.label(home), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** One line: the raw read and the detected currency. Resume shows only while the frame is frozen. */
@Composable
private fun Panel(items: List<ScanItem>, error: String?, frozen: Boolean, onResume: () -> Unit, modifier: Modifier) {
    val shown = items.firstOrNull { it.price.locked } ?: items.maxByOrNull { it.price.confidence }
    val unclear = stringResource(R.string.currency_unclear)
    val frozenState = stringResource(R.string.state_frozen)
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().safeDrawingPadding().padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val text = error?.let { stringResource(R.string.panel_error, it) }
                ?: shown?.let { stringResource(R.string.panel_read, it.price.candidate.raw, it.price.candidate.currency ?: unclear) }
                ?: stringResource(R.string.scan_placeholder)
            Text(text, Modifier.weight(1f).testTag("panel_raw"), style = MaterialTheme.typography.titleLarge)
            if (frozen) Button(onResume, Modifier.testTag("resume").semantics { stateDescription = frozenState }) { Text(stringResource(R.string.action_resume)) }
        }
    }
}
