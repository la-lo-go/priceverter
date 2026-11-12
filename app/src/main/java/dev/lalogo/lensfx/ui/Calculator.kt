package dev.lalogo.lensfx.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import dev.lalogo.lensfx.data.CalcFocus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.LineHeightStyle
import dev.lalogo.lensfx.R
import dev.lalogo.lensfx.calc.CalcEntry
import dev.lalogo.lensfx.calc.amountOf
import dev.lalogo.lensfx.calc.display
import dev.lalogo.lensfx.calc.evaluate
import dev.lalogo.lensfx.calc.format
import dev.lalogo.lensfx.calc.hasOps
import dev.lalogo.lensfx.data.Settings
import dev.lalogo.lensfx.fx.Rates
import dev.lalogo.lensfx.fx.convert
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Currency
import kotlin.math.round

private val KEY_GAP = 10.dp
private val CALC_SIDE_HEIGHT = 56.dp
private val CALC_SWAP_WIDTH = 56.dp
private const val KEYPAD_WEIGHT = 1.35f
private const val VALUE_DECIMALS = 10
private const val PERCENT = 100
private const val BIG_SP = 64
private const val MIN_SHRINK = 0.4f

/** The line height of a number, so the two amounts sit near each other (L6). */
private const val NUMBER_LINE = 1.1f

/** The space between the two amounts (L6). */
private val LINE_GAP = 12.dp

/** The amount and the swap memory survive the close of the calculator and the process death (docs/CALC-FAILURES.md O6, S5). */
val CalcEntrySaver = listSaver<CalcEntry, String?>({ listOf(it.expr, it.after, it.before, it.bottom.toString()) }) { CalcEntry(it[0].orEmpty(), it[1], it[2], it[3] == "true") }

/** Decimals of a currency (F1). A code with no decimals rule (XAU) uses 2. */
internal fun digitsOf(code: String) = runCatching { Currency.getInstance(code).defaultFractionDigits }.getOrDefault(2).takeIf { it >= 0 } ?: 2

private enum class Tone { DIGIT, OP, CLEAR, CAMERA, EQUALS }

private class CalcKey(val tag: String, val label: String, val tone: Tone, val desc: String? = null, val icon: Int? = null, val onTap: () -> Unit)

/** One line: its text, its currency, the "= value" line under a typed amount, and the state of the line. */
private data class Line(val text: String, val code: String, val value: String?, val typed: Boolean, val maxSp: Int, val fee: String? = null)

/** What the two lines show. A new [swapped] value slides the lines; other changes update them in place (L3). */
private data class Lines(val swapped: Boolean, val top: Line, val bottom: Line)

/**
 * The currency calculator (docs/CALC-FAILURES.md). The user types on one line, the other line shows the conversion. A tap on the other line
 * moves the typing there (T1 to T4), so the user can make an offer in either currency. The order is local first, then saved, so the lines never
 * show a half swap. [onPick] gets true for the prices side of the camera pair (C4).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Calculator(
    source: String,
    home: String,
    rates: Rates?,
    settings: Settings,
    entry: CalcEntry,
    onEntry: (CalcEntry) -> Unit,
    onPick: (Boolean) -> Unit,
    onSwapped: (Boolean) -> Unit,
    onClose: () -> Unit,
    onSettings: () -> Unit,
    onShowing: (Boolean) -> Unit,
    onOffer: (String, Double) -> Unit,
    onNewBargain: () -> Unit,
    onBargainMode: (Boolean) -> Unit,
    modifier: Modifier,
) {
    var swapped by remember(settings.calcSwapped) { mutableStateOf(settings.calcSwapped) }
    val top = if (swapped) home else source
    val bottom = if (swapped) source else home
    val typedCode = if (entry.bottom) bottom else top
    val otherCode = if (entry.bottom) top else bottom
    val digits = digitsOf(otherCode)
    val value = evaluate(entry.expr)
    // The fee goes on the way to home and comes off on the way back, so the two lines always agree (E2, E3).
    val fee = if (otherCode == home) settings.feeFactor else 1 / settings.feeFactor
    val result = value?.let { rates?.convert(it, typedCode, otherCode) }?.let { BigDecimal(it * fee).setScale(digits, RoundingMode.HALF_UP).toDouble() }
    val typed = display(entry.expr)
    val sub = value?.takeIf { hasOps(entry.expr) }?.let { v -> "= " + format(v, 0, VALUE_DECIMALS, settings.autoPowers) }
    val other = when {
        value == null -> stringResource(R.string.calc_error)
        // Zero is zero in every currency, also with no rates yet (Z1).
        value == 0.0 -> "0"
        result == null -> "?"
        else -> format(result, if (result == round(result)) 0 else digits, digits, settings.autoPowers)
    }
    fun big(code: String, isTyped: Boolean) = when (settings.calcFocus) {
        CalcFocus.TYPED -> isTyped
        CalcFocus.PRICES -> code == source
        CalcFocus.HOME -> code == home
    }
    val feeText = settings.fee?.let { stringResource(R.string.calc_fee, it.stripTrailingZeros().toPlainString()) }
    fun line(code: String, isTyped: Boolean) =
        Line(if (isTyped) typed else other, code, sub.takeIf { isTyped }, isTyped, if (big(code, isTyped)) BIG_SP else settings.calcSmall.sp, feeText.takeIf { code == home })
    val lines = Lines(swapped, line(top, !entry.bottom), line(bottom, entry.bottom))
    var turns by remember { mutableIntStateOf(0) }
    val swap = {
        turns++
        onEntry(entry.swap(result, digits))
        swapped = !swapped
        onSwapped(swapped)
    }
    val onLine = { toBottom: Boolean -> onEntry(entry.moveTo(toBottom, result, digits)) }.takeIf { settings.calcTapEdit }
    // The seller reads the prices currency: the typed amount, or the conversion when the user types on the home line (W1, W2).
    val forSeller = if (typedCode == source) value else result
    var showing by rememberSaveable { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf(false) }
    // The caller turns its swipe off while the seller screen shows, so a drag on it moves nothing (W8).
    val sellerShown = showing && forSeller != null
    DisposableEffect(sellerShown) { onShowing(sellerShown); onDispose { onShowing(false) } }
    // Bargain mode: "=" saves the seller value as the next offer, rounded to its currency; the same value two times in a row is saved once (H1, M2).
    val equals = {
        onEntry(entry.total())
        val last = settings.bargain?.takeIf { it.currency == source }?.offers?.lastOrNull()
        forSeller?.takeIf { settings.calcBargain && it > 0 }?.let { BigDecimal.valueOf(it).setScale(digitsOf(source), RoundingMode.HALF_UP).toDouble() }
            ?.takeIf { it != last }?.let { onOffer(source, it) }
        Unit
    }
    Surface(modifier, color = MaterialTheme.colorScheme.surface) {
        Box {
            Column(Modifier.fillMaxWidth().safeDrawingPadding().testTag("calc_screen")) {
                CalcTop(onSettings, onClose, { showing = true }.takeIf { forSeller != null && entry.expr.isNotEmpty() }, settings.calcBargain, onBargainMode)
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(LINE_GAP, Alignment.CenterVertically), horizontalAlignment = Alignment.End,
                ) {
                    // The amounts take the space that is left: the bar is measured first, so it always fits (L10).
                    CalcLines(lines, onLine, Modifier.weight(1f).fillMaxWidth())
                    if (settings.calcBargain) {
                        // A discount on a plain price (D1 to D4); the amount is rounded to the decimals of its currency.
                        val discountOf = { p: Int -> onEntry(CalcEntry(amountOf((value ?: 0.0) * (PERCENT - p) / PERCENT, digitsOf(typedCode)), bottom = entry.bottom)) }
                            .takeIf { !hasOps(entry.expr) && (value ?: 0.0) > 0 }
                        // An offer goes on the prices line: the bottom line when the order is swapped (H3).
                        BargainBar(discountOf, settings.bargain, source, { onEntry(CalcEntry(amountOf(it, digitsOf(source)), bottom = swapped)) }) { history = true }
                    }
                }
                CalcSides(top, bottom, turns, { onPick(!swapped) }, { onPick(swapped) }, swap)
                Keypad(keys(entry, onEntry, onClose, equals), Modifier.weight(KEYPAD_WEIGHT).fillMaxWidth().padding(16.dp))
            }
            ShowScreen(showing, forSeller, source, digitsOf(source)) { showing = false }
            // "New bargain" closes the sheet: the user goes back to the calculator to start (H4).
            if (history) BargainHistory(settings.bargain, settings.pastBargains, { onNewBargain(); history = false }) { history = false }
        }
    }
}

/**
 * The top row: settings and the bargain mode in the start corner (O9, M1), in the middle the same handle as on the camera (O10), and "show to the seller" in the end
 * corner (W1). [onShow] is null when there is nothing to show (W3).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CalcTop(onSettings: () -> Unit, onClose: () -> Unit, onShow: (() -> Unit)?, bargain: Boolean, onBargain: (Boolean) -> Unit) = Box(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 4.dp)) {
    val label = stringResource(R.string.settings_title)
    val showLabel = stringResource(R.string.calc_show)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(onSettings, modifier = Modifier.size(MIN_TOUCH).testTag("calc_settings").semantics { contentDescription = label }, shapes = IconButtonDefaults.shapes()) {
            Icon(painterResource(R.drawable.ic_settings), null, Modifier.clearAndSetSemantics {})
        }
        val bargainLabel = stringResource(R.string.calc_bargain_mode)
        FilledIconToggleButton(bargain, onBargain, shapes = IconButtonDefaults.toggleableShapes(), modifier = Modifier.size(MIN_TOUCH).testTag("calc_bargain_mode").semantics { contentDescription = bargainLabel }) {
            Icon(painterResource(R.drawable.ic_handshake), null, Modifier.clearAndSetSemantics {})
        }
    }
    Handle(stringResource(R.string.calc_close), "calc_handle", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.align(Alignment.Center), onClose)
    FilledTonalIconButton(
        { onShow?.invoke() }, modifier = Modifier.align(Alignment.CenterEnd).size(MIN_TOUCH).testTag("calc_show").semantics { contentDescription = showLabel },
        enabled = onShow != null, shapes = IconButtonDefaults.shapes(),
    ) { Icon(painterResource(R.drawable.ic_present), null, Modifier.clearAndSetSemantics {}) }
}

/**
 * A number on one line, up to [maxSp]: smaller when long or when the height is short, down to 40 %, then cut at the start (F8, B1, B5, L10).
 */
@Composable
private fun Number(text: String, color: Color, tag: String, maxSp: Int, bold: Boolean, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxWidth()) {
    // The automatic size fits the width only: the height that is left caps the size, so a short screen does not cut the digits (L10).
    val fit = with(LocalDensity.current) { (maxHeight / NUMBER_LINE).toSp().value }.coerceAtMost(maxSp.toFloat())
    BasicText(
    text, Modifier.fillMaxWidth().testTag(tag),
    style = TextStyle(
        color = color, textAlign = TextAlign.End, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        lineHeight = NUMBER_LINE.em, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    ),
    maxLines = 1, overflow = TextOverflow.StartEllipsis, softWrap = false,
    autoSize = TextAutoSize.StepBased(minFontSize = minOf(maxSp * MIN_SHRINK, fit).sp, maxFontSize = fit.sp, stepSize = 1.sp),
)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CalcLines(lines: Lines, onLine: ((Boolean) -> Unit)?, modifier: Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LINE_GAP, Alignment.CenterVertically), horizontalAlignment = Alignment.End) {
        // Each line gets at most half of the height, so the code under the bottom number is never cut (L10).
        Slot(lines, true, "calc_top", onLine?.let { { it(false) } }, Modifier.weight(1f, fill = false)) { it.top }
        Slot(lines, false, "calc_bottom", onLine?.let { { it(true) } }, Modifier.weight(1f, fill = false)) { it.bottom }
    }

/** One line in its place. On a swap the top value moves down and the bottom value moves up: they change places (L3). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Slot(lines: Lines, top: Boolean, tag: String, onTap: (() -> Unit)?, modifier: Modifier, pick: (Lines) -> Line) {
    val dir = if (top) 1 else -1
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    AnimatedContent(
        lines, modifier.fillMaxWidth(), contentKey = { it.swapped }, label = tag, contentAlignment = if (top) Alignment.BottomEnd else Alignment.TopEnd,
        transitionSpec = { ((slideInVertically(spec) { it * dir } + fadeIn()) togetherWith (slideOutVertically(spec) { it * dir } + fadeOut())).using(SizeTransform(clip = false)) },
    ) { CalcLine(pick(it), top, tag, onTap) }
}

/**
 * One line. The typed line has the text color and a dot before its code; the other line has the primary color. A tap on the other line moves
 * the typing there (T1). The two numbers are near each other: the top line has its code above the number, the bottom line below it (L6).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CalcLine(l: Line, top: Boolean, tag: String, onTap: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.calc_type_here, l.code)
    // No clip here: a rounded clip cut the corner of the last digit and of the code.
    val tap = if (onTap != null && !l.typed) Modifier.clickable(onClickLabel = label, onClick = onTap) else Modifier
    Column(
        tap.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // The code and the "= value" line are measured first; the number takes the height that is left (L10).
        val parts = listOf<@Composable ColumnScope.() -> Unit>(
            {
                val color = if (!l.typed) colors.primary else if (l.text.isEmpty()) colors.onSurfaceVariant else colors.onSurface
                Number(l.text.ifEmpty { "0" }, color, tag, l.maxSp, !l.typed, Modifier.weight(1f, fill = false))
            },
            { l.value?.let { Text(it, Modifier.testTag("calc_value"), style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant, maxLines = 1) } },
            {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (l.typed) Box(Modifier.size(8.dp).clip(CircleShape).background(colors.primary))
                    Text(l.code, Modifier.testTag("${tag}_code"), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    l.fee?.let { Text(it, Modifier.testTag("calc_fee"), style = MaterialTheme.typography.labelLarge, color = colors.tertiary) }
                }
            },
        )
        (if (top) parts.reversed() else parts).forEach { it() }
    }
}

/** The two currencies with the swap between them, as one connected group like the side toggle of the picker (C2, C4, L3). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CalcSides(top: String, bottom: String, turns: Int, onTop: () -> Unit, onBottom: () -> Unit, onSwap: () -> Unit) {
    val angle by animateFloatAsState(turns * 180f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "calc_swap_turn")
    val colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
    val swapLabel = stringResource(R.string.calc_swap)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        Side(top, 0, "calc_side_top", 1, onTop)
        ToggleButton(
            false, { onSwap() }, Modifier.width(CALC_SWAP_WIDTH).height(CALC_SIDE_HEIGHT).testTag("calc_swap").semantics { contentDescription = swapLabel },
            shapes = connectedShapes(1, 3), colors = colors, contentPadding = PaddingValues(0.dp),
        ) { Icon(painterResource(R.drawable.ic_swap), null, Modifier.rotate(angle).clearAndSetSemantics {}) }
        Side(bottom, 2, "calc_side_bottom", -1, onBottom)
    }
}

/** One side: the currency name, with no flag. The codes cross on a swap: the top one comes in from the right, the bottom one from the left. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun androidx.compose.foundation.layout.RowScope.Side(code: String, i: Int, tag: String, dir: Int, onClick: () -> Unit) {
    val label = stringResource(R.string.calc_side, code)
    val colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
    ToggleButton(
        false, { onClick() }, Modifier.weight(1f).height(CALC_SIDE_HEIGHT).testTag(tag).semantics { contentDescription = label },
        shapes = connectedShapes(i, 3), colors = colors, contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        AnimatedContent(
            code, Modifier.clipToBounds().clearAndSetSemantics {}, label = "calc_side_code",
            transitionSpec = { (slideInHorizontally { it * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir } + fadeOut()) },
        ) { c ->
            val name = runCatching { Currency.getInstance(c).displayName.replaceFirstChar { it.titlecase() } }.getOrDefault(c)
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * The keys, row by row. Parentheses, the root and the power key of a phone calculator are gone. ×10ˣ helps with large currencies (K6).
 * "=" turns the amount into its value (K19). The camera key goes back to the camera (O5).
 */
@Composable
private fun keys(entry: CalcEntry, onEntry: (CalcEntry) -> Unit, onClose: () -> Unit, onEquals: () -> Unit): List<List<CalcKey>> {
    val sep = DecimalFormatSymbols.getInstance().decimalSeparator
    fun digit(d: Char) = CalcKey("calc_key_$d", d.toString(), Tone.DIGIT) { onEntry(entry.key(d)) }
    @Composable fun op(c: Char, label: String, tag: String, desc: Int) = CalcKey(tag, label, Tone.OP, stringResource(desc)) { onEntry(entry.key(c)) }
    return listOf(
        listOf(
            CalcKey("calc_clear", "AC", Tone.CLEAR, stringResource(R.string.calc_clear)) { onEntry(entry.clear()) },
            CalcKey("calc_close", "", Tone.CAMERA, stringResource(R.string.calc_close), R.drawable.ic_camera, onClose),
            op('E', "×10ˣ", "calc_exp", R.string.calc_exp),
            op('/', "÷", "calc_div", R.string.calc_div),
        ),
        listOf(digit('7'), digit('8'), digit('9'), op('*', "×", "calc_mul", R.string.calc_mul)),
        listOf(digit('4'), digit('5'), digit('6'), op('-', "−", "calc_sub", R.string.calc_sub)),
        listOf(digit('1'), digit('2'), digit('3'), op('+', "+", "calc_add", R.string.calc_add)),
        listOf(
            CalcKey("calc_key_dot", sep.toString(), Tone.DIGIT, stringResource(R.string.calc_point)) { onEntry(entry.key('.')) },
            digit('0'),
            CalcKey("calc_del", "", Tone.DIGIT, stringResource(R.string.calc_delete), R.drawable.ic_backspace) { onEntry(entry.delete()) },
            CalcKey("calc_equals", "=", Tone.EQUALS, stringResource(R.string.calc_equals), onTap = onEquals),
        ),
    )
}

/** The rows share the free height. A key is at least 48 dp high (L5). */
@Composable
private fun Keypad(rows: List<List<CalcKey>>, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(KEY_GAP)) {
    rows.forEach { row ->
        Row(Modifier.weight(1f).heightIn(min = MIN_TOUCH).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
            row.forEach { k -> CalcButton(k, Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

/** A round key that morphs to a rounded square while pressed, with a short haptic tap (L1, L2, L4). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CalcButton(k: CalcKey, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val (bg, fg) = when (k.tone) {
        Tone.DIGIT -> c.surfaceContainerHigh to c.onSurface
        Tone.OP -> c.secondaryContainer to c.onSecondaryContainer
        Tone.CLEAR -> c.tertiaryContainer to c.onTertiaryContainer
        Tone.CAMERA -> c.primary to c.onPrimary
        Tone.EQUALS -> c.primaryContainer to c.onPrimaryContainer
    }
    val haptic = LocalHapticFeedback.current
    Button(
        { haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap); k.onTap() },
        modifier = modifier.testTag(k.tag).semantics { k.desc?.let { contentDescription = it } },
        shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(bg, fg), contentPadding = PaddingValues(4.dp),
    ) {
        val inner = if (k.desc != null) Modifier.clearAndSetSemantics {} else Modifier
        if (k.icon != null) Icon(painterResource(k.icon), null, inner.size(28.dp))
        else BasicText(
            k.label, inner, style = TextStyle(color = LocalContentColor.current, textAlign = TextAlign.Center), maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 30.sp, stepSize = 1.sp),
        )
    }
}
