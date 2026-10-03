package dev.lalogo.lensfx

import android.content.ContentValues
import android.provider.MediaStore
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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


    private fun nodes(n: AccessibilityNodeInfo?): Sequence<AccessibilityNodeInfo> = if (n == null) emptySequence() else sequence {
        yield(n)
        for (i in 0 until n.childCount) yieldAll(nodes(n.getChild(i)))
    }

    /** TalkBack state of the first chip (`Verifying`, `Locked`, `Not sure`, `Selected`...). Read from the node tree. */
    private fun chipState(): String? = nodes(instr.uiAutomation.rootInActiveWindow).firstOrNull { it.viewIdResourceName?.matches(Regex(".*chip_[0-9]+")) == true }?.let { c -> nodes(c).firstNotNullOfOrNull { it.stateDescription } }?.toString()

    private fun waitState(state: String, ms: Long): Boolean {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (chipState() == state) return true; Thread.sleep(150) }
        return false
    }

    /** Compose puts the description of a merged clickable on its first child. */
    private fun desc(tag: String) = device.wait(Until.findObject(By.res(tag)), 5_000L)?.let { it.contentDescription ?: it.children.firstOrNull()?.contentDescription }

    /** Top bar: source (detected CNY), swap, then home and source change and the chip converts again. */
    @Test
    fun top_bar_swap() {
        val r = JSONObject()
        launch("02_cn_yuan_word.png")
        device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
        Thread.sleep(SETTLE_MS)
        val before = JSONObject().put("source", desc("bar_source")).put("home", desc("bar_home")).put("chip", chipDesc())
        device.takeScreenshot(File(dir, "topbar_before.png"))
        device.findObject(By.res("bar_swap"))?.click()
        Thread.sleep(SETTLE_MS)
        val after = JSONObject().put("source", desc("bar_source")).put("home", desc("bar_home")).put("chip", chipDesc())
        device.takeScreenshot(File(dir, "topbar_after.png"))
        r.put("before", before).put("after", after)
        File(dir, "report-topbar.json").writeText(r.toString(2))
        publish()
        assertTrue(before.optString("source").contains("CNY") && before.optString("source").contains("detected"))
        assertTrue(after.optString("home").contains("CNY") && after.optString("source") == "Source currency: " + before.optString("home").substringAfter(": "))
        assertTrue(after.optString("chip") != before.optString("chip") && after.optString("chip").contains("about 128"))
    }

    /** Live lock: tap -> Verifying -> Locked, then the shutter must be Confirmed by photo. The ambiguous yen never gets strong frames: it ends Not sure with the hint. */
    @Test
    fun live_lock_and_photo_check() {
        val r = JSONObject()
        launch("02_cn_yuan_word.png")
        device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
        Thread.sleep(SETTLE_MS)
        chipNode()?.click()
        val verifying = waitState("Verifying", 3_000L)
        device.takeScreenshot(File(dir, "lock_verifying.png"))
        val locked = waitState("Locked", 20_000L)
        Thread.sleep(300L)
        device.takeScreenshot(File(dir, "lock_locked.png"))
        device.findObject(By.res("shutter"))?.click()
        device.wait(Until.findObject(By.res("retake")), 15_000L)
        val check = device.wait(Until.findObject(By.res("panel_check")), CHIP_WAIT)?.text
        Thread.sleep(500L)
        device.takeScreenshot(File(dir, "lock_photo_agrees.png"))
        r.put("sawVerifying", verifying).put("locked", locked).put("photoCheck", check ?: JSONObject.NULL)
        launch("10_amb_yen_500.png")
        device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
        Thread.sleep(SETTLE_MS)
        chipNode()?.click()
        val unsure = waitState("Not sure", 30_000L)
        val hint = device.wait(Until.findObject(By.res("hint_unsure")), 2_000L)?.text
        device.takeScreenshot(File(dir, "lock_unsure.png"))
        chipNode()?.click()
        val unlocked = device.wait(Until.gone(By.res("hint_unsure")), 5_000L)
        r.put("unsure", unsure).put("hint", hint ?: JSONObject.NULL).put("unlockedByTap", unlocked)
        File(dir, "report-lock.json").writeText(r.toString(2))
        publish()
        assertTrue("locked", locked)
        assertEquals("Confirmed by photo", check)
        assertTrue("unsure", unsure && hint == "Not sure: take a photo" && unlocked)
    }

    private fun insertImage(asset: String): android.net.Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "lensfx_e2e_$asset")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/lensfx-e2e")
        }
        val uri = checkNotNull(instr.targetContext.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        instr.targetContext.contentResolver.openOutputStream(uri)!!.use { out -> instr.targetContext.assets.open("testimages/$asset").use { it.copyTo(out) } }
        return uri
    }

    /** Gallery: the Photo Picker returns an image, and it goes through the still state machine (reading, chips, select, retake). */
    @Test
    fun gallery_pick() {
        val r = JSONObject()
        val uris = listOf("02_cn_yuan_word.png", "07_eu_499.png").map(::insertImage)
        try {
            // The picker (com.google.android.photopicker) names each thumbnail "Photo taken on ...". The order is not fixed, so each pick must give a price and the two picks must differ.
            val panels = mutableListOf<String?>()
            listOf(0 to "CNY|EUR", 1 to "CNY|EUR").forEach { (index, currency) ->
                launch("11_neg_phone.png")
                device.wait(Until.findObject(By.res("gallery")), CHIP_WAIT)
                Thread.sleep(SETTLE_MS)
                device.findObject(By.res("gallery"))?.click()
                val thumbs = device.wait(Until.findObjects(By.desc(Pattern.compile("Photo taken.*"))), 15_000L)?.sortedWith(compareBy({ it.visibleBounds.top }, { it.visibleBounds.left }))
                device.takeScreenshot(File(dir, "gallery_picker_$index.png"))
                thumbs?.getOrNull(index)?.click()
                // This picker build keeps a selection bar with a Done button.
                device.wait(Until.findObject(By.text("Done")), 3_000L)?.click()
                val still = device.wait(Until.findObject(By.res("retake")), 20_000L) != null
                val chip = device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT) != null
                Thread.sleep(SETTLE_MS)
                val panel = panel("panel_raw")
                device.takeScreenshot(File(dir, "gallery_still_$index.png"))
                r.put("pick$index", JSONObject().put("thumbs", thumbs?.size ?: 0).put("still", still).put("chip", chip).put("panel", panel ?: JSONObject.NULL).put("expectedCurrency", currency))
                chipNode()?.click()
                retake(r)
                panels += panel
                assertTrue("pick $index: $r", still && chip && Regex(currency).containsMatchIn(panel.orEmpty()))
            }
            assertTrue("the two picks must differ: $panels", panels[0] != panels[1])
        } finally {
            uris.forEach { instr.targetContext.contentResolver.delete(it, null, null) }
            File(dir, "report-gallery.json").writeText(r.toString(2))
            publish()
        }
    }

    private fun publish() {
        device.executeShellCommand("mkdir -p $SCAN_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { device.executeShellCommand("cp ${it.absolutePath} $SCAN_ARTIFACT_DIR/${it.name}") }
        device.executeShellCommand("chmod -R a+rX $SCAN_ARTIFACT_DIR")
    }
}
