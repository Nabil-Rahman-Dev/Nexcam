package com.example.core.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ExportFormat(val label: String, val mime: String, val ext: String) {
    JPEG("JPEG", "image/jpeg", "jpg"),
    PNG("PNG", "image/png", "png"),
    WEBP("WebP", "image/webp", "webp")
}

enum class MetadataMode(val label: String) {
    KEEP("Keep"),
    REMOVE_LOCATION("No location"),
    REMOVE_ALL("Remove all")
}

enum class WatermarkPosition(val label: String) {
    TOP_LEFT("Top left"),
    TOP_RIGHT("Top right"),
    BOTTOM_LEFT("Bottom left"),
    BOTTOM_RIGHT("Bottom right"),
    CENTER("Centre")
}

data class ExportOptions(
    val format: ExportFormat = ExportFormat.JPEG,
    /** 1..100. Ignored for PNG (lossless). */
    val quality: Int = 95,
    /** Longest side in pixels; 0 keeps the original size. Never upscales. */
    val maxSide: Int = 0,
    val metadata: MetadataMode = MetadataMode.KEEP,
    val watermarkText: String = "",
    val watermarkPosition: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT
)

object NexExport {

    /** Size after limiting the longest side to [maxSide] (0 = unchanged). Never enlarges. */
    fun targetSize(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        if (maxSide <= 0 || width <= 0 || height <= 0) return width to height
        val longest = max(width, height)
        if (longest <= maxSide) return width to height
        val scale = maxSide.toFloat() / longest
        return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
    }

    /** Top-left origin for a text block of the given size, inside a canvas, with a margin. */
    fun watermarkOrigin(
        canvasW: Int, canvasH: Int, textW: Float, textH: Float, margin: Float, pos: WatermarkPosition
    ): Pair<Float, Float> = when (pos) {
        WatermarkPosition.TOP_LEFT -> margin to margin
        WatermarkPosition.TOP_RIGHT -> (canvasW - textW - margin) to margin
        WatermarkPosition.BOTTOM_LEFT -> margin to (canvasH - textH - margin)
        WatermarkPosition.BOTTOM_RIGHT -> (canvasW - textW - margin) to (canvasH - textH - margin)
        WatermarkPosition.CENTER -> ((canvasW - textW) / 2f) to ((canvasH - textH) / 2f)
    }

    /**
     * Applies size limit and watermark. Returns [src] itself when nothing had to change, otherwise a new
     * bitmap (the caller keeps ownership of [src] and must only recycle the result if it is a different object).
     */
    fun prepare(src: Bitmap, opts: ExportOptions): Bitmap {
        var current = src
        val (tw, th) = targetSize(src.width, src.height, opts.maxSide)
        if (tw != src.width || th != src.height) {
            current = Bitmap.createScaledBitmap(src, tw, th, true)
        }
        val text = opts.watermarkText.trim()
        if (text.isNotEmpty()) {
            val mutable = current.copy(Bitmap.Config.ARGB_8888, true) ?: return current
            if (current !== src) current.recycle()
            drawWatermark(mutable, text, opts.watermarkPosition)
            current = mutable
        }
        return current
    }

    private fun drawWatermark(bmp: Bitmap, text: String, pos: WatermarkPosition) {
        val canvas = Canvas(bmp)
        val size = min(bmp.width, bmp.height) * 0.035f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xE6FFFFFF.toInt()
            textSize = max(12f, size)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(size * 0.18f, 0f, size * 0.06f, 0xAA000000.toInt())
        }
        val textW = paint.measureText(text)
        val fm = paint.fontMetrics
        val textH = fm.descent - fm.ascent
        val (x, y) = watermarkOrigin(bmp.width, bmp.height, textW, textH, paint.textSize, pos)
        canvas.drawText(text, x, y - fm.ascent, paint)
    }

    fun compressFormat(f: ExportFormat): Bitmap.CompressFormat = when (f) {
        ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
        ExportFormat.PNG -> Bitmap.CompressFormat.PNG
        ExportFormat.WEBP ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
            else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
    }

    fun encode(bitmap: Bitmap, opts: ExportOptions, out: OutputStream): Boolean =
        bitmap.compress(compressFormat(opts.format), opts.quality.coerceIn(1, 100), out)
}
