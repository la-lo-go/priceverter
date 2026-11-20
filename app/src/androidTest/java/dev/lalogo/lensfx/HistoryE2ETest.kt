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

private const val HIS_PKG = "dev.lalogo.priceverter"
private const val HIS_ARTIFACT_DIR = "/data/local/tmp/lensfx-e2e-history"
private const val HIS_WAIT = 8_000L
private const val HIS_SETTLE_MS = 700L

/** E2E for docs/CALC-FAILURES.md Z (zero), M (bargain mode), D (discounts), H (bargain history) and L10 (small screen). Each step goes to `report-history.json` with a screenshot. */
class HistoryE2ETest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instr)
    private val dir = File(instr.context.getExternalFilesDir("e2e-history"), "").apply { mkdirs() }
    private val steps = mutableListOf<JSONObject>()

    private fun find(tag: String, wait: Long = HIS_WAIT) = device.wait(Until.findObject(By.res(tag)), wait)

    private fun text(tag: String): String? {
        repeat(5) { runCatching { find(tag)?.text }.getOrNull()?.let { return it }; Thread.sleep(300L) }
        return null
    }

    private fun tap(tag: String) { runCatching { find(tag)!!.click() }.recoverCatching { Thread.sleep(300L); find(tag)!!.click() }.getOrThrow(); Thread.sleep(HIS_SETTLE_MS) }

    private fun keys(vararg tags: String) = tags.forEach { tap(it) }

    private fun digits(s: String) = keys(*s.map { "calc_key_$it" }.toTypedArray())

    private fun step(name: String, block: () -> Pair<Boolean, Any?>) {
        val o = JSONObject().put("step", name)
        runCatching { block() }.onSuccess { (ok, detail) -> o.put("matches", ok).put("detail", detail ?: JSONObject.NULL) }.onFailure { o.put("matches", false).put("error", it.toString()) }
        steps += o
        device.takeScreenshot(File(dir, "%02d_%s.png".format(steps.size, name)))
    }

    private fun launch() {
        instr.context.startActivity(
            Intent(Intent.ACTION_MAIN).setClassName(HIS_PKG, "dev.lalogo.lensfx.MainActivity").putExtra("test_image", "02_cn_yuan_word.png").putExtra("show_intro", false)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        find("shutter", 30_000L)
        Thread.sleep(2_000L)
        tap("calc_open")
    }

    @Test
    fun history_flow() {
        device.executeShellCommand("am force-stop $HIS_PKG")
        device.executeShellCommand("pm clear $HIS_PKG")
        device.executeShellCommand("pm grant $HIS_PKG android.permission.CAMERA")
        launch()
        step("M1_off_has_no_bar") { (find("calc_disc_5", 1_000L) == null && find("bargain_hint", 1_000L) == null) to null }
        step("M1_H7_mode_on_shows_hint") {
            tap("calc_bargain_mode")
            val hint = find("bargain_hint") != null
            tap("calc_bargain_history")
            val none = find("bargain_none") != null
            device.pressBack()
            Thread.sleep(HIS_SETTLE_MS)
            (hint && none) to null
        }
        step("Z1_zero_is_zero") { keys("calc_clear"); (text("calc_bottom") == "0") to text("calc_bottom") }
        step("D1_D2_discount") {
            digits("300")
            val shown = find("calc_disc_20") != null
            tap("calc_disc_20")
            (shown && text("calc_top") == "240") to text("calc_top")
        }
        step("D4_discount_again") { tap("calc_disc_20"); (text("calc_top") == "192") to text("calc_top") }
        step("D2_decimal_rounding") {
            keys("calc_clear", "calc_key_1", "calc_key_0", "calc_key_dot", "calc_key_1")
            tap("calc_disc_5")
            // 10.1 less 5 % is 9.595, which rounds to 9.60 (shown as 9.6).
            (text("calc_top") == "9.6") to text("calc_top")
        }
        step("D3_no_discount_on_expression") { keys("calc_add"); (device.wait(Until.gone(By.res("calc_disc_20")), HIS_WAIT)) to text("calc_top") }
        step("H1_H2_equals_saves_offers") {
            keys("calc_clear"); digits("300"); tap("calc_equals")
            keys("calc_clear"); digits("180"); tap("calc_equals")
            keys("calc_clear"); digits("250"); tap("calc_equals")
            val o = listOf("offer_0", "offer_1", "offer_2", "offer_change").map(::text)
            (o == listOf("300", "↓180", "↑250", "+39 %")) to JSONArray(o)
        }
        step("H1_same_value_saved_once") { tap("calc_equals"); (find("offer_3", 1_500L) == null) to null }
        step("H3_tap_offer_loads_it") { keys("calc_clear"); tap("offer_0"); (text("calc_top") == "300") to text("calc_top") }
        step("H6_H4_history_and_new") {
            tap("calc_bargain_history")
            val card = find("bargain_now") != null
            tap("calc_bargain_new")
            // "New bargain" closes the sheet (H4).
            val closed = device.wait(Until.gone(By.res("bargain_sheet")), HIS_WAIT)
            val hint = find("bargain_hint") != null
            tap("calc_bargain_history")
            val past = find("bargain_item_0") != null && find("bargain_now", 1_000L) == null
            device.pressBack()
            Thread.sleep(HIS_SETTLE_MS)
            (card && closed && hint && past) to null
        }
        step("M3_off_equals_saves_nothing") {
            tap("calc_bargain_mode")
            keys("calc_clear"); digits("50"); tap("calc_equals")
            tap("calc_bargain_mode")
            (find("bargain_hint") != null) to null
        }
        step("H9_saved_after_restart") {
            keys("calc_clear"); digits("90"); tap("calc_equals")
            device.executeShellCommand("am force-stop $HIS_PKG")
            launch()
            val now = text("offer_0")
            tap("calc_bargain_history")
            val ok = find("bargain_now") != null && find("bargain_item_0") != null
            device.pressBack()
            Thread.sleep(HIS_SETTLE_MS)
            (now == "90" && ok) to now
        }
        step("L10_small_screen_fits") {
            // 720 x 1280 px at 320 dpi is a 360 x 640 dp screen.
            device.executeShellCommand("wm size 720x1280")
            device.executeShellCommand("wm density 320")
            Thread.sleep(3_000L)
            // The screen size goes back also when a find fails, so the next tests run on the normal screen.
            val (bar, chip, sides, top, code) = try {
                keys("calc_clear"); digits("300")
                listOf("calc_bargain_history", "calc_disc_30", "calc_side_top", "calc_top", "calc_bottom_code").map { find(it)?.visibleBounds }
            } finally { device.takeScreenshot(File(dir, "small_screen.png")); device.executeShellCommand("wm size reset"); device.executeShellCommand("wm density reset") }
            // The number is fully drawn when its text box is as tall as one line of its font: at least 16 dp.
            // The small screen runs at 320 dpi: 1 dp is 2 px there, whatever the density of the normal screen.
            val minNumber = 16 * 2
            Thread.sleep(3_000L)
            // The code under the bottom number is on screen and above the chips: nothing is cut (L10).
            val fits = bar != null && chip != null && sides != null && top != null && code != null && bar.bottom <= sides.top && top.bottom <= chip.top && code.bottom <= chip.top && code.height() > 0 && top.height() >= minNumber
            fits to JSONObject().put("bar", bar?.flattenToString()).put("chip", chip?.flattenToString()).put("sides", sides?.flattenToString()).put("top", top?.flattenToString())
        }
        val report = JSONObject().put("summary", "${steps.count { it.optBoolean("matches") }}/${steps.size} steps matched").put("steps", JSONArray(steps))
        File(dir, "report-history.json").writeText(report.toString(2))
        device.executeShellCommand("rm -rf $HIS_ARTIFACT_DIR")
        device.executeShellCommand("mkdir -p $HIS_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { device.executeShellCommand("cp ${it.absolutePath} $HIS_ARTIFACT_DIR/${it.name}") }
        device.executeShellCommand("chmod -R a+rX $HIS_ARTIFACT_DIR")
        assertEquals(report.getString("summary"), steps.size, steps.count { it.optBoolean("matches") })
    }
}
