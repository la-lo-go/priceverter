package dev.lalogo.lensfx

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lalogo.lensfx.camera.debugFrameSource
import dev.lalogo.lensfx.ui.PermissionGate
import dev.lalogo.lensfx.ui.ScanScreen
import dev.lalogo.lensfx.ui.SettingsScreen
import dev.lalogo.lensfx.ui.theme.LensFxTheme
import dev.lalogo.lensfx.ui.theme.isDark
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {
    /** A photo sent (`SEND`) or opened (`VIEW`) from another app (docs/SCAN-FAILURES.md T12-2). */
    private var shared by mutableStateOf<Uri?>(null)

    private fun Intent.photo(): Uri? = when (action) {
        Intent.ACTION_SEND -> getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        Intent.ACTION_VIEW -> data
        else -> null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.photo()?.let { shared = it }
    }

    override fun onStart() {
        super.onStart()
        (application as LensFxApp).container.onAppStart()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val frames = debugFrameSource(this, intent.getStringExtra("test_image"))
        shared = intent.photo()
        val repo = (application as LensFxApp).container.settingsRepository
        // One blocking read before the first frame. It stops the theme flash from the default value.
        val initial = runBlocking { repo.settings.first() }
        setContent {
            val settings by repo.settings.collectAsStateWithLifecycle(initial)
            var inSettings by rememberSaveable { mutableStateOf(false) }
            // The start view comes from the settings read before the first frame (docs/CALC-FAILURES.md V1 to V4).
            var calcOpen by rememberSaveable { mutableStateOf(initial.startsInCalc) }
            LensFxTheme(settings.theme) {
                val dark = settings.theme.isDark()
                LaunchedEffect(dark) { enableEdgeToEdge(if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)) }
                // The intro flag comes from the settings read before the first frame, so the dialog does not flash (M8-8). Test images skip it (M8-7).
                val intro = !settings.introSeen && intent.getBooleanExtra("show_intro", frames == null)
                PermissionGate { if (inSettings) SettingsScreen(settings) { inSettings = false } else ScanScreen(frames, intro, shared, calcOpen, { calcOpen = it }) { inSettings = true } }
            }
        }
    }
}
