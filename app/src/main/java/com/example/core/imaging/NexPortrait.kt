package com.example.core.imaging

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A detected face. Every coordinate is 0..1 of the analysed photo. Probabilities are null when the detector could not tell. */
data class FaceInfo(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val smile: Float? = null,
    val leftEyeOpen: Float? = null,
    val rightEyeOpen: Float? = null,
    val leftEye: Pair<Float, Float>? = null,
    val rightEye: Pair<Float, Float>? = null,
    val mouthLeft: Pair<Float, Float>? = null,
    val mouthRight: Pair<Float, Float>? = null,
    val mouthBottom: Pair<Float, Float>? = null
)

/** Person-versus-background confidence (0..1) from the selfie segmenter. Works for people, not for pets or objects. */
class PersonMask(val width: Int, val height: Int, val conf: FloatArray) {
    init { require(conf.size == width * height) { "mask size mismatch" } }

    /** Bilinear confidence at a normalised position. */
    fun at(nx: Float, ny: Float): Float {
        val fx = (nx * width - 0.5f).coerceIn(0f, (width - 1).toFloat())
        val fy = (ny * height - 0.5f).coerceIn(0f, (height - 1).toFloat())
        val x0 = fx.toInt(); val y0 = fy.toInt()
        val x1 = min(width - 1, x0 + 1); val y1 = min(height - 1, y0 + 1)
        val tx = fx - x0; val ty = fy - y0
        return (conf[y0 * width + x0] * (1 - tx) + conf[y0 * width + x1] * tx) * (1 - ty) +
            (conf[y1 * width + x0] * (1 - tx) + conf[y1 * width + x1] * tx) * ty
    }
}

enum class BgMode(val label: String) { NONE("Original"), BLUR("Blur"), COLOR("Colour") }

data class PortraitEdit(
    val skinSmooth: Float = 0f,     // 0..1
    val teethWhiten: Float = 0f,    // 0..1
    val redEye: Boolean = false,
    val bgMode: BgMode = BgMode.NONE,
    val bgBlur: Float = 0.6f,       // 0..1
    val bgColor: Int = 0xFFFFFFFF.toInt()
) {
    val isNoop: Boolean
        get() = skinSmooth <= 0.001f && teethWhiten <= 0.001f && !redEye && bgMode == BgMode.NONE
}

object NexPortrait {

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        if (e1 == e0) return if (x >= e1) 1f else 0f
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Edits ARGB [px] in place. Faces and mask are in 0..1 coordinates of this same photo. */
    fun applyToPixels(px: IntArray, w: Int, h: Int, edit: PortraitEdit, faces: List<FaceInfo>, mask: PersonMask?) {
        require(px.size == w * h) { "pixel buffer does not match size" }
        if (edit.bgMode != BgMode.NONE && mask != null) background(px, w, h, edit, mask)
        for (f in faces) {
            if (edit.skinSmooth > 0.001f) smoothSkin(px, w, h, f, edit.skinSmooth)
            if (edit.redEye) fixRedEye(px, w, h, f)
            if (edit.teethWhiten > 0.001f) whitenTeeth(px, w, h, f, edit.teethWhiten)
        }
    }

    private fun background(px: IntArray, w: Int, h: Int, edit: PortraitEdit, mask: PersonMask) {
        var br: ByteArray? = null
        var bg: ByteArray? = null
        var bb: ByteArray? = null
        if (edit.bgMode == BgMode.BLUR) {
            val rr = ByteArray(px.size); val gg = ByteArray(px.size); val bl = ByteArray(px.size)
            for (i in px.indices) { rr[i] = (px[i] shr 16).toByte(); gg[i] = (px[i] shr 8).toByte(); bl[i] = px[i].toByte() }
            val radius = max(2, (edit.bgBlur * min(w, h) / 25f).toInt())
            // Two passes of a box blur approximate a Gaussian.
            br = NexDetailEdit.boxBlur(NexDetailEdit.boxBlur(rr, w, h, radius), w, h, radius)
            bg = NexDetailEdit.boxBlur(NexDetailEdit.boxBlur(gg, w, h, radius), w, h, radius)
            bb = NexDetailEdit.boxBlur(NexDetailEdit.boxBlur(bl, w, h, radius), w, h, radius)
        }
        val cr = (edit.bgColor shr 16) and 0xFF
        val cg = (edit.bgColor shr 8) and 0xFF
        val cb = edit.bgColor and 0xFF
        for (y in 0 until h) {
            val ny = (y + 0.5f) / h
            for (x in 0 until w) {
                val person = smooth(0.35f, 0.65f, mask.at((x + 0.5f) / w, ny))
                if (person >= 0.999f) continue
                val i = y * w + x
                val c = px[i]
                val r0 = (c shr 16) and 0xFF; val g0 = (c shr 8) and 0xFF; val b0 = c and 0xFF
                val tr: Int; val tg: Int; val tb: Int
                if (br != null && bg != null && bb != null) {
                    tr = br[i].toInt() and 0xFF; tg = bg[i].toInt() and 0xFF; tb = bb[i].toInt() and 0xFF
                } else { tr = cr; tg = cg; tb = cb }
                val a = person
                px[i] = (c and -0x1000000) or
                    ((tr + (r0 - tr) * a).toInt().coerceIn(0, 255) shl 16) or
                    ((tg + (g0 - tg) * a).toInt().coerceIn(0, 255) shl 8) or
                    (tb + (b0 - tb) * a).toInt().coerceIn(0, 255)
            }
        }
    }

    private fun smoothSkin(px: IntArray, w: Int, h: Int, f: FaceInfo, strength: Float) {
        val cx = (f.left + f.right) / 2f * w
        val cy = (f.top + f.bottom) / 2f * h
        val rx = max(4f, (f.right - f.left) * w * 0.5f)
        val ry = max(4f, (f.bottom - f.top) * h * 0.5f * 1.15f)
        val x0 = max(0, (cx - rx).toInt()); val x1 = min(w - 1, (cx + rx).toInt())
        val y0 = max(0, (cy - ry).toInt()); val y1 = min(h - 1, (cy + ry).toInt())
        val rw = x1 - x0 + 1
        val rh = y1 - y0 + 1
        if (rw < 8 || rh < 8) return
        val rr = ByteArray(rw * rh); val gg = ByteArray(rw * rh); val bl = ByteArray(rw * rh)
        for (y in 0 until rh) for (x in 0 until rw) {
            val c = px[(y + y0) * w + x + x0]
            rr[y * rw + x] = (c shr 16).toByte(); gg[y * rw + x] = (c shr 8).toByte(); bl[y * rw + x] = c.toByte()
        }
        val radius = max(2f, (f.right - f.left) * w / 45f).toInt()
        val br = NexDetailEdit.boxBlur(rr, rw, rh, radius)
        val bg = NexDetailEdit.boxBlur(gg, rw, rh, radius)
        val bb = NexDetailEdit.boxBlur(bl, rw, rh, radius)
        for (y in 0 until rh) for (x in 0 until rw) {
            val gx = x + x0; val gy = y + y0
            val d = hypot((gx - cx) / rx, (gy - cy) / ry)
            if (d >= 1f) continue
            val ramp = ((1f - d) / 0.4f).coerceIn(0f, 1f)
            val i = gy * w + gx
            val c = px[i]
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            // Skin test in YCbCr; lips, eyes and hair fall outside it.
            val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
            val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
            if (cb < 77f || cb > 127f || cr < 133f || cr > 173f) continue
            val j = y * rw + x
            val sr = br[j].toInt() and 0xFF; val sg = bg[j].toInt() and 0xFF; val sb = bb[j].toInt() and 0xFF
            val lumaDiff = abs((0.299f * r + 0.587f * g + 0.114f * b) - (0.299f * sr + 0.587f * sg + 0.114f * sb))
            val edgeKeep = (1f - lumaDiff / 30f).coerceIn(0f, 1f)   // keep strong edges (brows, lashes, nostrils)
            val m = ramp * edgeKeep * strength
            if (m <= 0f) continue
            px[i] = (c and -0x1000000) or
                ((r + (sr - r) * m).toInt().coerceIn(0, 255) shl 16) or
                ((g + (sg - g) * m).toInt().coerceIn(0, 255) shl 8) or
                (b + (sb - b) * m).toInt().coerceIn(0, 255)
        }
    }

    private fun fixRedEye(px: IntArray, w: Int, h: Int, f: FaceInfo) {
        val radius = max(3f, (f.right - f.left) * w * 0.06f)
        for (eye in listOfNotNull(f.leftEye, f.rightEye)) {
            val ex = eye.first * w
            val ey = eye.second * h
            for (y in max(0, (ey - radius).toInt())..min(h - 1, (ey + radius).toInt())) {
                for (x in max(0, (ex - radius).toInt())..min(w - 1, (ex + radius).toInt())) {
                    if (hypot(x - ex, y - ey) > radius) continue
                    val c = px[y * w + x]
                    val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
                    if (r > 70 && r > g * 1.4f && r > b * 1.4f) {
                        val v = ((g + b) / 2f * 0.85f).toInt().coerceIn(0, 255)
                        px[y * w + x] = (c and -0x1000000) or (v shl 16) or (g shl 8) or b
                    }
                }
            }
        }
    }

    private fun whitenTeeth(px: IntArray, w: Int, h: Int, f: FaceInfo, amount: Float) {
        val l = f.mouthLeft ?: return
        val r = f.mouthRight ?: return
        val cx = (l.first + r.first) / 2f * w
        val cy = (l.second + r.second) / 2f * h - (f.bottom - f.top) * h * 0.02f
        val rx = max(3f, hypot((r.first - l.first) * w, (r.second - l.second) * h) / 2f * 0.8f)
        val ry = rx * 0.4f
        for (y in max(0, (cy - ry).toInt())..min(h - 1, (cy + ry).toInt())) {
            for (x in max(0, (cx - rx).toInt())..min(w - 1, (cx + rx).toInt())) {
                val d = hypot((x - cx) / rx, (y - cy) / ry)
                if (d >= 1f) continue
                val c = px[y * w + x]
                val rr = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
                val mx = max(rr, max(g, b)); val mn = min(rr, min(g, b))
                val sat = if (mx > 0) (mx - mn) / mx.toFloat() else 0f
                val luma = 0.299f * rr + 0.587f * g + 0.114f * b
                // Teeth are bright and low in saturation; lips and tongue are redder and darker.
                if (luma < 110f || sat > 0.45f || rr < g) continue
                val m = amount * (1f - d)
                val gray = luma
                val nr = (rr + (gray - rr) * 0.6f * m + 10f * m).toInt().coerceIn(0, 255)
                val ng = (g + (gray - g) * 0.6f * m + 10f * m).toInt().coerceIn(0, 255)
                val nb = (b + (gray - b) * 0.6f * m + 22f * m).toInt().coerceIn(0, 255)
                px[y * w + x] = (c and -0x1000000) or (nr shl 16) or (ng shl 8) or nb
            }
        }
    }

    /** ARGB copy of [px] whose alpha is the person matte. */
    fun cutOut(px: IntArray, w: Int, h: Int, mask: PersonMask): IntArray {
        val out = IntArray(px.size)
        for (y in 0 until h) {
            val ny = (y + 0.5f) / h
            for (x in 0 until w) {
                val a = (smooth(0.35f, 0.65f, mask.at((x + 0.5f) / w, ny)) * 255f + 0.5f).toInt().coerceIn(0, 255)
                out[y * w + x] = (a shl 24) or (px[y * w + x] and 0x00FFFFFF)
            }
        }
        return out
    }

    /** Returns [src] itself when nothing is set. */
    suspend fun apply(src: Bitmap, edit: PortraitEdit, faces: List<FaceInfo>, mask: PersonMask?): Bitmap =
        withContext(Dispatchers.Default) {
            if (edit.isNoop) return@withContext src
            val w = src.width; val h = src.height
            val px = IntArray(w * h)
            src.getPixels(px, 0, w, 0, 0, w, h)
            applyToPixels(px, w, h, edit, faces, mask)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
        }

    suspend fun cutOutBitmap(src: Bitmap, mask: PersonMask): Bitmap = withContext(Dispatchers.Default) {
        val w = src.width; val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val out = cutOut(px, w, h, mask)
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(out, 0, w, 0, 0, w, h) }
    }
}
