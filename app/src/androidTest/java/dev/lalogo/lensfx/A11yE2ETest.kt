package dev.lalogo.lensfx

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min

private const val A11Y_PKG = "dev.lalogo.priceverter"
private const val A11Y_ARTIFACT_DIR = "/data/local/tmp/lensfx-e2e-a11y"
private const val A11Y_IMAGE = "02_cn_yuan_word.png"
private const val MIN_DP = 48
private const val AA = 4.5

/** E2E for docs/A11Y-FAILURES.md. Each check that fails goes to `report-a11y.json` as a violation. The test fails only if a scenario gives no result. */
class A11yE2ETest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instr)
    private val dir = File(instr.context.getExternalFilesDir("e2e-a11y"), "").apply { mkdirs() }
    private val density = instr.context.resources.displayMetrics.density

    // name, font scale, night mode
    private val scenarios = listOf(Triple("font1_light", "1.0", "no"), Triple("font2_light", "2.0", "no"), Triple("font2_dark", "2.0", "yes"))

    private fun sh(cmd: String) = device.executeShellCommand(cmd).trim()

    private fun walk(n: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(n)
        for (i in 0 until n.childCount) n.getChild(i)?.let { yieldAll(walk(it)) }
    }

    private fun tree() = walk(instr.uiAutomation.rootInActiveWindow).filter { it.isVisibleToUser }.toList()

    private fun id(n: AccessibilityNodeInfo) = n.viewIdResourceName?.substringAfterLast('/')

    private fun labeled(n: AccessibilityNodeInfo): Boolean = !n.text.isNullOrBlank() || !n.contentDescription.isNullOrBlank() || (0 until n.childCount).any { n.getChild(it)?.let(::labeled) == true }

    /** Contrast between the 2nd and 98th luminance percentile inside [r]. This is the rendered text on background contrast. */
    private fun contrast(bmp: Bitmap, r: Rect): Double {
        val c = Rect(max(r.left, 0), max(r.top, 0), min(r.right, bmp.width), min(r.bottom, bmp.height))
        if (c.width() < 2 || c.height() < 2) return 0.0
        val px = IntArray(c.width() * c.height()).also { bmp.getPixels(it, 0, c.width(), c.left, c.top, c.width(), c.height()) }
        val l = px.map { p ->
            fun ch(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
            0.2126 * ch(p shr 16 and 255) + 0.7152 * ch(p shr 8 and 255) + 0.0722 * ch(p and 255)
        }.sorted()
        val lo = l[l.size / 50]
        val hi = l[l.size - 1 - l.size / 50]
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun check(screen: String, shot: Bitmap): JSONObject {
        val nodes = tree()
        val violations = JSONArray()
        val screenRect = Rect(0, 0, device.displayWidth, device.displayHeight)
        val list = JSONArray()
        nodes.filter { it.isClickable || id(it)?.let { i -> i.startsWith("panel_") || i.startsWith("chip_") || i.startsWith("bar_") } == true }.forEach { n ->
            val b = Rect().also(n::getBoundsInScreen)
            val o = JSONObject().put("id", id(n) ?: "?").put("text", n.text?.toString() ?: "").put("desc", n.contentDescription?.toString() ?: "")
                .put("state", n.stateDescription?.toString() ?: "").put("live", n.liveRegion).put("clickable", n.isClickable)
                .put("wDp", b.width() / density).put("hDp", b.height() / density).put("insideScreen", screenRect.contains(b))
            val tag = id(n) ?: "?"
            if (n.isClickable) {
                if (b.width() < MIN_DP * density - 1 || b.height() < MIN_DP * density - 1) violations.put("$screen $tag: touch target ${b.width() / density} x ${b.height() / density} dp is under $MIN_DP dp")
                if (!labeled(n)) violations.put("$screen $tag: clickable node has no text and no description")
            }
            if (!screenRect.contains(b)) violations.put("$screen $tag: bounds $b are outside the screen")
            if (tag.startsWith("chip_") || tag.startsWith("bar_") || tag in listOf("panel_raw", "panel_check")) {
                val ratio = contrast(shot, b)
                o.put("contrast", ratio)
                if (ratio < AA) violations.put("$screen $tag: contrast ${"%.2f".format(ratio)}:1 is under $AA:1")
            }
            list.put(o)
        }
        return JSONObject().put("screen", screen).put("nodes", list).put("violations", violations)
    }

    private fun capture(name: String, screen: String): JSONObject {
        val shot = instr.uiAutomation.takeScreenshot()
        File(dir, "${name}_$screen.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return check(screen, shot)
    }

    private fun scenario(name: String, scale: String, night: String): JSONObject = JSONObject().put("name", name).put("fontScale", scale).put("night", night).also { r ->
        runCatching {
            sh("settings put system font_scale $scale")
            sh("cmd uimode night $night")
            sh("pm clear $A11Y_PKG")
            sh("pm grant $A11Y_PKG android.permission.CAMERA")
            instr.context.startActivity(
                Intent(Intent.ACTION_MAIN).setClassName(A11Y_PKG, "dev.lalogo.lensfx.MainActivity").putExtra("test_image", A11Y_IMAGE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
            val chip = device.wait(Until.findObject(By.res(java.util.regex.Pattern.compile("chip_[0-9]+"))), 30_000L)
            Thread.sleep(2_500L)
            val screens = JSONArray().put(capture(name, "scan"))
            device.findObject(By.res(java.util.regex.Pattern.compile("chip_[0-9]+")))?.click()
            Thread.sleep(6_000L)
            screens.put(capture(name, "scan_locked"))
            device.findObject(By.res("shutter"))?.click()
            device.wait(Until.findObject(By.res("retake")), 15_000L)
            device.wait(Until.findObject(By.res(java.util.regex.Pattern.compile("chip_[0-9]+"))), 30_000L)
            Thread.sleep(1_500L)
            screens.put(capture(name, "scan_still"))
            device.findObject(By.res("settings_button"))?.click()
            device.wait(Until.findObject(By.res("setting_home")), 5_000L)
            screens.put(capture(name, "settings"))
            r.put("screens", screens).put("produced", chip != null)
        }.onFailure { r.put("error", it.toString()).put("produced", false) }
    }

    @Test
    fun accessibility_checks() {
        val oldNight = sh("cmd uimode night").substringAfterLast(' ').ifBlank { "auto" }
        val results = try {
            scenarios.map { (n, s, d) -> scenario(n, s, d) }
        } finally {
            sh("settings put system font_scale 1.0")
            sh("cmd uimode night $oldNight")
            sh("am force-stop $A11Y_PKG")
        }
        val count = results.sumOf { r -> (0 until (r.optJSONArray("screens")?.length() ?: 0)).sumOf { r.getJSONArray("screens").getJSONObject(it).getJSONArray("violations").length() } }
        File(dir, "report-a11y.json").writeText(JSONObject().put("summary", "${results.count { it.optBoolean("produced") }}/${results.size} scenarios produced, $count violations").put("results", JSONArray(results)).toString(2))
        sh("rm -rf $A11Y_ARTIFACT_DIR")
        sh("mkdir -p $A11Y_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { sh("cp ${it.absolutePath} $A11Y_ARTIFACT_DIR/${it.name}") }
        sh("chmod -R a+rX $A11Y_ARTIFACT_DIR")
        assertEquals(scenarios.size, results.count { it.optBoolean("produced") })
    }
}
