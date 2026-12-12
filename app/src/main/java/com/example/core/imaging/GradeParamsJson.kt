package com.example.core.imaging

import org.json.JSONObject

/** Compact JSON form of [ColorGradeParams], shared by presets, edit projects and LMC profiles. */
object GradeParamsJson {

    fun toJsonObject(p: ColorGradeParams): JSONObject = JSONObject().apply {
        put("ev", p.exposureEv.toDouble())
        put("con", p.contrast.toDouble())
        put("hi", p.highlights.toDouble())
        put("sh", p.shadows.toDouble())
        put("wh", p.whites.toDouble())
        put("bl", p.blacks.toDouble())
        put("sat", p.saturation.toDouble())
        put("vib", p.vibrance.toDouble())
        put("warm", p.warmth.toDouble())
        put("tint", p.tint.toDouble())
        put("fade", p.fade.toDouble())
        put("cla", p.clarity.toDouble())
        put("shp", p.sharpness.toDouble())
        put("nr", p.noiseReduction.toDouble())
        put("vig", p.vignette.toDouble())
        put("grain", p.grain.toDouble())
        put("shtr", p.shadowTintR.toDouble())
        put("shtb", p.shadowTintB.toDouble())
        put("hitr", p.highlightTintR.toDouble())
        put("hitb", p.highlightTintB.toDouble())
        put("mono", p.monochrome)
    }

    fun toJson(p: ColorGradeParams): String = toJsonObject(p).toString()

    fun fromJsonObject(o: JSONObject): ColorGradeParams {
        fun f(key: String) = o.optDouble(key, 0.0).toFloat().let { if (it.isFinite()) it else 0f }
        return ColorGradeParams(
            exposureEv = f("ev"), contrast = f("con"), highlights = f("hi"), shadows = f("sh"),
            whites = f("wh"), blacks = f("bl"), saturation = f("sat"), vibrance = f("vib"),
            warmth = f("warm"), tint = f("tint"), fade = f("fade"), clarity = f("cla"),
            sharpness = f("shp"), noiseReduction = f("nr"), vignette = f("vig"), grain = f("grain"),
            shadowTintR = f("shtr"), shadowTintB = f("shtb"),
            highlightTintR = f("hitr"), highlightTintB = f("hitb"),
            monochrome = o.optBoolean("mono", false)
        )
    }

    fun fromJson(json: String): ColorGradeParams = fromJsonObject(JSONObject(json))
}
