package com.example.core.tools

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

data class DepthOfField(
    val hyperfocalM: Double,
    val nearM: Double,
    /** Infinity when the far limit is unbounded. */
    val farM: Double,
    val totalM: Double
)

data class FieldOfView(val horizontalDeg: Double, val verticalDeg: Double, val diagonalDeg: Double)

object NexPhotoMath {
    /** Full-frame circle of confusion, in millimetres. */
    const val FULL_FRAME_COC_MM = 0.029
    const val FULL_FRAME_WIDTH_MM = 36.0
    const val FULL_FRAME_HEIGHT_MM = 24.0

    fun cocMm(cropFactor: Double): Double = FULL_FRAME_COC_MM / cropFactor

    /** Hyperfocal distance in metres. [focalMm] is the real focal length, not the 35 mm equivalent. */
    fun hyperfocalM(focalMm: Double, aperture: Double, cocMm: Double): Double =
        (focalMm * focalMm / (aperture * cocMm) + focalMm) / 1000.0

    fun depthOfField(focalMm: Double, aperture: Double, subjectM: Double, cocMm: Double): DepthOfField {
        val h = hyperfocalM(focalMm, aperture, cocMm)
        val f = focalMm / 1000.0
        val s = subjectM
        val near = h * s / (h + (s - f))
        val far = if (s - f >= h) Double.POSITIVE_INFINITY else h * s / (h - (s - f))
        return DepthOfField(h, near, far, if (far.isInfinite()) Double.POSITIVE_INFINITY else far - near)
    }

    fun fieldOfView(focalMm: Double, sensorWidthMm: Double, sensorHeightMm: Double): FieldOfView {
        fun deg(d: Double) = 2.0 * atan(d / (2.0 * focalMm)) * 180.0 / PI
        val diag = sqrt(sensorWidthMm * sensorWidthMm + sensorHeightMm * sensorHeightMm)
        return FieldOfView(deg(sensorWidthMm), deg(sensorHeightMm), deg(diag))
    }

    fun equivalentFocalMm(focalMm: Double, cropFactor: Double) = focalMm * cropFactor
    fun cropFactor(sensorWidthMm: Double, sensorHeightMm: Double) =
        sqrt(FULL_FRAME_WIDTH_MM * FULL_FRAME_WIDTH_MM + FULL_FRAME_HEIGHT_MM * FULL_FRAME_HEIGHT_MM) /
            sqrt(sensorWidthMm * sensorWidthMm + sensorHeightMm * sensorHeightMm)

    private fun log2(x: Double) = ln(x) / ln(2.0)

    /** Exposure value referenced to ISO 100. */
    fun ev100(aperture: Double, shutterSec: Double, iso: Double): Double =
        log2(aperture * aperture / shutterSec) - log2(iso / 100.0)

    /** Shutter time that keeps the same exposure at a new aperture / ISO. */
    fun equivalentShutter(aperture: Double, shutterSec: Double, iso: Double, newAperture: Double, newIso: Double): Double =
        shutterSec * (newAperture * newAperture) / (aperture * aperture) * (iso / newIso)

    /** Shutter time for a target EV100 at the given aperture and ISO. */
    fun shutterForEv(ev100: Double, aperture: Double, iso: Double): Double =
        aperture * aperture / 2.0.pow(ev100 + log2(iso / 100.0))

    /** "Sunny 16" rule: in full sun, shutter = 1 / ISO at f/16, scaled to the chosen aperture. */
    fun sunny16Shutter(aperture: Double, iso: Double): Double = (aperture * aperture) / (256.0 * iso)

    /**
     * Brightness offset in stops between the preview and middle grey, from the average luma (0..1,
     * gamma-encoded). Not a calibrated meter: it reads the preview image after the camera's own exposure.
     */
    fun meterOffsetEv(averageLuma: Float): Double {
        val lin = averageLuma.coerceIn(0.002f, 1f).toDouble().pow(2.2)
        return log2(lin / 0.18)
    }

    fun formatShutter(sec: Double): String =
        if (sec >= 0.5) String.format(java.util.Locale.US, "%.1f s", sec) else "1/${(1.0 / sec + 0.5).toInt().coerceAtLeast(1)}"

    fun formatDistance(m: Double): String = when {
        m.isInfinite() -> "infinity"
        m >= 100 -> String.format(java.util.Locale.US, "%.0f m", m)
        m >= 1 -> String.format(java.util.Locale.US, "%.2f m", m)
        else -> String.format(java.util.Locale.US, "%.0f cm", m * 100)
    }
}

/** Social-media output sizes, with centre-crop and padding maths. */
enum class SocialPreset(val label: String, val width: Int, val height: Int) {
    IG_SQUARE("Instagram post 1:1", 1080, 1080),
    IG_PORTRAIT("Instagram post 4:5", 1080, 1350),
    STORY("Story / Reels / TikTok 9:16", 1080, 1920),
    YT_THUMB("YouTube thumbnail 16:9", 1280, 720),
    FB_COVER("Facebook cover", 1640, 624),
    X_POST("X post 16:9", 1600, 900),
    PINTEREST("Pinterest 2:3", 1000, 1500)
}

object NexSocial {
    /** Centre crop rectangle (left, top, right, bottom) of a [srcW]x[srcH] source for the preset's aspect. */
    fun cropRect(srcW: Int, srcH: Int, p: SocialPreset): IntArray {
        val target = p.width.toDouble() / p.height
        val src = srcW.toDouble() / srcH
        return if (src > target) {
            val w = (srcH * target).toInt().coerceAtLeast(1)
            val l = (srcW - w) / 2
            intArrayOf(l, 0, l + w, srcH)
        } else {
            val h = (srcW / target).toInt().coerceAtLeast(1)
            val t = (srcH - h) / 2
            intArrayOf(0, t, srcW, t + h)
        }
    }

    /** Destination rectangle of the whole photo inside the preset canvas, for "fit with bars". */
    fun fitRect(srcW: Int, srcH: Int, p: SocialPreset): IntArray {
        val k = minOf(p.width.toDouble() / srcW, p.height.toDouble() / srcH)
        val w = (srcW * k).toInt()
        val h = (srcH * k).toInt()
        val l = (p.width - w) / 2
        val t = (p.height - h) / 2
        return intArrayOf(l, t, l + w, t + h)
    }
}
