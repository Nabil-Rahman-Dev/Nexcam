package com.example.core.camera

import com.example.core.imaging.ColorGradeParams

/** A one-tap colour filter for the viewfinder. Applied live to the preview (approximately) and exactly to the saved photo. */
data class CameraFilter(
    val id: String,
    val name: String,
    val category: String,
    val params: ColorGradeParams
)

/** 75 colour filters in six families. Every filter has distinct grading parameters. */
object NexCameraFilters {

    const val VIVID = "Vivid"
    const val NEON = "Neon"
    const val CINEMA = "Cinema"
    const val RETRO = "Retro"
    const val PASTEL = "Pastel"
    const val MOODY = "Moody"

    val categories: List<String> = listOf(VIVID, NEON, CINEMA, RETRO, PASTEL, MOODY)

    val all: List<CameraFilter> = build()

    fun find(id: String?): CameraFilter? = all.firstOrNull { it.id == id }
    fun inCategory(category: String): List<CameraFilter> = all.filter { it.category == category }

    private fun build(): List<CameraFilter> {
        val out = ArrayList<CameraFilter>(75)
        fun f(
            id: String, name: String, cat: String,
            ev: Float = 0f, con: Float = 0f, hi: Float = 0f, sh: Float = 0f, wh: Float = 0f, bl: Float = 0f,
            sat: Float = 0f, vib: Float = 0f, warm: Float = 0f, tint: Float = 0f, fade: Float = 0f,
            cla: Float = 0f, shp: Float = 0f, vig: Float = 0f, grain: Float = 0f,
            sR: Float = 0f, sB: Float = 0f, hR: Float = 0f, hB: Float = 0f, mono: Boolean = false
        ) {
            out += CameraFilter(
                id = "cf_$id", name = name, category = cat,
                params = ColorGradeParams(
                    exposureEv = ev, contrast = con, highlights = hi, shadows = sh, whites = wh, blacks = bl,
                    saturation = sat, vibrance = vib, warmth = warm, tint = tint, fade = fade,
                    clarity = cla, sharpness = shp, vignette = vig, grain = grain,
                    shadowTintR = sR, shadowTintB = sB, highlightTintR = hR, highlightTintB = hB,
                    monochrome = mono
                )
            )
        }

        // ---- Vivid (13) ----
        f("candy_pop", "Candy Pop", VIVID, sat = .45f, vib = .35f, con = .10f, warm = .08f, hR = .05f)
        f("tropical_punch", "Tropical Punch", VIVID, sat = .50f, vib = .30f, warm = .18f, tint = -.05f, con = .12f, sB = -.05f)
        f("electric_blue", "Electric Blue", VIVID, sat = .35f, vib = .25f, warm = -.28f, con = .14f, sB = .12f)
        f("sunset_blaze", "Sunset Blaze", VIVID, sat = .40f, warm = .40f, tint = .06f, con = .15f, hR = .12f, sB = .08f, vig = .15f)
        f("emerald_rush", "Emerald Rush", VIVID, sat = .38f, vib = .30f, tint = -.18f, warm = -.04f, con = .12f)
        f("ruby_glow", "Ruby Glow", VIVID, sat = .36f, tint = .15f, warm = .12f, con = .12f, sR = .06f, hR = .08f)
        f("mango_tango", "Mango Tango", VIVID, sat = .42f, warm = .32f, vib = .22f, con = .10f, ev = .08f)
        f("aqua_splash", "Aqua Splash", VIVID, sat = .34f, warm = -.20f, tint = -.10f, vib = .28f, con = .08f)
        f("bloom_burst", "Bloom Burst", VIVID, sat = .44f, vib = .40f, tint = .10f, con = .06f, cla = .15f)
        f("lime_zest", "Lime Zest", VIVID, sat = .40f, tint = -.25f, warm = .10f, vib = .20f, con = .10f)
        f("hyper_real", "Hyper Real", VIVID, sat = .30f, con = .26f, cla = .35f, shp = .40f, vib = .20f)
        f("fiesta", "Fiesta", VIVID, sat = .48f, warm = .22f, con = .14f, vib = .30f, hR = .06f, sB = -.04f)
        f("rainbow_pop", "Rainbow Pop", VIVID, sat = .55f, vib = .45f, con = .08f, ev = .05f)

        // ---- Neon (12) ----
        f("neon_tokyo", "Neon Tokyo", NEON, sat = .30f, con = .22f, sB = .22f, hR = .18f, warm = -.05f, tint = .10f, vig = .18f, ev = -.05f)
        f("cyberpunk", "Cyberpunk", NEON, sat = .35f, con = .25f, sB = .25f, sR = .10f, hR = .20f, warm = -.12f, tint = .14f, vig = .20f)
        f("synthwave", "Synthwave", NEON, sat = .32f, con = .20f, sB = .20f, sR = .15f, hR = .22f, hB = -.05f, tint = .18f, fade = .06f, grain = .10f)
        f("miami_vice", "Miami Vice", NEON, sat = .30f, warm = .05f, sB = .14f, hR = .20f, tint = .12f, con = .12f, fade = .05f)
        f("laser_grid", "Laser Grid", NEON, sat = .28f, con = .24f, sB = .18f, hB = .14f, warm = -.20f, tint = -.05f)
        f("vapor_dream", "Vapor Dream", NEON, sat = .22f, sB = .15f, hR = .15f, tint = .12f, fade = .14f, con = -.02f, ev = .08f)
        f("acid_pop", "Acid Pop", NEON, sat = .50f, tint = -.20f, warm = .12f, con = .18f, hR = -.05f, sB = .10f)
        f("hot_pink", "Hot Pink", NEON, sat = .30f, tint = .28f, warm = .08f, con = .10f, hR = .12f)
        f("violet_night", "Violet Night", NEON, sat = .25f, sB = .22f, sR = .08f, hB = .05f, con = .18f, ev = -.10f, vig = .20f, tint = .08f)
        f("blue_hour_neon", "Blue Hour Neon", NEON, sat = .22f, warm = -.30f, sB = .20f, hR = .08f, con = .16f, vig = .12f)
        f("orange_teal_pop", "Orange Teal Pop", NEON, sat = .28f, sR = -.12f, sB = .12f, hR = .14f, hB = -.10f, warm = .06f, con = .18f)
        f("glow_stick", "Glow Stick", NEON, sat = .45f, con = .22f, sB = .12f, vib = .30f, tint = -.12f, vig = .10f)

        // ---- Cinema (13) ----
        f("teal_orange", "Teal & Orange", CINEMA, sR = -.14f, sB = .12f, hR = .14f, hB = -.12f, con = .16f, sat = .10f)
        f("blockbuster", "Blockbuster", CINEMA, sR = -.10f, sB = .10f, hR = .10f, hB = -.08f, con = .22f, sat = .05f, cla = .20f, vig = .14f)
        f("noir_blue", "Noir Blue", CINEMA, sB = .12f, sR = -.05f, con = .24f, sat = -.18f, warm = -.12f, vig = .20f, grain = .08f, ev = -.08f)
        f("golden_epic", "Golden Epic", CINEMA, warm = .26f, hR = .12f, hB = -.10f, con = .16f, sat = .10f, vig = .14f, ev = .04f)
        f("dune", "Dune", CINEMA, warm = .34f, sat = -.08f, con = .14f, fade = .08f, hR = .10f, hB = -.12f, vig = .12f)
        f("arctic_drama", "Arctic Drama", CINEMA, warm = -.30f, sat = -.06f, con = .18f, hB = .10f, sB = .08f, vig = .12f)
        f("matrix_green", "Matrix Green", CINEMA, tint = -.30f, warm = -.06f, con = .20f, sat = -.05f, sR = -.08f, vig = .18f, grain = .06f)
        f("pastel_symmetry", "Pastel Symmetry", CINEMA, warm = .12f, sat = .10f, con = -.04f, fade = .08f, hR = .08f, tint = .06f, ev = .10f)
        f("sunset_western", "Sunset Western", CINEMA, warm = .30f, sat = .08f, fade = .06f, con = .12f, sB = .06f, hR = .10f, grain = .10f)
        f("scifi_chrome", "Sci-Fi Chrome", CINEMA, warm = -.14f, sat = -.10f, con = .26f, cla = .35f, sB = .08f, shp = .30f)
        f("moonlit", "Moonlit", CINEMA, warm = -.24f, ev = -.18f, con = .14f, sB = .18f, hB = .08f, sat = -.05f, vig = .22f)
        f("drama_amber", "Drama Amber", CINEMA, warm = .22f, con = .24f, sat = .04f, bl = -.10f, vig = .18f, hR = .08f)
        f("noir_colour", "Noir Colour", CINEMA, sat = -.25f, con = .28f, warm = .06f, vig = .22f, grain = .12f, bl = -.12f)

        // ---- Retro (13) ----
        f("kodak_gold", "Kodak Gold", RETRO, warm = .22f, sat = .12f, con = .10f, fade = .06f, grain = .12f, hR = .06f, sB = .04f)
        f("fuji_vivid", "Fuji Vivid", RETRO, sat = .38f, con = .18f, vib = .20f, warm = -.04f, tint = -.04f, grain = .06f)
        f("portra_soft", "Portra Soft", RETRO, warm = .10f, sat = -.04f, con = -.04f, fade = .08f, sh = .12f, grain = .08f, hR = .04f)
        f("ektachrome", "Ektachrome", RETRO, sat = .22f, warm = -.10f, con = .14f, grain = .08f, sB = .04f)
        f("polaroid", "Polaroid", RETRO, warm = .16f, fade = .14f, con = -.06f, sat = .06f, vig = .18f, grain = .14f, hR = .06f, sB = .06f)
        f("sunburn_70s", "70s Sunburn", RETRO, warm = .36f, sat = .14f, fade = .12f, con = .04f, grain = .16f, vig = .16f, hR = .12f)
        f("vhs_80s", "80s VHS", RETRO, sat = .12f, warm = -.04f, tint = .08f, fade = .10f, grain = .22f, con = -.04f, sB = .08f, hR = .08f)
        f("cross_process", "Cross Process", RETRO, sat = .25f, con = .22f, warm = .10f, tint = -.12f, sB = .18f, hR = .14f, hB = -.14f)
        f("lomo", "Lomo", RETRO, sat = .30f, con = .26f, vig = .35f, grain = .10f, warm = .08f, tint = -.04f)
        f("cinestill_tungsten", "Tungsten 800", RETRO, warm = -.10f, sB = .12f, hR = .14f, sat = .10f, con = .12f, fade = .04f, grain = .14f)
        f("faded_postcard", "Faded Postcard", RETRO, fade = .22f, sat = -.08f, warm = .12f, con = -.10f, grain = .08f)
        f("sepia_memory", "Sepia Memory", RETRO, warm = .45f, sat = -.35f, fade = .10f, con = .08f, grain = .10f, vig = .20f)
        f("disposable_cam", "Disposable Cam", RETRO, sat = .14f, con = .18f, warm = .08f, vig = .22f, grain = .22f, ev = .06f, hR = .04f)

        // ---- Pastel (12) ----
        f("cotton_candy", "Cotton Candy", PASTEL, ev = .12f, sat = .08f, fade = .14f, tint = .14f, warm = -.02f, con = -.10f, hR = .06f, sB = .06f)
        f("peach_cream", "Peach Cream", PASTEL, ev = .10f, warm = .18f, tint = .06f, fade = .12f, con = -.08f, sat = .04f, sh = .12f)
        f("mint_breeze", "Mint Breeze", PASTEL, ev = .10f, tint = -.12f, warm = -.10f, fade = .12f, con = -.08f, sat = .02f)
        f("lavender_haze", "Lavender Haze", PASTEL, ev = .08f, tint = .12f, warm = -.12f, fade = .14f, con = -.08f, sB = .06f, hR = .04f)
        f("baby_blue", "Baby Blue", PASTEL, ev = .12f, warm = -.22f, fade = .12f, con = -.08f, sat = -.02f)
        f("rose_quartz", "Rose Quartz", PASTEL, ev = .10f, tint = .16f, warm = .06f, fade = .12f, con = -.06f, hR = .06f)
        f("lemon_sorbet", "Lemon Sorbet", PASTEL, ev = .14f, warm = .18f, tint = -.08f, fade = .10f, con = -.04f, sat = .05f)
        f("sakura", "Sakura", PASTEL, ev = .12f, tint = .12f, warm = .08f, fade = .14f, con = -.10f, sh = .10f, hR = .05f)
        f("dreamy_glow", "Dreamy Glow", PASTEL, fade = .10f, con = -.12f, sat = .06f, warm = .06f, sh = .15f, wh = .10f)
        f("angel_light", "Angel Light", PASTEL, ev = .22f, con = -.14f, fade = .10f, warm = .04f, hi = -.10f, sat = -.02f)
        f("soft_matcha", "Soft Matcha", PASTEL, ev = .06f, tint = -.14f, warm = .04f, fade = .12f, con = -.06f, sat = -.04f)
        f("opal", "Opal", PASTEL, ev = .10f, tint = .04f, warm = -.06f, fade = .14f, con = -.08f, sB = .05f, hR = .05f, hB = .03f)

        // ---- Moody (12) ----
        f("midnight", "Midnight", MOODY, ev = -.20f, warm = -.18f, con = .22f, sat = -.12f, sB = .14f, vig = .26f)
        f("dark_forest", "Dark Forest", MOODY, ev = -.14f, tint = -.20f, warm = -.04f, con = .22f, sat = .05f, vig = .24f, sh = -.10f)
        f("smoky_amber", "Smoky Amber", MOODY, ev = -.12f, warm = .22f, con = .24f, sat = -.06f, vig = .22f, bl = -.08f)
        f("rainy_day", "Rainy Day", MOODY, warm = -.20f, sat = -.18f, con = .12f, fade = .08f, ev = -.06f, sB = .06f)
        f("crimson_dusk", "Crimson Dusk", MOODY, ev = -.10f, warm = .12f, tint = .10f, con = .22f, sat = .12f, sR = .08f, vig = .22f)
        f("steel_blue", "Steel Blue", MOODY, warm = -.26f, sat = -.22f, con = .20f, cla = .20f, vig = .14f)
        f("classic_bw", "Classic B&W", MOODY, mono = true, con = .18f, shp = .25f, grain = .06f)
        f("high_key_mono", "High-Key Mono", MOODY, mono = true, ev = .22f, con = -.04f, fade = .04f, sh = .20f)
        f("deep_noir_bw", "Deep Noir B&W", MOODY, mono = true, con = .38f, bl = -.20f, ev = -.10f, vig = .26f, grain = .14f)
        f("silver_grain", "Silver Grain", MOODY, mono = true, con = .14f, grain = .28f, fade = .06f, shp = .20f)
        f("cool_mono", "Cool Mono", MOODY, sat = -.85f, warm = -.20f, con = .20f, vig = .14f, grain = .08f)
        f("warm_mono", "Warm Mono", MOODY, sat = -.85f, warm = .30f, con = .18f, vig = .14f, grain = .08f)

        return out
    }
}
