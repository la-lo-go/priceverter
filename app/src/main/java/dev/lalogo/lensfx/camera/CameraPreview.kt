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
import android.view.Surface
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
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

internal fun Bitmap.turned(degrees: Int) = if (degrees == 0) this else Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

/** Center crop to [aspect] (width / height), like FILL_CENTER does to the preview (G-R3). No crop when the aspect is not known yet. */
private fun Bitmap.cropTo(aspect: Float): Bitmap {
    if (aspect <= 0f) return this
    val w = minOf(width, (height * aspect).toInt()).coerceAtLeast(1)
    val h = minOf(height, (width / aspect).toInt()).coerceAtLeast(1)
    return if (w == width && h == height) this else Bitmap.createBitmap(this, (width - w) / 2, (height - h) / 2, w, h)
}

/** Live frame turned like the screen (docs/SCAN-FAILURES.md O1), so it matches the preview. */
private fun ImageProxy.upright(degrees: Int): Bitmap = toBitmap().turned(degrees)

/** Still JPEG decoded with a sample size (longest side at most 2048 px) and turned like the screen. `BitmapFactory` ignores EXIF, so the pixels are in sensor order (H2, H11, O1). */
private fun ImageProxy.still(degrees: Int, aspect: Float): Still {
    val bytes = ByteArray(planes[0].buffer.remaining()).also { planes[0].buffer.get(it) }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }
    val sample = generateSequence(1) { it * 2 }.first { maxOf(bounds.outWidth, bounds.outHeight) / it <= MAX_STILL_SIDE }
    val bmp = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })) { "Cannot decode the still" }
    val turned = bmp.turned(degrees)
    val photo = turned.cropTo(aspect)
    // The JPEG stays for full-resolution tiles (docs/REAL-IMAGES.md R31). A decoder error only loses that.
    val full = runCatching { FullRes(bytes, sample, degrees, bmp.width, bmp.height, (turned.width - photo.width) / 2, (turned.height - photo.height) / 2) }.getOrNull()
    return Still(photo, full)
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
class CameraSession(private val context: Context, onFrame: (() -> Bitmap) -> Unit, onError: (String) -> Unit) {
    private val executor = Executors.newSingleThreadExecutor()

    /** Sensor orientation of the back camera. Read one time on the main thread (`cameraInfo` throws on other threads), when the camera is ready. */
    @Volatile private var sensorDegrees: Int? = null

    /** Width / height of the preview view. The frames and the still are cropped to it, so the OCR reads only what the user sees (G-R3). */
    @Volatile var viewAspect = 0f

    /** Light state. It lives here, not in the bottom bar, so it stays true when the bar leaves the screen (T-L1). */
    var torchOn by mutableStateOf(false)
        private set

    /**
     * Rotation that turns the sensor image like the screen (O1). The controller sets the use-case rotation from the motion sensor, and that
     * sensor jumps between 90 and 270 degrees when the phone points down at a shelf or a table. The screen rotation does not jump, and it is
     * the rotation of the preview. `Display.getRotation` is safe on any thread. [fallback] is the use-case value, used only before the camera is ready.
     */
    private fun screenDegrees(fallback: Int): Int {
        val sensor = sensorDegrees ?: return fallback
        val screen = runCatching { context.display.rotation }.getOrDefault(Surface.ROTATION_0) * 90
        return (sensor - screen + 360) % 360
    }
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
            p.use { if (System.currentTimeMillis() - last >= MIN_FRAME_GAP_MS) { last = System.currentTimeMillis(); onFrame { it.upright(screenDegrees(it.imageInfo.rotationDegrees)).cropTo(viewAspect) } } }
        }
        initializationFuture.addListener(
            {
                val failure = runCatching { initializationFuture.get() }.exceptionOrNull()
                sensorDegrees = runCatching { cameraInfo?.sensorRotationDegrees }.getOrNull()
                Handler(Looper.getMainLooper()).post { (failure?.message ?: failure?.toString() ?: "Camera not available".takeIf { cameraInfo == null })?.let(onError) }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    /** Takes one still. The caller must run on the main thread. */
    suspend fun capture(): Still = suspendCancellableCoroutine { c ->
        controller.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) = c.resumeWith(runCatching { image.use { it.still(screenDegrees(it.imageInfo.rotationDegrees), viewAspect) } })
                override fun onError(exception: ImageCaptureException) = c.resumeWithException(exception)
            },
        )
    }

    /** True when the bound camera has a flash unit. A Compose state, set when the controller reports the torch state after the bind (M8-5). */
    var hasTorch by mutableStateOf(false)
        private set

    // The torch state comes when a camera is bound. Main thread: it is also the safe place to read the sensor orientation.
    private val bound = Observer<Int> { hasTorch = controller.cameraInfo?.also { sensorDegrees = it.sensorRotationDegrees }?.hasFlashUnit() == true }

    init { controller.torchState.observeForever(bound) }

    /** Main thread only. */
    fun torch(on: Boolean) { torchOn = on; controller.enableTorch(on) }

    fun close() { torch(false); controller.torchState.removeObserver(bound); controller.clearImageAnalysisAnalyzer(); executor.shutdown() }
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
        // The camera turns the light off when the screen stops. Keep the button state true to the hardware (G-R4).
        val stop = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) session.torch(false) }
        owner.lifecycle.addObserver(stop)
        onDispose { owner.lifecycle.removeObserver(stop); session.controller.unbind() }
    }
    AndroidView({ view }, modifier.onSizeChanged { if (it.height > 0) session.viewAspect = it.width / it.height.toFloat() })
}
