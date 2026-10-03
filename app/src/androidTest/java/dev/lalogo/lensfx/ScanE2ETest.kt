package dev.lalogo.lensfx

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

    // file, expected currency (null = unclear), expected amount text inside the panel raw value
    private val scenarios = listOf(
        Triple("02_cn_yuan_word.png", "CNY", "128"),
        Triple("07_eu_499.png", "EUR", "4"),
        Triple("10_amb_yen_500.png", null, "500"),
    )

    private fun launch(image: String) {
        device.executeShellCommand("am force-stop $SCAN_PKG")
        device.executeShellCommand("pm clear $SCAN_PKG")
        device.executeShellCommand("pm grant $SCAN_PKG android.permission.CAMERA")
        // A shell start is not blocked by the background-activity-start rules (the first scenario can run while the launcher is in front).
        // A system overlay (for example the assistant popup left by an earlier test) can hold the focus. Dismiss it and start again.
        repeat(3) {
            device.executeShellCommand("am start -n $SCAN_PKG/.MainActivity --es test_image $image")
            if (device.wait(Until.hasObject(By.pkg(SCAN_PKG)), 8_000L)) return
            device.pressBack()
            device.pressHome()
        }
    }

    private fun panel(tag: String) = (0 until 5).firstNotNullOfOrNull { device.findObject(By.res(tag))?.text ?: run { Thread.sleep(200); null } }

    private fun chipNode() = device.findObject(By.res(Pattern.compile("chip_[0-9]+")))

    /** Unclear yen: tap opens the choice, CNY re-resolves the chip to a converted price. */
    private fun choose(): JSONObject {
        chipNode()?.click()
        val shown = device.wait(Until.findObject(By.res("choose_CNY")), 5_000L) != null
        device.findObject(By.res("choose_CNY"))?.click()
        Thread.sleep(SETTLE_MS)
        val resolved = chipNode()?.let { it.contentDescription ?: it.children.firstOrNull()?.contentDescription }?.contains("about") == true
        device.takeScreenshot(File(dir, "amb_yen_after_choice.png"))
        return JSONObject().put("dialogShown", shown).put("resolvedAfterChoice", resolved)
    }

    /** Clear price: tap locks and freezes (Resume shows), Resume goes live (Resume gone). */
    private fun lockResume(): JSONObject {
        chipNode()?.click()
        val frozen = device.wait(Until.findObject(By.res("resume")), 5_000L) != null
        device.takeScreenshot(File(dir, "locked_frozen_${System.nanoTime()}.png"))
        device.findObject(By.res("resume"))?.click()
        val live = device.wait(Until.gone(By.res("resume")), 5_000L) == true
        return JSONObject().put("frozenAfterTap", frozen).put("liveAfterResume", live)
    }

    private fun run(file: String, currency: String?, amount: String): JSONObject = JSONObject().put("file", file).also { r ->
        r.put("expected", JSONObject().put("currency", currency ?: "any").put("amountContains", amount))
        runCatching {
            launch(file)
            val chip = device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
            Thread.sleep(SETTLE_MS)
            r.put("chipFound", chip != null)
            val live = device.findObject(By.res(Pattern.compile("chip_[0-9]+")))
            val texts = listOf("panel_raw")
            val got = JSONObject().also { o -> texts.forEach { o.put(it, panel(it) ?: JSONObject.NULL) } }
            val kid = live?.children?.firstOrNull()
            r.put("chipText", live?.text ?: kid?.text ?: JSONObject.NULL).put("chipDesc", live?.contentDescription ?: kid?.contentDescription ?: JSONObject.NULL).put("panel", got)
            r.put("matches", (currency ?: "unclear").let { got.optString("panel_raw").contains(it) } && got.optString("panel_raw").contains(amount))
            device.takeScreenshot(File(dir, file.removeSuffix(".png") + "_scan.png"))
            r.put("interaction", if (currency == null) choose() else lockResume())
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
