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
import java.math.BigDecimal
import java.util.Currency
import java.util.Locale

private const val RECENT_MAX = 5

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** REPLACE writes the price in place, DOTS shows dots with the home price (docs/SCAN-FAILURES.md N11-1). */
enum class DisplayMode { REPLACE, DOTS }

/** One control for the noise filter (docs/SETTINGS-FAILURES.md D5-4). [minQuality] is OCR confidence times parser certainty. */
enum class Sensitivity(val stableFrames: Int, val minQuality: Float) {
    LOW(3, 0.45f), MEDIUM(2, 0.2f), HIGH(1, 0f);

    /** The photo uses the next higher sensitivity (D5-6). */
    val still get() = entries[minOf(ordinal + 1, entries.lastIndex)]
}

/** Decimals of a converted price (docs/SCAN-FAILURES.md C10-5): never round, no decimals from 100, or always no decimals. */
enum class Rounding(val from: Double) { NEVER(Double.MAX_VALUE), FROM_100(100.0), ALWAYS(0.0) }

/** Fast reads the full photo only; Detailed also reads tiles (docs/REAL-IMAGES.md R34). */
enum class PhotoRead { FAST, DETAILED }

/** [sourceCurrency] null means Auto. */
data class Settings(
    val homeCurrency: String,
    val sourceCurrency: String?,
    val forceOffline: Boolean,
    val theme: ThemeMode,
    val displayMode: DisplayMode = DisplayMode.REPLACE,
    val sensitivity: Sensitivity = Sensitivity.MEDIUM,
    val minAmount: BigDecimal? = null,
    val dotRead: Boolean = false,
    val introSeen: Boolean = false,
    val rounding: Rounding = Rounding.FROM_100,
    val photoRead: PhotoRead = PhotoRead.DETAILED,
    val recent: List<String> = emptyList(),
    val favorites: List<String> = emptyList(),
)

/** A saved list of codes: blank items and duplicates are dropped (docs/EXPRESSIVE-FAILURES.md F8). */
private fun codes(text: String?) = text?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct().orEmpty()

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
    private val sensitivity = stringPreferencesKey("sensitivity")
    private val minAmount = stringPreferencesKey("min_amount")
    private val dotRead = booleanPreferencesKey("dot_read")
    private val introSeen = booleanPreferencesKey("intro_seen")
    private val rounding = stringPreferencesKey("rounding")
    private val photoRead = stringPreferencesKey("photo_read")
    private val recentKey = stringPreferencesKey("recent_currencies")
    private val favoritesKey = stringPreferencesKey("favorite_currencies")

    val defaults = Settings(defaultHome, null, false, ThemeMode.SYSTEM)

    val settings: Flow<Settings> = store.data.catch { emit(emptyPreferences()) }.map { p ->
        Settings(
            p[home] ?: defaultHome,
            p[source],
            p[offline] ?: false,
            p[theme]?.let { t -> ThemeMode.entries.firstOrNull { it.name == t } } ?: ThemeMode.SYSTEM,
            p[mode]?.let { m -> DisplayMode.entries.firstOrNull { it.name == m } } ?: DisplayMode.REPLACE,
            p[sensitivity]?.let { v -> Sensitivity.entries.firstOrNull { it.name == v } } ?: Sensitivity.MEDIUM,
            p[minAmount]?.toBigDecimalOrNull(),
            p[dotRead] ?: false,
            p[introSeen] ?: false,
            p[rounding]?.let { v -> Rounding.entries.firstOrNull { it.name == v } } ?: Rounding.FROM_100,
            p[photoRead]?.let { v -> PhotoRead.entries.firstOrNull { it.name == v } } ?: PhotoRead.DETAILED,
            p[recentKey]?.split(',')?.filter { it.isNotBlank() }.orEmpty(),
            codes(p[favoritesKey]),
        )
    }

    private suspend fun write(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) { runCatching { store.edit(block) } }

    /** The last 5 currencies picked in a sheet, newest first. A detected currency or a swap does not count (docs/SCAN-FAILURES.md T12-7). */
    private fun androidx.datastore.preferences.core.MutablePreferences.addRecent(code: String) {
        this[recentKey] = (listOf(code) + this[recentKey]?.split(',').orEmpty()).filter { it.isNotBlank() }.distinct().take(RECENT_MAX).joinToString(",")
    }

    /** Adds the code to the favorites, or removes it when it is there (docs/EXPRESSIVE-FAILURES.md F2, F3, F8). */
    suspend fun toggleFavorite(code: String) = write { p -> codes(p[favoritesKey]).let { l -> p[favoritesKey] = (if (code in l) l - code else l + code).joinToString(",") } }

    suspend fun setHome(code: String) = write { it[home] = code; it.addRecent(code) }

    suspend fun setSource(code: String?) = write { p -> code?.let { p[source] = it; p.addRecent(it) } ?: p.remove(source) }

    /** Swap: home and source in one edit, so no screen sees a half-written pair (docs/EXPRESSIVE-FAILURES.md W2, W5). */
    suspend fun setPair(newHome: String, newSource: String) = write { it[home] = newHome; it[source] = newSource }

    /** The read price in brackets after the home price on dots (N11-3). */
    suspend fun setDotRead(on: Boolean) = write { it[dotRead] = on }

    suspend fun setIntroSeen() = write { it[introSeen] = true }

    suspend fun setRounding(value: Rounding) = write { it[rounding] = value.name }

    suspend fun setPhotoRead(value: PhotoRead) = write { it[photoRead] = value.name }

    suspend fun setForceOffline(on: Boolean) = write { it[offline] = on }

    suspend fun setTheme(mode: ThemeMode) = write { it[theme] = mode.name }

    suspend fun setDisplayMode(value: DisplayMode) = write { it[mode] = value.name }

    suspend fun setSensitivity(value: Sensitivity) = write { it[sensitivity] = value.name }

    /** Null or zero clears the minimum (D5-2). */
    suspend fun setMinAmount(value: BigDecimal?) = write { p -> value?.takeIf { it.signum() > 0 }?.let { p[minAmount] = it.toPlainString() } ?: p.remove(minAmount) }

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
