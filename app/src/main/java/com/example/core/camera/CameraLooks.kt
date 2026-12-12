package com.example.core.camera

import com.example.core.imaging.ColorGradeParams

/** A named colour look that is baked into saved photos. */
data class CaptureLook(
    val id: String,
    val name: String,
    val blurb: String,
    val params: ColorGradeParams
)

/**
 * Looks for the DSLR ("Picture Styles") and iCam ("Photographic Styles") viewfinders.
 * They are applied to the saved photo after capture; the live preview is not tinted.
 */
object CameraLooks {

    val dslrStyles: List<CaptureLook> = listOf(
        CaptureLook("dslr_standard", "Standard", "Punchy, ready to share",
            ColorGradeParams(contrast = 0.08f, saturation = 0.06f, sharpness = 0.25f)),
        CaptureLook("dslr_neutral", "Neutral", "Flat and faithful, best for editing",
            ColorGradeParams(contrast = -0.05f, saturation = -0.10f, sharpness = 0.15f)),
        CaptureLook("dslr_landscape", "Landscape", "Rich greens and blues, crisp detail",
            ColorGradeParams(contrast = 0.15f, saturation = 0.20f, vibrance = 0.15f, clarity = 0.20f, sharpness = 0.35f, shadows = 0.05f)),
        CaptureLook("dslr_portrait", "Portrait", "Soft, warm skin tones",
            ColorGradeParams(contrast = -0.02f, saturation = 0.02f, warmth = 0.06f, shadows = 0.08f, sharpness = 0.12f, noiseReduction = 0.20f)),
        CaptureLook("dslr_mono", "Monochrome", "Contrasty black and white with grain",
            ColorGradeParams(contrast = 0.20f, sharpness = 0.30f, grain = 0.15f, monochrome = true))
    )

    val iphoneStyles: List<CaptureLook> = listOf(
        CaptureLook("ip_standard", "Standard", "Balanced, true to life",
            ColorGradeParams(contrast = 0.04f, sharpness = 0.15f)),
        CaptureLook("ip_rich", "Rich Contrast", "Deeper shadows, darker colours",
            ColorGradeParams(contrast = 0.28f, blacks = -0.15f, shadows = -0.10f, saturation = 0.06f, clarity = 0.20f, sharpness = 0.20f)),
        CaptureLook("ip_vibrant", "Vibrant", "Bright and colourful",
            ColorGradeParams(saturation = 0.22f, vibrance = 0.30f, contrast = 0.06f, sharpness = 0.18f)),
        CaptureLook("ip_warm", "Warm", "Golden undertones",
            ColorGradeParams(warmth = 0.30f, tint = 0.04f, saturation = 0.05f, contrast = 0.05f, sharpness = 0.15f)),
        CaptureLook("ip_cool", "Cool", "Blue-leaning, crisp",
            ColorGradeParams(warmth = -0.25f, tint = -0.03f, contrast = 0.05f, sharpness = 0.15f)),
        CaptureLook("ip_bright", "Bright", "Lifted shadows, airy",
            ColorGradeParams(exposureEv = 0.25f, shadows = 0.25f, highlights = -0.10f, contrast = -0.02f)),
        CaptureLook("ip_tender", "Tender", "Soft and faded",
            ColorGradeParams(fade = 0.08f, contrast = -0.08f, saturation = -0.03f, shadows = 0.10f))
    )

    fun findDslr(id: String?): CaptureLook? = dslrStyles.firstOrNull { it.id == id }
    fun findIphone(id: String?): CaptureLook? = iphoneStyles.firstOrNull { it.id == id }

    /** Field-wise sum of two looks, clamped to each parameter's valid range. */
    fun combine(a: ColorGradeParams, b: ColorGradeParams): ColorGradeParams = ColorGradeParams(
        exposureEv = (a.exposureEv + b.exposureEv).coerceIn(-2f, 2f),
        contrast = s(a.contrast, b.contrast),
        highlights = s(a.highlights, b.highlights),
        shadows = s(a.shadows, b.shadows),
        whites = s(a.whites, b.whites),
        blacks = s(a.blacks, b.blacks),
        saturation = s(a.saturation, b.saturation),
        vibrance = s(a.vibrance, b.vibrance),
        warmth = s(a.warmth, b.warmth),
        tint = s(a.tint, b.tint),
        fade = u(a.fade, b.fade),
        clarity = u(a.clarity, b.clarity),
        sharpness = u(a.sharpness, b.sharpness),
        noiseReduction = u(a.noiseReduction, b.noiseReduction),
        vignette = u(a.vignette, b.vignette),
        grain = u(a.grain, b.grain),
        shadowTintR = t(a.shadowTintR, b.shadowTintR),
        shadowTintB = t(a.shadowTintB, b.shadowTintB),
        highlightTintR = t(a.highlightTintR, b.highlightTintR),
        highlightTintB = t(a.highlightTintB, b.highlightTintB),
        monochrome = a.monochrome || b.monochrome
    )

    /** Scales every adjustment of [p] by [k] (0 = no effect, 1 = full). */
    fun scale(p: ColorGradeParams, k: Float): ColorGradeParams {
        val f = k.coerceIn(0f, 1f)
        return p.copy(
            exposureEv = p.exposureEv * f, contrast = p.contrast * f, highlights = p.highlights * f,
            shadows = p.shadows * f, whites = p.whites * f, blacks = p.blacks * f,
            saturation = p.saturation * f, vibrance = p.vibrance * f, warmth = p.warmth * f,
            tint = p.tint * f, fade = p.fade * f, clarity = p.clarity * f, sharpness = p.sharpness * f,
            noiseReduction = p.noiseReduction * f, vignette = p.vignette * f, grain = p.grain * f,
            shadowTintR = p.shadowTintR * f, shadowTintB = p.shadowTintB * f,
            highlightTintR = p.highlightTintR * f, highlightTintB = p.highlightTintB * f
        )
    }

    fun isNeutral(p: ColorGradeParams): Boolean = p == ColorGradeParams()

    private fun s(a: Float, b: Float) = (a + b).coerceIn(-1f, 1f)
    private fun u(a: Float, b: Float) = (a + b).coerceIn(0f, 1f)
    private fun t(a: Float, b: Float) = (a + b).coerceIn(-0.3f, 0.3f)
}
