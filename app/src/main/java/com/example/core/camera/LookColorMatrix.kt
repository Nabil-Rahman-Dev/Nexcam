package com.example.core.camera

import android.graphics.ColorMatrix
import com.example.core.imaging.ColorGradeParams
import kotlin.math.pow

/**
 * Builds an Android [ColorMatrix] that approximates a [ColorGradeParams] look, so the viewfinder can
 * show the filter live. The saved photo uses the full grading pipeline, which is more precise
 * (tone curves, clarity, grain, vignette); the preview is only a close colour approximation.
 */
object LookColorMatrix {

    fun build(p: ColorGradeParams, intensity: Float = 1f): ColorMatrix {
        val m = ColorMatrix() // identity

        // Exposure
        val gain = 2f.pow(p.exposureEv)
        m.postConcat(ColorMatrix(floatArrayOf(
            gain, 0f, 0f, 0f, 0f,
            0f, gain, 0f, 0f, 0f,
            0f, 0f, gain, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )))

        // Contrast around mid grey, plus lifted shadows / faded blacks
        val contrast = (1f + p.contrast * 0.8f).coerceAtLeast(0.2f)
        val lift = (p.shadows * 18f) + (p.blacks * 14f) + (p.fade * 40f)
        val fadeScale = 1f - p.fade * 0.25f
        val c = contrast * fadeScale
        val offset = 128f * (1f - contrast) * fadeScale + lift
        m.postConcat(ColorMatrix(floatArrayOf(
            c, 0f, 0f, 0f, offset,
            0f, c, 0f, 0f, offset,
            0f, 0f, c, 0f, offset,
            0f, 0f, 0f, 1f, 0f
        )))

        // Saturation (vibrance counts about half) and monochrome
        val sat = if (p.monochrome) 0f else (1f + p.saturation + p.vibrance * 0.5f).coerceIn(0f, 3f)
        m.postConcat(ColorMatrix().apply { setSaturation(sat) })

        // White balance: warmth moves red/blue, tint moves green against magenta
        val rGain = 1f + p.warmth * 0.18f
        val bGain = 1f - p.warmth * 0.18f
        val gGain = 1f - p.tint * 0.10f
        // Split toning, approximated as a global colour cast (red/blue only)
        val castR = (p.shadowTintR + p.highlightTintR) * 0.5f * 60f
        val castB = (p.shadowTintB + p.highlightTintB) * 0.5f * 60f
        m.postConcat(ColorMatrix(floatArrayOf(
            rGain, 0f, 0f, 0f, castR,
            0f, gGain, 0f, 0f, 0f,
            0f, 0f, bGain, 0f, castB,
            0f, 0f, 0f, 1f, 0f
        )))

        return blendWithIdentity(m, intensity.coerceIn(0f, 1f))
    }

    private fun blendWithIdentity(m: ColorMatrix, k: Float): ColorMatrix {
        if (k >= 0.999f) return m
        val a = m.array
        val id = ColorMatrix().array
        val out = FloatArray(20) { id[it] + (a[it] - id[it]) * k }
        return ColorMatrix(out)
    }
}
