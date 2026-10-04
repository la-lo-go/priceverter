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
import java.text.Normalizer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private fun android.graphics.Rect.box() = Box(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }.addOnFailureListener { c.resumeWithException(it) }
}

/** One OCR element (a word, or a few characters in CJK) with its box in frame pixels. */
data class OcrElement(val text: String, val box: Box)

/** One recognized text line with its box (frame pixels), ML Kit confidence (null when unknown) and its elements. */
data class OcrLine(val text: String, val box: Box, val confidence: Float?, val elements: List<OcrElement> = emptyList())

private fun String.nfkc() = Normalizer.normalize(this, Normalizer.Form.NFKC)

/** The part of a box between character [from] and [to] of a text of [len] characters (the characters are taken as equal in width). */
private fun Box.sliceX(from: Int, to: Int, len: Int) = (right - left).let { w -> Box(left + w * from / len, top, left + w * to / len, bottom) }

private fun union(a: Box, b: Box) = Box(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))

/**
 * Box of [raw] (NFKC text from the parser) inside this line (docs/TRACKING-FAILURES.md M1 to M3): the union of the element parts that hold
 * its characters. Without a matching element: the matching slice of the line box. Without the text in the line: the line box.
 */
fun OcrLine.boxOf(raw: String): Box {
    val line = text.nfkc()
    // The parser may write "$" where the OCR read "S" (PARSE-FAILURES 35).
    val start = listOf(raw, raw.replace('$', 'S')).map { line.indexOf(it) }.firstOrNull { it >= 0 }?.takeIf { raw.isNotEmpty() } ?: return box
    val end = start + raw.length
    var cursor = 0
    val parts = elements.mapNotNull { e ->
        val t = e.text.nfkc()
        val at = line.indexOf(t, cursor).takeIf { it >= 0 && t.isNotEmpty() } ?: return@mapNotNull null
        cursor = at + t.length
        if (at < end && cursor > start) e.box.sliceX(maxOf(at, start) - at, minOf(cursor, end) - at, t.length) else null
    }
    return parts.reduceOrNull(::union) ?: box.sliceX(start, end, line.length)
}

private fun Box.back(k: Float, x: Float, y: Float) = Box(left / k + x, top / k + y, right / k + x, bottom / k + y)

/** A line read on a crop at ([x], [y]) scaled by [k], moved back to photo pixels (docs/SCAN-FAILURES.md P5-5). */
fun OcrLine.fromCrop(k: Float, x: Float, y: Float) = copy(box = box.back(k, x, y), elements = elements.map { it.copy(box = it.box.back(k, x, y)) })

/** Bundled ML Kit recognizers (Latin, Chinese, Japanese). Works offline. Call `close()` when done. */
class TextRecognizer : AutoCloseable {
    private val recognizers = listOf(
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS),
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()),
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build()),
    )

    /** One line per text line with box and confidence, from all scripts in parallel. Lines without a box are dropped. The same text at two places stays two lines; the caller removes reads of one place (dedupeOverlapping). */
    /** [latinOnly] uses only the Latin model: it is several times faster, for the photo tiles (docs/REAL-IMAGES.md R14). */
    suspend fun recognizeDetections(bitmap: Bitmap, latinOnly: Boolean = false): List<OcrLine> = coroutineScope {
        val image = InputImage.fromBitmap(bitmap, 0)
        (if (latinOnly) recognizers.take(1) else recognizers).map { r -> async { r.process(image).await().textBlocks.flatMap { b -> b.lines } } }.awaitAll().flatten()
            .mapNotNull { l -> l.boundingBox?.let { OcrLine(l.text, it.box(), l.confidence.takeIf { c -> c > 0f }, l.elements.mapNotNull { e -> e.boundingBox?.let { b -> OcrElement(e.text, b.box()) } }) } }
    }

    /** One string per text line, merged over all scripts, without duplicates. */
    suspend fun recognizeLines(bitmap: Bitmap): List<String> = recognizeDetections(bitmap).map { it.text }.distinct()

    override fun close() = recognizers.forEach { it.close() }
}
