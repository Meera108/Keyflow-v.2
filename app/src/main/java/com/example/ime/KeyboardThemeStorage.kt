package com.example.ime

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object KeyboardThemeStorage {

    private const val MAX_DIMENSION_PX = 1280

    suspend fun savePickedPhoto(
        context: Context,
        uri: Uri,
        previousPath: String?
    ): String? = withContext(Dispatchers.IO) {
        val decoded = decodeScaledBitmap(context, uri) ?: return@withContext null
        val destFile = File(context.filesDir, "kbd_theme_${System.currentTimeMillis()}.jpg")
        try {
            FileOutputStream(destFile).use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            if (!previousPath.isNullOrBlank() && previousPath != destFile.absolutePath) {
                runCatching { File(previousPath).delete() }
            }
            destFile.absolutePath
        } catch (_: Exception) {
            runCatching { destFile.delete() }
            null
        } finally {
            decoded.recycle()
        }
    }

    fun deleteThemePhoto(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    fun loadBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    if (w > MAX_DIMENSION_PX || h > MAX_DIMENSION_PX) {
                        val scale = MAX_DIMENSION_PX.toFloat() / maxOf(w, h)
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, boundsOpts)
                }
                var sampleSize = 1
                while (
                    boundsOpts.outWidth / sampleSize > MAX_DIMENSION_PX ||
                    boundsOpts.outHeight / sampleSize > MAX_DIMENSION_PX
                ) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, decodeOpts)
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
