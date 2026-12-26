package dev.lalogo.lensfx

import android.content.ContentValues
import android.graphics.Point
import android.provider.MediaStore
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.regex.Pattern

private const val SCAN_PKG = "dev.lalogo.priceverter"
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
            device.executeShellCommand("am start --activity-clear-task -n $SCAN_PKG/dev.lalogo.lensfx.MainActivity --es test_image $image")
            if (device.wait(Until.hasObject(By.pkg(SCAN_PKG)), 8_000L)) return
            device.pressBack()
            device.pressHome()
        }
    }

    private fun panel(tag: String) = (0 until 5).firstNotNullOfOrNull { device.findObject(By.res(tag))?.text ?: run { Thread.sleep(200); null } }

    private fun chipNode() = device.findObject(By.res(Pattern.compile("chip_[0-9]+")))

    private fun chipDesc() = chipNode()?.let { it.contentDescription ?: it.children.firstOrNull()?.contentDescription }

    /** Unclear yen: tap opens the currency picker, CNY re-resolves the chip to a converted price. The picker is a separate window: find rows by text. */
    private fun choose(): JSONObject {
        chipNode()?.click()
        val search = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 5_000L)
        search?.click()
        type("CNY")
        val row = device.wait(Until.findObject(By.res("currency_CNY")), 5_000L)
        row?.click()
        Thread.sleep(SETTLE_MS)
        val resolved = chipDesc()?.contains("about") == true
        device.takeScreenshot(File(dir, "amb_yen_after_choice.png"))
        return JSONObject().put("dialogShown", row != null).put("resolvedAfterChoice", resolved).put("panelAfterChoice", panel("panel_raw") ?: JSONObject.NULL)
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
        device.executeShellCommand("am start --activity-clear-task -n $SCAN_PKG/dev.lalogo.lensfx.MainActivity")
        val r = JSONObject()
        // First start with the camera: the hint with an arrow (docs/EXPRESSIVE-FAILURES.md I1).
        val intro = device.wait(Until.findObject(By.res("intro_hint")), CHIP_WAIT)
        r.put("intro", introText(intro) ?: JSONObject.NULL)
        device.takeScreenshot(File(dir, "camera_intro.png"))
        device.findObject(By.res("intro_hint"))?.click()
        val shutter = device.wait(Until.findObject(By.res("shutter")), CHIP_WAIT)
        Thread.sleep(SETTLE_MS)
        r.put("noTorch", !device.hasObject(By.res("torch"))).put("settingsInBottomRow", device.findObject(By.res("settings_button"))?.visibleCenter?.y?.let { it > device.displayHeight / 2 } ?: false)
        device.takeScreenshot(File(dir, "camera_live.png"))
        // The camera draws the bar again often: find the shutter again just before the tap.
        device.findObject(By.res("shutter"))?.click()
        val still = device.wait(Until.findObject(By.res("retake")), CAPTURE_WAIT) != null
        device.wait(Until.gone(By.text("Reading price…")), CAPTURE_WAIT)
        Thread.sleep(SETTLE_MS)
        device.takeScreenshot(File(dir, "camera_still.png"))
        r.put("shutterFound", shutter != null).put("stillShown", still).put("error", device.findObject(By.res("panel_error"))?.text ?: JSONObject.NULL).put("panel", panel("panel_raw") ?: JSONObject.NULL)
        File(dir, "report-scan-camera.json").writeText(r.toString(2))
        publish()
        assertEquals(true, shutter != null)
        assertTrue("camera: $r", r.opt("intro") != JSONObject.NULL && r.optBoolean("settingsInBottomRow"))
    }

    /** Start hint (docs/EXPRESSIVE-FAILURES.md I1, I2, I5): it shows on a first start with no dialog, a tap hides it, and it does not show again. */
    @Test
    fun intro_once() {
        launch("02_cn_yuan_word.png")
        device.executeShellCommand("am force-stop $SCAN_PKG")
        device.executeShellCommand("am start --activity-clear-task -n $SCAN_PKG/dev.lalogo.lensfx.MainActivity --es test_image 02_cn_yuan_word.png --ez show_intro true")
        val r = JSONObject()
        r.put("intro", introText(device.wait(Until.findObject(By.res("intro_hint")), CHIP_WAIT)) ?: JSONObject.NULL)
        r.put("shutterUsable", device.hasObject(By.res("shutter")))
        device.takeScreenshot(File(dir, "intro.png"))
        device.findObject(By.res("intro_hint"))?.click()
        r.put("hiddenAfterTap", device.wait(Until.gone(By.res("intro_hint")), 5_000L))
        device.executeShellCommand("am force-stop $SCAN_PKG")
        device.executeShellCommand("am start --activity-clear-task -n $SCAN_PKG/dev.lalogo.lensfx.MainActivity --es test_image 02_cn_yuan_word.png --ez show_intro true")
        device.wait(Until.findObject(By.res("shutter")), CHIP_WAIT)
        Thread.sleep(SETTLE_MS)
        r.put("introAgain", device.hasObject(By.res("intro_hint")))
        File(dir, "report-intro.json").writeText(r.toString(2))
        publish()
        assertTrue("intro: $r", r.opt("intro") != JSONObject.NULL && r.optBoolean("hiddenAfterTap") && !r.optBoolean("introAgain"))
    }

    /** Favorites (F1, F3, F11): a starred currency is the first section of the picker, and the star again removes it. */
    @Test
    fun favorites_top() {
        launch("02_cn_yuan_word.png")
        val r = JSONObject()
        device.wait(Until.findObject(By.res("bar_source")), CHIP_WAIT)
        device.findObject(By.res("bar_source"))?.click()
        device.wait(Until.findObject(By.res("currency_search")), 5_000L)?.click()
        type("JPY")
        device.wait(Until.findObject(By.res("fav_JPY")), 5_000L)?.click()
        Thread.sleep(500L)
        closePicker()
        device.wait(Until.findObject(By.res("bar_source")), 5_000L)?.click()
        r.put("favoriteShown", device.wait(Until.findObject(By.res("currency_fav_JPY")), 5_000L) != null)
        device.takeScreenshot(File(dir, "favorites_picker.png"))
        device.findObject(By.res("fav_JPY"))?.click()
        r.put("removed", device.wait(Until.gone(By.res("currency_fav_JPY")), 5_000L))
        File(dir, "report-favorites.json").writeText(r.toString(2))
        publish()
        assertTrue("favorites: $r", r.optBoolean("favoriteShown") && r.optBoolean("removed"))
    }

    /** Empty photo (E1) and shutter (S5): a photo with no price shows the suggestion; the shutter keeps its tag. */
    @Test
    fun empty_photo() {
        val r = JSONObject()
        launch("11_neg_phone.png")
        r.put("shutter", device.wait(Until.findObject(By.res("shutter")), CHIP_WAIT) != null)
        device.findObject(By.res("shutter"))?.click()
        device.wait(Until.findObject(By.res("retake")), CAPTURE_WAIT)
        r.put("suggest", device.wait(Until.findObject(By.res("panel_suggest")), CAPTURE_WAIT) != null)
        device.takeScreenshot(File(dir, "empty_photo.png"))
        File(dir, "report-empty.json").writeText(r.toString(2))
        publish()
        assertTrue("empty: $r", r.optBoolean("shutter") && r.optBoolean("suggest"))
    }

    /** The hint is a clickable surface: its text is on the child node. */
    private fun introText(hint: UiObject2?) = hint?.let { it.text ?: it.children.firstNotNullOfOrNull { c -> c.text } }

    /** Back closes the keyboard first when it is open, so press Back until the picker is gone. */
    private fun closePicker() = repeat(3) { if (device.hasObject(By.res("currency_search"))) { device.pressBack(); device.wait(Until.gone(By.res("currency_search")), 1_500L) } }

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

    /** Types into the focused field with the shell, so it works with any keyboard (some phones ignore `UiObject2.setText`). */
    private fun type(text: String) { device.executeShellCommand("input text $text"); Thread.sleep(800L) }

    /** Top bar (docs/EXPRESSIVE-FAILURES.md S1 to S6): one pill, the picker with the side toggle, a choice of CNY, Auto again, and the home side. */
    @Test
    fun top_bar_pill() {
        val r = JSONObject()
        launch("02_cn_yuan_word.png")
        device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
        Thread.sleep(SETTLE_MS)
        r.put("pill", desc("bar_source")).put("noSwap", !device.hasObject(By.res("bar_swap"))).put("noHomeButton", !device.hasObject(By.res("bar_home")))
        device.takeScreenshot(File(dir, "topbar_pill.png"))
        device.findObject(By.res("bar_source"))?.click()
        r.put("sideToggle", device.wait(Until.findObject(By.res("side_home")), 5_000L) != null)
        device.wait(Until.findObject(By.clazz("android.widget.EditText")), 5_000L)?.click()
        type("CNY")
        device.wait(Until.findObject(By.res("currency_CNY")), 5_000L)?.click()
        Thread.sleep(SETTLE_MS)
        r.put("chosen", desc("bar_source")?.contains("CNY") == true)
        device.findObject(By.res("bar_source"))?.click()
        device.wait(Until.findObject(By.res("currency_auto")), 5_000L)?.click()
        Thread.sleep(SETTLE_MS)
        // The open picker hides the pill from the node tree: read the pair before it opens.
        val pair = Regex("""Prices in (\w+).*converted to (\w+)""")
        val pill = desc("bar_source").orEmpty()
        val before = pair.find(pill)?.destructured
        r.put("autoDetected", "detected" in pill)
        device.findObject(By.res("bar_source"))?.click()
        device.wait(Until.findObject(By.res("side_home")), 5_000L)?.click()
        Thread.sleep(800L)
        r.put("homeSideNoAuto", device.hasObject(By.res("currency_search")) && !device.hasObject(By.res("currency_auto")))
        device.takeScreenshot(File(dir, "topbar_home_side.png"))
        // Swap (W1, W2): the two codes of the pill change places.
        device.findObject(By.res("side_swap"))?.click()
        Thread.sleep(SETTLE_MS)
        closePicker()
        Thread.sleep(800L)
        val after = pair.find(desc("bar_source").orEmpty())?.destructured
        r.put("swapped", before != null && after != null && before.component1() == after.component2() && before.component2() == after.component1())
        File(dir, "report-topbar.json").writeText(r.toString(2))
        publish()
        assertTrue("pill: $r", r.optString("pill").startsWith("Prices in ") && r.optBoolean("noSwap") && r.optBoolean("noHomeButton"))
        assertTrue("picker: $r", r.optBoolean("sideToggle") && r.optBoolean("chosen") && r.optBoolean("autoDetected") && r.optBoolean("homeSideNoAuto") && r.optBoolean("swapped"))
    }

    private fun chips() = device.findObjects(By.res(Pattern.compile("chip_[0-9]+"))).orEmpty()

    /** Amounts read by the chips ("1,29 € ..." speech starts with the amount), and whether two chip targets overlap. */
    private fun shelfState(): JSONObject {
        val nodes = chips()
        val speech = nodes.mapNotNull { it.contentDescription ?: it.children.firstOrNull()?.contentDescription }
        val bounds = nodes.map { it.visibleBounds }
        val overlaps = bounds.indices.sumOf { i -> (i + 1 until bounds.size).count { j -> android.graphics.Rect(bounds[i]).intersect(bounds[j]) } }
        return JSONObject().put("count", nodes.size).put("amounts", JSONArray(speech.map { it.substringBefore(" ") }.distinct())).put("overlaps", overlaps).put("speech", JSONArray(speech))
    }

    /** Many prices (docs/SCAN-FAILURES.md L7-1 to L7-12, Q7-1): 8 tags, each with its own patch on its own price, live and on the photo, then the photo sensitivity. */
    @Test
    fun many_prices() {
        val r = JSONObject()
        launch("15_eu_shelf_8.png")
        device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
        Thread.sleep(SETTLE_MS * 2)
        r.put("live", shelfState())
        device.takeScreenshot(File(dir, "shelf_live.png"))
        device.findObject(By.res("shutter"))?.click()
        device.wait(Until.findObject(By.res("retake")), 15_000L)
        panelDone()
        Thread.sleep(SETTLE_MS)
        r.put("photo", shelfState())
        device.takeScreenshot(File(dir, "shelf_photo.png"))
        device.findObject(By.res("sensitivity_LOW"))?.click()
        Thread.sleep(SETTLE_MS)
        r.put("photoLow", shelfState()).put("lowChecked", device.findObject(By.res("sensitivity_LOW"))?.isChecked ?: JSONObject.NULL)
        device.takeScreenshot(File(dir, "shelf_photo_low.png"))
        File(dir, "report-shelf.json").writeText(r.toString(2))
        publish()
        listOf("live", "photo", "photoLow").forEach { k ->
            val o = r.getJSONObject(k)
            assertTrue("$k: $r", o.getJSONArray("amounts").length() >= 6 && o.getInt("overlaps") == 0)
        }
    }

    /** Live lock: tap -> Verifying -> Locked, then the shutter must be Confirmed by photo. An unclear price opens the currency picker, so it has no lock (docs/SCAN-FAILURES.md D12). */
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
        File(dir, "report-lock.json").writeText(r.toString(2))
        publish()
        assertTrue("locked", locked)
        assertEquals("Confirmed by photo", check)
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

    /** Another app opens a photo with the app (docs/SCAN-FAILURES.md T12-2): it opens as a photo with its prices. */
    @Test
    fun open_shared_photo() {
        val r = JSONObject()
        launch("11_neg_phone.png")
        device.wait(Until.findObject(By.res("shutter")), CHIP_WAIT)
        // The test sends the photo from its own FileProvider with a read grant, like a gallery or a chat app.
        val src = File(instr.context.cacheDir, "shared.png").apply { instr.context.assets.open("testimages/07_eu_499.png").use { i -> outputStream().use { i.copyTo(it) } } }
        val uri = androidx.core.content.FileProvider.getUriForFile(instr.context, "dev.lalogo.lensfx.test.files", src)
        instr.context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_SEND).setClassName(SCAN_PKG, "dev.lalogo.lensfx.MainActivity").setType("image/png")
                .putExtra(android.content.Intent.EXTRA_STREAM, uri).putExtra("show_intro", false)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        val still = device.wait(Until.findObject(By.res("retake")), 20_000L) != null
        val panel = panelDone()
        device.takeScreenshot(File(dir, "shared_photo.png"))
        r.put("still", still).put("panel", panel ?: JSONObject.NULL)
        src.delete()
        File(dir, "report-shared.json").writeText(r.toString(2))
        publish()
        assertTrue("shared: $r", still && r.optString("panel").contains("4,99"))
    }

    /** Dots mode (docs/SCAN-FAILURES.md D1 to D12): toggle, dots exist, a tap shows ONE popup with the conversion, the toggle goes back to chips. */
    @Test
    fun dots_mode() {
        val r = JSONObject()
        launch("02_cn_yuan_word.png")
        device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
        Thread.sleep(SETTLE_MS)
        val toggle = device.findObject(By.res("mode_DOTS"))
        r.put("toggleDesc", toggle?.contentDescription ?: JSONObject.NULL)
        toggle?.click()
        val dot = device.wait(Until.findObject(By.res("dot_0")), 10_000L)
        Thread.sleep(SETTLE_MS)
        device.takeScreenshot(File(dir, "dots_live.png"))
        r.put("dotFound", dot != null).put("dotDesc", dot?.contentDescription ?: dot?.children?.firstOrNull()?.contentDescription ?: JSONObject.NULL).put("noChipsInDots", !device.hasObject(By.res(Pattern.compile("chip_[0-9]+"))))
        dot?.click()
        val popup = device.wait(Until.findObject(By.res("dot_popup")), 5_000L)
        // Read the merged popup text from the node tree (some phones do not give it to UiObject2).
        val text = nodes(instr.uiAutomation.rootInActiveWindow).firstOrNull { it.viewIdResourceName?.endsWith("dot_popup") == true }?.let { p -> nodes(p).firstNotNullOfOrNull { it.contentDescription ?: it.text } }
        Thread.sleep(500L)
        device.takeScreenshot(File(dir, "dots_popup.png"))
        r.put("popupFound", popup != null).put("popupText", text ?: JSONObject.NULL)
        r.put("dotLabel", device.findObject(By.text(Pattern.compile(".*128.*")))?.text ?: JSONObject.NULL)
        device.findObject(By.res("mode_REPLACE"))?.click()
        val chips = device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), 10_000L) != null
        r.put("chipsAfterToggleBack", chips)
        File(dir, "report-dots.json").writeText(r.toString(2))
        publish()
        assertTrue("dots: $r", dot != null && popup != null && (text.toString().contains("≈") || text.toString().contains("about")) && chips)
    }

    /** TalkBack state of a node whose id matches [id]. */
    private fun stateOf(id: Regex): String? = nodes(instr.uiAutomation.rootInActiveWindow).firstOrNull { it.viewIdResourceName?.matches(id) == true }?.let { c -> nodes(c).firstNotNullOfOrNull { it.stateDescription } }?.toString()

    /** Waits until the panel shows a final text (not "Reading price…") and the photo tiles are read (docs/REAL-IMAGES.md R18). */
    private fun panelDone(ms: Long = CHIP_WAIT): String? {
        val end = System.currentTimeMillis() + ms
        device.wait(Until.gone(By.text("Looking for more prices…")), ms)
        while (System.currentTimeMillis() < end) { panel("panel_raw")?.takeIf { !it.startsWith("Reading") }?.let { return it }; Thread.sleep(200) }
        return null
    }

    /** Photo tools (docs/SCAN-FAILURES.md P5-1 to P5-19): Back, selected dot, tap on an empty area, line around the price, two-finger zoom. */
    @Test
    fun photo_tools() {
        val r = JSONObject()
        val w = device.displayWidth
        val h = device.displayHeight
        try {
            launch("07_eu_499.png")
            device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
            Thread.sleep(SETTLE_MS)
            device.findObject(By.res("shutter"))?.click()
            device.wait(Until.findObject(By.res("retake")), 15_000L)
            device.pressBack()
            r.put("backGoesLive", device.wait(Until.findObject(By.res("shutter")), 5_000L) != null && device.currentPackageName == SCAN_PKG)
            device.findObject(By.res("mode_DOTS"))?.click()
            device.wait(Until.findObject(By.res("dot_0")), CHIP_WAIT)
            Thread.sleep(SETTLE_MS)
            device.findObject(By.res("shutter"))?.click()
            device.wait(Until.findObject(By.res("retake")), 15_000L)
            device.wait(Until.findObject(By.res("dot_0")), CHIP_WAIT)
            panelDone()
            Thread.sleep(SETTLE_MS)
            r.put("dotState", stateOf(Regex(".*dot_[0-9]+")) ?: JSONObject.NULL)
            device.takeScreenshot(File(dir, "photo_dot_selected.png"))
            // The photo fits above the panel (L7-13), so the places come from the dot (the price center).
            val c = device.findObject(By.res("dot_0"))!!.visibleCenter
            // A tap on the empty wall above the tag: the area is read again and holds no price.
            device.click(w / 2, maxOf(c.y - h / 4, h / 7))
            r.put("emptyTap", panelDone() ?: JSONObject.NULL)
            device.takeScreenshot(File(dir, "photo_empty_tap.png"))
            // A line around the price, with the pencil on (T12-1): the area is read again and the price is selected.
            device.findObject(By.res("pencil"))?.click()
            val (top, bottom) = c.y - h / 10 to c.y + h * 8 / 100
            device.swipe(arrayOf(Point(w / 10, top), Point(w * 9 / 10, top), Point(w * 9 / 10, bottom), Point(w / 10, bottom), Point(w / 10, top + 20)), 8)
            Thread.sleep(300L)
            device.takeScreenshot(File(dir, "photo_area_reading.png"))
            r.put("areaRead", panelDone() ?: JSONObject.NULL)
            device.takeScreenshot(File(dir, "photo_area_read.png"))
            // Hold a still finger on the wall: the overlay hides while it is down (C10-3).
            val ua = instr.uiAutomation
            val t = android.os.SystemClock.uptimeMillis()
            fun touch(action: Int, at: Long) = android.view.MotionEvent.obtain(t, at, action, w / 2f, maxOf(c.y - h / 4, h / 7).toFloat(), 0).also { it.source = android.view.InputDevice.SOURCE_TOUCHSCREEN; ua.injectInputEvent(it, true); it.recycle() }
            touch(android.view.MotionEvent.ACTION_DOWN, t)
            // The accessibility tree can lag: wait for the dots to go while the finger is still down.
            val hidden = device.wait(Until.gone(By.res(Pattern.compile("dot_[0-9]+"))), 3_000L) == true
            r.put("dotsWhileHeld", if (hidden) 0 else device.findObjects(By.res(Pattern.compile("dot_[0-9]+"))).size)
            device.takeScreenshot(File(dir, "photo_hold_original.png"))
            touch(android.view.MotionEvent.ACTION_UP, android.os.SystemClock.uptimeMillis())
            device.wait(Until.hasObject(By.res(Pattern.compile("dot_[0-9]+"))), 5_000L)
            r.put("dotsAfterHold", device.findObjects(By.res(Pattern.compile("dot_[0-9]+"))).size)
            device.takeScreenshot(File(dir, "photo_after_hold.png"))
            // Two fingers zoom around a point above the price, so the dot moves down.
            val before = device.findObject(By.res("dot_0"))?.visibleCenter
            val cy = c.y - h * 5 / 100
            device.findObject(UiSelector().packageName(SCAN_PKG)).performTwoPointerGesture(Point(w / 2 - 100, cy), Point(w / 2 + 100, cy), Point(w / 2 - 250, cy), Point(w / 2 + 250, cy), 40)
            Thread.sleep(SETTLE_MS)
            val after = device.findObject(By.res("dot_0"))?.visibleCenter
            r.put("dotBeforeZoom", before?.toString() ?: JSONObject.NULL).put("dotAfterZoom", after?.toString() ?: JSONObject.NULL)
            device.takeScreenshot(File(dir, "photo_zoomed.png"))
            device.pressBack()
            r.put("backAfterZoomGoesLive", device.wait(Until.findObject(By.res("shutter")), 5_000L) != null && device.currentPackageName == SCAN_PKG)
            r.put("zoomMovedDot", before != null && after != null && after.y - before.y > 50)
        } finally {
            File(dir, "report-photo-tools.json").writeText(r.toString(2))
            publish()
        }
        assertTrue("photo tools: $r", r.optBoolean("backGoesLive") && r.optString("dotState") == "Selected" && r.optString("emptyTap") == "No price in this area" &&
            r.optString("areaRead").contains("4,99") && r.optBoolean("zoomMovedDot") && r.optBoolean("backAfterZoomGoesLive") &&
            r.optInt("dotsWhileHeld", -1) == 0 && r.optInt("dotsAfterHold") > 0)
    }

    /** Settings: round always, fast photo reading, the read price on dots (C10-5, R34, N11-3). */
    @Test
    fun options_round_fast_dot_read() {
        val r = JSONObject()
        launch("02_cn_yuan_word.png")
        device.wait(Until.findObject(By.res(Pattern.compile("chip_[0-9]+"))), CHIP_WAIT)
        device.findObject(By.res("settings_button"))?.click()
        listOf("rounding_ALWAYS", "photo_read_FAST", "switch_dot_read").forEach { tag ->
            val o = device.wait(Until.findObject(By.res(tag)), 3_000L) ?: run { device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 20); device.wait(Until.findObject(By.res(tag)), 5_000L) }
            // A tap during the scroll can miss: tap again until it is checked.
            repeat(3) { if (device.findObject(By.res(tag))?.isChecked != true) { device.findObject(By.res(tag))?.click(); Thread.sleep(600L) } }
        }
        device.takeScreenshot(File(dir, "options_settings.png"))
        device.pressBack()
        device.wait(Until.findObject(By.res("mode_DOTS")), 5_000L)?.click()
        val dot = device.wait(Until.findObject(By.res("dot_0")), CHIP_WAIT)
        Thread.sleep(SETTLE_MS)
        device.takeScreenshot(File(dir, "options_dots_read_live.png"))
        device.findObject(By.res("shutter"))?.click()
        device.wait(Until.findObject(By.res("retake")), 15_000L)
        val refining = device.wait(Until.hasObject(By.text("Looking for more prices…")), 3_000L) == true
        panelDone()
        val converted = device.findObject(By.res("panel_converted"))?.text
        device.takeScreenshot(File(dir, "options_photo.png"))
        r.put("dot", dot != null).put("refiningShown", refining).put("converted", converted ?: JSONObject.NULL)
        File(dir, "report-options.json").writeText(r.toString(2))
        publish()
        assertTrue("options: $r", dot != null && !refining && converted != null && !Regex("[.,]\\d{2}\\s*€").containsMatchIn(converted))
    }

    private fun publish() {
        device.executeShellCommand("mkdir -p $SCAN_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { device.executeShellCommand("cp ${it.absolutePath} $SCAN_ARTIFACT_DIR/${it.name}") }
        device.executeShellCommand("chmod -R a+rX $SCAN_ARTIFACT_DIR")
    }
}
