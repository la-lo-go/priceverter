package dev.lalogo.lensfx

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.regex.Pattern

private const val SCAN_PKG = "dev.lalogo.lensfx"
private const val SCAN_ARTIFACT_DIR = "/data/local/tmp/lensfx-e2e-scan"
private const val CHIP_WAIT = 30_000L
private const val SETTLE_MS = 2_500L

/** E2E for docs/SCAN-FAILURES.md: the live pipeline on injected test images. A mismatch goes to `report-scan.json`. It does not fail the test. */
class ScanE2ETest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instr)
    private val dir = File(instr.context.getExternalFilesDir("e2e-scan"), "").apply { mkdirs() }

    // file, expected currency (null = any), expected amount text inside the panel raw value
    private val scenarios = listOf(
        Triple("02_cn_yuan_word.png", "CNY", "128"),
        Triple("07_eu_499.png", "EUR", "4"),
        Triple("10_amb_yen_500.png", null, "500"),
    )

    private fun launch(image: String) {
        device.executeShellCommand("am force-stop $SCAN_PKG")
        device.executeShellCommand("pm grant $SCAN_PKG android.permission.CAMERA")
        instr.context.startActivity(
            Intent(Intent.ACTION_MAIN).setClassName(SCAN_PKG, "$SCAN_PKG.MainActivity").putExtra("test_image", image)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
    }

    private fun panel(tag: String) = (0 until 5).firstNotNullOfOrNull { device.findObject(By.res(tag))?.text ?: run { Thread.sleep(200); null } }

    private fun run(file: String, currency: String?, amount: String): JSONObject = JSONObject().put("file", file).also { r ->
        r.put("expected", JSONObject().put("currency", currency ?: "any").put("amountContains", amount))
        runCatching {
            launch(file)
            val chip = device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
            Thread.sleep(SETTLE_MS)
            r.put("chipFound", chip != null)
            val live = device.findObject(By.res(Pattern.compile("chip_[0-9]+")))
            val texts = listOf("panel_raw", "panel_currency", "panel_confidence", "panel_rate", "panel_age", "panel_source", "panel_note", "panel_error", "panel_state")
            val got = JSONObject().also { o -> texts.forEach { o.put(it, panel(it) ?: JSONObject.NULL) } }
            val kid = live?.children?.firstOrNull()
            r.put("chipText", live?.text ?: kid?.text ?: JSONObject.NULL).put("chipDesc", live?.contentDescription ?: kid?.contentDescription ?: JSONObject.NULL).put("panel", got)
            r.put("matches", (currency == null || got.optString("panel_currency").contains(currency)) && got.optString("panel_raw").contains(amount))
            device.takeScreenshot(File(dir, file.removeSuffix(".png") + "_scan.png"))
        }.onFailure { r.put("error", it.toString()).put("chipFound", false) }
    }

    @Test
    fun live_pipeline_on_test_images() {
        val results = scenarios.map { (f, c, a) -> run(f, c, a) }
        val produced = results.count { it.optBoolean("chipFound") }
        val report = JSONObject().put("summary", "$produced/${results.size} produced a chip, ${results.count { it.optBoolean("matches") }} matched").put("results", JSONArray(results))
        File(dir, "report-scan.json").writeText(report.toString(2))
        device.executeShellCommand("rm -rf $SCAN_ARTIFACT_DIR")
        device.executeShellCommand("mkdir -p $SCAN_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { device.executeShellCommand("cp ${it.absolutePath} $SCAN_ARTIFACT_DIR/${it.name}") }
        device.executeShellCommand("chmod -R a+rX $SCAN_ARTIFACT_DIR")
        assertEquals(scenarios.size, produced)
    }
}
