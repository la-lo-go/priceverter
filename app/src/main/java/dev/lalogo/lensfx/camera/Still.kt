package dev.lalogo.lensfx.camera

import android.graphics.Bitmap
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import dev.lalogo.lensfx.tracking.Box

/**
 * A photo for the scan: [bitmap] is the photo on the screen (2048 px at most). A camera photo also keeps its JPEG, so any part can be read at
 * full resolution (docs/REAL-IMAGES.md R31 to R33). A gallery photo or a debug image has no JPEG.
 */
class Still(val bitmap: Bitmap, private val full: FullRes? = null) : AutoCloseable {
    /** The part [b] (photo pixels) at full resolution, turned like the screen. Null without a JPEG or on a decode error. */
    fun region(b: Box): Bitmap? = full?.region(b)

    override fun close() { full?.close() }
}

/**
 * The JPEG of a camera photo and how the photo was made from it: decoded with [sample], turned by [degrees] (the sampled sensor image is
 * [sampledW] x [sampledH]), then center-cropped at ([cropX], [cropY]).
 */
class FullRes(bytes: ByteArray, private val sample: Int, private val degrees: Int, private val sampledW: Int, private val sampledH: Int, private val cropX: Int, private val cropY: Int) : AutoCloseable {
    private val decoder = BitmapRegionDecoder.newInstance(bytes, 0, bytes.size)

    /** A point of the turned sampled image, back in the sampled sensor image (Matrix.postRotate turns clockwise). */
    private fun sensor(x: Float, y: Float): Pair<Float, Float> = when (degrees) {
        90 -> y to sampledH - x
        180 -> sampledW - x to sampledH - y
        270 -> sampledW - y to x
        else -> x to y
    }

    /** R32: undo the center crop, undo the turn, then multiply by the sample size. */
    fun region(b: Box): Bitmap? = runCatching {
        val c = listOf(sensor(b.left + cropX, b.top + cropY), sensor(b.right + cropX, b.bottom + cropY))
        val r = Rect((c.minOf { it.first } * sample).toInt(), (c.minOf { it.second } * sample).toInt(), (c.maxOf { it.first } * sample).toInt(), (c.maxOf { it.second } * sample).toInt())
        if (!r.intersect(0, 0, decoder.width, decoder.height)) null else decoder.decodeRegion(r, null)?.turned(degrees)
    }.getOrNull()

    override fun close() = decoder.recycle()
}
