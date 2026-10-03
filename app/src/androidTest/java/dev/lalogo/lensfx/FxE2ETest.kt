package dev.lalogo.lensfx

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import dev.lalogo.lensfx.fx.RatesRepository
import dev.lalogo.lensfx.fx.RatesSource
import dev.lalogo.lensfx.fx.ageMillis
import dev.lalogo.lensfx.fx.convert
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

private const val FX_ARTIFACT_DIR = "/data/local/tmp/lensfx-e2e-fx"
private const val HOUR = 3_600_000L
private const val GOOD = """{"base":"EUR","date":"2026-10-01","rates":{"CNY":7.8,"JPY":160.0,"USD":1.1}}"""

/** Outcome of one scenario. `ok` false means a mismatch. `skipped` means the scenario could not run. */
private data class Out(val ok: Boolean, val detail: String, val skipped: Boolean = false)

/** E2E for docs/FX-E2E.md. A mismatch does not fail the test. The report `report-fx.json` holds the result per scenario. */
class FxE2ETest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val device = UiDevice.getInstance(instr)
    private val seedAsset = { runCatching { ctx.assets.open("rates-seed.json").bufferedReader().use { it.readText() } }.getOrNull() }
    private var clock = 1_000_000_000_000L
    private var n = 0

    private fun repo(seed: () -> String? = { null }, fetch: suspend () -> String = { error("network down") }) =
        RatesRepository(cacheFile(), seed, fetch) { clock }

    private fun cacheFile() = File(ctx.cacheDir, "fx-e2e-${n++}.json").apply { delete() }

    private fun RatesRepository.rates() = runBlocking { load() }.getOrThrow()

    private fun RatesRepository.fails() = runBlocking { load() }.isFailure

    // Fills the cache of a repository with GOOD rates at the fake clock time.
    private fun primed(seed: () -> String? = { null }, fetch: suspend () -> String = { error("network down") }): Pair<RatesRepository, File> {
        val file = cacheFile()
        RatesRepository(file, seed, { GOOD }) { clock }.rates()
        return RatesRepository(file, seed, fetch) { clock } to file
    }

    private fun shell(cmd: String) = device.executeShellCommand(cmd)

    // The shell process has network access and the test process has no ACCESS_NETWORK_STATE, so ping from the shell.
    private fun online() = "1 received" in shell("ping -c 1 -W 2 1.1.1.1")

    private fun waitFor(online: Boolean) = (0 until 40).any { (online() == online).also { ok -> if (!ok) Thread.sleep(500) } }

    private fun airplane(on: Boolean) {
        val out = shell("cmd connectivity airplane-mode ${if (on) "enable" else "disable"}")
        if ("rror" in out || "xception" in out) {
            shell("settings put global airplane_mode_on ${if (on) 1 else 0}")
            shell("am broadcast -a android.intent.action.AIRPLANE_MODE --ez state $on")
        }
        waitFor(!on)
    }

    private fun scenarios(): List<Pair<String, () -> Out>> = listOf(
        "1_network_ok" to {
            val file = cacheFile()
            val got = RatesRepository(file, { null }, { GOOD }) { clock }.rates()
            Out(got.source == RatesSource.NETWORK && file.exists(), "source=${got.source} cacheWritten=${file.exists()}")
        },
        "2_fetch_throws_uses_cache" to {
            val (r, _) = primed()
            val ages = listOf(0L, HOUR, 3 * HOUR).map { clock += it; r.rates().let { x -> x.source to x.ageMillis(clock) } }
            Out(ages.all { it.first == RatesSource.CACHE } && ages.map { it.second } == listOf(0L, HOUR, 4 * HOUR), "ages=${ages.map { it.second }} sources=${ages.map { it.first }}")
        },
        "3_bad_json_uses_cache" to {
            val (r, file) = primed(fetch = { "<html>not json</html>" })
            clock += 13 * HOUR // stale cache: the repository must try the network
            val before = file.readText()
            val got = r.rates()
            Out(got.source == RatesSource.CACHE && file.readText() == before, "source=${got.source} cacheUnchanged=${file.readText() == before}")
        },
        "3b_fresh_cache_skips_network" to {
            var calls = 0
            val (r, _) = primed(fetch = { calls++; GOOD })
            val fresh = r.rates()
            val callsFresh = calls
            clock += 13 * HOUR
            val stale = r.rates()
            Out(fresh.source == RatesSource.CACHE && callsFresh == 0 && stale.source == RatesSource.NETWORK && calls == 1, "freshSource=${fresh.source} callsFresh=$callsFresh staleSource=${stale.source} calls=$calls")
        },
        "4_no_cache_uses_seed" to {
            val got = repo(seedAsset).rates()
            Out(got.source == RatesSource.SEED, "source=${got.source} date=${got.date} currencies=${got.rates.size}")
        },
        "5_no_cache_no_seed" to {
            val failed = repo().fails()
            Out(failed, "failure=$failed")
        },
        "6_corrupt_cache_uses_seed" to {
            val file = cacheFile().apply { writeText("{\"base\":\"EUR\",\"rates\":{\"CN") }
            val got = RatesRepository(file, seedAsset, { error("network down") }) { clock }.rates()
            Out(got.source == RatesSource.SEED, "source=${got.source}")
        },
        "7_convert_sanity" to {
            val sets = listOf("network" to RatesRepository(cacheFile(), { null }, { GOOD }) { clock }.rates(), "seed" to repo(seedAsset).rates())
            val parts = sets.map { (name, x) -> Triple(name, x.convert(100.0, "CNY", "EUR"), x.convert(10000.0, "JPY", "EUR")) }
            val sane = parts.all { (_, c, j) -> c != null && c in 5.0..30.0 && j != null && j in 30.0..200.0 } && sets.all { it.second.convert(1.0, "XXX", "EUR") == null }
            Out(sane, parts.joinToString { (nm, c, j) -> "$nm: 100CNY=$c EUR, 10000JPY=$j EUR" } + "; unknown=null")
        },
        "8_airplane_mode" to {
            try {
                airplane(true)
                val offline = !online()
                // Real fetch with the default function. The cache exists first, then it does not.
                val (r, file) = primed(seedAsset, fetch = ::defaultFetch)
                val withCache = r.rates().source
                file.delete()
                val noCache = r.rates().source
                Out(offline && withCache == RatesSource.CACHE && noCache == RatesSource.SEED, "offline=$offline withCache=$withCache noCache=$noCache")
            } finally {
                airplane(false)
            }
        },
        "9_real_network" to {
            if (!waitFor(true)) {
                Out(false, "emulator has no network", skipped = true)
            } else {
                // Cache is 13 hours old (stale). The real clock is used for the next loads.
                val realNow = System.currentTimeMillis()
                val file = cacheFile()
                RatesRepository(file, { null }, { GOOD }) { realNow - 13 * HOUR }.rates()
                val r = RatesRepository(file, seedAsset)
                val first = r.rates()
                if (first.source != RatesSource.NETWORK) {
                    Out(false, "no internet: source=${first.source}", skipped = true)
                } else {
                    Thread.sleep(2_000)
                    val ageFirst = first.ageMillis(System.currentTimeMillis())
                    val second = r.rates() // the first load is fresh now: no second network call
                    val ageSecond = second.ageMillis(System.currentTimeMillis())
                    Out(second.source == RatesSource.CACHE && ageSecond >= ageFirst, "first=${first.source} ageFirstMs=$ageFirst secondAgeMs=$ageSecond date=${second.date}")
                }
            }
        },
    )

    private fun defaultFetch(): String = dev.lalogo.lensfx.fx.fetchRatesJson()

    @Test
    fun rates_scenarios() {
        val results = scenarios().map { (name, body) ->
            JSONObject().put("name", name).also { r ->
                runCatching(body).onSuccess { r.put("status", if (it.skipped) "skipped" else if (it.ok) "pass" else "fail").put("detail", it.detail) }
                    .onFailure { r.put("status", "fail").put("detail", "exception: $it") }
            }
        }
        val passed = results.count { it.getString("status") == "pass" }
        val report = JSONObject().put("summary", "$passed/${results.size} passed").put("passed", passed).put("total", results.size).put("results", JSONArray(results))
        val dir = File(instr.context.getExternalFilesDir("e2e-fx"), "").apply { mkdirs() }
        File(dir, "report-fx.json").writeText(report.toString(2))
        shell("mkdir -p $FX_ARTIFACT_DIR")
        shell("cp ${dir.absolutePath}/report-fx.json $FX_ARTIFACT_DIR/report-fx.json")
        shell("chmod -R a+rX $FX_ARTIFACT_DIR")
        assertEquals(scenarios().size, results.size)
    }
}
