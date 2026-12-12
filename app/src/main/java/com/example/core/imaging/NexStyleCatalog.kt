package com.example.core.imaging

object NexStyleCatalog {

    val categories: List<String> = listOf(
        "All", "Natural", "Cinematic", "DSLR-inspired", "Film", "Vintage", "Retro",
        "Moody", "Portrait", "Landscape", "Street", "Travel", "Food", "Night",
        "Black and White", "Warm", "Cool", "Golden", "Soft", "Dramatic",
        "Minimal", "Wedding", "Fashion", "Product", "Social Media", "Creative"
    )

    val allPresets: List<NexPresetDefinition> = buildPresets()

    private fun buildPresets(): List<NexPresetDefinition> {
        val list = mutableListOf<NexPresetDefinition>()
        fun add(
            id: String,
            name: String,
            cat: String,
            desc: String,
            ev: Float = 0f,
            con: Float = 0f,
            hi: Float = 0f,
            sh: Float = 0f,
            wh: Float = 0f,
            bl: Float = 0f,
            sat: Float = 0f,
            vib: Float = 0f,
            warm: Float = 0f,
            tint: Float = 0f,
            fade: Float = 0f,
            clarity: Float = 0f,
            sharp: Float = 0f,
            nr: Float = 0f,
            vig: Float = 0f,
            grain: Float = 0f,
            sR: Float = 0f,
            sB: Float = 0f,
            hR: Float = 0f,
            hB: Float = 0f,
            bw: Boolean = false
        ) {
            list += NexPresetDefinition(
                id = id,
                name = name,
                category = cat,
                description = desc,
                params = ColorGradeParams(
                    exposureEv = ev, contrast = con, highlights = hi, shadows = sh,
                    whites = wh, blacks = bl, saturation = sat, vibrance = vib,
                    warmth = warm, tint = tint, fade = fade, clarity = clarity,
                    sharpness = sharp, noiseReduction = nr, vignette = vig, grain = grain,
                    shadowTintR = sR, shadowTintB = sB, highlightTintR = hR, highlightTintB = hB,
                    monochrome = bw
                )
            )
        }

        // Natural (5)
        add("nat_true", "True Glass", "Natural", "Neutral reference with clean micro-contrast", con = 0.08f, sharp = 0.15f)
        add("nat_daylight", "Crisp Daylight", "Natural", "Balanced highlights and pure whites", hi = -0.15f, sh = 0.12f, vib = 0.10f)
        add("nat_soft_tone", "Soft Neutral", "Natural", "Gentle roll-off preserving skin accuracy", con = -0.06f, sh = 0.18f)
        add("nat_vivid", "Pure Vivid", "Natural", "Clean vibrance lift without oversaturation", vib = 0.25f, clarity = 0.12f)
        add("nat_balanced", "Dynamic Balance", "Natural", "HDR shadow/highlight recovery", hi = -0.25f, sh = 0.25f, sharp = 0.1f)

        // Cinematic (5)
        add("cin_teal_orange", "Teal & Amber", "Cinematic", "Classic cinema split-tone highlights & shadows", con = 0.22f, sB = 0.22f, hR = 0.20f, vig = 0.25f)
        add("cin_anamorphic", "Anamorphic Blue", "Cinematic", "Cool blue shadow bias and crisp contrast", con = 0.25f, warm = -0.15f, sB = 0.25f, vig = 0.30f)
        add("cin_blockbuster", "Blockbuster Slate", "Cinematic", "Deep blacks and muted midtone saturation", con = 0.28f, bl = -0.2f, sat = -0.15f, sB = 0.15f)
        add("cin_noir_color", "Neo Noir", "Cinematic", "High contrast dark shadows with cyan highlights", con = 0.35f, sh = -0.25f, hB = 0.18f, vig = 0.4f)
        add("cin_dune", "Solar Cinema", "Cinematic", "Warm desert amber highlights and lifted fade", warm = 0.28f, fade = 0.18f, con = 0.15f, hR = 0.22f)

        // DSLR-inspired (4)
        add("dslr_prime", "50mm Prime", "DSLR-inspired", "Rich optical contrast and crisp micro-edge", con = 0.16f, clarity = 0.22f, sharp = 0.28f, vig = 0.14f)
        add("dslr_ff", "Full Frame Neutral", "DSLR-inspired", "Wide latitude highlight protection", hi = -0.3f, sh = 0.22f, sat = 0.05f)
        add("dslr_pro_raw", "Studio Raw Base", "DSLR-inspired", "Flat contrast ready for subtle tone", con = -0.12f, sh = 0.30f, sharp = 0.20f)
        add("dslr_tele", "Telephoto Punch", "DSLR-inspired", "Atmospheric haze cut and clarity boost", con = 0.22f, clarity = 0.30f, sat = 0.12f)

        // Film (5)
        add("film_portra", "Portra Warmth", "Film", "Natural skin tones with warm highlight bloom", warm = 0.18f, sh = 0.20f, fade = 0.10f, grain = 0.18f)
        add("film_kodak_gold", "Gold 200", "Film", "Sunny golden mids and organic grain", warm = 0.26f, sat = 0.12f, grain = 0.22f, hR = 0.15f)
        add("film_velvia", "Velvia Slide", "Film", "Deep saturated landscape slide film", con = 0.26f, sat = 0.32f, bl = -0.15f)
        add("film_cinestill", "Tungsten 800T", "Film", "Cool tungsten night film aesthetic", warm = -0.32f, tint = 0.10f, con = 0.18f, grain = 0.25f)
        add("film_ektar", "Ektar Vivid", "Film", "Fine grain and punchy primary colors", con = 0.20f, vib = 0.28f, grain = 0.10f)

        // Vintage (4)
        add("vin_1974", "1974 Fade", "Vintage", "Lifted matte shadows and warm yellow cast", fade = 0.30f, warm = 0.22f, sat = -0.18f, grain = 0.28f)
        add("vin_polaroid", "Instant Cream", "Vintage", "Soft creamy highlights and cool shadow fade", fade = 0.25f, sB = 0.14f, hR = 0.14f, con = -0.10f)
        add("vin_sepia", "Archival Sepia", "Vintage", "Classic warm monochrome print", bw = true, warm = 0.35f, fade = 0.15f, vig = 0.25f)
        add("vin_attic", "Heirloom", "Vintage", "Muted greens and gentle vignette", sat = -0.25f, warm = 0.15f, vig = 0.35f, grain = 0.24f)

        // Retro (4)
        add("ret_80s", "1986 VHS", "Retro", "Magenta tint, lifted blacks, nostalgic grain", tint = 0.22f, fade = 0.22f, grain = 0.32f, sat = 0.14f)
        add("ret_arcade", "Neon Synth", "Retro", "Electric violet shadows and high contrast", con = 0.28f, tint = 0.30f, sB = 0.24f, vib = 0.30f)
        add("ret_kodachrome", "Koda 64", "Retro", "Rich reds and crisp midtone punch", con = 0.24f, hR = 0.18f, warm = 0.12f, grain = 0.16f)
        add("ret_camcorder", "Camcorder 98", "Retro", "Cool daylight cast and soft edge", warm = -0.14f, fade = 0.18f, grain = 0.25f)

        // Moody (4)
        add("mood_slate", "Rainy Slate", "Moody", "Desaturated greens and deep cool shadows", sat = -0.32f, con = 0.18f, sB = 0.16f, vig = 0.28f)
        add("mood_forest", "Nordic Pine", "Moody", "Dark matte shadows and earthy contrast", bl = -0.22f, fade = 0.14f, sat = -0.22f, warm = -0.08f)
        add("mood_obsidian", "Obsidian", "Moody", "Crushed blacks and dramatic vignette", con = 0.32f, bl = -0.35f, vig = 0.45f, sat = -0.20f)
        add("mood_storm", "Storm Front", "Moody", "Heavy clarity and moody cool midtones", clarity = 0.35f, warm = -0.20f, sat = -0.25f)

        // Portrait (5)
        add("por_skin", "True Skin", "Portrait", "Warm balanced skin tones and gentle contrast", warm = 0.08f, sh = 0.18f, clarity = -0.05f, nr = 0.18f)
        add("por_studio", "Studio Key", "Portrait", "Clean luminous highlights and subtle sharpness", ev = 0.15f, con = 0.12f, sharp = 0.22f)
        add("por_editorial", "Editorial Matte", "Portrait", "Soft matte blacks and warm highlights", fade = 0.16f, warm = 0.12f, sat = -0.10f)
        add("por_glow", "Soft Glow", "Portrait", "Luminous lift and denoised smooth skin", ev = 0.20f, nr = 0.30f, con = -0.08f)
        add("por_bronze", "Golden Skin", "Portrait", "Sun-kissed warmth and rich midtones", warm = 0.22f, vib = 0.15f, sh = 0.12f)

        // Landscape (4)
        add("lan_alpine", "Alpine Crisp", "Landscape", "Blue sky depth and sharp rock texture", clarity = 0.28f, sharp = 0.26f, warm = -0.10f, vib = 0.20f)
        add("lan_emerald", "Lush Valley", "Landscape", "Vibrant foliage and shadow detail", sh = 0.28f, vib = 0.28f, hi = -0.20f)
        add("lan_coastal", "Coastal Breeze", "Landscape", "Airy bright whites and cyan water lift", ev = 0.12f, warm = -0.12f, vib = 0.18f)
        add("lan_canyon", "Red Rock", "Landscape", "Warm terracotta contrast and crisp horizon", warm = 0.22f, con = 0.22f, clarity = 0.25f)

        // Street (4)
        add("str_grit", "Asphalt Grit", "Street", "Punchy clarity and deep street shadows", clarity = 0.38f, con = 0.26f, sat = -0.18f, vig = 0.22f)
        add("str_tokyo", "Midnight Rain", "Street", "Cool neon blues and high shadow contrast", warm = -0.22f, sB = 0.22f, con = 0.24f)
        add("str_chrome", "Urban Chrome", "Street", "Metallic contrast and restrained saturation", sat = -0.28f, clarity = 0.30f, sharp = 0.25f)
        add("str_crosswalk", "Crosswalk 400", "Street", "Documentary grain and fast punch", con = 0.20f, grain = 0.22f, fade = 0.08f)

        // Travel (4)
        add("trv_wander", "Wanderlust", "Travel", "Bright airy highlights and warm mids", ev = 0.15f, warm = 0.14f, vib = 0.20f)
        add("trv_med", "Mediterranean", "Travel", "Sunlit stone and deep sea blues", warm = 0.12f, vib = 0.25f, hi = -0.18f)
        add("trv_kyoto", "Quiet Temple", "Travel", "Calm muted greens and gentle fade", fade = 0.14f, sat = -0.12f, warm = 0.08f)
        add("trv_sahara", "Dune Amber", "Travel", "Warm sand tones and crisp shadow detail", warm = 0.28f, sh = 0.20f, con = 0.15f)

        // Food (4)
        add("food_bistro", "Warm Bistro", "Food", "Appetizing warm highlights and crisp texture", warm = 0.20f, sharp = 0.28f, vib = 0.18f)
        add("food_fresh", "Fresh Harvest", "Food", "Clean daylight whites and vibrant greens", ev = 0.18f, vib = 0.28f, clarity = 0.18f)
        add("food_espresso", "Dark Roast", "Food", "Rich moody shadows for coffee and pastry", con = 0.24f, bl = -0.18f, warm = 0.16f, vig = 0.28f)
        add("food_bakery", "Golden Crust", "Food", "Soft warm glow and lifted shadows", warm = 0.24f, sh = 0.22f, ev = 0.10f)

        // Night (4)
        add("ngt_clean", "Clean Night", "Night", "Denoised shadows with balanced highlights", nr = 0.42f, sh = 0.28f, hi = -0.25f)
        add("ngt_neon", "Cyber Neon", "Night", "Cool violet/blue night pop", warm = -0.24f, tint = 0.22f, vib = 0.32f, nr = 0.28f)
        add("ngt_sodium", "City Amber", "Night", "Tames yellow streetlights to balanced tone", warm = -0.18f, con = 0.18f, nr = 0.32f)
        add("ngt_starry", "Deep Astro", "Night", "Crisp stars with deep noise-cleaned sky", bl = -0.20f, nr = 0.45f, sharp = 0.24f)

        // Black and White (5)
        add("bw_silver", "Silver Gelatin", "Black and White", "Classic darkroom monochrome contrast", bw = true, con = 0.28f, grain = 0.16f)
        add("bw_leica", "Monochrom High", "Black and White", "Deep blacks and razor sharp texture", bw = true, con = 0.38f, clarity = 0.30f, sharp = 0.25f)
        add("bw_soft", "Matte Mono", "Black and White", "Lifted matte charcoal tones", bw = true, fade = 0.25f, con = 0.08f)
        add("bw_ir", "Infrared Sky", "Black and White", "Dramatic dark tonal contrast", bw = true, con = 0.42f, vig = 0.35f)
        add("bw_street", "Tri-X 400", "Black and White", "Gritty classic documentary grain", bw = true, con = 0.30f, grain = 0.35f)

        // Warm (4)
        add("wrm_amber", "Amber Glow", "Warm", "Rich golden warmth across midtones", warm = 0.32f, ev = 0.08f)
        add("wrm_honey", "Honey Light", "Warm", "Soft sunlit warmth and gentle contrast", warm = 0.26f, sh = 0.16f, fade = 0.10f)
        add("wrm_terra", "Terracotta", "Warm", "Earthy warm reds and muted blues", warm = 0.30f, hR = 0.18f, sat = 0.08f)
        add("wrm_campfire", "Ember", "Warm", "Cozy warm shadows and vignette", warm = 0.35f, vig = 0.30f, con = 0.15f)

        // Cool (4)
        add("cool_ice", "Arctic Blue", "Cool", "Crisp icy white balance and bright highlights", warm = -0.30f, wh = 0.18f, con = 0.12f)
        add("cool_cobalt", "Cobalt Mist", "Cool", "Deep cool shadows and clean contrast", warm = -0.24f, sB = 0.20f, fade = 0.10f)
        add("cool_steel", "Steel Gray", "Cool", "Cool desaturated architectural tone", warm = -0.22f, sat = -0.24f, clarity = 0.22f)
        add("cool_ocean", "Deep Tide", "Cool", "Cyan-tinted shadows and crisp contrast", warm = -0.26f, sB = 0.18f, vib = 0.16f)

        // Golden (4)
        add("gld_sunset", "Sunset Peak", "Golden", "Warm sunset radiance and soft contrast", warm = 0.38f, hR = 0.22f, sh = 0.18f)
        add("gld_brass", "Liquid Gold", "Golden", "Rich metallic highlights and deep blacks", warm = 0.30f, con = 0.22f, bl = -0.15f)
        add("gld_meadow", "Sunlit Meadow", "Golden", "Airy golden haze and lifted shadows", ev = 0.16f, warm = 0.28f, fade = 0.16f)
        add("gld_saffron", "Saffron", "Golden", "Vibrant golden warmth for festive scenes", warm = 0.32f, vib = 0.26f)

        // Soft (4)
        add("sft_pastel", "Pastel Air", "Soft", "Bright airy lift with low contrast", ev = 0.22f, con = -0.18f, fade = 0.18f, sat = -0.10f)
        add("sft_cloud", "Cloud Nine", "Soft", "Dreamy soft shadows and clean whites", sh = 0.30f, con = -0.14f, nr = 0.20f)
        add("sft_blossom", "Petal Soft", "Soft", "Gentle pink/warm tint and smooth tones", tint = 0.14f, warm = 0.10f, con = -0.12f)
        add("sft_silk", "Silk Matte", "Soft", "Low-clarity smooth tonal gradient", clarity = -0.15f, fade = 0.15f, nr = 0.22f)

        // Dramatic (4)
        add("drm_thunder", "Thunderhead", "Dramatic", "Maximum clarity and dark vignette", clarity = 0.48f, con = 0.35f, vig = 0.42f)
        add("drm_opera", "Grand Stage", "Dramatic", "Deep crushed shadows and spotlight center", bl = -0.32f, con = 0.32f, vig = 0.48f)
        add("drm_iron", "Ironworks", "Dramatic", "Cold high-contrast metallic edge", warm = -0.18f, sat = -0.32f, clarity = 0.42f, con = 0.30f)
        add("drm_ember", "Crimson Peak", "Dramatic", "Warm highlight punch with dark vignette", hR = 0.22f, con = 0.30f, vig = 0.38f)

        // Minimal (4)
        add("min_white", "Gallery White", "Minimal", "Clean bright whites and neutral gray", ev = 0.20f, sat = -0.22f, wh = 0.22f)
        add("min_scandi", "Scandi Calm", "Minimal", "Cool clean neutrality and soft blacks", warm = -0.10f, sat = -0.26f, fade = 0.14f)
        add("min_stone", "Warm Limestone", "Minimal", "Subtle warm neutrality for interiors", warm = 0.10f, sat = -0.18f, con = 0.06f)
        add("min_mono", "Pure Minimal", "Minimal", "Restrained contrast and clean sharpening", sat = -0.30f, sharp = 0.18f)

        // Wedding (4)
        add("wed_ivory", "Ivory Lace", "Wedding", "Luminous whites and flattering warm skin", ev = 0.18f, warm = 0.10f, sh = 0.24f, hi = -0.15f)
        add("wed_champagne", "Champagne Toast", "Wedding", "Warm golden elegance with soft matte", warm = 0.18f, fade = 0.12f, vib = 0.10f)
        add("wed_classic", "Timeless Vows", "Wedding", "Clean natural color fidelity and soft contrast", con = 0.08f, sh = 0.18f, nr = 0.15f)
        add("wed_fineart", "Fine Art Film", "Wedding", "Airy medium-format film look", ev = 0.22f, fade = 0.16f, sat = -0.10f, grain = 0.10f)

        // Fashion (4)
        add("fsh_runway", "Runway Crisp", "Fashion", "High micro-contrast and true fabric color", con = 0.24f, sharp = 0.30f, vib = 0.12f)
        add("fsh_vogue", "Magazine Gloss", "Fashion", "Deep blacks, bright highlights, clean skin", bl = -0.20f, wh = 0.18f, con = 0.22f)
        add("fsh_paris", "Parisian Mute", "Fashion", "Sophisticated muted tones and matte finish", sat = -0.22f, fade = 0.18f, warm = 0.06f)
        add("fsh_chrome", "Chrome Studio", "Fashion", "Cool editorial precision", warm = -0.15f, con = 0.26f, clarity = 0.22f)

        // Product (4)
        add("prd_clean", "Commercial Clean", "Product", "Neutral white balance and crisp detail", sharp = 0.32f, wh = 0.16f, con = 0.14f)
        add("prd_lux", "Luxury Dark", "Product", "Deep contrast and rich specular punch", bl = -0.25f, con = 0.26f, vig = 0.22f, sharp = 0.28f)
        add("prd_tech", "Tech Matte", "Product", "Cool neutral precision for gadgets", warm = -0.12f, clarity = 0.28f, sharp = 0.30f)
        add("prd_craft", "Artisan Warm", "Product", "Organic warm tones for handmade goods", warm = 0.16f, sh = 0.15f, sharp = 0.20f)

        // Social Media (4)
        add("soc_pop", "Feed Pop", "Social Media", "Punchy brightness and lively vibrance", ev = 0.14f, vib = 0.32f, con = 0.16f, sharp = 0.20f)
        add("soc_aesthetic", "Soft Aesthetic", "Social Media", "Warm lifted shadows and low contrast", fade = 0.20f, warm = 0.16f, con = -0.08f)
        add("soc_story", "Story Crisp", "Social Media", "Balanced HDR look for mobile screens", hi = -0.22f, sh = 0.22f, vib = 0.22f)
        add("soc_lifestyle", "Weekend Brunch", "Social Media", "Bright warm tones with clean whites", ev = 0.18f, warm = 0.14f, wh = 0.12f)

        // Creative (5)
        add("crt_prism", "NexPrism", "Creative", "Electric blue shadows + violet highlights", sB = 0.28f, hR = 0.18f, hB = 0.24f, con = 0.22f)
        add("crt_cyber", "Violet Shift", "Creative", "Bold magenta/violet creative grade", tint = 0.34f, sB = 0.24f, vib = 0.28f)
        add("crt_bleach", "Bleach Bypass", "Creative", "Silver-retained harsh contrast & low sat", con = 0.42f, sat = -0.48f, clarity = 0.35f)
        add("crt_cross", "Cross Process", "Creative", "Experimental green/amber shadow-highlight shift", tint = -0.18f, sB = 0.20f, hR = 0.22f, con = 0.25f)
        add("crt_dream", "Lucid Vapor", "Creative", "Soft glow with cool cyan highlights", fade = 0.22f, hB = 0.24f, warm = -0.16f, nr = 0.25f)

        return list
    }
}
