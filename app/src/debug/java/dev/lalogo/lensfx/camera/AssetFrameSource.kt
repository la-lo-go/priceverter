package dev.lalogo.lensfx.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_SIDE = 2048

/** Debug only. Loads `assets/testimages/<name>`. Loaded by reflection from `debugFrameSource`. */
class AssetFrameSource(private val context: Context, private val name: String) : FrameSource {
    override suspend fun next(): Bitmap = withContext(Dispatchers.IO) {
        require('/' !in name && ".." !in name) { "Bad test image name: $name" }
        fun open() = context.assets.open("testimages/$name")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { o -> open().use { BitmapFactory.decodeStream(it, null, o) } }
        val opts = BitmapFactory.Options().apply { inSampleSize = generateSequence(1) { it * 2 }.first { bounds.outWidth / it <= MAX_SIDE && bounds.outHeight / it <= MAX_SIDE } }
        checkNotNull(open().use { BitmapFactory.decodeStream(it, null, opts) }) { "Cannot decode test image: $name" }
    }
}
