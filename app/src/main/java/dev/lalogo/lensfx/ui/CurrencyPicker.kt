package dev.lalogo.lensfx.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.lalogo.lensfx.R
import java.text.Normalizer
import java.util.Currency
import java.util.Locale

private val MARKS = Regex("\\p{M}+")
private const val REGIONAL_A = 0x1F1E6

private fun fold(text: String) = MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

private fun currencyOrNull(code: String) = runCatching { Currency.getInstance(code) }.getOrNull()

/** Country of an ISO 4217 code: its first two letters (EUR: the EU). Null for codes with no country (XAU, XDR, XOF) (PICKER-FAILURES A5). */
private val COUNTRIES = Locale.getISOCountries().toSet()

private fun regionOf(code: String) = if (code == "EUR") "EU" else code.take(2).takeIf { code.length == 3 && it in COUNTRIES }

/** Flag emoji from the two regional letters, or an empty text. */
private fun flagOf(code: String) = regionOf(code)?.let { r -> r.map { String(Character.toChars(REGIONAL_A + (it - 'A'))) }.joinToString("") }.orEmpty()

/** Country name in the device language ("Japón"), or an empty text. */
private fun countryName(code: String) = regionOf(code)?.let { runCatching { Locale.Builder().setRegion(it).build().displayCountry }.getOrNull() }.orEmpty()

fun currencyLabel(code: String): String = currencyOrNull(code)?.let { "$code · ${it.displayName}" } ?: code

/** Case and accent free search over the code, the currency name, the symbol and the country name (A4). */
fun filterCurrencies(options: List<String>, query: String): List<String> =
    fold(query.trim()).let { q ->
        options.distinct().filter { code ->
            val c = currencyOrNull(code)
            listOf(code, c?.displayName.orEmpty(), c?.symbol.orEmpty(), countryName(code)).any { fold(it).contains(q) }
        }
    }

/**
 * Searchable currency sheet. No "Auto" row (A1): the user picks one real currency. [suggested] (location, home, current) comes first when the
 * search is empty (A6). Rows show the flag, the code, the name and the symbol.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyPicker(selected: String, options: List<String>, suggested: List<String>, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = filterCurrencies(options, query)
    val top = if (query.isBlank()) suggested.distinct().filter { it in options } else emptyList()
    val listState = rememberLazyListState()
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
            if (top.isNotEmpty()) {
                header(R.string.picker_suggested)
                items(top, key = { "top_$it" }) { code -> PickerRow(code, code == selected, "currency_top_$code") { onSelect(code) } }
                header(R.string.picker_all)
            }
            items(shown, key = { it }) { code -> PickerRow(code, code == selected, "currency_$code") { onSelect(code) } }
            if (shown.isEmpty()) item { Text(stringResource(R.string.picker_none), modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

private fun LazyListScope.header(title: Int) = item(key = "h_$title") {
    Text(
        stringResource(title),
        Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** Flag, code (bold), name below, symbol at the end. The selected row has a filled background and a check mark. */
@Composable
private fun PickerRow(code: String, isSelected: Boolean, tag: String, onClick: () -> Unit) {
    val c = currencyOrNull(code)
    ListItem(
        leadingContent = { Text(flagOf(code), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.clearAndSetSemantics {}) },
        headlineContent = { Text(code, fontWeight = FontWeight.Bold) },
        supportingContent = c?.let { cur ->
            // The country only when the currency name does not hold it already ("US Dollar · United States", not "UAE Dirham · UAE").
            { Text(listOf(cur.displayName, countryName(code).takeUnless { n -> cur.displayName.contains(n, ignoreCase = true) }.orEmpty()).filter(String::isNotBlank).joinToString(" · ")) }
        },
        trailingContent = {
            Text(
                listOfNotNull(c?.symbol?.takeIf { it != code }, "✓".takeIf { isSelected }).joinToString("  "),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isSelected) FontWeight.Bold else null,
            )
        },
        colors = ListItemDefaults.colors(containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
        modifier = Modifier.padding(horizontal = 12.dp).clip(MaterialTheme.shapes.small).selectable(isSelected, role = Role.RadioButton, onClick = onClick).testTag(tag),
    )
}
