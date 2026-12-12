package com.example.core.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

enum class OverlayKind { TEXT, STICKER }

/** A text or emoji layer. Position is the centre, 0..1 of the image; [sizeFrac] is text height as a fraction of the shorter side. */
data class OverlayItem(
    val id: Long,
    val kind: OverlayKind,
    val text: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val sizeFrac: Float = 0.12f,
    val rotationDeg: Float = 0f,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val visible: Boolean = true
)

enum class FrameStyle(val label: String) {
    NONE("No frame"), WHITE("White border"), BLACK("Black border"), POLAROID("Polaroid"), ROUNDED("Rounded")
}

object NexOverlays {

    val STICKERS = listOf("😀", "😍", "😎", "🔥", "✨", "❤️", "⭐", "🌈", "🌸", "📍", "🎉", "👍")

    /** left, top, right, bottom margins in pixels for a frame around a [w] x [h] photo. */
    fun frameMargins(w: Int, h: Int, style: FrameStyle): IntArray {
        val m = min(w, h)
        return when (style) {
            FrameStyle.NONE -> intArrayOf(0, 0, 0, 0)
            FrameStyle.WHITE, FrameStyle.BLACK -> { val b = max(2, (m * 0.04f).toInt()); intArrayOf(b, b, b, b) }
            FrameStyle.POLAROID -> { val b = max(2, (m * 0.05f).toInt()); intArrayOf(b, b, b, max(4, (m * 0.18f).toInt())) }
            FrameStyle.ROUNDED -> { val b = max(2, (m * 0.03f).toInt()); intArrayOf(b, b, b, b) }
        }
    }

    fun needsDraw(overlays: List<OverlayItem>, frame: FrameStyle): Boolean =
        frame != FrameStyle.NONE || overlays.any { it.visible && it.text.isNotBlank() }

    /** Returns [src] itself when there is nothing to draw; otherwise a new bitmap (framed images are larger). */
    suspend fun draw(src: Bitmap, overlays: List<OverlayItem>, frame: FrameStyle): Bitmap = withContext(Dispatchers.Default) {
        if (!needsDraw(overlays, frame)) return@withContext src
        val w = src.width
        val h = src.height
        val base = src.copy(Bitmap.Config.ARGB_8888, true) ?: return@withContext src
        val canvas = Canvas(base)
        val minSide = min(w, h).toFloat()
        for (o in overlays) {
            if (!o.visible || o.text.isBlank()) continue
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = max(8f, o.sizeFrac * minSide)
                textAlign = Paint.Align.CENTER
                if (o.kind == OverlayKind.TEXT) {
                    color = o.colorArgb
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    setShadowLayer(textSize * 0.08f, 0f, textSize * 0.03f, 0x99000000.toInt())
                }
            }
            val fm = paint.fontMetrics
            canvas.save()
            canvas.translate(o.x * w, o.y * h)
            canvas.rotate(o.rotationDeg)
            canvas.drawText(o.text, 0f, -(fm.ascent + fm.descent) / 2f, paint)
            canvas.restore()
        }
        if (frame == FrameStyle.NONE) return@withContext base
        val mg = frameMargins(w, h, frame)
        val outW = w + mg[0] + mg[2]
        val outH = h + mg[1] + mg[3]
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(if (frame == FrameStyle.BLACK) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
        if (frame == FrameStyle.ROUNDED) {
            val path = Path().apply {
                val rad = min(w, h) * 0.06f
                addRoundRect(RectF(mg[0].toFloat(), mg[1].toFloat(), (mg[0] + w).toFloat(), (mg[1] + h).toFloat()), rad, rad, Path.Direction.CW)
            }
            c.save(); c.clipPath(path); c.drawBitmap(base, mg[0].toFloat(), mg[1].toFloat(), null); c.restore()
        } else {
            c.drawBitmap(base, mg[0].toFloat(), mg[1].toFloat(), null)
        }
        base.recycle()
        out
    }
}
