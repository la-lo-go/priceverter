package dev.lalogo.lensfx.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import dev.lalogo.lensfx.R
import dev.lalogo.lensfx.camera.FrameSource

@Composable
fun ScanScreen(frames: FrameSource? = null) {
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val frame = frames?.let { source -> produceState<Result<android.graphics.Bitmap>?>(null, source) { value = runCatching { source.next() } }.value }
            when {
                frames == null -> Text(stringResource(R.string.scan_placeholder), style = MaterialTheme.typography.headlineMedium)
                frame == null -> Unit
                else -> frame.fold(
                    { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) },
                    { Text(it.message.orEmpty(), style = MaterialTheme.typography.bodyLarge) },
                )
            }
        }
    }
}
