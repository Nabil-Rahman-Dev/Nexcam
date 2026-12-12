package com.example.core.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The eight HSL colour bands. [centerDeg] is the hue at the middle of the band. */
enum class HslBand(val label: String, val centerDeg: Int) {
    RED("Red", 0), ORANGE("Orange", 30), YELLOW("Yellow", 60), GREEN("Green", 120),
    AQUA("Aqua", 180), BLUE("Blue", 240), PURPLE("Purple", 275), MAGENTA("Magenta", 320)
}

/** Which tone curve a slider group edits. */
enum class CurveChannel(val label: String) { MASTER("RGB"), RED("R"), GREEN("G"), BLUE("B") }

/**
 * Editor settings that sit on top of [ColorGradeParams]: HSL, tone curves, dehaze, texture and geometry.
 * HSL values are -1..1 per band (hue shifts up to 30 degrees); curves have five points (x = 0, .25, .5, .75, 1)
 * holding the output height 0..1.
 */
data class DetailEdit(
    val hue: List<Float> = List(8) { 0f },
    val sat: List<Float> = List(8) { 0f },
    val lum: List<Float> = List(8) { 0f },
    val curveMaster: List<Float> = IDENTITY_CURVE,
    val curveRed: List<Float> = IDENTITY_CURVE,
    val curveGreen: List<Float> = IDENTITY_CURVE,
    val curveBlue: List<Float> = IDENTITY_CURVE,
    val dehaze: Float = 0f,        // 0..1
    val texture: Float = 0f,       // -1..1 (negative smooths)
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val perspectiveV: Float = 0f,  // -1..1
    val perspectiveH: Float = 0f,  // -1..1
    val straightenDeg: Float = 0f  // -15..15
) {
    val hasHsl: Boolean get() = hue.any { it != 0f } || sat.any { it != 0f } || lum.any { it != 0f }
    val hasCurves: Boolean get() = listOf(curveMaster, curveRed, curveGreen, curveBlue).any { it != IDENTITY_CURVE }
    val hasColorWork: Boolean get() = hasHsl || hasCurves || dehaze > 0.001f || abs(texture) > 0.001f
    val hasGeometry: Boolean
        get() = flipH || flipV || abs(perspectiveV) > 0.001f || abs(perspectiveH) > 0.001f || abs(straightenDeg) > 0.05f

    fun curve(c: CurveChannel): List<Float> = when (c) {
        CurveChannel.MASTER -> curveMaster
        CurveChannel.RED -> curveRed
        CurveChannel.GREEN -> curveGreen
        CurveChannel.BLUE -> curveBlue
    }

    fun withCurve(c: CurveChannel, pts: List<Float>): DetailEdit = when (c) {
        CurveChannel.MASTER -> copy(curveMaster = pts)
        CurveChannel.RED -> copy(curveRed = pts)
        CurveChannel.GREEN -> copy(curveGreen = pts)
        CurveChannel.BLUE -> copy(curveBlue = pts)
    }

    companion object {
        val IDENTITY_CURVE: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
    }
}

object NexDetailEdit {

    // ------------------------------------------------------------------ curves

    /** Monotone cubic (Fritsch-Carlson) curve through five points, as a 256-entry lookup table. */
    fun buildCurveLut(points: List<Float>): IntArray {
        val ys = FloatArray(5) { (points.getOrElse(it) { IDENT[it] }).coerceIn(0f, 1f) }
        val xs = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        val d = FloatArray(4) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
        val m = FloatArray(5)
        m[0] = d[0]; m[4] = d[3]
        for (i in 1..3) m[i] = if (d[i - 1] * d[i] <= 0f) 0f else (d[i - 1] + d[i]) / 2f
        for (i in 0..3) {
            if (abs(d[i]) < 1e-6f) { m[i] = 0f; m[i + 1] = 0f } else {
                val a = m[i] / d[i]
                val b = m[i + 1] / d[i]
                val s = a * a + b * b
                if (s > 9f) {
                    val tau = 3f / kotlin.math.sqrt(s)
                    m[i] = tau * a * d[i]
                    m[i + 1] = tau * b * d[i]
                }
            }
        }
        val lut = IntArray(256)
        for (i in 0..255) {
            val x = i / 255f
            val seg = min(3, (x / 0.25f).toInt())
            val h = 0.25f
            val t = (x - xs[seg]) / h
            val t2 = t * t
            val t3 = t2 * t
            val y = (2 * t3 - 3 * t2 + 1) * ys[seg] + (t3 - 2 * t2 + t) * h * m[seg] +
                (-2 * t3 + 3 * t2) * ys[seg + 1] + (t3 - t2) * h * m[seg + 1]
            lut[i] = (y.coerceIn(0f, 1f) * 255f).roundToInt()
        }
        return lut
    }

    private val IDENT = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)

    // ------------------------------------------------------------------ HSL

    private class HslTables(val dh: FloatArray, val ds: FloatArray, val dl: FloatArray)

    private fun hslTables(e: DetailEdit): HslTables {
        val dh = FloatArray(360); val ds = FloatArray(360); val dl = FloatArray(360)
        for (deg in 0 until 360) {
            for ((k, band) in HslBand.entries.withIndex()) {
                var dist = abs(deg - band.centerDeg).toFloat()
                if (dist > 180f) dist = 360f - dist
                val w = max(0f, 1f - dist / 40f)
                if (w > 0f) {
                    dh[deg] += w * e.hue[k] * 30f
                    ds[deg] += w * e.sat[k]
                    dl[deg] += w * e.lum[k]
                }
            }
        }
        return HslTables(dh, ds, dl)
    }

    private fun hue2rgb(p: Float, q: Float, tIn: Float): Float {
        var t = tIn
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 0.5f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }

    // ------------------------------------------------------------------ main pixel pipeline (JVM-testable)

    /** Applies dehaze, texture, HSL and curves to ARGB [px] in place. */
    fun applyToPixels(px: IntArray, w: Int, h: Int, e: DetailEdit) {
        require(px.size == w * h) { "pixel buffer does not match size" }
        if (e.dehaze > 0.001f) dehaze(px, w, h, e.dehaze)
        if (abs(e.texture) > 0.001f) texture(px, w, h, e.texture)
        if (e.hasHsl) hsl(px, e)
        if (e.hasCurves) curves(px, e)
    }

    private fun hsl(px: IntArray, e: DetailEdit) {
        val t = hslTables(e)
        for (i in px.indices) {
            val c = px[i]
            val r = ((c shr 16) and 0xFF) / 255f
            val g = ((c shr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val d = mx - mn
            if (d < 0.004f) continue
            val l = (mx + mn) / 2f
            val s = d / (1f - abs(2f * l - 1f)).coerceAtLeast(1e-4f)
            var hdeg = when (mx) {
                r -> 60f * (((g - b) / d) % 6f)
                g -> 60f * ((b - r) / d + 2f)
                else -> 60f * ((r - g) / d + 4f)
            }
            if (hdeg < 0f) hdeg += 360f
            val idx = hdeg.toInt().coerceIn(0, 359)
            val dh = t.dh[idx]; val ds = t.ds[idx]; val dl = t.dl[idx]
            if (dh == 0f && ds == 0f && dl == 0f) continue
            var h2 = hdeg + dh
            if (h2 < 0f) h2 += 360f
            if (h2 >= 360f) h2 -= 360f
            val s2 = (s * (1f + ds)).coerceIn(0f, 1f)
            val l2 = (l + dl * 0.3f * s).coerceIn(0f, 1f)
            val q = if (l2 < 0.5f) l2 * (1f + s2) else l2 + s2 - l2 * s2
            val p = 2f * l2 - q
            val hn = h2 / 360f
            val nr = hue2rgb(p, q, hn + 1f / 3f)
            val ng = hue2rgb(p, q, hn)
            val nb = hue2rgb(p, q, hn - 1f / 3f)
            px[i] = (c and -0x1000000) or
                ((nr * 255f + 0.5f).toInt().coerceIn(0, 255) shl 16) or
                ((ng * 255f + 0.5f).toInt().coerceIn(0, 255) shl 8) or
                (nb * 255f + 0.5f).toInt().coerceIn(0, 255)
        }
    }

    private fun curves(px: IntArray, e: DetailEdit) {
        val m = buildCurveLut(e.curveMaster)
        val lr = buildCurveLut(e.curveRed)
        val lg = buildCurveLut(e.curveGreen)
        val lb = buildCurveLut(e.curveBlue)
        for (i in px.indices) {
            val c = px[i]
            val r = lr[m[(c shr 16) and 0xFF]]
            val g = lg[m[(c shr 8) and 0xFF]]
            val b = lb[m[c and 0xFF]]
            px[i] = (c and -0x1000000) or (r shl 16) or (g shl 8) or b
        }
    }

    /** Fine local contrast. Positive adds crisp texture, negative smooths it (skin-friendly). */
    private fun texture(px: IntArray, w: Int, h: Int, amount: Float) {
        val luma = ByteArray(px.size)
        for (i in px.indices) {
            val c = px[i]
            luma[i] = ((((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8).toByte()
        }
        val radius = max(2, min(w, h) / 400)
        val blur = boxBlur(luma, w, h, radius)
        val k = if (amount >= 0f) amount * 1.5f else amount * 0.9f
        for (i in px.indices) {
            val detail = ((luma[i].toInt() and 0xFF) - (blur[i].toInt() and 0xFF)) * k
            if (detail == 0f) continue
            val c = px[i]
            val r = (((c shr 16) and 0xFF) + detail).toInt().coerceIn(0, 255)
            val g = (((c shr 8) and 0xFF) + detail).toInt().coerceIn(0, 255)
            val b = ((c and 0xFF) + detail).toInt().coerceIn(0, 255)
            px[i] = (c and -0x1000000) or (r shl 16) or (g shl 8) or b
        }
    }

    internal fun boxBlur(src: ByteArray, w: Int, h: Int, radius: Int): ByteArray {
        val tmp = ByteArray(src.size)
        val out = ByteArray(src.size)
        val win = radius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var sum = 0
            for (x in -radius..radius) sum += src[row + x.coerceIn(0, w - 1)].toInt() and 0xFF
            for (x in 0 until w) {
                tmp[row + x] = (sum / win).toByte()
                sum += (src[row + (x + radius + 1).coerceAtMost(w - 1)].toInt() and 0xFF) -
                    (src[row + (x - radius).coerceAtLeast(0)].toInt() and 0xFF)
            }
        }
        for (x in 0 until w) {
            var sum = 0
            for (y in -radius..radius) sum += tmp[y.coerceIn(0, h - 1) * w + x].toInt() and 0xFF
            for (y in 0 until h) {
                out[y * w + x] = (sum / win).toByte()
                sum += (tmp[(y + radius + 1).coerceAtMost(h - 1) * w + x].toInt() and 0xFF) -
                    (tmp[(y - radius).coerceAtLeast(0) * w + x].toInt() and 0xFF)
            }
        }
        return out
    }

    /** Dark-channel dehaze: estimates haze on a coarse grid and removes it. */
    private fun dehaze(px: IntArray, w: Int, h: Int, amount: Float) {
        val cell = 8
        val sw = max(1, w / cell)
        val sh = max(1, h / cell)
        val dark = FloatArray(sw * sh) { 255f }
        val brightSum = IntArray(sw * sh)
        val brightPx = IntArray(sw * sh)
        for (y in 0 until h step 2) {
            val cy = min(sh - 1, y / cell)
            for (x in 0 until w step 2) {
                val c = px[y * w + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val ci = cy * sw + min(sw - 1, x / cell)
                val mn = min(r, min(g, b)).toFloat()
                if (mn < dark[ci]) dark[ci] = mn
                if (r + g + b > brightSum[ci]) { brightSum[ci] = r + g + b; brightPx[ci] = c }
            }
        }
        // 5x5 minimum filter on the coarse dark channel
        val filtered = FloatArray(dark.size)
        for (y in 0 until sh) for (x in 0 until sw) {
            var m = 255f
            for (dy in -2..2) for (dx in -2..2) {
                val v = dark[(y + dy).coerceIn(0, sh - 1) * sw + (x + dx).coerceIn(0, sw - 1)]
                if (v < m) m = v
            }
            filtered[y * sw + x] = m
        }
        // Atmospheric light: average of the brightest pixels in the haziest 0.5% of cells.
        val order = filtered.indices.sortedByDescending { filtered[it] }
        val take = max(1, dark.size / 200)
        var ar = 0; var ag = 0; var ab = 0
        for (k in 0 until take) {
            val c = brightPx[order[k]]
            ar += (c shr 16) and 0xFF; ag += (c shr 8) and 0xFF; ab += c and 0xFF
        }
        val aR = max(150f, ar / take.toFloat()); val aG = max(150f, ag / take.toFloat()); val aB = max(150f, ab / take.toFloat())
        val aMean = (aR + aG + aB) / 3f
        val omega = 0.9f * amount
        val trans = FloatArray(filtered.size) { (1f - omega * filtered[it] / aMean).coerceIn(0.3f, 1f) }
        for (y in 0 until h) {
            val fy = (y.toFloat() / cell - 0.5f).coerceIn(0f, (sh - 1).toFloat())
            val y0 = fy.toInt(); val y1 = min(sh - 1, y0 + 1); val ty = fy - y0
            for (x in 0 until w) {
                val fx = (x.toFloat() / cell - 0.5f).coerceIn(0f, (sw - 1).toFloat())
                val x0 = fx.toInt(); val x1 = min(sw - 1, x0 + 1); val tx = fx - x0
                val t = (trans[y0 * sw + x0] * (1 - tx) + trans[y0 * sw + x1] * tx) * (1 - ty) +
                    (trans[y1 * sw + x0] * (1 - tx) + trans[y1 * sw + x1] * tx) * ty
                val c = px[y * w + x]
                val r = (((((c shr 16) and 0xFF) - aR) / t) + aR).toInt().coerceIn(0, 255)
                val g = (((((c shr 8) and 0xFF) - aG) / t) + aG).toInt().coerceIn(0, 255)
                val b = ((((c and 0xFF) - aB) / t) + aB).toInt().coerceIn(0, 255)
                px[y * w + x] = (c and -0x1000000) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    // ------------------------------------------------------------------ Bitmap wrappers

    /** Colour work: dehaze, texture, HSL, curves. Returns [src] itself when nothing is set. */
    suspend fun apply(src: Bitmap, e: DetailEdit): Bitmap = withContext(Dispatchers.Default) {
        if (!e.hasColorWork) return@withContext src
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        applyToPixels(px, w, h, e)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        out
    }

    /** Flip, perspective and straighten. Returns [src] itself when nothing is set. */
    suspend fun transform(src: Bitmap, e: DetailEdit): Bitmap = withContext(Dispatchers.Default) {
        if (!e.hasGeometry) return@withContext src
        var cur = src
        if (e.flipH || e.flipV) {
            val m = Matrix().apply { postScale(if (e.flipH) -1f else 1f, if (e.flipV) -1f else 1f, cur.width / 2f, cur.height / 2f) }
            val flipped = Bitmap.createBitmap(cur, 0, 0, cur.width, cur.height, m, true)
            if (cur !== src) cur.recycle()
            cur = flipped
        }
        val mAmount = max(abs(e.perspectiveV), abs(e.perspectiveH))
        if (mAmount > 0.001f) {
            val w = cur.width.toFloat()
            val h = cur.height.toFloat()
            val v = e.perspectiveV
            val hh = e.perspectiveH
            val inX = 0.2f * w * abs(v)
            val inY = 0.2f * h * abs(hh)
            // Positive V narrows the top edge, negative narrows the bottom; H does the same for left / right.
            val tl = floatArrayOf(if (v > 0) inX else 0f, if (hh > 0) inY else 0f)
            val tr = floatArrayOf(w - (if (v > 0) inX else 0f), if (hh < 0) inY else 0f)
            val br = floatArrayOf(w - (if (v < 0) inX else 0f), h - (if (hh < 0) inY else 0f))
            val bl = floatArrayOf(if (v < 0) inX else 0f, h - (if (hh > 0) inY else 0f))
            val src4 = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            val dst4 = floatArrayOf(tl[0], tl[1], tr[0], tr[1], br[0], br[1], bl[0], bl[1])
            val m = Matrix()
            if (m.setPolyToPoly(src4, 0, dst4, 0, 4)) {
                val warped = Bitmap.createBitmap(cur.width, cur.height, Bitmap.Config.ARGB_8888)
                Canvas(warped).drawBitmap(cur, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                val c = (1f - 0.4f * mAmount).coerceIn(0.5f, 1f)
                val cw = (cur.width * c).toInt().coerceAtLeast(16)
                val ch = (cur.height * c).toInt().coerceAtLeast(16)
                val cropped = Bitmap.createBitmap(warped, (cur.width - cw) / 2, (cur.height - ch) / 2, cw, ch)
                if (cropped !== warped) warped.recycle()
                if (cur !== src) cur.recycle()
                cur = cropped
            }
        }
        if (abs(e.straightenDeg) > 0.05f) {
            val rad = Math.toRadians(abs(e.straightenDeg.toDouble()))
            val longSide = max(cur.width, cur.height).toFloat()
            val shortSide = min(cur.width, cur.height).toFloat()
            val s = (cos(rad) + (longSide / shortSide) * sin(rad)).toFloat()
            val m = Matrix().apply {
                postRotate(e.straightenDeg, cur.width / 2f, cur.height / 2f)
                postScale(s, s, cur.width / 2f, cur.height / 2f)
            }
            val out = Bitmap.createBitmap(cur.width, cur.height, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(cur, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            if (cur !== src) cur.recycle()
            cur = out
        }
        cur
    }
}
