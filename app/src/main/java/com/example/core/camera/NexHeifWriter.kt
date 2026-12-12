package com.example.core.camera

import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.heifwriter.HeifWriter
import java.io.File

/**
 * Thin wrapper around androidx.heifwriter. HEIF needs API 28+ and a hardware HEVC/HEIC encoder, so every
 * call is guarded and callers fall back to JPEG when this returns false.
 */
object NexHeifWriter {

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    fun write(bitmap: Bitmap, target: File, quality: Int): Boolean {
        if (!isSupported() || bitmap.isRecycled) return false
        var writer: HeifWriter? = null
        return try {
            writer = HeifWriter.Builder(target.absolutePath, bitmap.width, bitmap.height, HeifWriter.INPUT_MODE_BITMAP)
                .setQuality(quality.coerceIn(1, 100))
                .setMaxImages(1)
                .build()
            writer.start()
            writer.addBitmap(bitmap)
            writer.stop(15_000)
            target.exists() && target.length() > 0
        } catch (e: Throwable) {
            Log.w("NexHeifWriter", "HEIF encode failed, falling back to JPEG: ${e.message}")
            false
        } finally {
            runCatching { writer?.close() }
        }
    }
}
