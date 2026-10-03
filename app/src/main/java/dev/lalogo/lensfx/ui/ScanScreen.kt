package dev.lalogo.lensfx.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.lalogo.lensfx.LensFxApp
import dev.lalogo.lensfx.R
import dev.lalogo.lensfx.camera.CameraPreview
import dev.lalogo.lensfx.camera.FrameSource
import dev.lalogo.lensfx.fx.Rates
import dev.lalogo.lensfx.fx.RatesSource
import dev.lalogo.lensfx.fx.ageMillis
import dev.lalogo.lensfx.fx.convert
import dev.lalogo.lensfx.pipeline.ScanItem
import dev.lalogo.lensfx.pipeline.ScanViewModel
import dev.lalogo.lensfx.tracking.Level
import java.text.NumberFormat
import java.util.Currency
import kotlin.math.roundToInt

private const val CHIP_ALPHA = 0.92f
private const val CHIP_ALPHA_LOW = 0.85f
private const val PANEL_MAX_HEIGHT = 0.4f
private val MIN_TOUCH = 48.dp

private fun money(value: Double, code: String) = NumberFormat.getCurrencyInstance().apply { currency = Currency.getInstance(code) }.format(value)

@Composable
private fun name(code: String?) = code?.let { runCatching { Currency.getInstance(it).displayName }.getOrDefault(it) } ?: stringResource(R.string.unknown_currency)

private fun percent(i: ScanItem) = (i.price.confidence * 100).roundToInt()

@Composable
private fun Level.word() = stringResource(
    when (this) {
        Level.HIGH -> R.string.level_high
        Level.MEDIUM -> R.string.level_medium
        Level.LOW -> R.string.level_low
    },
)

private fun ScanItem.label(home: String) = when {
    converted == null -> "${price.candidate.raw} ?"
    price.level == Level.LOW -> "≈ ${money(converted, home)} ?"
    else -> "≈ ${money(converted, home)}"
}

@Composable
private fun ScanItem.speech(home: String): String {
    val amount = price.candidate.amount.stripTrailingZeros().toPlainString()
    val level = price.level.word()
    return converted?.let { stringResource(R.string.speech_converted, amount, name(price.candidate.currency), "%.2f".format(it), name(home), level) }
        ?: stringResource(R.string.speech_unconverted, amount, name(price.candidate.currency), level)
}

@Composable
private fun age(ms: Long) = (ms / 60_000).toInt().let { m ->
    if (m < 60) stringResource(R.string.age_min, m) else if (m < 2880) stringResource(R.string.age_hour, m / 60) else stringResource(R.string.age_day, m / 1440)
}

@Composable
private fun sourceText(r: Rates) = stringResource(
    when (r.source) {
        RatesSource.NETWORK -> R.string.source_network
        RatesSource.CACHE -> R.string.source_cache
        RatesSource.SEED -> R.string.source_seed
    },
    r.date,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ScanScreen(frames: FrameSource? = null, onSettings: () -> Unit = {}) {
    val container = (LocalContext.current.applicationContext as LensFxApp).container
    val vm = viewModel { ScanViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    if (frames != null) LaunchedEffect(frames) { vm.startStatic(frames) }
    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = Color.Black) {
        Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
            if (frames == null) CameraPreview(Modifier.fillMaxSize(), vm::submit, vm::reportError)
            state.frame?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            Chips(state.items, state.frameWidth, state.frameHeight, settings.homeCurrency, vm::toggleLock)
            Panel(state.items, state.error, state.frozen, rates, settings.homeCurrency, settings.forceOffline, vm::toggleFreeze, Modifier.align(Alignment.BottomCenter))
            val settingsLabel = stringResource(R.string.settings_title)
            TextButton(
                onSettings,
                Modifier.align(Alignment.TopEnd).safeDrawingPadding().sizeIn(minWidth = MIN_TOUCH, minHeight = MIN_TOUCH).testTag("settings_button")
                    .semantics { contentDescription = settingsLabel; traversalIndex = -1f },
            ) { Text("⚙", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.headlineMedium) }
        }
    }
}

@Composable
private fun Chips(items: List<ScanItem>, fw: Int, fh: Int, home: String, onTap: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    val scale = if (fw > 0 && fh > 0) minOf(w / fw.toFloat(), h / fh.toFloat()) else 0f
    val dx = (w - fw * scale) / 2
    val dy = (h - fh * scale) / 2
    items.forEach { i ->
        val speech = i.speech(home)
        val lockState = stringResource(if (i.price.locked) R.string.state_locked else R.string.state_unlocked)
        val container = if (i.price.locked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
        Surface(
            Modifier.offset { IntOffset((dx + i.price.box.left * scale).roundToInt(), (dy + i.price.box.bottom * scale).roundToInt()) }
                .testTag("chip_${i.price.id}")
                .semantics(mergeDescendants = true) { contentDescription = speech; stateDescription = lockState }
                .clickable(onClickLabel = stringResource(if (i.price.locked) R.string.chip_unlock else R.string.chip_lock)) { onTap(i.price.id) },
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Panel(items: List<ScanItem>, error: String?, frozen: Boolean, rates: Rates?, home: String, forceOffline: Boolean, onFreeze: () -> Unit, modifier: Modifier) {
    val shown = items.firstOrNull { it.price.locked } ?: items.maxByOrNull { it.price.confidence }
    val freezeState = stringResource(if (frozen) R.string.state_frozen else R.string.state_live)
    Surface(
        modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * PANEL_MAX_HEIGHT),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (shown == null) Text(stringResource(if (frozen) R.string.state_frozen else R.string.scan_placeholder), Modifier.weight(1f).testTag("panel_state"), style = MaterialTheme.typography.titleMedium)
                else Text(stringResource(R.string.panel_read, shown.price.candidate.raw), Modifier.weight(1f).testTag("panel_raw"), style = MaterialTheme.typography.titleLarge)
                if (rates == null) LoadingIndicator(Modifier.testTag("panel_loading"))
                Button(onFreeze, Modifier.testTag("freeze").semantics { stateDescription = freezeState }) { Text(stringResource(if (frozen) R.string.action_resume else R.string.action_freeze)) }
            }
            shown?.let { Details(it, rates, home) }
            error?.let { Text(stringResource(R.string.panel_error, it), Modifier.testTag("panel_error"), color = MaterialTheme.colorScheme.error) }
            Text(if (rates == null) stringResource(R.string.panel_loading_rates) else sourceText(rates), Modifier.testTag("panel_source"))
            if (rates != null && (forceOffline || rates.source != RatesSource.NETWORK)) {
                Text(stringResource(R.string.offline_label, age(rates.ageMillis(System.currentTimeMillis()))), Modifier.testTag("panel_offline"), color = MaterialTheme.colorScheme.tertiary)
            }
            Text(stringResource(R.string.settings_rates_note), Modifier.testTag("panel_note"), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Details(i: ScanItem, rates: Rates?, home: String) {
    val cur = i.price.candidate.currency
    Text(stringResource(R.string.panel_currency, cur ?: stringResource(R.string.currency_unclear)), Modifier.testTag("panel_currency"))
    Text(stringResource(R.string.panel_confidence, percent(i), i.price.level.word()), Modifier.testTag("panel_confidence"))
    val rate = cur?.let { rates?.convert(1.0, it, home) }
    Text(rate?.let { stringResource(R.string.panel_rate, cur, "%.4f".format(it), home) } ?: stringResource(R.string.panel_rate_none), Modifier.testTag("panel_rate"))
    rates?.let { Text(stringResource(R.string.panel_age, age(it.ageMillis(System.currentTimeMillis()))), Modifier.testTag("panel_age")) }
}
