package com.example.core.imaging

object NexTemplateCatalog {

    val categories: List<String> = listOf(
        "All", "Portrait", "Wedding", "Travel", "Nature", "Landscape",
        "Product", "Social Media", "Profile", "Cinematic", "Fashion",
        "Food", "Business", "Minimal", "Collage", "Creative Frames"
    )

    val allTemplates: List<NexTemplateDefinition> = listOf(
        // Portrait (4)
        NexTemplateDefinition("tpl_por_atelier", "Atelier Frame", "Portrait", "Clean dark gallery mat with Playfair serif title.", TemplateEditState("ATELIER PORTRAIT", "Natural Light · 50mm Prime", "Playfair Display", 0xFF3B82F6, 0xFF0A0D16, 18f, 12f, true, "4:5"), 1, "Atelier"),
        NexTemplateDefinition("tpl_por_glass", "Liquid Glass Card", "Portrait", "Translucent electric blue trim with Space Grotesk.", TemplateEditState("NEX PORTRAIT", "Captured on NexCam", "Space Grotesk", 0xFF60A5FA, 0xFF0E1424, 14f, 24f, true, "4:5"), 1, "Liquid Glass"),
        NexTemplateDefinition("tpl_por_studio", "Studio Proof", "Portrait", "Technical contact-sheet frame with monospace EXIF.", TemplateEditState("PROOF #014", "ISO 100 · f/1.8 · 1/250s", "JetBrains Mono", 0xFF8B5CF6, 0xFF07090F, 12f, 6f, true, "3:4"), 1, "Contact Sheet"),
        NexTemplateDefinition("tpl_por_soft", "Soft Editorial", "Portrait", "Warm dark charcoal mat for portraits.", TemplateEditState("QUIET HOURS", "Portrait Series", "Playfair Display", 0xFFF59E0B, 0xFF161412, 20f, 16f, true, "4:5"), 1, "Editorial"),

        // Wedding (4)
        NexTemplateDefinition("tpl_wed_vows", "Timeless Vows", "Wedding", "Ivory & gold accent wedding keepsake.", TemplateEditState("FOREVER & ALWAYS", "Captured with Natural Color", "Playfair Display", 0xFFD4AF37, 0xFF141210, 22f, 10f, true, "4:5"), 1, "Fine Art"),
        NexTemplateDefinition("tpl_wed_save", "Save The Date", "Wedding", "Ceremony invitation-inspired typography layout.", TemplateEditState("SAVE THE DATE", "Autumn Ceremony · 2026", "Playfair Display", 0xFFE2C792, 0xFF1C1917, 18f, 14f, false, "4:5"), 1, "Invitation"),
        NexTemplateDefinition("tpl_wed_film", "Medium Format", "Wedding", "Soft film border with generous bottom margin.", TemplateEditState("THE RECEPTION", "35mm Film Simulation", "Playfair Display", 0xFFCBD5E1, 0xFF0F172A, 24f, 4f, true, "3:4"), 1, "Film Border"),
        NexTemplateDefinition("tpl_wed_modern", "Modern Couple", "Wedding", "Sleek sans-serif modern wedding poster.", TemplateEditState("CHAPTER ONE", "NexBrand Wedding Collection", "Plus Jakarta Sans", 0xFFA78BFA, 0xFF0B0F19, 16f, 20f, true, "1:1"), 1, "Modern"),

        // Travel (4)
        NexTemplateDefinition("tpl_trv_journal", "Field Journal", "Travel", "Expedition diary layout with coordinate-style footer.", TemplateEditState("NORTHERN PASS", "Field Journal · Day 04", "Space Grotesk", 0xFF06B6D4, 0xFF09111B, 14f, 16f, true, "4:5"), 1, "Expedition"),
        NexTemplateDefinition("tpl_trv_postcard", "Modern Postcard", "Travel", "Clean border and bold travel headline.", TemplateEditState("POSTCARD FROM KYOTO", "Early Morning Walk", "Playfair Display", 0xFFF59E0B, 0xFF13151C, 18f, 12f, true, "3:4"), 1, "Postcard"),
        NexTemplateDefinition("tpl_trv_boarding", "Transit Pass", "Travel", "Monospace travel log for city exploration.", TemplateEditState("DEPARTURE · 06:40", "Terminal Notes", "JetBrains Mono", 0xFF3B82F6, 0xFF080C14, 12f, 18f, true, "9:16"), 1, "Transit"),
        NexTemplateDefinition("tpl_trv_horizon", "Wide Horizon", "Travel", "Widescreen 16:9 travel cinema frame.", TemplateEditState("COASTLINE", "Wide Angle · NexCam", "Space Grotesk", 0xFF60A5FA, 0xFF07090F, 10f, 8f, true, "16:9"), 1, "Widescreen"),

        // Nature (3)
        NexTemplateDefinition("tpl_nat_botanical", "Botanical Plate", "Nature", "Museum specimen layout for flora & macro.", TemplateEditState("FLORA SPECIMEN", "Macro Study · Natural Light", "Playfair Display", 0xFF10B981, 0xFF091410, 18f, 10f, true, "3:4"), 1, "Botanical"),
        NexTemplateDefinition("tpl_nat_wild", "Wildlife Field", "Nature", "High-contrast frame for telephoto wildlife shots.", TemplateEditState("INTO THE WILD", "Telephoto Hybrid Capture", "Space Grotesk", 0xFF34D399, 0xFF070D0B, 14f, 14f, true, "4:5"), 1, "Wildlife"),
        NexTemplateDefinition("tpl_nat_forest", "Canopy Quiet", "Nature", "Deep forest charcoal border.", TemplateEditState("FOREST CANOPY", "Ambient Light", "Plus Jakarta Sans", 0xFF10B981, 0xFF0B1210, 20f, 18f, true, "1:1"), 1, "Organic"),

        // Landscape (3)
        NexTemplateDefinition("tpl_lan_pano", "Vista Print", "Landscape", "Gallery exhibition frame for mountain & sea vistas.", TemplateEditState("ALPINE VISTA", "Golden Hour · Horizon Locked", "Playfair Display", 0xFF3B82F6, 0xFF07090F, 22f, 6f, true, "16:9"), 1, "Exhibition"),
        NexTemplateDefinition("tpl_lan_atlas", "Atlas Series", "Landscape", "Bold geographic print layout.", TemplateEditState("HIGHLAND RIDGE", "Computational HDR Merge", "Space Grotesk", 0xFF06B6D4, 0xFF0B111E, 16f, 12f, true, "4:5"), 1, "Atlas"),
        NexTemplateDefinition("tpl_lan_mono", "Monolith", "Landscape", "Stark monochrome architecture & landscape plate.", TemplateEditState("MONOLITH", "Black & White Study", "Space Grotesk", 0xFF94A3B8, 0xFF050507, 20f, 0f, true, "3:4"), 1, "Monolith"),

        // Product (3)
        NexTemplateDefinition("tpl_prd_launch", "Product Drop", "Product", "Clean commercial showcase with bold badge.", TemplateEditState("SERIES ZERO", "Studio Precision · NexCam", "Space Grotesk", 0xFF3B82F6, 0xFF0C101B, 14f, 20f, true, "1:1"), 1, "Showcase"),
        NexTemplateDefinition("tpl_prd_spec", "Hardware Spec", "Product", "Technical product card with JetBrains Mono.", TemplateEditState("SPECIFICATION", "Crafted Detail · Macro", "JetBrains Mono", 0xFF06B6D4, 0xFF090D16, 12f, 12f, true, "4:5"), 1, "Tech Spec"),
        NexTemplateDefinition("tpl_prd_artisan", "Artisan Catalog", "Product", "Editorial catalog plate for craft & studio goods.", TemplateEditState("HANDCRAFTED", "Edition 2026", "Playfair Display", 0xFFF59E0B, 0xFF15120F, 18f, 14f, true, "4:5"), 1, "Catalog"),

        // Social Media (4)
        NexTemplateDefinition("tpl_soc_story", "Story Spotlight", "Social Media", "9:16 vertical story layout with glass footer.", TemplateEditState("TODAY'S FRAME", "Shot with NexCam", "Space Grotesk", 0xFF8B5CF6, 0xFF0A0E1A, 12f, 24f, true, "9:16"), 1, "Story 9:16"),
        NexTemplateDefinition("tpl_soc_carousel", "Carousel Cover", "Social Media", "Square 1:1 feed cover with crisp border.", TemplateEditState("BEHIND THE LENS", "Swipe for details →", "Plus Jakarta Sans", 0xFF3B82F6, 0xFF0E1320, 14f, 18f, true, "1:1"), 1, "Feed 1:1"),
        NexTemplateDefinition("tpl_soc_reel", "Reel Poster", "Social Media", "Vertical high-contrast cover frame.", TemplateEditState("CAPTURED LIVE", "4K Cinema Grade", "Space Grotesk", 0xFF06B6D4, 0xFF07090F, 10f, 20f, true, "9:16"), 1, "Reel Cover"),
        NexTemplateDefinition("tpl_soc_photo_dump", "Curated Dump", "Social Media", "4:5 vertical feed aesthetic.", TemplateEditState("RECENTLY", "Weekend Light", "Playfair Display", 0xFFA78BFA, 0xFF111522, 16f, 16f, true, "4:5"), 1, "Curated"),

        // Profile (3)
        NexTemplateDefinition("tpl_prf_creator", "Creator Badge", "Profile", "1:1 rounded portrait avatar frame.", TemplateEditState("NABIL RAHMAN", "Visual Creator · NexBrand", "Space Grotesk", 0xFF3B82F6, 0xFF0A0E1A, 16f, 40f, true, "1:1"), 1, "Avatar"),
        NexTemplateDefinition("tpl_prf_pro", "Photographer ID", "Profile", "Studio press pass aesthetic.", TemplateEditState("PRESS / CREATOR", "Verified Local Capture", "JetBrains Mono", 0xFF10B981, 0xFF080D14, 14f, 16f, true, "1:1"), 1, "Press ID"),
        NexTemplateDefinition("tpl_prf_minimal", "Clean Bio Card", "Profile", "Minimalist profile header frame.", TemplateEditState("PORTFOLIO", "Light & Geometry", "Plus Jakarta Sans", 0xFF60A5FA, 0xFF0F1420, 18f, 28f, false, "1:1"), 1, "Bio Card"),

        // Cinematic (4)
        NexTemplateDefinition("tpl_cin_scope", "2.39 Letterbox", "Cinematic", "Widescreen cinema still with film title typography.", TemplateEditState("UNTITLED SCENE", "Shot on NexCam Cinema", "Space Grotesk", 0xFF3B82F6, 0xFF040508, 12f, 2f, true, "16:9"), 1, "Cinema Scope"),
        NexTemplateDefinition("tpl_cin_trailer", "Title Card", "Cinematic", "Bold dramatic movie poster frame.", TemplateEditState("BEYOND LIMITS", "A NexCam Visual Study", "Playfair Display", 0xFF8B5CF6, 0xFF06080F, 16f, 8f, true, "3:4"), 1, "Poster"),
        NexTemplateDefinition("tpl_cin_slate", "Director Slate", "Cinematic", "Clapperboard monospace telemetry bar.", TemplateEditState("SCENE 04 · TAKE 02", "24fps · Anamorphic Grade", "JetBrains Mono", 0xFFF59E0B, 0xFF0A0B0E, 14f, 6f, true, "16:9"), 1, "Slate"),
        NexTemplateDefinition("tpl_cin_noir", "Midnight Frame", "Cinematic", "High-contrast dark thriller aesthetic.", TemplateEditState("AFTER HOURS", "Low-Light Fusion", "Space Grotesk", 0xFF06B6D4, 0xFF05070C, 18f, 4f, true, "4:5"), 1, "Noir"),

        // Fashion (3)
        NexTemplateDefinition("tpl_fsh_cover", "Editorial Cover", "Fashion", "High-fashion magazine cover typography.", TemplateEditState("AUTUMN ISSUE", "Editorial Portrait", "Playfair Display", 0xFFA78BFA, 0xFF0C0A14, 16f, 0f, true, "3:4"), 1, "Magazine"),
        NexTemplateDefinition("tpl_fsh_lookbook", "Lookbook 01", "Fashion", "Clean runway lookbook plate.", TemplateEditState("LOOKBOOK // 01", "Studio Collection", "Space Grotesk", 0xFF60A5FA, 0xFF0B0E17, 18f, 8f, true, "4:5"), 1, "Lookbook"),
        NexTemplateDefinition("tpl_fsh_atelier", "Couture Print", "Fashion", "Refined serif border for garment detail.", TemplateEditState("SILHOUETTE", "Detail Study", "Playfair Display", 0xFFE2E8F0, 0xFF10131C, 22f, 6f, true, "4:5"), 1, "Couture"),

        // Food (3)
        NexTemplateDefinition("tpl_fod_menu", "Chef's Table", "Food", "Culinary feature frame with serif headline.", TemplateEditState("CHEF'S SPECIAL", "Natural Bistro Light", "Playfair Display", 0xFFF59E0B, 0xFF14110E, 16f, 16f, true, "4:5"), 1, "Culinary"),
        NexTemplateDefinition("tpl_fod_cafe", "Morning Roast", "Food", "Cozy café card for coffee and pastry photos.", TemplateEditState("MORNING ESPRESSO", "Warm Roast Grade", "Plus Jakarta Sans", 0xFFD97706, 0xFF16120F, 14f, 20f, true, "1:1"), 1, "Cafe"),
        NexTemplateDefinition("tpl_fod_recipe", "Recipe Plate", "Food", "Clean editorial card for dish presentation.", TemplateEditState("FRESH HARVEST", "Kitchen Notes", "Space Grotesk", 0xFF10B981, 0xFF0D1412, 16f, 14f, true, "4:5"), 1, "Recipe"),

        // Business (3)
        NexTemplateDefinition("tpl_biz_keynote", "Keynote Slide", "Business", "16:9 presentation visual frame.", TemplateEditState("QUARTERLY VISION", "NexBrand Presentation", "Space Grotesk", 0xFF3B82F6, 0xFF0B1120, 14f, 12f, true, "16:9"), 1, "Keynote"),
        NexTemplateDefinition("tpl_biz_brand", "Brand Feature", "Business", "Corporate showcase card with clean hierarchy.", TemplateEditState("BRAND STORY", "Official Press Media", "Plus Jakarta Sans", 0xFF60A5FA, 0xFF0F172A, 16f, 14f, true, "4:5"), 1, "Brand Card"),
        NexTemplateDefinition("tpl_biz_team", "Executive Portrait", "Business", "Polished headshot frame.", TemplateEditState("LEADERSHIP", "NexBrand Studio", "Plus Jakarta Sans", 0xFF94A3B8, 0xFF0D111A, 18f, 16f, true, "1:1"), 1, "Executive"),

        // Minimal (4)
        NexTemplateDefinition("tpl_min_obsidian", "Pure Obsidian", "Minimal", "Ultra-clean deep black border with subtle caption.", TemplateEditState("MINIMAL", "NexCam", "Space Grotesk", 0xFF475569, 0xFF05070B, 22f, 4f, false, "4:5"), 1, "Minimal"),
        NexTemplateDefinition("tpl_min_thin", "Hairline Border", "Minimal", "Thin 1dp precision border and clean type.", TemplateEditState("STUDY IN LIGHT", "01", "JetBrains Mono", 0xFF60A5FA, 0xFF07090F, 8f, 8f, true, "3:4"), 1, "Hairline"),
        NexTemplateDefinition("tpl_min_square", "Square Archive", "Minimal", "Balanced 1:1 square mat.", TemplateEditState("ARCHIVE", "2026", "Plus Jakarta Sans", 0xFF94A3B8, 0xFF0B0F19, 24f, 6f, true, "1:1"), 1, "Archive"),
        NexTemplateDefinition("tpl_min_caption", "Clean Caption", "Minimal", "Minimal border with focus on subtitle.", TemplateEditState("QUIET FRAME", "Natural Light Only", "Plus Jakarta Sans", 0xFF3B82F6, 0xFF090C14, 14f, 14f, true, "4:5"), 1, "Caption"),

        // Collage (3)
        NexTemplateDefinition("tpl_col_duo", "Split Comparison", "Collage", "Dual-slot layout for Before/After or diptychs.", TemplateEditState("DIPTYCH", "Two Perspectives", "Space Grotesk", 0xFF8B5CF6, 0xFF090D16, 14f, 14f, true, "4:5"), 2, "Diptych"),
        NexTemplateDefinition("tpl_col_trio", "Story Strip", "Collage", "Triple-frame narrative strip.", TemplateEditState("SEQUENCE", "Three Moments", "JetBrains Mono", 0xFF06B6D4, 0xFF070A12, 12f, 12f, true, "9:16"), 3, "Triptych"),
        NexTemplateDefinition("tpl_col_grid", "Gallery Quad", "Collage", "4-up square showcase frame.", TemplateEditState("COLLECTION", "Four Frames", "Plus Jakarta Sans", 0xFF3B82F6, 0xFF0B0F19, 14f, 16f, true, "1:1"), 4, "Quad Grid"),

        // Creative Frames (4)
        NexTemplateDefinition("tpl_crf_prism", "Prism Glow", "Creative Frames", "Electric blue & violet gradient-inspired frame.", TemplateEditState("PRISM EDITION", "NexCam Liquid Glass", "Space Grotesk", 0xFF8B5CF6, 0xFF080B16, 16f, 24f, true, "4:5"), 1, "Prism"),
        NexTemplateDefinition("tpl_crf_analog", "35mm Sprocket", "Creative Frames", "Retro film-strip inspired border.", TemplateEditState("FRAME 36A", "ISO 400 · Color Negative", "JetBrains Mono", 0xFFF59E0B, 0xFF0A0A0A, 18f, 2f, true, "3:4"), 1, "35mm Strip"),
        NexTemplateDefinition("tpl_crf_polar", "Instant Print", "Creative Frames", "Classic wide bottom caption area.", TemplateEditState("INSTANT MEMORY", "Captured Today", "Playfair Display", 0xFF3B82F6, 0xFF141824, 16f, 8f, true, "3:4"), 1, "Instant"),
        NexTemplateDefinition("tpl_crf_hud", "Telemetry HUD", "Creative Frames", "Camera viewfinder HUD overlay frame.", TemplateEditState("AF-C · RAW+JPG", "NEXCAM OPTICAL ENGINE", "JetBrains Mono", 0xFF06B6D4, 0xFF060910, 12f, 10f, true, "16:9"), 1, "Viewfinder HUD")
    )
}
