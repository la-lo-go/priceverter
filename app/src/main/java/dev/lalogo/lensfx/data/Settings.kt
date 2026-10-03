package dev.lalogo.lensfx.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.util.Currency
import java.util.Locale

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class DisplayMode { NUMBERS, DOTS }

/** [sourceCurrency] null means Auto. */
data class Settings(val homeCurrency: String, val sourceCurrency: String?, val forceOffline: Boolean, val theme: ThemeMode, val displayMode: DisplayMode = DisplayMode.NUMBERS)

/** Currency of the device locale, or EUR when the locale has none. */
fun localeCurrency(locale: Locale = Locale.getDefault()): String = runCatching { Currency.getInstance(locale).currencyCode }.getOrDefault("EUR")

/** Settings in a DataStore. See docs/SETTINGS-FAILURES.md. */
class SettingsRepository(private val store: DataStore<Preferences>, private val defaultHome: String = localeCurrency()) {
    private val home = stringPreferencesKey("home")
    private val source = stringPreferencesKey("source")
    private val offline = booleanPreferencesKey("force_offline")
    private val theme = stringPreferencesKey("theme")
    private val mode = stringPreferencesKey("display_mode")
    private val lastCountry = stringPreferencesKey("last_country")

    val defaults = Settings(defaultHome, null, false, ThemeMode.SYSTEM)

    val settings: Flow<Settings> = store.data.catch { emit(emptyPreferences()) }.map { p ->
        Settings(
            p[home] ?: defaultHome,
            p[source],
            p[offline] ?: false,
            p[theme]?.let { t -> ThemeMode.entries.firstOrNull { it.name == t } } ?: ThemeMode.SYSTEM,
            p[mode]?.let { m -> DisplayMode.entries.firstOrNull { it.name == m } } ?: DisplayMode.NUMBERS,
        )
    }

    private suspend fun write(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) { runCatching { store.edit(block) } }

    suspend fun setHome(code: String) = write { it[home] = code }

    suspend fun setSource(code: String?) = write { p -> code?.let { p[source] = it } ?: p.remove(source) }

    suspend fun setForceOffline(on: Boolean) = write { it[offline] = on }

    suspend fun setTheme(mode: ThemeMode) = write { it[theme] = mode.name }

    suspend fun setDisplayMode(value: DisplayMode) = write { it[mode] = value.name }

    /**
     * Network country changed (docs/PICKER-FAILURES.md A3): clear the chosen source, so the location currency is used. Returns true when a
     * known country changed to a new one (false on the first start, when nothing is stored yet).
     */
    suspend fun followCountry(country: String): Boolean = runCatching {
        var moved = false
        store.edit { p -> p[lastCountry].let { old -> if (old != country) { moved = old != null; p[lastCountry] = country; if (moved) p.remove(source) } } }
        moved
    }.getOrDefault(false)
}
