package com.example.core.imaging

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class RetouchKind { HEAL, CLONE }

/**
 * One retouch spot. Coordinates are 0..1 of the photo; [radius] is a fraction of the shorter side.
 * HEAL borrows the best matching nearby patch and matches its tone. CLONE copies from ([srcX], [srcY]).
 * Erasing an object is a series of HEAL spots, so it suits small objects (dust, wires, blemishes).
 */
data class RetouchOp(
    val kind: RetouchKind,
    val x: Float,
    val y: Float,
    val radius: Float,
    val srcX: Float = 0f,
    val srcY: Float = 0f
)

object NexRetouch {

    fun applyToPixels(px: IntArray, w: Int, h: Int, ops: List<RetouchOp>) {
        require(px.size == w * h) { "pixel buffer does not match size" }
        val minSide = min(w, h)
        for (op in ops) {
            val r = max(3, (op.radius * minSide).toInt())
            val cx = (op.x * w).toInt().coerceIn(0, w - 1)
            val cy = (op.y * h).toInt().coerceIn(0, h - 1)
            if (op.kind == RetouchKind.CLONE) {
                cloneSpot(px, w, h, cx, cy, (op.srcX * w).toInt(), (op.srcY * h).toInt(), r)
            } else {
                healSpot(px, w, h, cx, cy, r)
            }
        }
    }

    private fun cloneSpot(px: IntArray, w: Int, h: Int, cx: Int, cy: Int, sx: Int, sy: Int, r: Int) {
        val size = r * 2 + 1
        val patch = IntArray(size * size)
        for (dy in -r..r) for (dx in -r..r) {
            val x = (sx + dx).coerceIn(0, w - 1)
            val y = (sy + dy).coerceIn(0, h - 1)
            patch[(dy + r) * size + dx + r] = px[y * w + x]
        }
        for (dy in -r..r) {
            val y = cy + dy
            if (y !in 0 until h) continue
            for (dx in -r..r) {
                val x = cx + dx
                if (x !in 0 until w) continue
                val d = hypot(dx.toFloat(), dy.toFloat()) / r
                if (d > 1f) continue
                val a = ((1f - d) / 0.4f).coerceIn(0f, 1f)
                px[y * w + x] = mix(px[y * w + x], patch[(dy + r) * size + dx + r], a, 0, 0, 0)
            }
        }
    }

    private const val RING = 16

    private fun healSpot(px: IntArray, w: Int, h: Int, cx: Int, cy: Int, r: Int) {
        val ringR = r * 1.25f
        val target = IntArray(RING)
        for (k in 0 until RING) target[k] = sample(px, w, h, cx + ringR * cos(2.0 * Math.PI * k / RING).toFloat(), cy + ringR * sin(2.0 * Math.PI * k / RING).toFloat())
        var bestCost = Long.MAX_VALUE
        var bestX = 0
        var bestY = 0
        for (dist in floatArrayOf(2.6f * r, 3.8f * r)) {
            for (dir in 0 until 8) {
                val ang = 2.0 * Math.PI * dir / 8
                val sx = (cx + dist * cos(ang)).toInt()
                val sy = (cy + dist * sin(ang)).toInt()
                if (sx - ringR < 0 || sy - ringR < 0 || sx + ringR >= w || sy + ringR >= h) continue
                var cost = 0L
                for (k in 0 until RING) {
                    val c = sample(px, w, h, sx + ringR * cos(2.0 * Math.PI * k / RING).toFloat(), sy + ringR * sin(2.0 * Math.PI * k / RING).toFloat())
                    val t = target[k]
                    cost += abs(((c shr 16) and 0xFF) - ((t shr 16) and 0xFF)) + abs(((c shr 8) and 0xFF) - ((t shr 8) and 0xFF)) + abs((c and 0xFF) - (t and 0xFF))
                }
                if (cost < bestCost) { bestCost = cost; bestX = sx; bestY = sy }
            }
        }
        var tr = 0; var tg = 0; var tb = 0
        for (c in target) { tr += (c shr 16) and 0xFF; tg += (c shr 8) and 0xFF; tb += c and 0xFF }
        tr /= RING; tg /= RING; tb /= RING
        if (bestCost == Long.MAX_VALUE) {
            // No clean source nearby (edge of the photo): fill with the surrounding average.
            val flat = (0xFF shl 24) or (tr shl 16) or (tg shl 8) or tb
            for (dy in -r..r) for (dx in -r..r) {
                val x = cx + dx; val y = cy + dy
                if (x !in 0 until w || y !in 0 until h) continue
                val d = hypot(dx.toFloat(), dy.toFloat()) / r
                if (d > 1f) continue
                px[y * w + x] = mix(px[y * w + x], flat, ((1f - d) / 0.4f).coerceIn(0f, 1f), 0, 0, 0)
            }
            return
        }
        var sr = 0; var sg = 0; var sb = 0
        for (k in 0 until RING) {
            val c = sample(px, w, h, bestX + ringR * cos(2.0 * Math.PI * k / RING).toFloat(), bestY + ringR * sin(2.0 * Math.PI * k / RING).toFloat())
            sr += (c shr 16) and 0xFF; sg += (c shr 8) and 0xFF; sb += c and 0xFF
        }
        sr /= RING; sg /= RING; sb /= RING
        val dr = tr - sr; val dg = tg - sg; val db = tb - sb
        val ox = bestX - cx
        val oy = bestY - cy
        for (dy in -r..r) {
            val y = cy + dy
            if (y !in 0 until h) continue
            for (dx in -r..r) {
                val x = cx + dx
                if (x !in 0 until w) continue
                val d = hypot(dx.toFloat(), dy.toFloat()) / r
                if (d > 1f) continue
                val s = px[(y + oy).coerceIn(0, h - 1) * w + (x + ox).coerceIn(0, w - 1)]
                px[y * w + x] = mix(px[y * w + x], s, ((1f - d) / 0.4f).coerceIn(0f, 1f), dr, dg, db)
            }
        }
    }

    private fun sample(px: IntArray, w: Int, h: Int, x: Float, y: Float): Int =
        px[y.toInt().coerceIn(0, h - 1) * w + x.toInt().coerceIn(0, w - 1)]

    /** Blends [src] (plus a tone offset) over [dst] by [a]. */
    private fun mix(dst: Int, src: Int, a: Float, dr: Int, dg: Int, db: Int): Int {
        val r = ((src shr 16) and 0xFF) + dr
        val g = ((src shr 8) and 0xFF) + dg
        val b = (src and 0xFF) + db
        val o0 = (dst shr 16) and 0xFF
        val og = (dst shr 8) and 0xFF
        val ob = dst and 0xFF
        val nr = (o0 + (r - o0) * a).toInt().coerceIn(0, 255)
        val ng = (og + (g - og) * a).toInt().coerceIn(0, 255)
        val nb = (ob + (b - ob) * a).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    /** Returns [src] itself when there are no operations. */
    suspend fun apply(src: Bitmap, ops: List<RetouchOp>): Bitmap = withContext(Dispatchers.Default) {
        if (ops.isEmpty()) return@withContext src
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        applyToPixels(px, w, h, ops)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        out
    }
}
