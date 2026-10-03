package dev.lalogo.lensfx.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.lalogo.lensfx.R
import java.text.Normalizer
import java.util.Currency

private const val AUTO_TAG = "currency_AUTO"
private val MARKS = Regex("\\p{M}+")

private fun fold(text: String) = MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

private fun currencyOrNull(code: String) = runCatching { Currency.getInstance(code) }.getOrNull()

fun currencyLabel(code: String): String = currencyOrNull(code)?.let { "$code · ${it.displayName}" } ?: code

fun filterCurrencies(options: List<String>, query: String): List<String> =
    fold(query.trim()).let { q -> options.distinct().filter { code ->
        val c = currencyOrNull(code)
        listOf(code, c?.displayName.orEmpty(), c?.symbol.orEmpty()).any { fold(it).contains(q) }
    } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyPicker(
    selected: String?,
    options: List<String>,
    allowAuto: Boolean,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = filterCurrencies(options, query)
    val showAuto = allowAuto && query.isBlank()
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (shown.indexOf(selected) + if (showAuto) 1 else 0).coerceAtLeast(0),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            label = { Text(stringResource(R.string.picker_search)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("currency_search"),
        )
        LazyColumn(state = listState, modifier = Modifier.testTag("currency_picker")) {
            if (showAuto) item(key = AUTO_TAG) { PickerRow(stringResource(R.string.settings_source_auto), selected == null, AUTO_TAG) { onSelect(null) } }
            items(shown, key = { it }) { code -> PickerRow(currencyLabel(code), code == selected, "currency_$code") { onSelect(code) } }
            if (shown.isEmpty() && !showAuto) item { Text(stringResource(R.string.picker_none), modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

/** The selected row has a filled background, bold text and a check mark. */
@Composable
private fun PickerRow(label: String, isSelected: Boolean, tag: String, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(label, fontWeight = if (isSelected) FontWeight.Bold else null) },
    trailingContent = { if (isSelected) Text("✓", fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics {}) },
    colors = ListItemDefaults.colors(containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
    modifier = Modifier.padding(horizontal = 12.dp).clip(MaterialTheme.shapes.small).selectable(isSelected, role = Role.RadioButton, onClick = onClick).testTag(tag),
)
