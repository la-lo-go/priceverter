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
import java.text.DecimalFormatSymbols
import kotlin.math.abs

private const val CALC_PKG = "dev.lalogo.priceverter"
private const val CALC_ARTIFACT_DIR = "/data/local/tmp/lensfx-e2e-calc"
private const val CALC_WAIT = 8_000L
private const val CALC_SETTLE_MS = 700L

/** E2E for docs/CALC-FAILURES.md. Each step goes to `report-calc.json` with a screenshot. The test fails when a step does not match. */
class CalcE2ETest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instr)
    private val dir = File(instr.context.getExternalFilesDir("e2e-calc"), "").apply { mkdirs() }
    private val steps = mutableListOf<JSONObject>()
    private val sym = DecimalFormatSymbols.getInstance()

    private fun find(tag: String, wait: Long = CALC_WAIT) = device.wait(Until.findObject(By.res(tag)), wait)

    private fun shot(name: String) = device.takeScreenshot(File(dir, "$name.png"))

    private fun tap(tag: String) = keys(tag)

    /** A node can be drawn again between the find and the read: read again then (StaleObjectException). */
    private fun text(tag: String): String? {
        repeat(5) { runCatching { find(tag)?.text }.getOrNull()?.let { return it }; Thread.sleep(300L) }
        return null
    }

    /** Polls the text of [tag] until it is [want], for up to 8 s. */
    private fun waitText(tag: String, want: String): Boolean {
        repeat(16) { if (text(tag) == want) return true; Thread.sleep(500L) }
        return false
    }

    private fun descOf(o: androidx.test.uiautomator.UiObject2): String? = o.contentDescription ?: o.children.firstNotNullOfOrNull { descOf(it) }

    private fun desc(tag: String) = runCatching { find(tag)?.let(::descOf) }.recoverCatching { Thread.sleep(300L); find(tag)?.let(::descOf) }.getOrNull()

    /** "1,234.5" or "−12.5" to a number. Null for "?", "Error" or a power or a fraction. */
    private fun num(t: String?) = t?.replace(sym.groupingSeparator.toString(), "")?.replace(sym.decimalSeparator, '.')?.replace('−', '-')?.toDoubleOrNull()

    private fun keys(vararg tags: String) = tags.forEach { t -> runCatching { find(t)!!.click() }.recoverCatching { Thread.sleep(300L); find(t)!!.click() }.getOrThrow() }.also { Thread.sleep(CALC_SETTLE_MS) }

    private fun digits(s: String) = keys(*s.map { if (it == '.') "calc_key_dot" else "calc_key_$it" }.toTypedArray())

    private fun step(name: String, block: () -> Pair<Boolean, Any?>) {
        val o = JSONObject().put("step", name)
        runCatching { block() }.onSuccess { (ok, detail) -> o.put("matches", ok).put("detail", detail ?: JSONObject.NULL) }.onFailure { o.put("matches", false).put("error", it.toString()) }
        steps += o
        shot("%02d_%s".format(steps.size, name))
    }

    private fun launch() {
        instr.context.startActivity(
            Intent(Intent.ACTION_MAIN).setClassName(CALC_PKG, "dev.lalogo.lensfx.MainActivity").putExtra("test_image", "02_cn_yuan_word.png").putExtra("show_intro", false)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        find("shutter", 30_000L)
        Thread.sleep(2_000L)
    }

    /** Scrolls the settings list until [tag] shows, waits for the list to stop, then taps it. A tap during the fling lands on the wrong row. */
    private fun scrollTap(tag: String, up: Boolean = true) {
        repeat(6) {
            if (find(tag, 1_000L) != null) return@repeat
            val (from, to) = if (up) device.displayHeight * 3 / 4 to device.displayHeight / 4 else device.displayHeight / 4 to device.displayHeight * 3 / 4
            device.swipe(device.displayWidth / 2, from, device.displayWidth / 2, to, 60)
        }
        Thread.sleep(1_000L)
        tap(tag)
    }

    private fun swipeUp() { device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 5, 20); Thread.sleep(CALC_SETTLE_MS) }

    private fun state() = JSONObject().put("top", text("calc_top")).put("topCode", text("calc_top_code")).put("bottom", text("calc_bottom")).put("bottomCode", text("calc_bottom_code"))

    @Test
    fun calculator_flow() {
        device.executeShellCommand("am force-stop $CALC_PKG")
        device.executeShellCommand("pm clear $CALC_PKG")
        device.executeShellCommand("pm grant $CALC_PKG android.permission.CAMERA")
        launch()
        // The pill is read after the detection: before it, it shows the default currency (C1).
        device.wait(Until.findObject(By.res(java.util.regex.Pattern.compile("chip_[0-9]+"))), 30_000L)
        Thread.sleep(2_000L)
        val pill = desc("bar_source").orEmpty()
        step("O1_swipe_up_opens") { swipeUp(); (find("calc_screen") != null) to pill }
        step("O1_O8_swipe_5_rounds") {
            // A swipe must never leave the calculator half open (O1, O8).
            val rounds = (1..5).map {
                device.swipe(device.displayWidth / 2, device.displayHeight / 5, device.displayWidth / 2, device.displayHeight * 4 / 5, 20)
                val closed = device.wait(Until.gone(By.res("calc_screen")), CALC_WAIT)
                swipeUp()
                closed && find("calc_screen") != null && find("calc_close")!!.visibleBounds.bottom <= device.displayHeight
            }
            rounds.all { it } to JSONArray(rounds)
        }
        val top0 = text("calc_top_code").orEmpty()
        val bottom0 = text("calc_bottom_code").orEmpty()
        step("C1_camera_pair") { (pill.indexOf(top0) in 0 until pill.indexOf(bottom0)) to state().put("pill", pill) }
        var result10 = 0.0
        step("K1_type_10") {
            digits("010")
            result10 = num(text("calc_bottom")) ?: -1.0
            (text("calc_top") == "10" && result10 > 0) to state()
        }
        step("S1_swap_moves_value") {
            tap("calc_swap")
            val s = state()
            (text("calc_top_code") == bottom0 && abs((num(text("calc_top")) ?: -1.0) - result10) < 0.01 && abs((num(text("calc_bottom")) ?: -1.0) - 10) < 0.1) to s
        }
        step("S2_swap_back_exact") { tap("calc_swap"); (text("calc_top") == "10" && text("calc_top_code") == top0) to state() }
        step("L8_key_order") {
            fun b(t: String) = find(t)!!.visibleBounds
            val row1 = listOf("calc_clear", "calc_close", "calc_exp", "calc_div").map(::b)
            // The last column, top to bottom: ÷, ×, −, +, =.
            val column = listOf("calc_div", "calc_mul", "calc_sub", "calc_add", "calc_equals").map(::b)
            val row5 = listOf("calc_key_dot", "calc_key_0", "calc_del", "calc_equals").map(::b)
            val ordered = { r: List<android.graphics.Rect> -> r.zipWithNext().all { (a, c) -> a.right <= c.left && abs(a.centerY() - c.centerY()) < 4 } }
            (ordered(row1) && ordered(row5) && column.zipWithNext().all { (a, c) -> a.bottom <= c.top && abs(a.centerX() - c.centerX()) < 4 } && row1[0].bottom < row5[0].top && find("calc_lock", 1_000L) == null) to null
        }
        step("O5_C2_close_keeps_camera_pair") { tap("calc_close"); val now = desc("bar_source").orEmpty(); (device.wait(Until.gone(By.res("calc_screen")), CALC_WAIT) && now.indexOf(top0) in 0 until now.indexOf(bottom0)) to now }
        step("O4_O6_handle_reopens_same_amount") { tap("calc_open"); (text("calc_top") == "10") to state() }
        step("operator_priority") { keys("calc_clear", "calc_key_1", "calc_add", "calc_key_2", "calc_mul", "calc_key_4"); (waitText("calc_value", "= 9")) to text("calc_value") }
        step("K19_equals") {
            keys("calc_clear", "calc_key_1", "calc_key_2", "calc_mul", "calc_key_3", "calc_equals")
            (text("calc_top") == "36" && device.wait(Until.gone(By.res("calc_value")), CALC_WAIT)) to state()
        }
        step("K20_equals_on_error_keeps") { keys("calc_clear", "calc_key_5", "calc_div", "calc_key_0", "calc_equals"); (text("calc_top") == "5÷0") to state() }
        step("K8_F2_power_of_ten") {
            // 1.5×10⁸ is 10 000 000 or more in every currency pair of the test, so the result is a power of 10 too.
            keys("calc_clear", "calc_key_1", "calc_key_dot", "calc_key_5", "calc_exp", "calc_key_8")
            (text("calc_top") == "1${sym.decimalSeparator}5×10⁸" && text("calc_bottom")?.contains("×10") == true) to state()
        }
        step("K7_second_exponent_ignored") { keys("calc_exp"); (text("calc_top") == "1${sym.decimalSeparator}5×10⁸") to text("calc_top") }
        step("K15_division_by_zero") { keys("calc_clear", "calc_key_5", "calc_div", "calc_key_0"); (text("calc_bottom") == "Error") to state() }
        step("K12_delete") { keys("calc_del"); (text("calc_top") == "5÷") to state() }
        step("L6_O10_lines_and_handle") {
            val top = find("calc_top")!!.visibleBounds
            val bottom = find("calc_bottom")!!.visibleBounds
            val sides = find("calc_side_top")!!.visibleBounds
            val handle = find("calc_handle")!!.visibleBounds
            val settings = find("calc_settings")!!.visibleBounds
            // L6: the top code is above its number, the two numbers are within 24 dp, and nothing spills.
            val code = find("calc_top_code")!!.visibleBounds
            val near = 24 * instr.targetContext.resources.displayMetrics.density
            val fits = code.top >= settings.bottom && find("calc_bottom_code")!!.visibleBounds.bottom <= sides.top
            val ok = code.bottom <= top.top && bottom.top - top.bottom < near && fits && handle.centerX() in device.displayWidth / 2 - 8..device.displayWidth / 2 + 8 && settings.right < handle.left
            ok to JSONObject().put("top", top.flattenToString()).put("bottom", bottom.flattenToString()).put("handle", handle.flattenToString())
        }
        step("T1_tap_bottom_types_there") {
            keys("calc_clear")
            digits("10")
            val before = num(text("calc_bottom"))
            tap("calc_bottom")
            (before != null && abs((num(text("calc_bottom")) ?: -1.0) - before) < 0.01 && abs((num(text("calc_top")) ?: -1.0) - 10) < 0.1) to state()
        }
        step("T2_tap_top_restores") { tap("calc_top"); (text("calc_top") == "10") to state() }
        step("T1b_type_offer_on_bottom") {
            tap("calc_bottom")
            keys("calc_clear")
            digits("50")
            (text("calc_bottom") == "50" && (num(text("calc_top")) ?: -1.0) > 0) to state()
        }
        val target = listOf("GBP", "CHF").first { it != top0 && it != bottom0 }
        step("C4_pick_changes_camera") {
            tap("calc_side_bottom")
            device.wait(Until.findObject(By.clazz("android.widget.EditText")), CALC_WAIT)!!.click()
            device.executeShellCommand("input text $target")
            Thread.sleep(CALC_SETTLE_MS)
            find("currency_$target")!!.click()
            Thread.sleep(CALC_SETTLE_MS)
            val inCalc = text("calc_bottom_code")
            tap("calc_close")
            (inCalc == target && desc("bar_source")?.contains(target) == true) to JSONObject().put("calc", inCalc).put("pill", desc("bar_source"))
        }
        step("C3_camera_swap_changes_calc") {
            tap("calc_open")
            val before = state()
            tap("calc_close")
            tap("bar_source")
            find("side_swap")!!.click()
            Thread.sleep(CALC_SETTLE_MS)
            device.pressBack()
            Thread.sleep(CALC_SETTLE_MS)
            swipeUp()
            // The camera swap exchanges the two currencies; the calculator keeps its order, so its two codes change places.
            (text("calc_top_code") == before.optString("bottomCode") && text("calc_bottom_code") == before.optString("topCode")) to state().put("before", before)
        }
        step("O10_handle_closes") { tap("calc_handle"); val gone = device.wait(Until.gone(By.res("calc_screen")), CALC_WAIT); swipeUp(); (gone && find("calc_screen") != null) to null }
        step("O5_back_closes") { device.pressBack(); (device.wait(Until.gone(By.res("calc_screen")), CALC_WAIT) && find("shutter") != null) to null }
        step("V2_start_on_calculator") {
            tap("settings_button")
            scrollTap("start_view_CALCULATOR")
            // The choice is saved before the restart.
            Thread.sleep(1_500L)
            device.executeShellCommand("am force-stop $CALC_PKG")
            launch()
            (find("calc_screen") != null) to null
        }
        step("O9_settings_from_calculator") {
            tap("calc_settings")
            val inSettings = find("settings_back") != null
            tap("settings_back")
            (inSettings && find("calc_screen") != null) to null
        }
        step("V4_settings_back_shows_camera") {
            tap("calc_close")
            tap("settings_button")
            tap("settings_back")
            (find("calc_screen", 2_000L) == null) to null
        }
        step("L1_dark_theme") {
            tap("settings_button")
            scrollTap("theme_DARK")
            scrollTap("calc_small_TINY", up = false)
            tap("settings_back")
            tap("calc_open")
            keys("calc_clear")
            digits("1500")
            // B5: the small amount is at most 16 sp, the typed amount up to 64 sp.
            val big = find("calc_top")!!.visibleBounds.height()
            val small = find("calc_bottom")!!.visibleBounds.height()
            (text("calc_top") == "1${sym.groupingSeparator}500" && small * 2 < big) to state().put("bigPx", big).put("smallPx", small)
        }
        val report = JSONObject().put("summary", "${steps.count { it.optBoolean("matches") }}/${steps.size} steps matched").put("steps", JSONArray(steps))
        File(dir, "report-calc.json").writeText(report.toString(2))
        device.executeShellCommand("rm -rf $CALC_ARTIFACT_DIR")
        device.executeShellCommand("mkdir -p $CALC_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { device.executeShellCommand("cp ${it.absolutePath} $CALC_ARTIFACT_DIR/${it.name}") }
        device.executeShellCommand("chmod -R a+rX $CALC_ARTIFACT_DIR")
        assertEquals(report.getString("summary"), steps.size, steps.count { it.optBoolean("matches") })
    }
}
