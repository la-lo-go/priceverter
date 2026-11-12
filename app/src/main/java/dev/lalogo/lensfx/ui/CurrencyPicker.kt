package dev.lalogo.lensfx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.IconButton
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
private val ROW_HEIGHT = 64.dp

/** A code with no country (ANG, XOF) shows a globe, so the flag column is the same in every row (C1). */
private const val NO_FLAG = "\uD83C\uDF10"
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

/** What the list shows for one code. It is built one time and kept: a row does not ask `Currency` or `Locale` again (docs/EXPRESSIVE-FAILURES.md C5). */
private class Info(val flag: String, val name: String, val key: String)

private val INFO = ConcurrentHashMap<String, Info>()

private fun info(code: String) = INFO.getOrPut(code) {
    val c = currencyOrNull(code)
    Info(flagOf(code).ifEmpty { NO_FLAG }, c?.displayName?.replaceFirstChar { it.titlecase() } ?: code, fold(listOf(code, c?.displayName.orEmpty(), c?.symbol.orEmpty(), countryName(code)).joinToString(" ")))
}

/** Case and accent free search over the code, the currency name, the symbol and the country name (A4). */
fun filterCurrencies(options: List<String>, query: String): List<String> =
    fold(query.trim()).let { q -> options.distinct().filter { info(it).key.contains(q) } }

/**
 * Searchable currency sheet. No "Auto" row (A1): the user picks one real currency. Every row shows the flag, the code, the name and the star, and nothing else (docs/EXPRESSIVE-FAILURES.md C1).
 * The [disabled] row is the code of the other side: it cannot be picked, so the two sides never get equal (E7-1)
 * (H5-1 to H5-4). The sheet has a fixed full height and a [title], so it does not move when the list gets shorter (docs/SCAN-FAILURES.md B6-1 to B6-5).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun CurrencyPicker(
    title: String,
    selected: String?,
    options: List<String>,
    home: String,
    disabled: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    autoSelected: Boolean = false,
    onAuto: (() -> Unit)? = null,
    recent: List<String> = emptyList(),
    favorites: List<String> = emptyList(),
    onFavorite: (String) -> Unit = {},
    header: @Composable () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(options, query) { filterCurrencies(options, query) }
    val optionSet = remember(options) { options.toHashSet() }
    // Favorites are the first section; the code shows once (docs/EXPRESSIVE-FAILURES.md F5 to F7).
    val favs = if (query.isBlank()) favorites.filter { it in optionSet } else emptyList()
    val recents = if (query.isBlank()) recent.filter { it in optionSet && it !in favs } else emptyList()
    val listState = rememberLazyListState()
    LaunchedEffect(query) { listState.scrollToItem(0) }
    val homeWord = stringResource(R.string.picker_home)
    val pricesWord = stringResource(R.string.bar_caption_prices)
    // Only the disabled row says where its code is used: "Used in Home" or "Used in Prices" (docs/EXPRESSIVE-FAILURES.md V1, V2).
    val usedIn = stringResource(R.string.picker_taken, if (disabled == home) homeWord else pricesWord)
    fun roleOf(code: String) = usedIn.takeIf { code == disabled }
    @Composable fun row(code: String, tag: String) = PickerRow(code, code == selected, code != disabled, roleOf(code), tag, code in favorites, { onFavorite(code) }) { onSelect(code) }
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
            header()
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
                if (favs.isNotEmpty()) {
                    header(R.string.picker_favorites)
                    items(favs, key = { "fav_$it" }) { code -> row(code, "currency_fav_$code") }
                }
                if (recents.isNotEmpty()) {
                    header(R.string.picker_recent)
                    items(recents, key = { "recent_$it" }) { code -> row(code, "currency_recent_$code") }
                }
                // "Auto" is the first row of "All currencies" (D1 to D3). The detected currency comes back with it (C10-6).
                if (query.isBlank() && (onAuto != null || favs.isNotEmpty() || recents.isNotEmpty())) {
                    header(R.string.picker_all)
                    if (onAuto != null) item(key = "auto") { AutoRow(autoSelected, onAuto) }
                }
                items(shown, key = { it }) { code -> row(code, "currency_$code") }
                if (shown.isEmpty()) item { Text(stringResource(R.string.picker_none), modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
            }
        }
    }
}

/** One row of the list: a leading picture, two lines and an end slot. Every row has the same parts and the same height (C1, C2). A disabled row has a label next to its code (V1). */
@Composable
private fun ListRow(selected: Boolean, enabled: Boolean, tag: String, taken: String?, onClick: () -> Unit, lead: @Composable () -> Unit, title: String, subtitle: String, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(ROW_HEIGHT).clip(MaterialTheme.shapes.small)
        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
        .selectable(selected, enabled, Role.RadioButton, onClick = onClick).testTag(tag).semantics { taken?.let { stateDescription = it } }.padding(start = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val dim = Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA)
    Box(dim.width(40.dp).clearAndSetSemantics {}, contentAlignment = Alignment.CenterStart) { lead() }
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, dim.weight(1f, fill = false), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            if (taken != null) Text(
                taken, Modifier.clearAndSetSemantics {}.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 8.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.onTertiaryContainer, style = MaterialTheme.typography.labelSmall, maxLines = 1,
            )
        }
        Text(subtitle, dim, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    end()
}

/** "Detect automatically": no chosen source; the currency on the tags, else the location (C10-6). */
@Composable
private fun AutoRow(isSelected: Boolean, onClick: () -> Unit) = ListRow(
    isSelected, true, "currency_auto", null, onClick,
    { Icon(painterResource(R.drawable.ic_auto), null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary) },
    stringResource(R.string.picker_auto), stringResource(R.string.picker_auto_hint), {},
)

/** 48 dp clear target in the search field (B6-5). */
@Composable
private fun ClearButton(onClick: () -> Unit) {
    val label = stringResource(R.string.picker_clear)
    Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.extraLarge).clickable(role = Role.Button, onClick = onClick).testTag("currency_clear").semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_close), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun LazyListScope.header(title: Int) = item(key = "h_$title") { HeaderText(title) }

@Composable
private fun HeaderText(title: Int) {
    Text(
        stringResource(title),
        Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** Flag, code and currency name, then the star (C1). The selected row has the selected background. */
@Composable
private fun PickerRow(code: String, isSelected: Boolean, enabled: Boolean, taken: String?, tag: String, favorite: Boolean, onFavorite: () -> Unit, onClick: () -> Unit) {
    val i = info(code)
    // A 48 dp star; it works also on a disabled row (F4, F9).
    val starLabel = stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add, code)
    ListRow(
        isSelected, enabled, tag, taken, onClick,
        { Text(i.flag, style = MaterialTheme.typography.headlineSmall) }, code, i.name,
    ) {
        IconButton(onFavorite, Modifier.size(ROW_HEIGHT).testTag("fav_$code").semantics { contentDescription = starLabel }) {
            Icon(painterResource(if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline), null, Modifier.clearAndSetSemantics {}, tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
