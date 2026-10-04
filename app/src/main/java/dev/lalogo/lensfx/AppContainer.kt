package dev.lalogo.lensfx

import android.app.Application
import android.content.Context
import android.telephony.TelephonyManager
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dev.lalogo.lensfx.data.Settings
import dev.lalogo.lensfx.data.SettingsRepository
import dev.lalogo.lensfx.parse.currencyOfCountry
import dev.lalogo.lensfx.fx.Rates
import dev.lalogo.lensfx.fx.RatesRepository
import dev.lalogo.lensfx.fx.fetchRatesJson
import dev.lalogo.lensfx.ocr.TextRecognizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

private val Context.settingsStore by preferencesDataStore("settings", corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() })

/** Manual DI. Holds the long-lived objects. The rates load at start and again when force offline changes. */
class AppContainer(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _rates = MutableStateFlow<Rates?>(null)

    @Volatile private var forceOffline = false

    val settingsRepository = SettingsRepository(app.settingsStore)
    val ratesRepository = RatesRepository(
        File(app.filesDir, "rates-cache.json"),
        { runCatching { app.assets.open("rates-seed.json").bufferedReader().use { it.readText() } }.getOrNull() },
        { check(!forceOffline) { "Force offline is on" }.let { fetchRatesJson() } },
    )
    val rates: StateFlow<Rates?> = _rates
    val recognizer by lazy { TextRecognizer() }

    private val telephony = app.getSystemService(TelephonyManager::class.java)

    /** Country of the mobile network (where the user is, also in roaming), else the SIM country, upper case, or null. Needs no permission. Read each time (G-R5). */
    val country: String? get() = telephony?.let { t -> listOf(t.networkCountryIso, t.simCountryIso) }?.firstOrNull { !it.isNullOrBlank() }?.uppercase()

    private val _notice = MutableStateFlow<String?>(null)

    /** Country code after a country change (PICKER-FAILURES A3). The scan screen shows it for a short time, then calls [clearNotice]. */
    val notice: StateFlow<String?> = _notice

    fun clearNotice() { _notice.value = null }

    /** The source currency the app uses: the chosen one, else the location currency, else the home currency (PICKER-FAILURES A1, A2). Never "Auto". */
    /** The source in use: the chosen one, else the location currency, else USD (EUR when home is USD). Never home (docs/SCAN-FAILURES.md M8-6). */
    fun sourceOf(s: Settings): String = (s.sourceCurrency ?: currencyOfCountry(country))?.takeIf { it != s.homeCurrency } ?: if (s.homeCurrency == "USD") "EUR" else "USD"

    /** App comes to the front: load the rates again (the 12-hour rule stops extra calls, FX-FAILURES 26) and follow the network country (A3). */
    fun onAppStart() {
        scope.launch { ratesRepository.load().onSuccess { _rates.value = it } }
        country?.let { c -> scope.launch { if (settingsRepository.followCountry(c)) _notice.value = c } }
    }

    init {
        // Load the three OCR models off the main thread, before the first frame.
        scope.launch { recognizer }
        scope.launch {
            settingsRepository.settings.map { it.forceOffline }.distinctUntilChanged().collect { off ->
                forceOffline = off
                ratesRepository.load().onSuccess { _rates.value = it }
            }
        }
    }
}

class LensFxApp : Application() {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container
    }
}
