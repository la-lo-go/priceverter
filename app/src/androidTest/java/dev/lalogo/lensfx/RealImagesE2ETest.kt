package dev.lalogo.lensfx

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
import java.math.BigDecimal

private const val REAL_PKG = "dev.lalogo.priceverter"
private const val REAL_ARTIFACT_DIR = "/data/local/tmp/lensfx-e2e-real"
private const val REAL_WAIT = 30_000L
private const val REAL_SETTLE_MS = 6_000L
private val MODES = listOf("REPLACE", "DOTS")

/**
 * E2E for docs/REAL-IMAGES.md: real shop photos, live and on the photo, in the three modes. The report `report-real.json` gives, for each
 * photo, the prices found, the `mustFind` hits, the noise hits and the prices read as yen. A low score does not fail the test: it is a measure.
 */
class RealImagesE2ETest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instr)
    private val dir = File(instr.context.getExternalFilesDir("e2e-real"), "").apply { mkdirs() }

    private fun launch(image: String) {
        device.executeShellCommand("am force-stop $REAL_PKG")
        device.executeShellCommand("pm clear $REAL_PKG")
        device.executeShellCommand("pm grant $REAL_PKG android.permission.CAMERA")
        device.executeShellCommand("am start --activity-clear-task -n $REAL_PKG/dev.lalogo.lensfx.MainActivity --es test_image $image")
        device.wait(Until.hasObject(By.res("shutter")), REAL_WAIT)
        // A slow emulator can show the app late.
        val end = System.currentTimeMillis() + REAL_WAIT
        while (!front() && System.currentTimeMillis() < end) Thread.sleep(500L)
    }

    private fun nodes(n: AccessibilityNodeInfo?): Sequence<AccessibilityNodeInfo> = if (n == null) emptySequence() else sequence {
        yield(n)
        for (i in 0 until n.childCount) yieldAll(nodes(n.getChild(i)))
    }

    /** TalkBack text of every price patch or card: "51700 Japanese yen, about 300.12 euro, high confidence". */
    private fun speech(): List<String> = if (!front()) error("Another app is in front") else nodes(instr.uiAutomation.rootInActiveWindow)
        .filter { it.viewIdResourceName?.matches(Regex(".*chip_[0-9]+")) == true }
        .mapNotNull { c -> nodes(c).firstNotNullOfOrNull { it.contentDescription?.toString() } }.toList()

    private fun amount(s: String) = s.substringBefore(" ").toBigDecimalOrNull()

    private fun score(found: List<String>, m: JSONObject): JSONObject {
        val amounts = found.mapNotNull(::amount)
        fun hits(key: String) = m.getJSONArray(key).let { a -> (0 until a.length()).map { BigDecimal(a.get(it).toString()) } }.filter { e -> amounts.any { it.compareTo(e) == 0 } }
        val must = m.getJSONArray("mustFind").length()
        return JSONObject().put("found", found.size).put("mustFindHits", hits("mustFind").size).put("mustFind", must)
            .put("noiseHits", JSONArray(hits("noise").map { it.toPlainString() })).put("yen", found.count { it.contains("yen", ignoreCase = true) })
            .put("speech", JSONArray(found))
    }

    private fun mode(name: String) { device.findObject(By.res("mode_$name"))?.click(); Thread.sleep(1_500L) }

    /** The app must be in front: the phone can be in use while the test runs. A screenshot of another app is never taken (privacy). */
    private fun front() = device.currentPackageName == REAL_PKG

    private fun shot(name: String) { check(front()) { "Another app is in front" }; device.takeScreenshot(File(dir, "$name.png")) }

    private fun run(m: JSONObject): JSONObject {
        val file = m.getString("file")
        val base = file.substringBeforeLast('.')
        val r = JSONObject().put("file", file).put("note", m.getString("note"))
        runCatching {
            launch(file)
            Thread.sleep(REAL_SETTLE_MS)
            mode("REPLACE")
            r.put("live", score(speech(), m))
            MODES.forEach { mode(it); shot("${base}_live_$it") }
            mode("REPLACE")
            val t0 = System.currentTimeMillis()
            device.findObject(By.res("shutter"))?.click()
            device.wait(Until.findObject(By.res("retake")), REAL_WAIT)
            device.wait(Until.gone(By.text("Reading price…")), REAL_WAIT)
            r.put("photoFirstMs", System.currentTimeMillis() - t0)
            device.wait(Until.gone(By.text("Looking for more prices…")), REAL_WAIT)
            r.put("photoReadMs", System.currentTimeMillis() - t0)
            Thread.sleep(2_000L)
            r.put("photo", score(speech(), m))
            MODES.forEach { mode(it); shot("${base}_photo_$it") }
        }.onFailure { r.put("error", it.toString()) }
        return r
    }

    @Test
    fun real_shop_photos() {
        val real = JSONArray(instr.context.assets.open("testimages/real.json").bufferedReader().use { it.readText() })
        val results = (0 until real.length()).map { run(real.getJSONObject(it)) }
        fun total(k: String, f: String) = results.sumOf { it.optJSONObject(k)?.optInt(f) ?: 0 }
        val must = results.sumOf { it.optJSONObject("photo")?.optInt("mustFind") ?: 0 }
        val summary = "live: ${total("live", "mustFindHits")}/$must must-find, ${total("live", "yen")} yen of ${total("live", "found")}; " +
            "photo: ${total("photo", "mustFindHits")}/$must must-find, ${total("photo", "yen")} yen of ${total("photo", "found")}"
        File(dir, "report-real.json").writeText(JSONObject().put("summary", summary).put("results", JSONArray(results)).toString(2))
        device.executeShellCommand("rm -rf $REAL_ARTIFACT_DIR")
        device.executeShellCommand("mkdir -p $REAL_ARTIFACT_DIR")
        dir.listFiles()!!.forEach { device.executeShellCommand("cp ${it.absolutePath} $REAL_ARTIFACT_DIR/${it.name}") }
        device.executeShellCommand("chmod -R a+rX $REAL_ARTIFACT_DIR")
        assertEquals("every photo ran: $summary", 0, results.count { it.has("error") })
    }
}
