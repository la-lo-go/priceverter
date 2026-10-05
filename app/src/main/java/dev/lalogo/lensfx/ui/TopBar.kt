package dev.lalogo.lensfx.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.lalogo.lensfx.R
import dev.lalogo.lensfx.data.DisplayMode

internal const val BAR_SCRIM = 0.65f
internal val MIN_TOUCH = 48.dp

/** The same margin on the top, left and right edges of every floating control (docs/EXPRESSIVE-FAILURES.md T5). */
internal val EDGE = 16.dp
internal const val COMPACT_FONT = 1.5f
private const val SWAP_SLIDE_MS = 1_000L
private val MODE_ICONS = mapOf(DisplayMode.REPLACE to R.drawable.ic_translate, DisplayMode.DOTS to R.drawable.ic_dots)
private val MODE_LABELS = mapOf(DisplayMode.REPLACE to R.string.mode_to_replace, DisplayMode.DOTS to R.string.mode_to_dots)

/** A code that changes slides in from the other side after a swap tap, and fades after any other change (B6-8, B6-11). */
private fun AnimatedContentTransitionScope<String>.move(swapped: Boolean, fromRight: Boolean): ContentTransform {
    if (!swapped) return fadeIn() togetherWith fadeOut()
    val dir = if (fromRight) 1 else -1
    return (slideInHorizontally { it * dir } + fadeIn()) togetherWith (slideOutHorizontally { it * dir } + fadeOut())
}

/** One side of the pair: a small caption and the code (no flag, E7-3). A tonal button in the connected group; [shape] squares the side that touches the swap button. */
@Composable
private fun Side(code: String, caption: String, description: String, tag: String, compact: Boolean, slide: () -> Boolean, fromRight: Boolean, shape: Shape, auto: Boolean, onClick: () -> Unit) = FilledTonalButton(
    onClick, Modifier.fillMaxHeight().sizeIn(minWidth = MIN_TOUCH, minHeight = MIN_TOUCH).testTag(tag).semantics { contentDescription = description },
    shape = shape, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (!compact) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (auto) Icon(painterResource(R.drawable.ic_auto), null, Modifier.size(12.dp).clearAndSetSemantics {})
            Text(caption, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        AnimatedContent(code, transitionSpec = { move(slide(), fromRight) }, label = tag) { c ->
            Text(c, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * `Prices CODE ⇄ Home CODE` and the mode group (docs/SCAN-FAILURES.md T1 to T12, B6-8 to B6-11, E7-1, E7-3, E7-4, M8-1, M8-4, M8-6). The
 * settings button is in the bottom row, away from the mode group.
 */
@Composable
fun TopBar(source: String, detected: Boolean, home: String, onSource: () -> Unit, onSwap: () -> Unit, onHome: () -> Unit, mode: DisplayMode, onMode: (DisplayMode) -> Unit, modifier: Modifier) {
    var turns by remember { mutableIntStateOf(0) }
    var swapAt by remember { mutableLongStateOf(0L) }
    val angle by animateFloatAsState(turns * 180f, label = "swap")
    val slide = { System.currentTimeMillis() - swapAt < SWAP_SLIDE_MS }
    val compact = LocalDensity.current.fontScale >= COMPACT_FONT
    val sourceLabel = stringResource(if (detected) R.string.bar_source_detected else R.string.bar_source, source)
    val swapLabel = stringResource(R.string.bar_swap)
    Row(
        modifier.fillMaxWidth().safeDrawingPadding().padding(EDGE).semantics { isTraversalGroup = true; traversalIndex = -1f },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // One connected group on a solid backing: the sides are round on the outside and squared where they touch the swap button, which is squared too.
        Row(Modifier.groupBacking().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween), verticalAlignment = Alignment.CenterVertically) {
            Side(source, stringResource(if (detected) R.string.bar_caption_detected else R.string.bar_caption_prices), sourceLabel, "bar_source", compact, slide, true, connectedShapes(0, 3).shape, detected, onSource)
            FilledIconButton(
                { turns++; swapAt = System.currentTimeMillis(); onSwap() }, Modifier.width(MIN_TOUCH).fillMaxHeight().testTag("bar_swap").semantics { contentDescription = swapLabel },
                shape = connectedShapes(1, 3).shape,
            ) { Icon(painterResource(R.drawable.ic_swap), null, Modifier.rotate(angle).clearAndSetSemantics {}) }
            Side(home, stringResource(R.string.bar_caption_home), stringResource(R.string.bar_home, home), "bar_home", compact, slide, false, connectedShapes(2, 3).shape, false, onHome)
        }
        ToggleGroup(
            DisplayMode.entries, mode, onMode, { "mode_${it.name}" }, { stringResource(MODE_LABELS.getValue(it)) }, overlayToggleColors(), Modifier.groupBacking(), tooltip = true,
        ) { Icon(painterResource(MODE_ICONS.getValue(it)), null) }
    }
}
