package dev.lalogo.lensfx.camera

import android.content.Context
import android.graphics.Bitmap

/** Gives frames to the analyzer. The debug build can replace the camera with a static image. */
fun interface FrameSource {
    suspend fun next(): Bitmap
}

private const val DEBUG_SOURCE = "dev.lalogo.lensfx.camera.AssetFrameSource"

/** Returns the debug source for [name], or null when [name] is empty or the debug class is absent (release). */
fun debugFrameSource(context: Context, name: String?): FrameSource? = name?.takeIf { it.isNotBlank() }?.let {
    runCatching {
        Class.forName(DEBUG_SOURCE).getConstructor(Context::class.java, String::class.java).newInstance(context, it) as FrameSource
    }.getOrNull()
}
