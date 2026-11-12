package dev.lalogo.lensfx.ui

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lalogo.lensfx.R
import java.text.NumberFormat
import java.util.Currency
import kotlin.math.round

private const val SHOW_START_SCALE = 0.92f
private val SHOW_BUTTON = 56.dp

/** [v] as money in [code] ("CN¥1,280"): no decimals for a whole number, else the decimals of the currency (W1). */
private fun moneyOf(v: Double, code: String, digits: Int) = runCatching {
    NumberFormat.getCurrencyInstance().apply {
        currency = Currency.getInstance(code)
        minimumFractionDigits = if (v == round(v)) 0 else digits
        maximumFractionDigits = digits
    }.format(v)
}.getOrDefault("$v $code")

/**
 * Show to the seller (docs/CALC-FAILURES.md W1 to W7): the amount in [code] as large as it fits, and the currency name. "Turn" turns the amount
 * a half turn for a person on the other side; the buttons stay for the user. While it shows, the screen stays on at full brightness.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShowScreen(visible: Boolean, amount: Double?, code: String, digits: Int, onClose: () -> Unit) = AnimatedVisibility(
    visible && amount != null,
    enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleIn(MaterialTheme.motionScheme.fastSpatialSpec(), SHOW_START_SCALE),
    exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), SHOW_START_SCALE),
) {
    BackHandler(onBack = onClose)
    BrightAndAwake()
    var turned by rememberSaveable { mutableStateOf(false) }
    val angle by animateFloatAsState(if (turned) 180f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "show_turn")
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize().testTag("show_screen"), color = colors.surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth().graphicsLayer { rotationZ = angle }, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(
                    moneyOf(amount ?: 0.0, code, digits), Modifier.fillMaxWidth().testTag("show_amount"),
                    style = TextStyle(color = colors.onSurface, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold),
                    maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 200.sp, stepSize = 2.sp),
                )
                Text(
                    runCatching { Currency.getInstance(code).displayName.replaceFirstChar { it.titlecase() } }.getOrDefault(code),
                    Modifier.testTag("show_name"), style = MaterialTheme.typography.headlineSmall, color = colors.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton({ turned = !turned }, modifier = Modifier.weight(1f).height(SHOW_BUTTON).testTag("show_turn"), shapes = ButtonDefaults.shapes()) {
                    Icon(painterResource(R.drawable.ic_swap), null, Modifier.rotate(90f).clearAndSetSemantics {})
                    Text(stringResource(R.string.show_turn), Modifier.padding(start = 8.dp))
                }
                Button(onClose, modifier = Modifier.weight(1f).height(SHOW_BUTTON).testTag("show_close"), shapes = ButtonDefaults.shapes()) {
                    Icon(painterResource(R.drawable.ic_close), null, Modifier.clearAndSetSemantics {})
                    Text(stringResource(R.string.show_close), Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

/** Full brightness and the screen on while the seller reads; both go back on close (W4). */
@Composable
private fun BrightAndAwake() {
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val old = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }; w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        onDispose { window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = old }; w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } }
    }
}
