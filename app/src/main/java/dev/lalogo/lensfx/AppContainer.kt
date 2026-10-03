package dev.lalogo.lensfx

import android.app.Application
import android.content.Context
import android.telephony.TelephonyManager
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dev.lalogo.lensfx.data.SettingsRepository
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

    /** SIM country, upper case, or null. Needs no permission. */
    val country: String? = app.getSystemService(TelephonyManager::class.java)?.simCountryIso?.takeIf { it.isNotBlank() }?.uppercase()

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
