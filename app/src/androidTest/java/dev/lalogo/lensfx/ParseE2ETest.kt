package dev.lalogo.lensfx

import android.graphics.BitmapFactory
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.google.mlkit.common.sdkinternal.MlKitContext
import dev.lalogo.lensfx.ocr.TextRecognizer
import dev.lalogo.lensfx.parse.ParseContext
import dev.lalogo.lensfx.parse.PriceCandidate
import dev.lalogo.lensfx.parse.parsePrices
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal

private const val PARSE_ARTIFACT_DIR = "/data/local/tmp/lensfx-e2e-parse"

/**
 * E2E for docs/OCR-FAILURES.md: OCR then parser over testimages/manifest.json.
 * A mismatch does not fail the test. The report `report-parse.json` holds the result per image.
 */
class ParseE2ETest {
    private val instr = InstrumentationRegistry.getInstrumentation()

    // Ambiguous yen images with a known currency get the matching country. Other images get no context.
    private fun context(m: JSONObject) = when {
        !m.getBoolean("ambiguous") -> ParseContext()
        m.isNull("expectedCurrency") -> ParseContext()
        else -> ParseContext(country = if (m.getString("expectedCurrency") == "CNY") "CN" else "JP")
    }

    private fun matches(m: JSONObject, got: List<PriceCandidate>): Boolean {
        if (m.isNull("expectedAmount")) return got.isEmpty()
        val amount = BigDecimal(m.getString("expectedAmount"))
        val hit = got.firstOrNull { it.amount.compareTo(amount) == 0 } ?: return false
        val currencyOk = hit.currency == m.optString("expectedCurrency").takeIf { !m.isNull("expectedCurrency") }
        return currencyOk && (m.isNull("expectedCurrency") && m.getBoolean("ambiguous")).let { !it || hit.ambiguous }
    }

    private fun run(rec: TextRecognizer, m: JSONObject): JSONObject = JSONObject().put("file", m.getString("file")).also { r ->
        r.put("expected", JSONObject().put("currency", m.opt("expectedCurrency")).put("amount", m.opt("expectedAmount")).put("ambiguous", m.getBoolean("ambiguous")))
        runCatching {
            val bmp = instr.context.assets.open("testimages/" + m.getString("file")).use { BitmapFactory.decodeStream(it) }
            val lines = runBlocking { rec.recognizeLines(bmp) }
            val got = parsePrices(lines, context(m))
            r.put("ocrLines", JSONArray(lines))
            r.put("got", JSONArray(got.map { JSONObject().put("currency", it.currency ?: JSONObject.NULL).put("amount", it.amount.toPlainString()).put("ambiguous", it.ambiguous).put("raw", it.raw).put("certainty", it.certainty.toDouble()) }))
            r.put("pass", matches(m, got))
        }.onFailure { r.put("error", it.toString()).put("pass", false) }
    }

    @Test
    fun ocr_and_parse_all_test_images() {
        // The test process has no app manifest, so the ML Kit init provider did not run.
        MlKitContext.initializeIfNeeded(instr.targetContext)
        val manifest = JSONArray(instr.context.assets.open("testimages/manifest.json").bufferedReader().use { it.readText() })
        val results = TextRecognizer().use { rec -> (0 until manifest.length()).map { run(rec, manifest.getJSONObject(it)) } }
        // Noise lines (docs/PARSE-FAILURES.md rules 28 to 31) with a source currency set: no candidate allowed. Last line has a mark and must stay.
        val noise = listOf("Save 50% off", "3.5 mm", "Qty 12 pcs 2x", "Model No. 12 ZX-500").associateWith { parsePrices(listOf(it), ParseContext(sourceCurrency = "CNY")).size }
        val noiseOk = noise.values.all { it == 0 } && parsePrices(listOf("¥128 No. 12"), ParseContext(sourceCurrency = "CNY")).size == 1
        // Bare numbers (docs/PARSE-FAILURES.md rule 35) with no source currency: one candidate each, currency null, ambiguous.
        val bare = listOf("12.50", "1,299", "88", "4.99").associateWith { parsePrices(listOf(it), ParseContext()).let { c -> c.size == 1 && c[0].currency == null && c[0].ambiguous } }
        val bareOk = bare.values.all { it }
        // Opus review 4: thousands marks with a space or an apostrophe (PARSE-FAILURES 36, 37), "S" read for "$" (35), country currency for a bare number (38).
        val review = mapOf(
            "1 299,00 €" to (parsePrices(listOf("1 299,00 €")).singleOrNull()?.let { it.amount.compareTo(java.math.BigDecimal("1299.00")) == 0 && it.currency == "EUR" } == true),
            "1'299.00 CHF" to (parsePrices(listOf("Fr. 1'299.00")).singleOrNull()?.let { it.amount.compareTo(java.math.BigDecimal("1299.00")) == 0 } == true),
            "S8000,00" to (parsePrices(listOf("S8000,00")).singleOrNull()?.let { it.currency == "USD" && it.amount.compareTo(java.math.BigDecimal("8000.00")) == 0 } == true),
            "50.000 ₫" to (parsePrices(listOf("50.000 ₫")).singleOrNull()?.let { it.currency == "VND" && it.amount.toInt() == 50000 } == true),
            "R$ 25,90" to (parsePrices(listOf("R$ 25,90")).singleOrNull()?.let { it.currency == "BRL" && it.amount.compareTo(java.math.BigDecimal("25.90")) == 0 } == true),
            "HK$88" to (parsePrices(listOf("HK$88")).singleOrNull()?.currency == "HKD"),
            "THB 120" to (parsePrices(listOf("THB 120")).singleOrNull()?.currency == "THB"),
            "TOP 10 is noise" to parsePrices(listOf("TOP 10 deals")).isEmpty(),
            "JP bare 1,980" to (parsePrices(listOf("1,980"), ParseContext(country = "JP")).singleOrNull()?.currency == "JPY"),
            // A fixed source wins over the script, the country and any mark.
            "fixed CNY: ¥ on kana in JP" to (parsePrices(listOf("セール ¥128"), ParseContext(country = "JP", sourceCurrency = "CNY", script = "JP", chosen = true)).singleOrNull()?.currency == "CNY"),
            "fixed CNY: 128円" to (parsePrices(listOf("128円"), ParseContext(sourceCurrency = "CNY", chosen = true)).singleOrNull()?.currency == "CNY"),
            "fixed CNY: \$12.50" to (parsePrices(listOf("\$12.50"), ParseContext(sourceCurrency = "CNY", chosen = true)).singleOrNull()?.currency == "CNY"),
        )
        val reviewOk = review.values.all { it }
        val passed = results.count { it.getBoolean("pass") }
        val report = JSONObject().put("summary", "$passed/${results.size} passed, noise ${if (noiseOk) "ok" else "FAIL"}, bare ${if (bareOk) "ok" else "FAIL"}").put("passed", passed).put("total", results.size).put("noise", JSONObject(noise)).put("noiseOk", noiseOk).put("bare", JSONObject(bare.mapValues { it.value })).put("bareOk", bareOk).put("review", JSONObject(review.mapValues { it.value })).put("reviewOk", reviewOk).put("results", JSONArray(results))
        val dir = File(instr.context.getExternalFilesDir("e2e-parse"), "").apply { mkdirs() }
        File(dir, "report-parse.json").writeText(report.toString(2))
        val device = UiDevice.getInstance(instr)
        device.executeShellCommand("mkdir -p $PARSE_ARTIFACT_DIR")
        device.executeShellCommand("cp ${dir.absolutePath}/report-parse.json $PARSE_ARTIFACT_DIR/report-parse.json")
        device.executeShellCommand("chmod -R a+rX $PARSE_ARTIFACT_DIR")
        assertEquals(manifest.length(), results.size)
        assertTrue("noise lines gave candidates: $noise", noiseOk)
        assertTrue("bare lines: $bare", bareOk)
        assertTrue("review lines: $review", reviewOk)
    }
}
