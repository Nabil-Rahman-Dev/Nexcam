package com.example.core.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

/** Cells are (left, top, right, bottom) as 0..1 of the canvas. */
enum class CollageLayout(val label: String, val cells: List<FloatArray>) {
    SIDE_BY_SIDE("2 side by side", listOf(floatArrayOf(0f, 0f, .5f, 1f), floatArrayOf(.5f, 0f, 1f, 1f))),
    STACKED("2 stacked", listOf(floatArrayOf(0f, 0f, 1f, .5f), floatArrayOf(0f, .5f, 1f, 1f))),
    GRID_4("2 x 2", listOf(
        floatArrayOf(0f, 0f, .5f, .5f), floatArrayOf(.5f, 0f, 1f, .5f),
        floatArrayOf(0f, .5f, .5f, 1f), floatArrayOf(.5f, .5f, 1f, 1f)
    )),
    LEFT_BIG("1 big + 2", listOf(floatArrayOf(0f, 0f, .6f, 1f), floatArrayOf(.6f, 0f, 1f, .5f), floatArrayOf(.6f, .5f, 1f, 1f))),
    TOP_BIG("Top big + 2", listOf(floatArrayOf(0f, 0f, 1f, .6f), floatArrayOf(0f, .6f, .5f, 1f), floatArrayOf(.5f, .6f, 1f, 1f))),
    GRID_6("3 x 2", listOf(
        floatArrayOf(0f, 0f, 1f / 3f, .5f), floatArrayOf(1f / 3f, 0f, 2f / 3f, .5f), floatArrayOf(2f / 3f, 0f, 1f, .5f),
        floatArrayOf(0f, .5f, 1f / 3f, 1f), floatArrayOf(1f / 3f, .5f, 2f / 3f, 1f), floatArrayOf(2f / 3f, .5f, 1f, 1f)
    ));

    val slots: Int get() = cells.size
}

object NexCollage {

    /** Source rectangle that fills a cell of the given aspect ratio from a w x h image (centre crop). */
    fun coverRect(srcW: Int, srcH: Int, cellW: Float, cellH: Float): Rect {
        val cellAspect = cellW / cellH
        val srcAspect = srcW / srcH.toFloat()
        return if (srcAspect > cellAspect) {
            val w = (srcH * cellAspect).toInt().coerceIn(1, srcW)
            val x = (srcW - w) / 2
            Rect(x, 0, x + w, srcH)
        } else {
            val h = (srcW / cellAspect).toInt().coerceIn(1, srcH)
            val y = (srcH - h) / 2
            Rect(0, y, srcW, y + h)
        }
    }

    /** Pixel rectangle of a cell inside a square-ish canvas, after the gap (fraction of the shorter side) is removed. */
    fun cellRect(cell: FloatArray, canvasW: Int, canvasH: Int, gapFrac: Float): RectF {
        val gap = gapFrac * min(canvasW, canvasH)
        return RectF(
            cell[0] * canvasW + (if (cell[0] == 0f) gap else gap / 2f),
            cell[1] * canvasH + (if (cell[1] == 0f) gap else gap / 2f),
            cell[2] * canvasW - (if (cell[2] == 1f) gap else gap / 2f),
            cell[3] * canvasH - (if (cell[3] == 1f) gap else gap / 2f)
        )
    }

    suspend fun render(
        images: List<Bitmap>, layout: CollageLayout, sizePx: Int, gapFrac: Float, background: Int
    ): Bitmap = withContext(Dispatchers.Default) {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(background)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        layout.cells.forEachIndexed { i, cell ->
            val img = images.getOrNull(i) ?: return@forEachIndexed
            val dst = cellRect(cell, sizePx, sizePx, gapFrac)
            if (dst.width() < 2f || dst.height() < 2f) return@forEachIndexed
            canvas.drawBitmap(img, coverRect(img.width, img.height, dst.width(), dst.height()), dst, paint)
        }
        out
    }
}
