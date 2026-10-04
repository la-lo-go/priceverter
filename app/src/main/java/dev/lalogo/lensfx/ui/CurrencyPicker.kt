package dev.lalogo.lensfx.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.lalogo.lensfx.R
import java.text.Normalizer
import java.util.Currency
import java.util.Locale

private const val DISABLED_ALPHA = 0.38f
private val MARKS = Regex("\\p{M}+")
private const val REGIONAL_A = 0x1F1E6

private fun fold(text: String) = MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

private fun currencyOrNull(code: String) = runCatching { Currency.getInstance(code) }.getOrNull()

/** Country of an ISO 4217 code: its first two letters (EUR: the EU). Null for codes with no country (XAU, XDR, XOF) (PICKER-FAILURES A5). */
private val COUNTRIES = Locale.getISOCountries().toSet()

private fun regionOf(code: String) = if (code == "EUR") "EU" else code.take(2).takeIf { code.length == 3 && it in COUNTRIES }

/** Flag emoji from the two regional letters, or an empty text. */
internal fun flagOf(code: String) = regionOf(code)?.let { r -> r.map { String(Character.toChars(REGIONAL_A + (it - 'A'))) }.joinToString("") }.orEmpty()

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
 * search is empty (A6). Rows show the flag, the code, the name and the symbol. The [home] row says "Home", the [location] row says "Location".
 * The [disabled] row is the code of the other side: it cannot be picked, so the two sides never get equal (E7-1)
 * (H5-1 to H5-4). The sheet has a fixed full height and a [title], so it does not move when the list gets shorter (docs/SCAN-FAILURES.md B6-1 to B6-5).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun CurrencyPicker(
    title: String,
    selected: String?,
    options: List<String>,
    suggested: List<String>,
    home: String,
    location: String?,
    disabled: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    autoSelected: Boolean = false,
    onAuto: (() -> Unit)? = null,
    recent: List<String> = emptyList(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = filterCurrencies(options, query)
    val recents = if (query.isBlank()) recent.filter { it in options } else emptyList()
    val top = if (query.isBlank()) suggested.distinct().filter { it in options && it !in recents } else emptyList()
    val listState = rememberLazyListState()
    LaunchedEffect(query) { listState.scrollToItem(0) }
    val homeWord = stringResource(R.string.picker_home)
    val locationWord = stringResource(R.string.picker_location)
    val pricesWord = stringResource(R.string.bar_caption_prices)
    fun tagOf(code: String) = homeWord.takeIf { code == home } ?: pricesWord.takeIf { code == disabled } ?: locationWord.takeIf { code == location }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Full height: square corners, so no camera shows at the top; the handle sits below the status bar (T12-9).
        shape = RectangleShape,
        dragHandle = { Box(Modifier.statusBarsPadding()) { BottomSheetDefaults.DragHandle() } },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        // The sheet is its own window: export the test tags here too.
        Column(Modifier.fillMaxHeight().semantics { testTagsAsResourceId = true }) {
            Text(title, Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp).semantics { heading() }.testTag("picker_title"), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                label = { Text(stringResource(R.string.picker_search)) },
                trailingIcon = { if (query.isNotEmpty()) ClearButton { query = "" } },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("currency_search"),
            )
            LazyColumn(state = listState, modifier = Modifier.weight(1f).testTag("currency_picker")) {
                // The detected currency comes back with this row (docs/SCAN-FAILURES.md C10-6).
                if (onAuto != null && query.isBlank()) item(key = "auto") { AutoRow(autoSelected, onAuto) }
                if (recents.isNotEmpty()) {
                    header(R.string.picker_recent)
                    items(recents, key = { "recent_$it" }) { code -> PickerRow(code, code == selected, code != disabled, tagOf(code), "currency_recent_$code") { onSelect(code) } }
                }
                if (top.isNotEmpty()) {
                    header(R.string.picker_suggested)
                    items(top, key = { "top_$it" }) { code -> PickerRow(code, code == selected, code != disabled, tagOf(code), "currency_top_$code") { onSelect(code) } }
                    header(R.string.picker_all)
                }
                items(shown, key = { it }) { code -> PickerRow(code, code == selected, code != disabled, tagOf(code), "currency_$code") { onSelect(code) } }
                if (shown.isEmpty()) item { Text(stringResource(R.string.picker_none), modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
            }
        }
    }
}

/** "Detect automatically": no chosen source; the currency on the tags, else the location (C10-6). */
@Composable
private fun AutoRow(isSelected: Boolean, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(stringResource(R.string.picker_auto), fontWeight = FontWeight.Bold) },
    supportingContent = { Text(stringResource(R.string.picker_auto_hint)) },
    trailingContent = { if (isSelected) Text("✓", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    colors = ListItemDefaults.colors(containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp).clip(MaterialTheme.shapes.small).selectable(isSelected, role = Role.RadioButton, onClick = onClick).testTag("currency_auto"),
)

/** 48 dp clear target in the search field (B6-5). */
@Composable
private fun ClearButton(onClick: () -> Unit) {
    val label = stringResource(R.string.picker_clear)
    Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.extraLarge).clickable(role = Role.Button, onClick = onClick).testTag("currency_clear").semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_close), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun PickerRow(code: String, isSelected: Boolean, enabled: Boolean, note: String?, tag: String, onClick: () -> Unit) {
    val c = currencyOrNull(code)
    ListItem(
        leadingContent = { Text(flagOf(code), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.clearAndSetSemantics {}) },
        headlineContent = { Text(note?.let { "$code · $it" } ?: code, fontWeight = FontWeight.Bold) },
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
        modifier = Modifier.padding(horizontal = 12.dp).clip(MaterialTheme.shapes.small).alpha(if (enabled) 1f else DISABLED_ALPHA).selectable(isSelected, enabled, Role.RadioButton, onClick = onClick).testTag(tag),
    )
}
