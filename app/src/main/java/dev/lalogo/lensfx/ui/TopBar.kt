package dev.lalogo.lensfx.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
private val PILL_HEIGHT = 56.dp
private val MODE_ICONS = mapOf(DisplayMode.REPLACE to R.drawable.ic_translate, DisplayMode.DOTS to R.drawable.ic_dots)
private val MODE_LABELS = mapOf(DisplayMode.REPLACE to R.string.mode_to_replace, DisplayMode.DOTS to R.string.mode_to_dots)

/**
 * One pill, `[sparkle] CNY → EUR`, and the mode group (docs/EXPRESSIVE-FAILURES.md S1 to S10). The pill opens the picker, which has the
 * Prices and Home sides. The settings button is in the bottom row, away from the mode group.
 */
@Composable
fun TopBar(source: String, detected: Boolean, home: String, onPrices: () -> Unit, mode: DisplayMode, onMode: (DisplayMode) -> Unit, modifier: Modifier) {
    val label = stringResource(if (detected) R.string.bar_pill_detected else R.string.bar_pill, source, home)
    Row(
        modifier.fillMaxWidth().safeDrawingPadding().padding(EDGE).semantics { isTraversalGroup = true; traversalIndex = -1f },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalButton(onPrices, Modifier.height(PILL_HEIGHT).testTag("bar_source").semantics { contentDescription = label }, contentPadding = PaddingValues(horizontal = 20.dp)) {
            Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
                if (detected) Icon(painterResource(R.drawable.ic_auto), null, Modifier.padding(end = 8.dp).size(18.dp))
                Text(source, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                Icon(painterResource(R.drawable.ic_arrow_forward), null, Modifier.padding(horizontal = 8.dp).size(20.dp))
                Text(home, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
        ToggleGroup(
            DisplayMode.entries, mode, onMode, { "mode_${it.name}" }, { stringResource(MODE_LABELS.getValue(it)) }, overlayToggleColors(), Modifier.groupBacking(), tooltip = true,
        ) { Icon(painterResource(MODE_ICONS.getValue(it)), null) }
    }
}
