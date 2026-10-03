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
private const val CAPTURE_WAIT = 20_000L

/** E2E for docs/SCAN-FAILURES.md: live chips, shutter, still chips, select, Retake and the yen choice on injected test images. A mismatch goes to `report-scan.json`. It does not fail the test. */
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

    private fun chipDesc() = chipNode()?.let { it.contentDescription ?: it.children.firstOrNull()?.contentDescription }

    /** Unclear yen: tap opens the choice, CNY re-resolves the chip to a converted price. */
    private fun choose(): JSONObject {
        chipNode()?.click()
        val shown = device.wait(Until.findObject(By.res("choose_CNY")), 5_000L) != null
        device.findObject(By.res("choose_CNY"))?.click()
        Thread.sleep(SETTLE_MS)
        val resolved = chipDesc()?.contains("about") == true
        device.takeScreenshot(File(dir, "amb_yen_after_choice.png"))
        return JSONObject().put("dialogShown", shown).put("resolvedAfterChoice", resolved).put("panelAfterChoice", panel("panel_raw") ?: JSONObject.NULL)
    }

    /** Clear price: a tap on the chip keeps it selected (the panel keeps the raw read). */
    private fun select(): JSONObject {
        chipNode()?.click()
        Thread.sleep(500L)
        return JSONObject().put("panelAfterSelect", panel("panel_raw") ?: JSONObject.NULL)
    }

    /** Retake goes back to live: Retake gone, shutter back, no raw read panel. */
    private fun retake(r: JSONObject) {
        device.findObject(By.res("retake"))?.click()
        r.put("liveAfterRetake", device.wait(Until.findObject(By.res("shutter")), 5_000L) != null && device.findObject(By.res("retake")) == null && device.findObject(By.res("panel_raw")) == null)
    }

    private fun run(file: String, currency: String?, amount: String): JSONObject = JSONObject().put("file", file).also { r ->
        r.put("expected", JSONObject().put("currency", currency ?: "any").put("amountContains", amount))
        runCatching {
            launch(file)
            val live = device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
            Thread.sleep(SETTLE_MS)
            r.put("liveChip", live != null).put("liveShutter", device.hasObject(By.res("shutter")) && device.findObject(By.res("shutter")).contentDescription == "Take photo")
                .put("liveNoCameraReady", !device.hasObject(By.text("Camera ready"))).put("liveNoPanel", !device.hasObject(By.res("panel_raw")))
            device.takeScreenshot(File(dir, file.removeSuffix(".png") + "_live.png"))
            device.findObject(By.res("shutter"))?.click()
            val still = device.wait(Until.findObject(By.res("retake")), 15_000L) != null
            val chip = device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
            Thread.sleep(SETTLE_MS)
            r.put("stillShown", still).put("chipFound", chip != null)
            val got = JSONObject().put("panel_raw", panel("panel_raw") ?: JSONObject.NULL)
            r.put("chipDesc", chipDesc() ?: JSONObject.NULL).put("panel", got)
            r.put("matches", (currency ?: "unclear").let { got.optString("panel_raw").contains(it) } && got.optString("panel_raw").contains(amount))
            device.takeScreenshot(File(dir, file.removeSuffix(".png") + "_still.png"))
            r.put("interaction", if (currency == null) choose() else select())
            retake(r)
        }.onFailure { r.put("error", it.toString()).put("chipFound", false) }
    }

    @Test
    fun live_pipeline_on_test_images() {
        val results = scenarios.map { (f, c, a) -> run(f, c, a) }
        val produced = results.count { it.optBoolean("chipFound") }
        val report = JSONObject().put("summary", "$produced/${results.size} produced a still chip, ${results.count { it.optBoolean("matches") }} matched").put("results", JSONArray(results))
        File(dir, "report-scan.json").writeText(report.toString(2))
        publish()
        assertEquals(scenarios.size, produced)
    }

    /** Real camera (the emulator virtual scene): the shutter takes a still and the screen shows it. A failed capture goes to the report. */
    @Test
    fun real_camera_still() {
        device.executeShellCommand("am force-stop $SCAN_PKG")
        device.executeShellCommand("pm clear $SCAN_PKG")
        device.executeShellCommand("pm grant $SCAN_PKG android.permission.CAMERA")
        device.executeShellCommand("am start -n $SCAN_PKG/.MainActivity")
        val r = JSONObject()
        val shutter = device.wait(Until.findObject(By.res("shutter")), CHIP_WAIT)
        Thread.sleep(SETTLE_MS)
        device.takeScreenshot(File(dir, "camera_live.png"))
        shutter?.click()
        val still = device.wait(Until.findObject(By.res("retake")), CAPTURE_WAIT) != null
        device.wait(Until.gone(By.text("Reading price…")), CAPTURE_WAIT)
        Thread.sleep(SETTLE_MS)
        device.takeScreenshot(File(dir, "camera_still.png"))
        r.put("shutterFound", shutter != null).put("stillShown", still).put("error", device.findObject(By.res("panel_error"))?.text ?: JSONObject.NULL).put("panel", panel("panel_raw") ?: JSONObject.NULL)
        File(dir, "report-scan-camera.json").writeText(r.toString(2))
        publish()
        assertEquals(true, shutter != null)
    }

    private fun publish() {
        device.executeShellCommand("mkdir -p $SCAN_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { device.executeShellCommand("cp ${it.absolutePath} $SCAN_ARTIFACT_DIR/${it.name}") }
        device.executeShellCommand("chmod -R a+rX $SCAN_ARTIFACT_DIR")
    }
}
