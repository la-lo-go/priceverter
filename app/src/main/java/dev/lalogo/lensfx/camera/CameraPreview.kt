package dev.lalogo.lensfx.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors

private const val MIN_FRAME_GAP_MS = 140L

/** Frame with the rotation applied, so the text is upright. */
private fun ImageProxy.upright(): Bitmap = toBitmap().let { b ->
    if (imageInfo.rotationDegrees == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(imageInfo.rotationDegrees.toFloat()) }, true)
}

/** CameraX preview plus analysis, bound to the lifecycle. Calls [onFrame] at most 7 times a second (docs/SCAN-FAILURES.md items 1 to 3, 8 to 10). */
@Composable
fun CameraPreview(modifier: Modifier, onFrame: (Bitmap) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val frame = rememberUpdatedState(onFrame)
    val view = remember(context) { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
    LaunchedEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            var last = 0L
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build().apply {
                    setAnalyzer(executor) { p ->
                        p.use { if (System.currentTimeMillis() - last >= MIN_FRAME_GAP_MS) { last = System.currentTimeMillis(); frame.value(it.upright()) } }
                    }
                }
            provider.unbindAll()
            provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }, analysis)
            kotlinx.coroutines.awaitCancellation()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            onError(e.message ?: e.toString())
        } finally {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            executor.shutdown()
        }
    }
    AndroidView({ view }, modifier)
}
