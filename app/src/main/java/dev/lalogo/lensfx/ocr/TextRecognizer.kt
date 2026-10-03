package dev.lalogo.lensfx.ocr

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dev.lalogo.lensfx.tracking.Box
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }.addOnFailureListener { c.resumeWithException(it) }
}

/** One recognized text line with its box (frame pixels) and ML Kit confidence (null when unknown). */
data class OcrLine(val text: String, val box: Box, val confidence: Float?)

/** Bundled ML Kit recognizers (Latin, Chinese, Japanese). Works offline. Call `close()` when done. */
class TextRecognizer : AutoCloseable {
    private val recognizers = listOf(
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS),
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()),
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()),
    )

    /** One line per text line with box and confidence, from all scripts in parallel. Lines without a box are dropped. The same text at two places stays two lines; the caller removes reads of one place (dedupeOverlapping). */
    suspend fun recognizeDetections(bitmap: Bitmap): List<OcrLine> = coroutineScope {
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizers.map { r -> async { r.process(image).await().textBlocks.flatMap { b -> b.lines } } }.awaitAll().flatten()
            .mapNotNull { l -> l.boundingBox?.let { OcrLine(l.text, Box(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()), l.confidence.takeIf { c -> c > 0f }) } }
    }

    /** One string per text line, merged over all scripts, without duplicates. */
    suspend fun recognizeLines(bitmap: Bitmap): List<String> = recognizeDetections(bitmap).map { it.text }.distinct()

    override fun close() = recognizers.forEach { it.close() }
}
