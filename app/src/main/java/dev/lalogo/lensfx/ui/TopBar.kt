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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
private const val COMPACT_FONT = 1.5f
private const val SWAP_SLIDE_MS = 1_000L
private val MODE_ICONS = mapOf(DisplayMode.REPLACE to R.drawable.ic_translate, DisplayMode.DOTS to R.drawable.ic_dots)
private val MODE_LABELS = mapOf(DisplayMode.REPLACE to R.string.mode_to_replace, DisplayMode.DOTS to R.string.mode_to_dots)

/** A code that changes slides in from the other side after a swap tap, and fades after any other change (B6-8, B6-11). */
private fun AnimatedContentTransitionScope<String>.move(swapped: Boolean, fromRight: Boolean): ContentTransform {
    if (!swapped) return fadeIn() togetherWith fadeOut()
    val dir = if (fromRight) 1 else -1
    return (slideInHorizontally { it * dir } + fadeIn()) togetherWith (slideOutHorizontally { it * dir } + fadeOut())
}

/** One side of the pair: a small caption and the code (no flag, E7-3). */
@Composable
private fun Side(code: String, caption: String, description: String, tag: String, compact: Boolean, slide: () -> Boolean, fromRight: Boolean, onClick: () -> Unit) = Column(
    Modifier.sizeIn(minWidth = MIN_TOUCH, minHeight = MIN_TOUCH).clip(RoundedCornerShape(24.dp))
        .clickable(role = Role.Button, onClick = onClick).testTag(tag).semantics { contentDescription = description }.padding(horizontal = 12.dp, vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
) {
    if (!compact) Text(caption, Modifier.clearAndSetSemantics {}, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    AnimatedContent(code, transitionSpec = { move(slide(), fromRight) }, label = tag) { c ->
        Text(c, Modifier.clearAndSetSemantics {}, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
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
        modifier.fillMaxWidth().safeDrawingPadding().padding(4.dp).semantics { isTraversalGroup = true; traversalIndex = -1f },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.clip(RoundedCornerShape(28.dp)).background(Color.Black.copy(alpha = BAR_SCRIM)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Side(source, stringResource(if (detected) R.string.bar_caption_detected else R.string.bar_caption_prices), sourceLabel, "bar_source", compact, slide, true, onSource)
            Box(
                Modifier.size(MIN_TOUCH).clip(CircleShape).clickable(role = Role.Button) { turns++; swapAt = System.currentTimeMillis(); onSwap() }
                    .testTag("bar_swap").semantics { contentDescription = swapLabel },
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_swap), null, Modifier.rotate(angle).clearAndSetSemantics {}, tint = Color.White) }
            Side(home, stringResource(R.string.bar_caption_home), stringResource(R.string.bar_home, home), "bar_home", compact, slide, false, onHome)
        }
        // One dark pill behind all segments, so the ones that are not on also show on a dark picture (M8-4).
        ToggleGroup(
            DisplayMode.entries, mode, onMode, { "mode_${it.name}" }, { stringResource(MODE_LABELS.getValue(it)) }, overlayToggleColors(),
            Modifier.clip(RoundedCornerShape(28.dp)).background(Color.Black.copy(alpha = BAR_SCRIM)).padding(4.dp), tooltip = true,
        ) { Icon(painterResource(MODE_ICONS.getValue(it)), null) }
    }
}
