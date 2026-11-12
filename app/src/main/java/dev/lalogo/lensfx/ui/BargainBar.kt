package dev.lalogo.lensfx.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.lalogo.lensfx.R
import dev.lalogo.lensfx.calc.format
import dev.lalogo.lensfx.data.Bargain
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** The discount chips (D1). */
private val DISCOUNTS = listOf(5, 10, 20, 30)
private const val PERCENT = 100

/** An amount with the decimals of its currency, and no decimals for a whole number. */
private fun amount(v: Double, code: String) = digitsOf(code).let { d -> format(v, if (v % 1 == 0.0) 0 else d, d, false) }

/** The change from [from] to [to] in percent, with its sign: "−40 %", "+39 %", "0 %". */
private fun change(from: Double, to: Double) = ((to - from) / from * PERCENT).roundToInt().let { if (it > 0) "+$it %" else if (it < 0) "−${-it} %" else "0 %" }

/** Down is good for the buyer: primary. Up: error. No change: the plain text color. */
@Composable
private fun trend(from: Double, to: Double) = MaterialTheme.colorScheme.let { if (to < from) it.primary else if (to > from) it.error else it.onSurfaceVariant }

/**
 * The bargain mode bar, just under the two amounts (docs/CALC-FAILURES.md D1 to D4, H1 to H3, H11): the discount chips when a plain price is
 * typed ([discountOf] null else), and one light line with the offers of the bargain. "=" saves an offer; there is no extra button.
 */
@Composable
fun BargainBar(discountOf: ((Int) -> Unit)?, bargain: Bargain?, sellerCode: String, onPick: (Double) -> Unit, onHistory: () -> Unit) =
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End) {
        AnimatedVisibility(discountOf != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            // The chips scroll when a large font makes them wider than the screen.
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DISCOUNTS.forEach { p -> Chip(stringResource(R.string.calc_disc, p), "calc_disc_$p") { discountOf?.invoke(p) } }
            }
        }
        OfferLine(bargain, sellerCode, onPick, onHistory)
    }

/** One discount chip. */
@Composable
private fun Chip(text: String, tag: String, onClick: () -> Unit) = Surface(
    onClick, Modifier.heightIn(min = 36.dp).testTag(tag), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
) { Text(text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge) }

/**
 * The offers as one line of text: "300 ↓180 ↑250 +39 %". Each step has its arrow in the trend color; the last offer is bold and the change is
 * only for the last step. A tap on an offer loads it (H3); the history button opens the sheet (H6). With no offer, a short hint (H1).
 */
@Composable
private fun OfferLine(bargain: Bargain?, sellerCode: String, onPick: (Double) -> Unit, onHistory: () -> Unit) {
    val offers = bargain?.offers.orEmpty()
    val code = bargain?.currency ?: sellerCode
    val scroll = rememberScrollState()
    LaunchedEffect(offers.size) { scroll.animateScrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().heightIn(min = MIN_TOUCH), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (offers.isEmpty()) Text(stringResource(R.string.bargain_hint), Modifier.testTag("bargain_hint"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            offers.forEachIndexed { i, v ->
                val prev = offers.getOrNull(i - 1)
                val arrow = prev?.let { if (v < it) "↓" else if (v > it) "↑" else "=" }.orEmpty()
                Text(
                    arrow + amount(v, code),
                    Modifier.clip(CircleShape).clickable(enabled = code == sellerCode) { onPick(v) }.testTag("offer_$i").padding(horizontal = 6.dp, vertical = 8.dp),
                    color = prev?.let { trend(it, v) } ?: MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall, fontWeight = if (i == offers.lastIndex) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
                )
            }
            if (offers.size > 1) Text(
                change(offers[offers.lastIndex - 1], offers.last()), Modifier.padding(start = 4.dp).testTag("offer_change"),
                color = trend(offers[offers.lastIndex - 1], offers.last()), style = MaterialTheme.typography.labelMedium,
            )
        }
        val label = stringResource(R.string.calc_bargain_history)
        IconButton(onHistory, Modifier.testTag("calc_bargain_history").semantics { contentDescription = label }) {
            Icon(painterResource(R.drawable.ic_history), null, Modifier.size(20.dp).clearAndSetSemantics {}, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The bargain history (H4, H6, H7). The current bargain is a card: its last offer large, the offers small, the total change and a chart.
 * "New bargain" is at the top. The past bargains are short rows, newest first. A chart shows only with 2 offers or more: one point says nothing.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun BargainHistory(current: Bargain?, past: List<Bargain>, onNew: () -> Unit, onDismiss: () -> Unit) = ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }.testTag("bargain_sheet").padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.calc_bargain_history), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            if (current != null) FilledTonalButton(onNew, Modifier.testTag("calc_bargain_new")) { Text(stringResource(R.string.calc_bargain_new)) }
        }
        if (current == null && past.isEmpty()) Text(stringResource(R.string.bargain_none), Modifier.padding(vertical = 12.dp).testTag("bargain_none"), style = MaterialTheme.typography.bodyLarge)
        current?.let { NowCard(it) }
        if (past.isNotEmpty()) Text(
            stringResource(R.string.bargain_earlier), Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        )
        LazyColumn { itemsIndexed(past) { i, b -> PastRow(b, i) } }
    }
}

/** The current bargain: the last offer is the large number (H6). */
@Composable
private fun NowCard(b: Bargain) = Surface(Modifier.fillMaxWidth().testTag("bargain_now"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.bargain_now) + " · " + b.currency, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(amount(b.offers.last(), b.currency), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            if (b.offers.size > 1) Text(
                b.offers.dropLast(1).joinToString(" → ") { amount(it, b.currency) } + " · " + change(b.offers.first(), b.offers.last()),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
            )
        }
        Sparkline(b.offers, 88.dp, 32.dp)
    }
}

/** One past bargain on one short row: date, first and last offer, total change, small chart (H6). */
@Composable
private fun PastRow(b: Bargain, i: Int) = Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("bargain_item_$i"), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(b.started)) + " · " + b.currency, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(listOf(b.offers.first(), b.offers.last()).distinct().joinToString(" → ") { amount(it, b.currency) }, style = MaterialTheme.typography.bodyMedium)
    }
    if (b.offers.size > 1) Text(change(b.offers.first(), b.offers.last()), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelMedium, color = trend(b.offers.first(), b.offers.last()))
    Sparkline(b.offers, 56.dp, 20.dp)
}

/** A small line chart of the offers. Nothing for fewer than 2 offers (H6); the same width is kept, so the rows line up. */
@Composable
private fun Sparkline(offers: List<Double>, w: Dp, h: Dp) {
    val color = MaterialTheme.colorScheme.primary
    if (offers.size < 2) { Spacer(Modifier.size(w, h)); return }
    Canvas(Modifier.size(w, h).clearAndSetSemantics {}) {
        val lo = offers.min()
        val span = (offers.max() - lo).takeIf { it > 0 } ?: 1.0
        val step = size.width / (offers.size - 1)
        val points = offers.mapIndexed { i, v -> Offset(i * step, (size.height * (1 - (v - lo) / span)).toFloat()) }
        drawPath(Path().apply { moveTo(points[0].x, points[0].y); points.drop(1).forEach { lineTo(it.x, it.y) } }, color, style = Stroke(1.5.dp.toPx()))
        drawCircle(color, 2.5.dp.toPx(), points.last())
    }
}
