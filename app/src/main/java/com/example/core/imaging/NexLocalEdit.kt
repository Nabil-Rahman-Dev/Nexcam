package com.example.core.imaging

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

enum class MaskKind(val label: String) { LINEAR("Linear band"), RADIAL("Radial"), BRUSH("Brush") }

/**
 * A local adjustment: a mask plus the changes applied inside it. Coordinates are 0..1 of the edited image.
 * [size] and [brushRadius] are in units of the image height / shorter side.
 * Linear = a band around a line (use [invert] for tilt-shift: sharp in the band, blurred outside).
 */
data class LocalAdjust(
    val kind: MaskKind,
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val angleDeg: Float = 0f,
    val size: Float = 0.25f,
    val feather: Float = 0.6f,
    val invert: Boolean = false,
    val strokes: List<List<Pair<Float, Float>>> = emptyList(),
    val brushRadius: Float = 0.06f,
    val exposure: Float = 0f,     // -2..2 EV
    val contrast: Float = 0f,     // -1..1
    val saturation: Float = 0f,   // -1..1
    val warmth: Float = 0f,       // -1..1
    val blur: Float = 0f          // 0..1
) {
    val isNoop: Boolean
        get() = exposure == 0f && contrast == 0f && saturation == 0f && warmth == 0f && blur <= 0.001f ||
            (kind == MaskKind.BRUSH && strokes.isEmpty())
}

object NexLocalEdit {

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        if (e1 <= e0) return if (x >= e1) 1f else 0f
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Mask weight 0..1 for the parametric masks at a normalised position. [aspect] = width / height. */
    fun parametricMask(l: LocalAdjust, nx: Float, ny: Float, aspect: Float): Float {
        val x = (nx - l.cx) * aspect
        val y = ny - l.cy
        val w = when (l.kind) {
            MaskKind.LINEAR -> {
                val rad = Math.toRadians(l.angleDeg.toDouble())
                val v = -x * sin(rad).toFloat() + y * cos(rad).toFloat()
                1f - smooth(l.size * (1f - l.feather), l.size, abs(v))
            }
            MaskKind.RADIAL -> 1f - smooth(l.size * (1f - l.feather), l.size, hypot(x, y))
            MaskKind.BRUSH -> 0f
        }
        return if (l.invert) 1f - w else w
    }

    /** Per-pixel mask as 0..255. */
    fun buildMask(l: LocalAdjust, w: Int, h: Int): ByteArray {
        val out = ByteArray(w * h)
        if (l.kind == MaskKind.BRUSH) {
            val mw = max(1, w / 4)
            val mh = max(1, h / 4)
            val low = FloatArray(mw * mh)
            val rad = max(1f, l.brushRadius * min(mw, mh))
            fun stamp(px: Float, py: Float) {
                val x0 = max(0, (px - rad).toInt()); val x1 = min(mw - 1, (px + rad).toInt() + 1)
                val y0 = max(0, (py - rad).toInt()); val y1 = min(mh - 1, (py + rad).toInt() + 1)
                for (yy in y0..y1) for (xx in x0..x1) {
                    val d = hypot(xx - px, yy - py) / rad
                    if (d < 1f) {
                        val v = 1f - smooth(1f - l.feather, 1f, d)
                        val i = yy * mw + xx
                        if (v > low[i]) low[i] = v
                    }
                }
            }
            for (s in l.strokes) {
                var prev: Pair<Float, Float>? = null
                for (p in s) {
                    val px = p.first * mw
                    val py = p.second * mh
                    val q = prev
                    if (q != null) {
                        val dist = hypot(px - q.first * mw, py - q.second * mh)
                        val steps = max(1, (dist / (rad * 0.5f)).toInt())
                        for (k in 1..steps) {
                            val t = k / steps.toFloat()
                            stamp(q.first * mw + (px - q.first * mw) * t, q.second * mh + (py - q.second * mh) * t)
                        }
                    } else stamp(px, py)
                    prev = p
                }
            }
            for (y in 0 until h) {
                val fy = (y * mh / h.toFloat()).coerceIn(0f, (mh - 1).toFloat())
                val y0 = fy.toInt(); val y1 = min(mh - 1, y0 + 1); val ty = fy - y0
                for (x in 0 until w) {
                    val fx = (x * mw / w.toFloat()).coerceIn(0f, (mw - 1).toFloat())
                    val x0 = fx.toInt(); val x1 = min(mw - 1, x0 + 1); val tx = fx - x0
                    val v = (low[y0 * mw + x0] * (1 - tx) + low[y0 * mw + x1] * tx) * (1 - ty) +
                        (low[y1 * mw + x0] * (1 - tx) + low[y1 * mw + x1] * tx) * ty
                    val m = if (l.invert) 1f - v else v
                    out[y * w + x] = (m * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
                }
            }
            return out
        }
        val aspect = w / h.toFloat()
        for (y in 0 until h) {
            val ny = (y + 0.5f) / h
            for (x in 0 until w) {
                val m = parametricMask(l, (x + 0.5f) / w, ny, aspect)
                out[y * w + x] = (m * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    fun applyToPixels(px: IntArray, w: Int, h: Int, locals: List<LocalAdjust>) {
        require(px.size == w * h) { "pixel buffer does not match size" }
        for (l in locals) {
            if (l.isNoop) continue
            val mask = buildMask(l, w, h)
            var br: ByteArray? = null
            var bg: ByteArray? = null
            var bb: ByteArray? = null
            if (l.blur > 0.001f) {
                val rr = ByteArray(px.size); val gg = ByteArray(px.size); val bl = ByteArray(px.size)
                for (i in px.indices) {
                    rr[i] = (px[i] shr 16).toByte(); gg[i] = (px[i] shr 8).toByte(); bl[i] = px[i].toByte()
                }
                val radius = max(1, (l.blur * min(w, h) / 50f).toInt())
                br = NexDetailEdit.boxBlur(rr, w, h, radius)
                bg = NexDetailEdit.boxBlur(gg, w, h, radius)
                bb = NexDetailEdit.boxBlur(bl, w, h, radius)
            }
            val ev = l.exposure
            for (i in px.indices) {
                val m = (mask[i].toInt() and 0xFF) / 255f
                if (m <= 0f) continue
                val c = px[i]
                var r = ((c shr 16) and 0xFF).toFloat()
                var g = ((c shr 8) and 0xFF).toFloat()
                var b = (c and 0xFF).toFloat()
                if (br != null && bg != null && bb != null) {
                    r += ((br[i].toInt() and 0xFF) - r) * m
                    g += ((bg[i].toInt() and 0xFF) - g) * m
                    b += ((bb[i].toInt() and 0xFF) - b) * m
                }
                if (ev != 0f) {
                    val f = 2f.pow(ev * m)
                    r *= f; g *= f; b *= f
                }
                if (l.contrast != 0f) {
                    val k = 1f + l.contrast * 0.6f * m
                    r = (r - 128f) * k + 128f; g = (g - 128f) * k + 128f; b = (b - 128f) * k + 128f
                }
                if (l.saturation != 0f) {
                    val gray = 0.299f * r + 0.587f * g + 0.114f * b
                    val k = max(0f, 1f + l.saturation * m)
                    r = gray + (r - gray) * k; g = gray + (g - gray) * k; b = gray + (b - gray) * k
                }
                if (l.warmth != 0f) {
                    r += l.warmth * 25f * m
                    b -= l.warmth * 25f * m
                }
                px[i] = (c and -0x1000000) or
                    (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
            }
        }
    }

    /** Returns [src] itself when there is nothing to apply. */
    suspend fun apply(src: Bitmap, locals: List<LocalAdjust>): Bitmap = withContext(Dispatchers.Default) {
        if (locals.all { it.isNoop }) return@withContext src
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        applyToPixels(px, w, h, locals)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        out
    }
}
