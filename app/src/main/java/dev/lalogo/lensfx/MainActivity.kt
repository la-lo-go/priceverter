package dev.lalogo.lensfx

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.lalogo.lensfx.camera.debugFrameSource
import dev.lalogo.lensfx.ui.PermissionGate
import dev.lalogo.lensfx.ui.ScanScreen
import dev.lalogo.lensfx.ui.theme.LensFxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val frames = debugFrameSource(this, intent.getStringExtra("test_image"))
        setContent { LensFxTheme { PermissionGate { ScanScreen(frames) } } }
    }
}
