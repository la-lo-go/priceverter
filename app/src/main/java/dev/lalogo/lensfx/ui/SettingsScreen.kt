package dev.lalogo.lensfx.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lalogo.lensfx.LensFxApp
import dev.lalogo.lensfx.R
import dev.lalogo.lensfx.data.Settings
import dev.lalogo.lensfx.data.ThemeMode
import kotlinx.coroutines.launch

private const val HOME = "home"
private const val SOURCE = "source"

private val THEME_LABELS = mapOf(ThemeMode.SYSTEM to R.string.theme_system, ThemeMode.LIGHT to R.string.theme_light, ThemeMode.DARK to R.string.theme_dark)

@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(initial: Settings, onBack: () -> Unit) {
    val container = (LocalContext.current.applicationContext as LensFxApp).container
    val repo = container.settingsRepository
    val settings by repo.settings.collectAsStateWithLifecycle(initial)
    val rates by container.rates.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val backLabel = stringResource(R.string.settings_back)
                TextButton(onBack, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("settings_back").semantics { contentDescription = backLabel }) { Text("←", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.headlineMedium) }
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
            }
            ListItem({ Text(stringResource(R.string.settings_home)) }, Modifier.clickable { picking = HOME }.testTag("setting_home"), supportingContent = { Text(currencyLabel(settings.homeCurrency)) })
            ListItem(
                { Text(stringResource(R.string.settings_source)) },
                Modifier.clickable { picking = SOURCE }.testTag("setting_source"),
                supportingContent = { Text(settings.sourceCurrency?.let(::currencyLabel) ?: stringResource(R.string.settings_source_auto)) },
            )
            ListItem(
                { Text(stringResource(R.string.settings_offline)) },
                Modifier.toggleable(settings.forceOffline, role = Role.Switch) { on -> scope.launch { repo.setForceOffline(on) } }.testTag("switch_offline"),
                supportingContent = { Text(stringResource(R.string.settings_offline_hint)) },
                trailingContent = { Switch(settings.forceOffline, null) },
            )
            Text(stringResource(R.string.settings_theme), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                ThemeMode.entries.forEachIndexed { i, mode ->
                    SegmentedButton(settings.theme == mode, { scope.launch { repo.setTheme(mode) } }, SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size), Modifier.testTag("theme_${mode.name}")) {
                        Text(stringResource(THEME_LABELS.getValue(mode)))
                    }
                }
            }
            Text(stringResource(R.string.settings_rates_note), Modifier.padding(16.dp).testTag("settings_note"), style = MaterialTheme.typography.bodySmall)
        }
    }
    picking?.let { which ->
        val current = if (which == HOME) settings.homeCurrency else settings.sourceCurrency
        CurrencyPicker(
            selected = current,
            options = ((rates?.rates?.keys ?: emptySet()) + listOfNotNull(current)).sorted(),
            allowAuto = which == SOURCE,
            onSelect = { code ->
                picking = null
                scope.launch { if (which == SOURCE) repo.setSource(code) else code?.let { repo.setHome(it) } }
            },
            onDismiss = { picking = null },
        )
    }
}
