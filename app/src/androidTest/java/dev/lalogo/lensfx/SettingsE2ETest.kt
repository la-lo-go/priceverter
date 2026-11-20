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
import java.util.Currency
import java.util.Locale
import java.util.regex.Pattern

private const val SET_PKG = "dev.lalogo.priceverter"
private const val SET_ARTIFACT_DIR = "/data/local/tmp/lensfx-e2e-settings"
private const val SET_WAIT = 30_000L
private const val SET_SETTLE_MS = 2_500L
private val CHIP = Pattern.compile("chip_[0-9]+")

/** E2E for docs/SETTINGS-FAILURES.md. A mismatch goes to `report-settings.json`. It does not fail the test. The test asserts only that every step produced a result. */
class SettingsE2ETest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instr)
    private val dir = File(instr.context.getExternalFilesDir("e2e-settings"), "").apply { mkdirs() }
    private val steps = mutableListOf<JSONObject>()

    private fun find(tag: String, wait: Long = 8_000L) = device.wait(Until.findObject(By.res(tag)), wait)

    private fun chipDesc() = device.wait(Until.findObject(By.res(CHIP)), SET_WAIT)?.also { Thread.sleep(SET_SETTLE_MS) }.let { device.findObject(By.res(CHIP))?.let { n -> listOfNotNull(n.contentDescription, n.text, n.children.firstOrNull()?.contentDescription, n.children.firstOrNull()?.text).joinToString(" | ").ifBlank { null } } }

    private fun shot(name: String) = device.takeScreenshot(File(dir, "$name.png"))

    /** Runs one step. Records the detail and whether the check matched. A crash inside the step is recorded as an error. */
    private fun step(name: String, block: () -> Pair<Boolean, Any?>) {
        val o = JSONObject().put("step", name)
        runCatching { block() }.onSuccess { (ok, detail) -> o.put("matches", ok).put("detail", detail ?: JSONObject.NULL) }.onFailure { o.put("matches", false).put("error", it.toString()) }
        steps += o
    }

    private fun <T> retry(block: () -> T): T? = runCatching(block).recoverCatching { block() }.getOrNull()

    /** Scrolls the settings list until [tag] shows, then taps it. */
    private fun click(tag: String) = (find(tag, 3_000L) ?: run { device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 20); find(tag) })!!.click()

    /** Types into the focused field with the shell, so it works with any keyboard. */
    private fun type(text: String) { device.executeShellCommand("input text $text"); Thread.sleep(800L) }

    @Test
    fun settings_flow() {
        device.executeShellCommand("am force-stop $SET_PKG")
        device.executeShellCommand("pm clear $SET_PKG")
        device.executeShellCommand("pm grant $SET_PKG android.permission.CAMERA")
        instr.context.startActivity(
            Intent(Intent.ACTION_MAIN).setClassName(SET_PKG, "dev.lalogo.lensfx.MainActivity").putExtra("test_image", "02_cn_yuan_word.png")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        val defaultHome = runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrDefault("EUR")
        // USD (or EUR) is the default price currency, so it is disabled in the home sheet (M8-6, E7-1). JPY is never the default.
        val target = if (defaultHome == "JPY") "GBP" else "JPY"
        val targetName = Currency.getInstance(target).displayName
        var before: String? = null
        step("first_run_chip") { before = chipDesc(); shot("00_first_run"); (before != null) to before }
        step("home_currency_$target") {
            click("settings_button")
            click("setting_home")
            // The picker is a separate window. It does not export test tags, so find its views by class and text.
            device.wait(Until.findObject(By.clazz("android.widget.EditText")), 8_000L)!!.click()
            type(target)
            shot("01_picker")
            device.wait(Until.findObject(By.res("currency_$target")), 8_000L)!!.click()
            find("setting_home")
            shot("02_settings_after_pick")
            click("settings_back")
            val after = chipDesc()
            shot("03_scan_after_home")
            (after?.contains(targetName) == true || after?.contains(Currency.getInstance(target).symbol) == true) to JSONObject().put("defaultHome", defaultHome).put("before", before ?: JSONObject.NULL).put("after", after ?: JSONObject.NULL).put("expectedContains", targetName)
        }
        step("force_offline") {
            click("settings_button")
            click("switch_offline")
            Thread.sleep(500)
            val label = find("rates_status")?.text
            shot("04_settings_offline")
            (label?.contains("offline") == true) to label
        }
        step("theme_light_dark_font2") {
            click("theme_LIGHT")
            Thread.sleep(500)
            shot("05_settings_light")
            click("theme_DARK")
            Thread.sleep(500)
            shot("06_settings_dark")
            device.executeShellCommand("settings put system font_scale 2.0")
            Thread.sleep(2_000)
            device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 20)
            Thread.sleep(1_000)
            shot("07_settings_font2_dark")
            val bounds = retry { find("theme_SYSTEM")!!.visibleBounds }
            device.executeShellCommand("settings put system font_scale 1.0")
            Thread.sleep(3_000)
            retry { click("settings_back") }
            (bounds != null && bounds.height() <= bounds.width()) to "Auto segment bounds at font 2.0: $bounds; see 05, 06 and 07 screenshots"
        }
        step("detection_min_and_sensitivity") {
            click("settings_button")
            click("sensitivity_LOW")
            click("setting_min_amount")
            // The dialog is a separate window: find its views by class and text.
            device.wait(Until.findObject(By.clazz("android.widget.EditText")), 8_000L)!!.click()
            type("1000")
            device.findObject(By.text("Save"))!!.click()
            val shown = find("setting_min_amount")?.children?.mapNotNull { it.text }?.joinToString(" | ")
            shot("08_settings_detection")
            click("settings_back")
            // 128 is under 1000, so no chip shows.
            val hidden = !device.wait(Until.hasObject(By.res(CHIP)), 8_000L)
            shot("09_scan_min_1000")
            click("settings_button")
            click("setting_min_amount")
            device.wait(Until.findObject(By.clazz("android.widget.EditText")), 8_000L)!!.clear()
            device.findObject(By.text("Save"))!!.click()
            click("settings_back")
            // Low sensitivity keeps a clear price (128 元, quality 0.8).
            val back = chipDesc()
            shot("10_scan_min_cleared_low")
            (hidden && back != null) to JSONObject().put("minRow", shown ?: JSONObject.NULL).put("hiddenUnderMin", hidden).put("chipAfterClear", back ?: JSONObject.NULL)
        }
        val report = JSONObject().put("summary", "${steps.count { it.optBoolean("matches") }}/${steps.size} steps matched").put("steps", JSONArray(steps))
        File(dir, "report-settings.json").writeText(report.toString(2))
        device.executeShellCommand("rm -rf $SET_ARTIFACT_DIR")
        device.executeShellCommand("mkdir -p $SET_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { device.executeShellCommand("cp ${it.absolutePath} $SET_ARTIFACT_DIR/${it.name}") }
        device.executeShellCommand("chmod -R a+rX $SET_ARTIFACT_DIR")
        assertEquals(5, steps.size)
    }
}
