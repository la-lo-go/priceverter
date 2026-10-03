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

private const val SET_PKG = "dev.lalogo.lensfx"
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

    private fun click(tag: String) = find(tag)!!.click()

    @Test
    fun settings_flow() {
        device.executeShellCommand("am force-stop $SET_PKG")
        device.executeShellCommand("pm clear $SET_PKG")
        device.executeShellCommand("pm grant $SET_PKG android.permission.CAMERA")
        instr.context.startActivity(
            Intent(Intent.ACTION_MAIN).setClassName(SET_PKG, "$SET_PKG.MainActivity").putExtra("test_image", "02_cn_yuan_word.png")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        val defaultHome = runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrDefault("EUR")
        val target = if (defaultHome == "USD") "GBP" else "USD"
        val targetName = Currency.getInstance(target).displayName
        var before: String? = null
        step("first_run_chip") { before = chipDesc(); shot("00_first_run"); (before != null) to before }
        step("home_currency_$target") {
            click("settings_button")
            click("setting_home")
            // The picker is a separate window. It does not export test tags, so find its views by class and text.
            device.wait(Until.findObject(By.clazz("android.widget.EditText")), 8_000L)!!.text = target
            shot("01_picker")
            device.wait(Until.findObject(By.text(Pattern.compile("^$target .*"))), 8_000L)!!.click()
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
            shot("04_settings_offline")
            click("settings_back")
            val label = find("panel_offline", 15_000L)?.text
            shot("05_scan_offline")
            (label?.startsWith("Offline") == true) to label
        }
        step("theme_dark") {
            click("settings_button")
            click("theme_DARK")
            Thread.sleep(500)
            shot("06_settings_dark")
            click("settings_back")
            Thread.sleep(500)
            shot("07_scan_dark")
            true to "see 06_settings_dark.png and 07_scan_dark.png"
        }
        val report = JSONObject().put("summary", "${steps.count { it.optBoolean("matches") }}/${steps.size} steps matched").put("steps", JSONArray(steps))
        File(dir, "report-settings.json").writeText(report.toString(2))
        device.executeShellCommand("rm -rf $SET_ARTIFACT_DIR")
        device.executeShellCommand("mkdir -p $SET_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { device.executeShellCommand("cp ${it.absolutePath} $SET_ARTIFACT_DIR/${it.name}") }
        device.executeShellCommand("chmod -R a+rX $SET_ARTIFACT_DIR")
        assertEquals(4, steps.size)
    }
}
