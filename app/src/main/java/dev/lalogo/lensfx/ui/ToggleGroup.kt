package dev.lalogo.lensfx.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Colors on the camera picture, on a dark pill: clear, white when checked. */
@Composable
fun overlayToggleColors() = ToggleButtonDefaults.colors(
    containerColor = Color.Transparent,
    contentColor = Color.White,
    checkedContainerColor = Color.White,
    checkedContentColor = Color.Black,
)

/** Colors on a surface (panel, settings), like the sort selector of Passtick. */
@Composable
fun surfaceToggleColors() = ToggleButtonDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
)

/**
 * One choice of [options]: Material 3 connected toggle buttons, 48 dp high (docs/SCAN-FAILURES.md E7-4). Each button is a radio button for
 * TalkBack, with [describe] as its name and `tag_<index>` as its test tag. [weighted] makes the buttons share the row width.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun <T> ToggleGroup(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    tag: (T) -> String,
    describe: @Composable (T) -> String,
    colors: ToggleButtonColors,
    modifier: Modifier = Modifier,
    weighted: Boolean = false,
    tooltip: Boolean = false,
    content: @Composable RowScope.(T) -> Unit,
) = Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
    options.forEachIndexed { i, option ->
        val name = describe(option)
        val m = (if (weighted) Modifier.weight(1f) else Modifier)
        // A long press shows the name of an icon-only button (docs/SCAN-FAILURES.md T12-4).
        if (tooltip) TooltipBox(TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below), { PlainTooltip { Text(name) } }, rememberTooltipState()) {
            Toggle(option, options, i, selected, onSelect, tag, name, colors, Modifier, content)
        } else Toggle(option, options, i, selected, onSelect, tag, name, colors, m, content)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> Toggle(option: T, options: List<T>, i: Int, selected: T, onSelect: (T) -> Unit, tag: (T) -> String, name: String, colors: ToggleButtonColors, m: Modifier, content: @Composable RowScope.(T) -> Unit) {
    ToggleButton(
        checked = option == selected,
        onCheckedChange = { onSelect(option) },
        modifier = m.height(48.dp).testTag(tag(option)).semantics { role = Role.RadioButton; contentDescription = name },
        shapes = when (i) {
            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        },
        colors = colors,
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) { content(option) }
}
