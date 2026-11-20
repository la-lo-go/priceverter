package dev.lalogo.lensfx

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.io.File
import java.util.regex.Pattern

private const val PKG = "dev.lalogo.priceverter"
private const val WAIT = 8_000L
private const val ARTIFACT_DIR = "/data/local/tmp/lensfx-e2e"
private val results = mutableListOf<String>()

/** E2E for docs/PERMISSION-FAILURES.md items 1 to 5. Each test starts from a revoked permission and a stopped app. */
class PermissionE2ETest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instr)
    private val dir = File(instr.context.getExternalFilesDir("e2e"), "").apply { mkdirs() }

    @get:Rule
    val report = object : TestWatcher() {
        override fun finished(d: Description) = Unit
        override fun succeeded(d: Description) = record(d, "pass", null)
        override fun failed(e: Throwable, d: Description) = record(d, "fail", e.message)
    }

    private fun record(d: Description, status: String, error: String?) {
        shot(d.methodName + "_end")
        results += """{"test":"${d.methodName}","status":"$status","error":${quote(error)}}"""
        File(dir, "report.json").writeText("""{"package":"$PKG","results":[${results.joinToString(",")}]}""")
        sh("mkdir -p $ARTIFACT_DIR")
        dir.listFiles()!!.forEach { sh("cp ${it.absolutePath} $ARTIFACT_DIR/${it.name}") }
        sh("chmod -R a+rX $ARTIFACT_DIR")
    }

    private fun quote(s: String?) = if (s == null) "null" else "\"" + s.replace("\\", "\\\\").replace("\"", "'").replace("\n", " ") + "\""

    private fun sh(cmd: String) = device.executeShellCommand(cmd)

    private fun clearArtifacts() {
        dir.listFiles()!!.forEach { it.delete() }
        sh("rm -rf $ARTIFACT_DIR")
    }

    private fun shot(name: String) = device.takeScreenshot(File(dir, "$name.png"))

    private fun text(t: String) = device.wait(Until.findObject(By.text(t)), WAIT)

    private fun intent() = Intent(Intent.ACTION_MAIN)
        .setClassName(PKG, "dev.lalogo.lensfx.MainActivity")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra("show_intro", false)

    private fun resume() {
        instr.context.startActivity(intent())
    }

    private fun launch() {
        instr.context.startActivity(intent().addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK))
        device.wait(Until.hasObject(By.pkg(PKG)), WAIT)
    }

    private val denyButton = By.text(Pattern.compile("Don.t allow"))

    /** The system dialog can ignore a click during its enter animation. Click until the dialog is gone. */
    private fun dialogDeny() {
        repeat(5) {
            val b = device.wait(Until.findObject(denyButton), WAIT) ?: if (it == 0) error("no system dialog") else return
            b.click()
            if (device.wait(Until.gone(denyButton), 2_000) == true) return
        }
        error("system dialog did not close")
    }

    private fun waitAppDead() {
        repeat(20) { if (sh("pidof $PKG").isNotBlank()) Thread.sleep(250) }
    }

    @Before
    fun reset() {
        if (results.isEmpty()) clearArtifacts()
        sh("am force-stop $PKG")
        sh("pm revoke $PKG android.permission.CAMERA")
        sh("pm clear-permission-flags $PKG android.permission.CAMERA user-set user-fixed")
        device.pressHome()
    }

    @Test
    fun item1_undecided_shows_explain_and_allow() {
        launch()
        assertNotNull(text("Allow camera"))
        assertNotNull(text("Camera access"))
        shot("item1_undecided")
    }

    @Test
    fun item2_deny_once_shows_denied_and_settings() {
        launch()
        text("Allow camera")!!.click()
        dialogDeny()
        assertNotNull(text("Open settings"))
        assertNotNull(text("Camera access is off. Open the app settings and turn on the camera permission."))
        shot("item2_denied")
        text("Open settings")!!.click()
        assertNotNull("settings screen not shown", device.wait(Until.hasObject(By.pkg("com.android.settings")), WAIT))
        shot("item2_settings_opened")
    }

    @Test
    fun item3_deny_twice_no_more_dialog() {
        launch()
        text("Allow camera")!!.click()
        dialogDeny()
        assertNotNull(text("Open settings"))
        launch()
        text("Allow camera")!!.click()
        dialogDeny()
        assertNotNull(text("Open settings"))
        launch()
        text("Allow camera")!!.click()
        assertNotNull("denied screen not shown", text("Open settings"))
        assertNull("system dialog shown again", device.findObject(denyButton))
        shot("item3_permanent_denial")
    }

    @Test
    fun item4_grant_in_background_then_resume_shows_scan() {
        launch()
        text("Allow camera")!!.click()
        dialogDeny()
        assertNotNull(text("Open settings"))
        device.pressHome()
        sh("pm grant $PKG android.permission.CAMERA")
        // pm grant keeps the process. Bring the same task back to the front.
        resume()
        assertNotNull("scan screen not shown", device.wait(Until.findObject(By.res("shutter")), WAIT))
        shot("item4_scan_after_grant")
    }

    @Test
    fun item5_revoke_in_background_then_resume_shows_permission() {
        sh("pm grant $PKG android.permission.CAMERA")
        launch()
        assertNotNull(device.wait(Until.findObject(By.res("shutter")), WAIT))
        shot("item5_scan_before_revoke")
        device.pressHome()
        sh("pm revoke $PKG android.permission.CAMERA")
        waitAppDead()
        resume()
        assertNotNull("permission screen not shown", text("Allow camera"))
        assertNull(device.findObject(By.res("shutter")))
        shot("item5_permission_after_revoke")
    }
}
