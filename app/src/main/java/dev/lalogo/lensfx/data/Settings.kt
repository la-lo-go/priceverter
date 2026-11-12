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
private const val PAST_MAX = 30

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

/** The view at a cold start: the camera, the calculator, or the view that was open last (docs/CALC-FAILURES.md V1 to V4). */
enum class StartView { CAMERA, CALCULATOR, LAST }

/** The large line of the calculator: the line the user types in, the prices currency or the home currency (B1 to B4). */
enum class CalcFocus { TYPED, PRICES, HOME }

/** The largest size of the small amount, so the second price does not distract while the user bargains (B5). */
enum class SmallSize(val sp: Int) { NORMAL(36), SMALL(24), TINY(16) }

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
    val calcSwapped: Boolean = false,
    val autoPowers: Boolean = true,
    val calcTapEdit: Boolean = true,
    val calcFocus: CalcFocus = CalcFocus.TYPED,
    val calcSmall: SmallSize = SmallSize.NORMAL,
    val startView: StartView = StartView.CAMERA,
    val lastCalc: Boolean = false,
    val fee: BigDecimal? = null,
    val calcBargain: Boolean = false,
    val bargain: Bargain? = null,
    val pastBargains: List<Bargain> = emptyList(),
) {
    /** A home amount is the plain conversion times this factor: the bank or card fee (docs/CALC-FAILURES.md E1, E2). */
    val feeFactor get() = 1 + (fee?.toDouble() ?: 0.0) / 100

    /** True when a cold start opens the calculator (V1 to V3). */
    val startsInCalc get() = startView == StartView.CALCULATOR || (startView == StartView.LAST && lastCalc)
}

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
    private val calcSwapped = booleanPreferencesKey("calc_swapped")
    private val autoPowers = booleanPreferencesKey("auto_powers")
    private val calcTapEdit = booleanPreferencesKey("calc_tap_edit")
    private val calcFocus = stringPreferencesKey("calc_focus")
    private val calcSmall = stringPreferencesKey("calc_small")
    private val startView = stringPreferencesKey("start_view")
    private val lastCalc = booleanPreferencesKey("last_calc")
    private val fee = stringPreferencesKey("fee_percent")
    private val calcBargainKey = booleanPreferencesKey("calc_bargain")
    private val bargainNow = stringPreferencesKey("bargain_now")
    private val bargainsPast = stringPreferencesKey("bargains_past")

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
            p[calcSwapped] ?: false,
            p[autoPowers] ?: true,
            p[calcTapEdit] ?: true,
            p[calcFocus]?.let { v -> CalcFocus.entries.firstOrNull { it.name == v } } ?: CalcFocus.TYPED,
            p[calcSmall]?.let { v -> SmallSize.entries.firstOrNull { it.name == v } } ?: SmallSize.NORMAL,
            p[startView]?.let { v -> StartView.entries.firstOrNull { it.name == v } } ?: StartView.CAMERA,
            p[lastCalc] ?: false,
            p[fee]?.toBigDecimalOrNull(),
            p[calcBargainKey] ?: false,
            p[bargainNow]?.let(Bargain::decode),
            Bargain.decodeAll(p[bargainsPast]),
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

    /** The calculator order: true puts home on the top line. It does not change the camera pair (docs/CALC-FAILURES.md C2). */
    suspend fun setCalcSwapped(on: Boolean) = write { it[calcSwapped] = on }

    suspend fun setAutoPowers(on: Boolean) = write { it[autoPowers] = on }

    suspend fun setCalcTapEdit(on: Boolean) = write { it[calcTapEdit] = on }

    suspend fun setCalcFocus(value: CalcFocus) = write { it[calcFocus] = value.name }

    suspend fun setCalcSmall(value: SmallSize) = write { it[calcSmall] = value.name }

    suspend fun setStartView(value: StartView) = write { it[startView] = value.name }

    /** The view that is open now, for the "last used" start (V3). */
    suspend fun setLastCalc(on: Boolean) = write { it[lastCalc] = on }

    suspend fun setIntroSeen() = write { it[introSeen] = true }

    suspend fun setRounding(value: Rounding) = write { it[rounding] = value.name }

    suspend fun setPhotoRead(value: PhotoRead) = write { it[photoRead] = value.name }

    suspend fun setForceOffline(on: Boolean) = write { it[offline] = on }

    suspend fun setTheme(mode: ThemeMode) = write { it[theme] = mode.name }

    suspend fun setDisplayMode(value: DisplayMode) = write { it[mode] = value.name }

    suspend fun setSensitivity(value: Sensitivity) = write { it[sensitivity] = value.name }

    /** A saved offer in [currency]. An offer in another currency than the current bargain starts a new bargain (H1, H5). */
    suspend fun addOffer(currency: String, amount: Double, now: Long = System.currentTimeMillis()) = write { p ->
        val current = p[bargainNow]?.let(Bargain::decode)
        if (current != null && current.currency != currency) p.archive(current)
        val base = current?.takeIf { it.currency == currency } ?: Bargain(currency, now, emptyList())
        p[bargainNow] = base.copy(offers = base.offers + amount).encode()
    }

    /** Bargain mode: "=" saves the offer, and the discounts and the offers show (M1 to M4). */
    suspend fun setCalcBargain(on: Boolean) = write { it[calcBargainKey] = on }

    /** "New": the current bargain goes to the past bargains (H4). */
    suspend fun newBargain() = write { p -> p[bargainNow]?.let(Bargain::decode)?.let { p.archive(it) }; p.remove(bargainNow) }

    /** The newest past bargain first, at most 30 (H8). An empty bargain is not kept. */
    private fun androidx.datastore.preferences.core.MutablePreferences.archive(b: Bargain) {
        if (b.offers.isNotEmpty()) this[bargainsPast] = (listOf(b) + Bargain.decodeAll(this[bargainsPast])).take(PAST_MAX).joinToString(";") { it.encode() }
    }

    /** Null or zero clears the fee (E1). The dialog allows 0 to 20 only (E5). */
    suspend fun setFee(value: BigDecimal?) = write { p -> value?.takeIf { it.signum() > 0 }?.let { p[fee] = it.toPlainString() } ?: p.remove(fee) }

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
