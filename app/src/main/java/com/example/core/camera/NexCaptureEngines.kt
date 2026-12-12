package com.example.core.camera

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Software capture engines. Everything here works on plain ARGB rasters so it can be unit tested on the JVM.
 * None of this needs special Android permissions: it only combines ordinary photos the camera already took.
 */
object NexCaptureEngines {

    class Raster(val width: Int, val height: Int, val px: IntArray) {
        init { require(px.size == width * height) { "raster size mismatch" } }
    }

    enum class AccumulateMode { AVERAGE, LIGHTEN }

    /** Combines many equally sized frames: AVERAGE = long-exposure / motion blur, LIGHTEN = light painting and star trails. */
    class Accumulator(val width: Int, val height: Int, private val mode: AccumulateMode) {
        private val sum = if (mode == AccumulateMode.AVERAGE) IntArray(width * height * 3) else IntArray(0)
        private val best = if (mode == AccumulateMode.LIGHTEN) IntArray(width * height) { -0x1000000 } else IntArray(0)
        var count = 0
            private set

        fun add(r: Raster) {
            require(r.width == width && r.height == height) { "frame size differs" }
            val p = r.px
            if (mode == AccumulateMode.AVERAGE) {
                var j = 0
                for (i in p.indices) {
                    val c = p[i]
                    sum[j++] += (c shr 16) and 0xFF
                    sum[j++] += (c shr 8) and 0xFF
                    sum[j++] += c and 0xFF
                }
            } else {
                for (i in p.indices) {
                    val c = p[i]
                    val b = best[i]
                    val r2 = max((c shr 16) and 0xFF, (b shr 16) and 0xFF)
                    val g2 = max((c shr 8) and 0xFF, (b shr 8) and 0xFF)
                    val b2 = max(c and 0xFF, b and 0xFF)
                    best[i] = (0xFF shl 24) or (r2 shl 16) or (g2 shl 8) or b2
                }
            }
            count++
        }

        fun build(): Raster {
            val out = IntArray(width * height)
            if (count == 0) return Raster(width, height, out)
            if (mode == AccumulateMode.AVERAGE) {
                var j = 0
                for (i in out.indices) {
                    val r = (sum[j++] + count / 2) / count
                    val g = (sum[j++] + count / 2) / count
                    val b = (sum[j++] + count / 2) / count
                    out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            } else {
                best.copyInto(out)
            }
            return Raster(width, height, out)
        }
    }

    /** Photoshop-style "screen" blend: the classic double-exposure look (never darker than either frame). */
    fun screenBlend(a: Raster, b: Raster): Raster {
        require(a.width == b.width && a.height == b.height) { "frame size differs" }
        val out = IntArray(a.px.size)
        for (i in out.indices) {
            val x = a.px[i]
            val y = b.px[i]
            val r = screen((x shr 16) and 0xFF, (y shr 16) and 0xFF)
            val g = screen((x shr 8) and 0xFF, (y shr 8) and 0xFF)
            val bl = screen(x and 0xFF, y and 0xFF)
            out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
        }
        return Raster(a.width, a.height, out)
    }

    private fun screen(a: Int, b: Int): Int = 255 - ((255 - a) * (255 - b)) / 255

    private fun luma(c: Int): Int = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8

    /**
     * Focus stacking for frames shot from a fixed position (tripod). For every block the frame with the most
     * local detail wins. There is no alignment, so hand-held stacks will show seams.
     */
    fun focusStack(frames: List<Raster>, block: Int = 16): Raster? {
        if (frames.isEmpty()) return null
        val w = frames[0].width
        val h = frames[0].height
        if (frames.any { it.width != w || it.height != h }) return null
        if (frames.size == 1) return frames[0]
        val bw = (w + block - 1) / block
        val bh = (h + block - 1) / block
        val bestScore = LongArray(bw * bh) { -1L }
        val bestFrame = IntArray(bw * bh)
        frames.forEachIndexed { fi, f ->
            val score = LongArray(bw * bh)
            for (y in 0 until h - 1) {
                val row = y * w
                for (x in 0 until w - 1) {
                    val l = luma(f.px[row + x])
                    val d = abs(l - luma(f.px[row + x + 1])) + abs(l - luma(f.px[row + w + x]))
                    score[(y / block) * bw + x / block] += (d * d).toLong()
                }
            }
            for (i in score.indices) {
                if (score[i] > bestScore[i]) {
                    bestScore[i] = score[i]
                    bestFrame[i] = fi
                }
            }
        }
        val out = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val src = frames[bestFrame[(y / block) * bw + x / block]]
                out[y * w + x] = src.px[y * w + x]
            }
        }
        return Raster(w, h, out)
    }

    /** Camera offset of [b] relative to [a] in pixels (positive dx = camera moved right). */
    data class Shift(val dx: Int, val dy: Int)

    fun estimateShift(a: Raster, b: Raster): Shift {
        val f = max(1, a.width / 128)
        val sw = a.width / f
        val sh = a.height / f
        if (sw < 16 || sh < 16) return Shift(0, 0)
        fun small(r: Raster): IntArray {
            val o = IntArray(sw * sh)
            for (y in 0 until sh) for (x in 0 until sw) o[y * sw + x] = luma(r.px[(y * f) * r.width + (x * f)])
            return o
        }
        val la = small(a)
        val lb = small(b)
        val maxDx = (sw * 0.7f).toInt()
        val maxDy = max(2, sh / 8)
        var bestCost = Long.MAX_VALUE
        var bestDx = 0
        var bestDy = 0
        for (dy in -maxDy..maxDy) {
            for (dx in -maxDx..maxDx) {
                // b(x, y) should look like a(x + dx, y + dy)
                val x0 = max(0, -dx)
                val x1 = min(sw, sw - dx)
                val y0 = max(0, -dy)
                val y1 = min(sh, sh - dy)
                val ow = x1 - x0
                val oh = y1 - y0
                if (ow < sw * 0.3f || oh < sh * 0.5f) continue
                var cost = 0L
                var n = 0
                var y = y0
                while (y < y1) {
                    var x = x0
                    while (x < x1) {
                        cost += abs(lb[y * sw + x] - la[(y + dy) * sw + (x + dx)])
                        n++
                        x += 2
                    }
                    y += 2
                }
                if (n == 0) continue
                val norm = cost * 1000L / n
                if (norm < bestCost) {
                    bestCost = norm
                    bestDx = dx
                    bestDy = dy
                }
            }
        }
        return Shift(bestDx * f, bestDy * f)
    }

    /**
     * Strip panorama for a steady, mostly horizontal pan. Shifts are estimated by block matching and the
     * frames are pasted side by side, cutting in the middle of every overlap. No warping or exposure blending.
     * Returns null when fewer than two usable frames are left or the frames drift too far vertically.
     */
    fun stitchStrips(frames: List<Raster>): Raster? {
        if (frames.size < 2) return null
        val w = frames[0].width
        val h = frames[0].height
        if (frames.any { it.width != w || it.height != h }) return null

        val xs = ArrayList<Int>()
        val ys = ArrayList<Int>()
        val used = ArrayList<Raster>()
        used += frames[0]; xs += 0; ys += 0
        var prev = frames[0]
        var cx = 0
        var cy = 0
        for (i in 1 until frames.size) {
            val s = estimateShift(prev, frames[i])
            if (abs(s.dx) < w * 0.04f && abs(s.dy) < h * 0.04f) continue // camera did not move: skip
            cx += s.dx
            cy += s.dy
            used += frames[i]; xs += cx; ys += cy
            prev = frames[i]
        }
        if (used.size < 2) return null

        val order = used.indices.sortedBy { xs[it] }
        val x0 = xs[order.first()]
        val canvasW = xs[order.last()] + w - x0
        val top = ys.max()
        val bottom = ys.min() + h
        val canvasH = bottom - top
        if (canvasH < h / 2 || canvasW <= 0 || canvasW.toLong() * canvasH > 40_000_000L) return null

        val out = IntArray(canvasW * canvasH)
        for (k in order.indices) {
            val idx = order[k]
            val fx = xs[idx] - x0
            val start = if (k == 0) 0 else ((xs[order[k - 1]] - x0 + w) + fx) / 2
            val end = if (k == order.lastIndex) canvasW else ((fx + w) + (xs[order[k + 1]] - x0)) / 2
            val src = used[idx].px
            val fy = ys[idx]
            for (cyy in 0 until canvasH) {
                val sy = cyy + top - fy
                if (sy !in 0 until h) continue
                for (cxx in max(0, start) until min(canvasW, end)) {
                    val sx = cxx - fx
                    if (sx in 0 until w) out[cyy * canvasW + cxx] = src[sy * w + sx]
                }
            }
        }
        return Raster(canvasW, canvasH, out)
    }

    // ---- Bitmap bridge (Android only) ----

    fun toRaster(src: Bitmap, maxSide: Int): Raster {
        val scale = min(1f, maxSide.toFloat() / max(src.width, src.height))
        val w = max(1, (src.width * scale).toInt())
        val h = max(1, (src.height * scale).toInt())
        val scaled = if (w == src.width && h == src.height) src else Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        scaled.getPixels(px, 0, w, 0, 0, w, h)
        if (scaled !== src) scaled.recycle()
        for (i in px.indices) px[i] = px[i] or (0xFF shl 24)
        return Raster(w, h, px)
    }

    fun toBitmap(r: Raster): Bitmap {
        val bmp = Bitmap.createBitmap(r.width, r.height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(r.px, 0, r.width, 0, 0, r.width, r.height)
        return bmp
    }
}
