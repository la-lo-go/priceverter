package dev.lalogo.lensfx.fx

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class RatesRepository(
    private val cacheFile: File,
    private val seed: () -> String?,
    private val fetch: suspend () -> String = ::fetchRatesJson,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()

    suspend fun load(): Result<Rates> = lock.withLock {
        withContext(Dispatchers.IO) {
            cache()?.takeIf { it.ageMillis(now()) < FRESH_MILLIS } ?: network() ?: cache() ?: seedRates()
        }?.let(Result.Companion::success) ?: Result.failure(IllegalStateException("No rates: network, cache and seed failed"))
    }

    private suspend fun network(): Rates? = runCatching { fetch() }.getOrNull()
        ?.let { parseRates(it, RatesSource.NETWORK, now()) }
        ?.also { runCatching { save(it) } }

    private fun save(r: Rates) {
        val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
        tmp.writeText(r.toJson())
        Files.move(tmp.toPath(), cacheFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    private fun cache(): Rates? = runCatching { cacheFile.readText() }.getOrNull()?.let { parseRates(it, RatesSource.CACHE, 0) }

    private fun seedRates(): Rates? = runCatching { seed() }.getOrNull()?.let { parseRates(it, RatesSource.SEED, 0) }

    private companion object {
        const val FRESH_MILLIS = 12 * 60 * 60 * 1000L
    }
}
