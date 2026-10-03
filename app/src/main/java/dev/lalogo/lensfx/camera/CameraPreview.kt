package dev.lalogo.lensfx.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Size
import androidx.camera.core.AspectRatio
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.coroutines.resumeWithException

private const val MIN_FRAME_GAP_MS = 140L
private const val MAX_STILL_SIDE = 2048

private fun resolution(width: Int, height: Int) = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO))
    .setResolutionStrategy(ResolutionStrategy(Size(width, height), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()

private fun Bitmap.turned(degrees: Int) = if (degrees == 0) this else Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

/** Live frame with the rotation applied, so the text is upright. */
private fun ImageProxy.upright(): Bitmap = toBitmap().turned(imageInfo.rotationDegrees)

/** Still JPEG decoded with a sample size (longest side at most 2048 px) and rotated (docs/SCAN-FAILURES.md H2, H11). */
private fun ImageProxy.still(): Bitmap {
    val bytes = ByteArray(planes[0].buffer.remaining()).also { planes[0].buffer.get(it) }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }
    val sample = generateSequence(1) { it * 2 }.first { maxOf(bounds.outWidth, bounds.outHeight) / it <= MAX_STILL_SIDE }
    val bmp = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })) { "Cannot decode the still" }
    return bmp.turned(imageInfo.rotationDegrees)
}

/** Gallery image: sample size so the longest side is at most 2048 px. `ImageDecoder` applies the EXIF rotation. A decode error or a memory error ends as an error text (docs/SCAN-FAILURES.md G2 to G4). */
suspend fun decodeImage(context: Context, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
    try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.setTargetSampleSize(maxOf(1, (maxOf(info.size.width, info.size.height) + MAX_STILL_SIDE - 1) / MAX_STILL_SIDE))
        }
    } catch (e: OutOfMemoryError) {
        error("Image too large")
    }
}

/** CameraX controller: preview, high-resolution still, analysis at most 7 times a second. Tap-to-focus and pinch-to-zoom are built in (docs/SCAN-FAILURES.md items 1 to 3, 8 to 10, H1 to H11). */
class CameraSession(context: Context, onFrame: (() -> Bitmap) -> Unit, onError: (String) -> Unit) {
    private val executor = Executors.newSingleThreadExecutor()
    val controller = LifecycleCameraController(context).apply {
        setEnabledUseCases(LifecycleCameraController.IMAGE_CAPTURE or LifecycleCameraController.IMAGE_ANALYSIS)
        imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        setImageCaptureResolutionSelector(resolution(4000, 3000))
        setImageAnalysisResolutionSelector(resolution(1920, 1440))
        setPreviewResolutionSelector(resolution(1920, 1440))
        imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        imageAnalysisOutputImageFormat = ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888
        var last = 0L
        setImageAnalysisAnalyzer(executor) { p ->
            p.use { if (System.currentTimeMillis() - last >= MIN_FRAME_GAP_MS) { last = System.currentTimeMillis(); onFrame { it.upright() } } }
        }
        initializationFuture.addListener(
            {
                val failure = runCatching { initializationFuture.get() }.exceptionOrNull()
                Handler(Looper.getMainLooper()).post { (failure?.message ?: failure?.toString() ?: "Camera not available".takeIf { cameraInfo == null })?.let(onError) }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    /** Takes one still. The caller must run on the main thread. */
    suspend fun capture(): Bitmap = suspendCancellableCoroutine { c ->
        controller.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) = c.resumeWith(runCatching { image.use { it.still() } })
                override fun onError(exception: ImageCaptureException) = c.resumeWithException(exception)
            },
        )
    }

    /** True when the camera has a flash unit (known after init). */
    val hasTorch get() = controller.cameraInfo?.hasFlashUnit() == true

    fun torch(on: Boolean) { controller.enableTorch(on) }

    fun close() { controller.clearImageAnalysisAnalyzer(); executor.shutdown() }
}

@Composable
fun rememberCameraSession(onFrame: (() -> Bitmap) -> Unit, onError: (String) -> Unit): CameraSession {
    val context = LocalContext.current
    val session = remember(context) { CameraSession(context, onFrame, onError) }
    DisposableEffect(session) { onDispose { session.close() } }
    return session
}

/** Full-screen preview (FILL_CENTER) bound to the lifecycle owner. The overlay uses the same center crop. Unbinds when the screen leaves. */
@Composable
fun CameraPreview(modifier: Modifier, session: CameraSession) {
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val view = remember(session) { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; controller = session.controller } }
    DisposableEffect(owner, session) {
        session.controller.bindToLifecycle(owner)
        onDispose { session.controller.unbind() }
    }
    AndroidView({ view }, modifier)
}
