package dev.lalogo.lensfx

import android.app.Application
import android.content.Context
import android.telephony.TelephonyManager
import dev.lalogo.lensfx.fx.Rates
import dev.lalogo.lensfx.fx.RatesRepository
import dev.lalogo.lensfx.ocr.TextRecognizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Manual DI. Holds the long-lived objects. The rates load once, when the app starts. */
class AppContainer(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _rates = MutableStateFlow<Rates?>(null)

    val ratesRepository = RatesRepository(File(app.filesDir, "rates-cache.json"), { runCatching { app.assets.open("rates-seed.json").bufferedReader().use { it.readText() } }.getOrNull() })
    val rates: StateFlow<Rates?> = _rates
    val recognizer by lazy { TextRecognizer() }

    /** SIM country, upper case, or null. Needs no permission. */
    val country: String? = app.getSystemService(TelephonyManager::class.java)?.simCountryIso?.takeIf { it.isNotBlank() }?.uppercase()

    init {
        scope.launch { ratesRepository.load().onSuccess { _rates.value = it } }
    }
}

class LensFxApp : Application() {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container
    }
}
