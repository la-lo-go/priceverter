package dev.lalogo.lensfx.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lalogo.lensfx.LensFxApp
import dev.lalogo.lensfx.R
import dev.lalogo.lensfx.data.PhotoRead
import dev.lalogo.lensfx.data.Rounding
import dev.lalogo.lensfx.data.Sensitivity
import dev.lalogo.lensfx.data.Settings
import dev.lalogo.lensfx.data.ThemeMode
import dev.lalogo.lensfx.fx.Rates
import dev.lalogo.lensfx.fx.RatesSource
import dev.lalogo.lensfx.fx.ageMillis
import dev.lalogo.lensfx.parse.currencyOfCountry
import kotlinx.coroutines.launch
import java.math.BigDecimal

private const val HOME = "home"
private const val SOURCE = "source"
private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR

private val SENSITIVITY_LABELS = mapOf(Sensitivity.LOW to R.string.sensitivity_low, Sensitivity.MEDIUM to R.string.sensitivity_medium, Sensitivity.HIGH to R.string.sensitivity_high)

private val ROUNDING_LABELS = mapOf(Rounding.NEVER to R.string.rounding_never, Rounding.FROM_100 to R.string.rounding_from_100, Rounding.ALWAYS to R.string.rounding_always)
private val PHOTO_READ_LABELS = mapOf(PhotoRead.FAST to R.string.photo_read_fast, PhotoRead.DETAILED to R.string.photo_read_detailed)

/** A titled choice as one connected toggle group (E7-4): rounding, photo reading (C10-5, R34). */
@Composable
private fun <T : Enum<T>> Choice(title: Int, options: List<T>, value: T, labels: Map<T, Int>, tag: String, onSelect: (T) -> Unit) {
    val word = stringResource(title)
    Text(word, Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp), style = MaterialTheme.typography.bodyLarge)
    ToggleGroup(options, value, onSelect, { "${tag}_${it.name}" }, { "$word: ${stringResource(labels.getValue(it))}" }, surfaceToggleColors(), Modifier.fillMaxWidth().padding(12.dp), weighted = true) {
        Text(stringResource(labels.getValue(it)), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
    }
}

/** Low, Medium, High as one connected toggle group (E7-4). Used in Settings and on the photo panel (Q7-1). */
@Composable
internal fun SensitivityGroup(value: Sensitivity, modifier: Modifier, onSelect: (Sensitivity) -> Unit) {
    val word = stringResource(R.string.settings_sensitivity)
    ToggleGroup(Sensitivity.entries, value, onSelect, { "sensitivity_${it.name}" }, { "$word: ${stringResource(SENSITIVITY_LABELS.getValue(it))}" }, surfaceToggleColors(), modifier, weighted = true) {
        Text(stringResource(SENSITIVITY_LABELS.getValue(it)), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
    }
}

private val THEME_LABELS = mapOf(ThemeMode.SYSTEM to R.string.theme_system, ThemeMode.LIGHT to R.string.theme_light, ThemeMode.DARK to R.string.theme_dark)

/** One titled group: title above, rounded card below, optional footnote under the card. */
@Composable
private fun SettingsGroup(title: Int, footnote: Int? = null, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(title), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) { Column(content = content) }
    footnote?.let { Text(stringResource(it), Modifier.padding(horizontal = 16.dp).testTag("settings_note"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

private val rowColors @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

/** Age in plain words: "just now", "3 min ago", "3 h ago", "1 day ago". */
@Composable
private fun ageText(ageMillis: Long): String = when {
    ageMillis < MINUTE -> stringResource(R.string.rates_age_now)
    ageMillis < HOUR -> stringResource(R.string.rates_age_min, (ageMillis / MINUTE).toInt())
    ageMillis < DAY -> stringResource(R.string.rates_age_hour, (ageMillis / HOUR).toInt())
    else -> (ageMillis / DAY).toInt().let { pluralStringResource(R.plurals.rates_age_days, it, it) }
}

/** The source shows only when the rates are not fresh network data: offline setting first, then built-in. */
@Composable
private fun ratesStatus(rates: Rates?, forceOffline: Boolean): String {
    if (rates == null) return stringResource(R.string.rates_loading)
    val age = stringResource(R.string.rates_updated, ageText(rates.ageMillis(remember(rates) { System.currentTimeMillis() })))
    val note = when {
        forceOffline -> R.string.rates_note_offline
        rates.source == RatesSource.SEED -> R.string.rates_note_builtin
        else -> null
    }
    return note?.let { "$age · ${stringResource(it)}" } ?: age
}

/** The source in use, and why when the user did not choose it: the location, or nothing known yet (PICKER-FAILURES A1, A2). */
@Composable
private fun sourceText(settings: Settings, source: String?, country: String?): String {
    val label = source?.let(::currencyLabel) ?: return stringResource(R.string.source_not_set)
    if (settings.sourceCurrency != null) return label
    // "from your location" only when the location gave it; the USD or EUR default says to choose (M8-6).
    val place = country?.takeIf { currencyOfCountry(it) == source }?.let { runCatching { java.util.Locale.Builder().setRegion(it).build().displayCountry }.getOrNull() }
    return place?.let { "$label · ${stringResource(R.string.source_from_location, it)}" } ?: "$label · ${stringResource(R.string.source_not_set)}"
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(initial: Settings, onBack: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as LensFxApp).container
    val repo = container.settingsRepository
    val settings by repo.settings.collectAsStateWithLifecycle(initial)
    val rates by container.rates.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    var editingMin by rememberSaveable { mutableStateOf(false) }
    val version = remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?" }
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val backLabel = stringResource(R.string.settings_back)
                TextButton(onBack, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("settings_back").semantics { contentDescription = backLabel }) { Icon(painterResource(R.drawable.ic_arrow_back), null, Modifier.clearAndSetSemantics {}) }
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
            }
            Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(16.dp).testTag("settings_list"), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    SettingsGroup(R.string.group_currency, R.string.settings_rates_note) {
                        ListItem({ Text(stringResource(R.string.settings_home)) }, Modifier.clickable(role = Role.Button) { picking = HOME }.testTag("setting_home"), supportingContent = { Text(currencyLabel(settings.homeCurrency)) }, colors = rowColors)
                        ListItem(
                            { Text(stringResource(R.string.settings_source)) },
                            Modifier.clickable(role = Role.Button) { picking = SOURCE }.testTag("setting_source"),
                            supportingContent = { Text(sourceText(settings, container.sourceOf(settings), container.country)) },
                            colors = rowColors,
                        )
                        ListItem(
                            { Text(stringResource(R.string.settings_offline)) },
                            Modifier.toggleable(settings.forceOffline, role = Role.Switch) { on -> scope.launch { repo.setForceOffline(on) } }.testTag("switch_offline"),
                            supportingContent = { Text(stringResource(R.string.settings_offline_hint)) },
                            trailingContent = { Switch(settings.forceOffline, null) },
                            colors = rowColors,
                        )
                        Text(ratesStatus(rates, settings.forceOffline), Modifier.padding(horizontal = 16.dp, vertical = 12.dp).testTag("rates_status"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SettingsGroup(R.string.group_detection, R.string.settings_sensitivity_hint) {
                        Text(stringResource(R.string.settings_sensitivity), Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp), style = MaterialTheme.typography.bodyLarge)
                        SensitivityGroup(settings.sensitivity, Modifier.fillMaxWidth().padding(12.dp)) { value -> scope.launch { repo.setSensitivity(value) } }
                        ListItem(
                            { Text(stringResource(R.string.settings_min_amount)) },
                            Modifier.clickable(role = Role.Button) { editingMin = true }.testTag("setting_min_amount"),
                            supportingContent = { Text(settings.minAmount?.toPlainString() ?: stringResource(R.string.settings_min_none)) },
                            colors = rowColors,
                        )
                        Choice(R.string.settings_rounding, Rounding.entries, settings.rounding, ROUNDING_LABELS, "rounding") { scope.launch { repo.setRounding(it) } }
                        Choice(R.string.settings_photo_read, PhotoRead.entries, settings.photoRead, PHOTO_READ_LABELS, "photo_read") { scope.launch { repo.setPhotoRead(it) } }
                    }
                    SettingsGroup(R.string.group_appearance) {
                        ListItem(
                            { Text(stringResource(R.string.settings_dot_read)) },
                            Modifier.toggleable(settings.dotRead, role = Role.Switch) { on -> scope.launch { repo.setDotRead(on) } }.testTag("switch_dot_read"),
                            supportingContent = { Text(stringResource(R.string.settings_dot_read_hint)) },
                            trailingContent = { Switch(settings.dotRead, null) },
                            colors = rowColors,
                        )
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(12.dp)) {
                            ThemeMode.entries.forEachIndexed { i, mode ->
                                SegmentedButton(settings.theme == mode, { scope.launch { repo.setTheme(mode) } }, SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size), Modifier.testTag("theme_${mode.name}")) {
                                    Text(stringResource(THEME_LABELS.getValue(mode)), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                                }
                            }
                        }
                    }
                    SettingsGroup(R.string.group_about) {
                        ListItem({ Text(stringResource(R.string.settings_privacy)) }, Modifier.clickable(role = Role.Button) { showPrivacy = true }.testTag("setting_privacy"), supportingContent = { Text(stringResource(R.string.settings_privacy_hint)) }, colors = rowColors)
                    }
                    Text(stringResource(R.string.settings_version, version), Modifier.fillMaxWidth().testTag("settings_version"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        }
    }
    if (showPrivacy) PrivacyDialog { showPrivacy = false }
    if (editingMin) MinAmountDialog(settings.minAmount, { value -> editingMin = false; scope.launch { repo.setMinAmount(value) } }) { editingMin = false }
    picking?.let { which ->
        val source = container.sourceOf(settings)
        val current = if (which == HOME) settings.homeCurrency else source
        CurrencyPicker(
            title = stringResource(if (which == HOME) R.string.settings_home else R.string.picker_title_source),
            // On Auto the detected currency is not marked: only the "Auto" row is selected (docs/EXPRESSIVE-FAILURES.md D4).
            selected = current.takeIf { which == HOME || settings.sourceCurrency != null },
            options = remember(rates, current) { ((rates?.rates?.keys ?: emptySet()) + listOfNotNull(current)).sorted() },
            suggested = remember(settings.homeCurrency, source) { listOfNotNull(settings.homeCurrency, currencyOfCountry(container.country), source) },
            home = settings.homeCurrency,
            disabled = if (which == HOME) source else settings.homeCurrency,
            onSelect = { code ->
                picking = null
                scope.launch { if (which == SOURCE) repo.setSource(code) else repo.setHome(code) }
            },
            onDismiss = { picking = null },
            autoSelected = settings.sourceCurrency == null,
            onAuto = if (which == HOME) null else ({ picking = null; scope.launch { repo.setSource(null) } }),
            recent = settings.recent,
            favorites = settings.favorites,
            onFavorite = { code -> scope.launch { repo.toggleFavorite(code) } },
        )
    }
}

/** Minimum price (docs/SETTINGS-FAILURES.md D5-1, D5-2). A comma is a decimal point. Empty clears. A negative or wrong value cannot be saved. */
@Composable
private fun MinAmountDialog(current: BigDecimal?, onSave: (BigDecimal?) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current?.toPlainString().orEmpty()) }
    val value = text.trim().replace(',', '.').toBigDecimalOrNull()
    val valid = text.isBlank() || (value != null && value.signum() >= 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onSave(value) }, Modifier.testTag("min_save"), enabled = valid) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        title = { Text(stringResource(R.string.settings_min_amount)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.settings_min_hint))
                OutlinedTextField(
                    text, { text = it }, Modifier.testTag("min_field"),
                    label = { Text(stringResource(R.string.min_amount_field)) }, singleLine = true, isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        shape = MaterialTheme.shapes.large,
    )
}

@Composable
private fun PrivacyDialog(onDismiss: () -> Unit) {
    val res = LocalContext.current.resources
    val fallback = stringResource(R.string.privacy_fallback)
    val text = remember { runCatching { res.openRawResource(R.raw.privacy_policy).bufferedReader().use { it.readText() } }.getOrDefault(fallback) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss, Modifier.testTag("privacy_close")) { Text(stringResource(R.string.privacy_close)) } },
        title = { Text(stringResource(R.string.settings_privacy)) },
        text = { Text(text, Modifier.verticalScroll(rememberScrollState()).testTag("privacy_text")) },
        shape = MaterialTheme.shapes.large,
    )
}
