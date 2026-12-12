package com.example.core.imaging

data class ColorGradeParams(
    val exposureEv: Float = 0f,       // -2.0 .. +2.0
    val contrast: Float = 0f,         // -1.0 .. +1.0
    val highlights: Float = 0f,       // -1.0 .. +1.0
    val shadows: Float = 0f,          // -1.0 .. +1.0
    val whites: Float = 0f,           // -1.0 .. +1.0
    val blacks: Float = 0f,           // -1.0 .. +1.0
    val saturation: Float = 0f,       // -1.0 .. +1.0
    val vibrance: Float = 0f,         // -1.0 .. +1.0
    val warmth: Float = 0f,           // -1.0 .. +1.0
    val tint: Float = 0f,             // -1.0 .. +1.0
    val fade: Float = 0f,             // 0.0 .. 1.0
    val clarity: Float = 0f,          // 0.0 .. 1.0
    val sharpness: Float = 0f,        // 0.0 .. 1.0
    val noiseReduction: Float = 0f,   // 0.0 .. 1.0
    val vignette: Float = 0f,         // 0.0 .. 1.0
    val grain: Float = 0f,            // 0.0 .. 1.0
    val shadowTintR: Float = 0f,      // -0.3 .. +0.3
    val shadowTintB: Float = 0f,      // -0.3 .. +0.3
    val highlightTintR: Float = 0f,   // -0.3 .. +0.3
    val highlightTintB: Float = 0f,   // -0.3 .. +0.3
    val monochrome: Boolean = false
)

data class NexPresetDefinition(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val params: ColorGradeParams,
    val license: String = "NexBrand Original (Apache-2.0)"
)

data class TemplateEditState(
    val headline: String = "NEXCAM STUDIO",
    val subtitle: String = "Shot on NexCam · Natural Optics",
    val fontStyle: String = "Space Grotesk",
    val accentColorHex: Long = 0xFF3B82F6,
    val backgroundColorHex: Long = 0xFF0B0F19,
    val borderWidthDp: Float = 14f,
    val cornerRadiusDp: Float = 16f,
    val showMetadataFooter: Boolean = true,
    val aspectRatio: String = "4:5"
)

data class NexTemplateDefinition(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val defaultEdit: TemplateEditState,
    val slotCount: Int = 1,
    val frameStyle: String = "Editorial"
)

data class CustomCubeLut(
    val name: String,
    val size: Int,
    val table: FloatArray // size*size*size*3 RGB floats [0..1]
)
