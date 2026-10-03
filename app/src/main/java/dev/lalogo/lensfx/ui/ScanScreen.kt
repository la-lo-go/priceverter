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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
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

private val LEVEL_COLOR = mapOf(Level.HIGH to Color(0xFF2E7D32), Level.MEDIUM to Color(0xFFF9A825), Level.LOW to Color(0xFFC62828))

private fun money(value: Double, code: String) = NumberFormat.getCurrencyInstance().apply { currency = Currency.getInstance(code) }.format(value)

private fun name(code: String?) = code?.let { runCatching { Currency.getInstance(it).displayName }.getOrDefault(it) } ?: "unknown currency"

private fun percent(i: ScanItem) = (i.price.confidence * 100).roundToInt()

private fun ScanItem.label(home: String) = when {
    converted == null -> "${price.candidate.raw} ?"
    price.level == Level.LOW -> "≈ ${money(converted, home)} ?"
    else -> "≈ ${money(converted, home)}"
}

private fun ScanItem.speech(home: String) =
    "${price.candidate.amount.stripTrailingZeros().toPlainString()} ${name(price.candidate.currency)}, " +
        (converted?.let { "about ${"%.2f".format(it)} ${name(home)}" } ?: "no conversion") + ", ${price.level.name.lowercase()} confidence"

private fun age(ms: Long) = (ms / 60_000).let { m -> if (m < 60) "$m min" else if (m < 2880) "${m / 60} h" else "${m / 1440} d" }

private fun sourceText(r: Rates) = when (r.source) {
    RatesSource.NETWORK -> "Live rates, ${r.date} (online)"
    RatesSource.CACHE -> "Saved rates, ${r.date} (offline)"
    RatesSource.SEED -> "Built-in rates, ${r.date} (offline)"
}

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
        Box(Modifier.fillMaxSize()) {
            if (frames == null) CameraPreview(Modifier.fillMaxSize(), vm::submit, vm::reportError)
            state.frame?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            Chips(state.items, state.frameWidth, state.frameHeight, settings.homeCurrency, vm::toggleLock)
            Panel(state.items, state.error, state.frozen, rates, settings.homeCurrency, settings.forceOffline, vm::toggleFreeze, Modifier.align(Alignment.BottomCenter))
            TextButton(onSettings, Modifier.align(Alignment.TopEnd).safeDrawingPadding().testTag("settings_button").semantics { contentDescription = "Settings" }) { Text("⚙", style = MaterialTheme.typography.headlineMedium) }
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
        Surface(
            Modifier.offset { IntOffset((dx + i.price.box.left * scale).roundToInt(), (dy + i.price.box.bottom * scale).roundToInt()) }
                .alpha(if (i.price.level == Level.LOW) 0.55f else 0.92f).testTag("chip_${i.price.id}")
                .semantics(mergeDescendants = true) { contentDescription = i.speech(home) }
                .clickable { onTap(i.price.id) },
            shape = RoundedCornerShape(16.dp),
            color = if (i.price.locked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ) { Text(i.label(home), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.titleMedium) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Panel(items: List<ScanItem>, error: String?, frozen: Boolean, rates: Rates?, home: String, forceOffline: Boolean, onFreeze: () -> Unit, modifier: Modifier) {
    val shown = items.firstOrNull { it.price.locked } ?: items.maxByOrNull { it.price.confidence }
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (shown == null) Text(if (frozen) "Frozen" else "Camera ready", Modifier.testTag("panel_state"), style = MaterialTheme.typography.titleMedium)
                else Text("Read: ${shown.price.candidate.raw}", Modifier.testTag("panel_raw"), style = MaterialTheme.typography.titleLarge)
                if (rates == null) LoadingIndicator(Modifier.testTag("panel_loading"))
                Button(onFreeze, Modifier.testTag("freeze")) { Text(if (frozen) "Resume" else "Freeze") }
            }
            shown?.let { Details(it, rates, home) }
            error?.let { Text("Error: $it", Modifier.testTag("panel_error"), color = MaterialTheme.colorScheme.error) }
            Text(if (rates == null) "Loading rates" else sourceText(rates), Modifier.testTag("panel_source"))
            if (rates != null && (forceOffline || rates.source != RatesSource.NETWORK)) Text(stringResource(R.string.offline_label, age(rates.ageMillis(System.currentTimeMillis()))), Modifier.testTag("panel_offline"), color = MaterialTheme.colorScheme.tertiary)
            Text("These are reference rates, not bank rates.", Modifier.testTag("panel_note"), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Details(i: ScanItem, rates: Rates?, home: String) {
    val cur = i.price.candidate.currency
    Text("Currency: ${cur ?: "unclear"}", Modifier.testTag("panel_currency"))
    Text("Confidence: ${percent(i)}% (${i.price.level.name.lowercase()})", Modifier.testTag("panel_confidence"), color = LEVEL_COLOR.getValue(i.price.level))
    val rate = cur?.let { rates?.convert(1.0, it, home) }
    Text(rate?.let { "Rate: 1 $cur = ${"%.4f".format(it)} $home" } ?: "Rate: none", Modifier.testTag("panel_rate"))
    rates?.let { Text("Rate age: ${age(it.ageMillis(System.currentTimeMillis()))}", Modifier.testTag("panel_age")) }
}
