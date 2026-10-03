package dev.lalogo.lensfx

import android.graphics.Color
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val frames = debugFrameSource(this, intent.getStringExtra("test_image"))
        val repo = (application as LensFxApp).container.settingsRepository
        setContent {
            val settings by repo.settings.collectAsStateWithLifecycle(repo.defaults)
            var inSettings by rememberSaveable { mutableStateOf(false) }
            LensFxTheme(settings.theme) {
                val dark = settings.theme.isDark()
                LaunchedEffect(dark) { enableEdgeToEdge(if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)) }
                PermissionGate { if (inSettings) SettingsScreen { inSettings = false } else ScanScreen(frames) { inSettings = true } }
            }
        }
    }
}
