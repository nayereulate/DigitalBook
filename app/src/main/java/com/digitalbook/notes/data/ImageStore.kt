package com.digitalbook.notes.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.UUID

/**
 * Photos placed on pages. Imported pictures are scaled down and copied into app storage
 * (files/images), so the notebook keeps working even if the original is deleted.
 */
object ImageStore {
    private const val MAX_SIDE = 2048

    private lateinit var appContext: Context

    private val cache = object : LruCache<String, ImageBitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun dir(): File = File(appContext.filesDir, "images").apply { mkdirs() }

    /** Copies the picture at [uri] into the notebook. Returns its file name and aspect (h / w). */
    fun import(uri: Uri): Pair<String, Float>? = runCatching {
        val bitmap = decode(uri) ?: return null
        val hasAlpha = bitmap.hasAlpha()
        val name = UUID.randomUUID().toString() + if (hasAlpha) ".png" else ".jpg"
        File(dir(), name).outputStream().use { out ->
            bitmap.compress(if (hasAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, out)
        }
        cache.put(name, bitmap.asImageBitmap())
        name to bitmap.height.toFloat() / bitmap.width.toFloat()
    }.getOrNull()

    private fun decode(uri: Uri): Bitmap? {
        val resolver = appContext.contentResolver
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder also applies the photo's EXIF rotation.
            val source = ImageDecoder.createSource(resolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = MAX_SIDE.toFloat() / maxOf(w, h)
                if (scale < 1f) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    /** The picture for drawing; decoded once, then served from memory. */
    fun bitmap(fileName: String): ImageBitmap? {
        cache.get(fileName)?.let { return it }
        val file = File(dir(), fileName)
        if (!file.exists()) return null
        val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        return bitmap.asImageBitmap().also { cache.put(fileName, it) }
    }

    fun clearCache() = cache.evictAll()
}
