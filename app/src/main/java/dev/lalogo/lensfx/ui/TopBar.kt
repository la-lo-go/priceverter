package dev.lalogo.lensfx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import dev.lalogo.lensfx.R

internal const val BAR_SCRIM = 0.65f
internal val MIN_TOUCH = 48.dp

/** One 48 dp target on the dark scrim. The text is white (AA contrast on any camera image). */
@Composable
private fun BarButton(text: String, description: String, tag: String, onClick: () -> Unit) = Box(
    Modifier.sizeIn(minWidth = MIN_TOUCH, minHeight = MIN_TOUCH).clickable(role = Role.Button, onClick = onClick).testTag(tag).semantics { contentDescription = description }.padding(horizontal = 10.dp),
    contentAlignment = Alignment.Center,
) { Text(text, Modifier.clearAndSetSemantics {}, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1) }

/** `source ▾ ⇄ home ▾` and the gear. [source] is the chosen or detected code (null: `Auto`). [auto] is true when the setting is Auto (docs/SCAN-FAILURES.md T1 to T12). */
@Composable
fun TopBar(source: String?, auto: Boolean, home: String, onSource: () -> Unit, onSwap: () -> Unit, onHome: () -> Unit, onSettings: () -> Unit, modifier: Modifier) {
    val autoWord = stringResource(R.string.settings_source_auto)
    val sourceText = source ?: autoWord
    val sourceLabel = stringResource(if (auto && source != null) R.string.bar_source_detected else R.string.bar_source, sourceText)
    val settingsLabel = stringResource(R.string.settings_title)
    Row(
        modifier.fillMaxWidth().safeDrawingPadding().padding(4.dp).semantics { isTraversalGroup = true; traversalIndex = -1f },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = BAR_SCRIM)), verticalAlignment = Alignment.CenterVertically) {
            BarButton("$sourceText ▾", sourceLabel, "bar_source", onSource)
            BarButton("⇄", stringResource(R.string.bar_swap), "bar_swap", onSwap)
            BarButton("$home ▾", stringResource(R.string.bar_home, home), "bar_home", onHome)
        }
        Box(
            Modifier.sizeIn(minWidth = MIN_TOUCH, minHeight = MIN_TOUCH).clip(CircleShape).background(Color.Black.copy(alpha = BAR_SCRIM))
                .clickable(onClick = onSettings).testTag("settings_button").semantics { contentDescription = settingsLabel },
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_settings), null, Modifier.clearAndSetSemantics {}, tint = Color.White) }
    }
}
