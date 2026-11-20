package dev.lalogo.lensfx

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.regex.Pattern
import kotlin.math.abs

private const val BAR_PKG = "dev.lalogo.priceverter"
private const val BAR_ARTIFACT_DIR = "/data/local/tmp/lensfx-e2e-bargain"
private const val BAR_WAIT = 8_000L
private const val BAR_SETTLE_MS = 700L
private val BAR_CHIP = Pattern.compile("chip_[0-9]+")
private val ABOUT = Regex("about ([0-9.,]+)")

/** E2E for docs/CALC-FAILURES.md P (price to calculator), W (show to the seller) and E (bank fee). Each step goes to `report-bargain.json` with a screenshot. */
class BargainE2ETest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instr)
    private val dir = File(instr.context.getExternalFilesDir("e2e-bargain"), "").apply { mkdirs() }
    private val steps = mutableListOf<JSONObject>()

    private fun find(tag: String, wait: Long = BAR_WAIT) = device.wait(Until.findObject(By.res(tag)), wait)

    private fun text(tag: String): String? {
        repeat(5) { runCatching { find(tag)?.text }.getOrNull()?.let { return it }; Thread.sleep(300L) }
        return null
    }

    private fun descOf(o: UiObject2): String? = o.contentDescription ?: o.children.firstNotNullOfOrNull { descOf(it) }

    private fun chip() = device.wait(Until.findObject(By.res(BAR_CHIP)), 30_000L)

    /** The home price that the chip speaks ("about 17.92"). */
    private fun chipHome() = runCatching { chip()?.let(::descOf) }.getOrNull()?.let { ABOUT.find(it)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() }

    private fun tap(tag: String) { runCatching { find(tag)!!.click() }.recoverCatching { Thread.sleep(300L); find(tag)!!.click() }.getOrThrow(); Thread.sleep(BAR_SETTLE_MS) }

    /** A finger tap: down, a 4 px move, up. A tap must survive the small move of a real finger (W8). */
    private fun fingerTap(tag: String) { val c = find(tag)!!.visibleCenter; device.swipe(c.x, c.y, c.x + 4, c.y + 4, 4); Thread.sleep(BAR_SETTLE_MS) }

    private fun gone(tag: String) = device.wait(Until.gone(By.res(tag)), BAR_WAIT)

    private fun num(t: String?) = t?.replace(",", "")?.toDoubleOrNull()

    private fun step(name: String, block: () -> Pair<Boolean, Any?>) {
        val o = JSONObject().put("step", name)
        runCatching { block() }.onSuccess { (ok, detail) -> o.put("matches", ok).put("detail", detail ?: JSONObject.NULL) }.onFailure { o.put("matches", false).put("error", it.toString()) }
        steps += o
        device.takeScreenshot(File(dir, "%02d_%s.png".format(steps.size, name)))
    }

    /** Scrolls the settings list until [tag] shows, waits for the list to stop, then taps it. */
    private fun scrollTap(tag: String) {
        repeat(6) { if (find(tag, 1_000L) == null) device.swipe(device.displayWidth / 2, device.displayHeight / 4, device.displayWidth / 2, device.displayHeight * 3 / 4, 60) }
        Thread.sleep(1_000L)
        tap(tag)
    }

    private fun state() = JSONObject().put("top", text("calc_top")).put("topCode", text("calc_top_code")).put("bottom", text("calc_bottom")).put("bottomCode", text("calc_bottom_code"))

    /** The app window attributes: "sbrt=1.0" is full brightness, KEEP_SCREEN_ON keeps the screen on (W4). */
    private fun window(): String {
        Thread.sleep(500L)
        val lines = device.executeShellCommand("dumpsys window windows").lines()
        val i = lines.indexOfFirst { "Window{" in it && "lensfx.MainActivity}" in it }
        return if (i < 0) "" else lines.subList(i, minOf(i + 12, lines.size)).joinToString(" ")
    }

    private fun bright() = window().let { "sbrt=1.0" in it && "KEEP_SCREEN_ON" in it }

    @Test
    fun bargain_flow() {
        device.executeShellCommand("am force-stop $BAR_PKG")
        device.executeShellCommand("pm clear $BAR_PKG")
        device.executeShellCommand("pm grant $BAR_PKG android.permission.CAMERA")
        instr.context.startActivity(
            Intent(Intent.ACTION_MAIN).setClassName(BAR_PKG, "dev.lalogo.lensfx.MainActivity").putExtra("test_image", "02_cn_yuan_word.png").putExtra("show_intro", false)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        val home0 = chipHome()
        step("P1_hold_price_opens_calculator") {
            chip()!!.longClick()
            Thread.sleep(BAR_SETTLE_MS)
            (find("calc_screen") != null && text("calc_top") == "128" && text("calc_top_code") == "CNY") to state().put("chipHome", home0)
        }
        step("W1_W4_show_to_seller") {
            tap("calc_show")
            val amount = text("show_amount")
            (find("show_screen") != null && amount?.contains("128") == true && bright()) to JSONObject().put("amount", amount).put("name", text("show_name")).put("bright", bright())
        }
        step("W8_drag_on_show_moves_nothing") {
            device.swipe(device.displayWidth / 2, device.displayHeight / 4, device.displayWidth / 2, device.displayHeight * 4 / 5, 20)
            Thread.sleep(BAR_SETTLE_MS)
            // The calculator is covered, so it is not in the tree now; W6 checks it is still open behind.
            (find("show_screen") != null && find("show_amount") != null) to null
        }
        step("W5_turn") { tap("show_turn"); (find("show_amount") != null && find("show_turn") != null) to null }
        step("W6_back_closes_show") { device.pressBack(); (gone("show_screen") && find("calc_screen") != null && !bright()) to JSONObject().put("brightAfter", bright()) }
        step("W2_typed_on_home_shows_prices") {
            tap("calc_bottom")
            tap("calc_show")
            val amount = text("show_amount")
            fingerTap("show_close")
            (amount?.contains("12") == true && gone("show_screen")) to JSONObject().put("amount", amount)
        }
        step("W3_nothing_to_show") { tap("calc_clear"); (find("calc_show")?.isEnabled == false) to null }
        step("P5_tap_does_not_open") {
            tap("calc_close")
            gone("calc_screen")
            chip()!!.click()
            Thread.sleep(BAR_SETTLE_MS)
            (find("calc_screen", 1_500L) == null) to null
        }
        step("E5_fee_over_20_cannot_save") {
            tap("settings_button")
            tap("setting_fee")
            device.wait(Until.findObject(By.clazz("android.widget.EditText")), BAR_WAIT)!!.click()
            device.executeShellCommand("input text 25")
            Thread.sleep(BAR_SETTLE_MS)
            // The dialog is a separate window: find its button by text.
            (device.findObject(By.text("Save"))?.parent?.isEnabled == false) to null
        }
        step("E2_fee_2_percent_in_settings") {
            device.wait(Until.findObject(By.clazz("android.widget.EditText")), BAR_WAIT)!!.clear()
            device.executeShellCommand("input text 2")
            Thread.sleep(BAR_SETTLE_MS)
            device.findObject(By.text("Save"))!!.click()
            Thread.sleep(BAR_SETTLE_MS)
            val row = find("setting_fee")?.children?.mapNotNull { it.text }?.joinToString(" | ")
            (row?.contains("2 %") == true) to row
        }
        step("E2_E7_fee_on_chip") {
            tap("settings_back")
            Thread.sleep(2_000L)
            val now = chipHome()
            (home0 != null && now != null && abs(now / home0 - 1.02) < 0.002) to JSONObject().put("before", home0).put("after", now)
        }
        step("E2_E3_fee_in_calculator") {
            chip()!!.longClick()
            Thread.sleep(BAR_SETTLE_MS)
            val usd = num(text("calc_bottom"))
            val fee = text("calc_fee")
            tap("calc_bottom")
            val backTop = num(text("calc_top"))
            (fee == "+2 %" && home0 != null && usd != null && abs(usd / home0 - 1.02) < 0.002 && backTop != null && abs(backTop - 128) < 0.05) to state().put("fee", fee).put("usd", usd)
        }
        step("P7_P8_photo_panel_bargain") {
            tap("calc_close")
            gone("calc_screen")
            tap("shutter")
            find("retake", 15_000L)
            find("panel_bargain", 15_000L)!!.click()
            Thread.sleep(BAR_SETTLE_MS)
            val opened = find("calc_screen") != null && text("calc_top") == "128"
            device.swipe(device.displayWidth / 2, device.displayHeight / 5, device.displayWidth / 2, device.displayHeight * 4 / 5, 20)
            (opened && gone("calc_screen") && find("retake") != null) to null
        }
        step("P6_hold_price_on_photo") {
            chip()!!.longClick()
            Thread.sleep(BAR_SETTLE_MS)
            (find("calc_screen") != null) to state()
        }
        val report = JSONObject().put("summary", "${steps.count { it.optBoolean("matches") }}/${steps.size} steps matched").put("steps", JSONArray(steps))
        File(dir, "report-bargain.json").writeText(report.toString(2))
        device.executeShellCommand("rm -rf $BAR_ARTIFACT_DIR")
        device.executeShellCommand("mkdir -p $BAR_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { device.executeShellCommand("cp ${it.absolutePath} $BAR_ARTIFACT_DIR/${it.name}") }
        device.executeShellCommand("chmod -R a+rX $BAR_ARTIFACT_DIR")
        assertEquals(report.getString("summary"), steps.size, steps.count { it.optBoolean("matches") })
    }
}
