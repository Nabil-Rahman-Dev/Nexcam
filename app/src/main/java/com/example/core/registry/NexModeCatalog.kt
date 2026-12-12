package com.example.core.registry

import com.example.core.camera.CaptureTab
import com.example.core.camera.ProCameraSettings
import com.example.core.camera.WhiteBalancePreset
import com.example.core.capabilities.DeviceCapabilityReport

enum class ModeCategory(val title: String) {
    STANDARD("Standard"),
    ADVANCED("Advanced"),
    CREATIVE("Creative"),
    VIDEO("Video")
}

enum class ModeAvailability(val label: String) {
    AVAILABLE("Available"),
    LIMITED("Fallback"),
    UNSUPPORTED("Unsupported")
}

data class ShootingModeDefinition(
    val id: String,
    val name: String,
    val category: ModeCategory,
    val description: String,
    val captureTab: CaptureTab = CaptureTab.PHOTO,
    val requiresManualSensor: Boolean = false,
    val requiresRaw: Boolean = false,
    val requiresMultiFrame: Boolean = false,
    val requiresOisOrTripod: Boolean = false,
    val requiresConcurrentCamera: Boolean = false,
    val recommendedPro: ProCameraSettings = ProCameraSettings(),
    val fallbackExplanation: String = ""
) {
    fun evaluateAvailability(report: DeviceCapabilityReport): ModeAvailability {
        if (requiresConcurrentCamera && !report.supportsConcurrentCameras) {
            return ModeAvailability.UNSUPPORTED
        }
        if (requiresRaw && !report.anySupportsRaw) {
            return ModeAvailability.LIMITED
        }
        if (requiresManualSensor && !report.anySupportsManualControls) {
            return ModeAvailability.LIMITED
        }
        if (requiresOisOrTripod && !report.anySupportsOisOrEis) {
            return ModeAvailability.LIMITED
        }
        return ModeAvailability.AVAILABLE
    }

    fun availabilityReason(report: DeviceCapabilityReport): String? {
        return when (evaluateAvailability(report)) {
            ModeAvailability.AVAILABLE -> null
            ModeAvailability.UNSUPPORTED -> fallbackExplanation.ifBlank {
                "Hardware lacks concurrent dual-camera session capability"
            }
            ModeAvailability.LIMITED -> fallbackExplanation.ifBlank {
                when {
                    requiresRaw -> "Hardware lacks RAW/DNG; captures high-bit JPEG fallback"
                    requiresManualSensor -> "Hardware lacks full Camera2 MANUAL_SENSOR; uses EV + AWB fallback"
                    requiresOisOrTripod -> "No OIS detected; brace phone or use tripod for sharp fusion"
                    else -> "Hardware limited fallback active"
                }
            }
        }
    }
}

object NexModeCatalog {
    val allModes: List<ShootingModeDefinition> = listOf(
        // Standard 1..20
        ShootingModeDefinition("mode_auto", "Auto", ModeCategory.STANDARD, "Balanced computational exposure, auto AWB, and adaptive HDR.", requiresMultiFrame = true),
        ShootingModeDefinition("mode_pro", "Pro", ModeCategory.STANDARD, "Full manual ISO, shutter, focus, white balance, and live histogram.", requiresManualSensor = true, recommendedPro = ProCameraSettings(manualEnabled = true)),
        ShootingModeDefinition("mode_manual", "Manual", ModeCategory.STANDARD, "Pure manual exposure triangle without automatic compensation.", requiresManualSensor = true, recommendedPro = ProCameraSettings(manualEnabled = true, manualFocusEnabled = true)),
        ShootingModeDefinition("mode_portrait", "Portrait", ModeCategory.STANDARD, "Skin-tone preserving exposure with shallow depth bokeh in Studio.", recommendedPro = ProCameraSettings(exposureCompensationIndex = 1)),
        ShootingModeDefinition("mode_landscape", "Landscape", ModeCategory.STANDARD, "Deep focus, sky highlight protection, and wide dynamic range.", requiresMultiFrame = true, recommendedPro = ProCameraSettings(whiteBalance = WhiteBalancePreset.DAYLIGHT)),
        ShootingModeDefinition("mode_night", "Night", ModeCategory.STANDARD, "Multi-frame low-light alignment, noise reduction, and shadow lift.", requiresMultiFrame = true, requiresOisOrTripod = true),
        ShootingModeDefinition("mode_macro", "Macro", ModeCategory.STANDARD, "Short-distance focus assist and crisp micro-contrast.", recommendedPro = ProCameraSettings(manualFocusEnabled = true, focusDistance = 7.5f)),
        ShootingModeDefinition("mode_panorama", "Panorama", ModeCategory.STANDARD, "Wide sweep capture guidance with horizon lock assist."),
        ShootingModeDefinition("mode_food", "Food", ModeCategory.STANDARD, "Warm appetizing color balance and punchy midtone clarity.", recommendedPro = ProCameraSettings(exposureCompensationIndex = 1, whiteBalance = WhiteBalancePreset.SHADE)),
        ShootingModeDefinition("mode_street", "Street", ModeCategory.STANDARD, "Fast shutter responsiveness and snappy contrast.", recommendedPro = ProCameraSettings(manualEnabled = true, shutterSpeedNs = 4_000_000L, iso = 400)),
        ShootingModeDefinition("mode_wildlife", "Wildlife", ModeCategory.STANDARD, "High-shutter action capture with hybrid zoom tracking.", recommendedPro = ProCameraSettings(manualEnabled = true, shutterSpeedNs = 2_000_000L, iso = 800)),
        ShootingModeDefinition("mode_architecture", "Architecture", ModeCategory.STANDARD, "Horizon level lock and crisp geometric edge micro-contrast."),
        ShootingModeDefinition("mode_product", "Product", ModeCategory.STANDARD, "Neutral white balance and highlight control for studio objects.", recommendedPro = ProCameraSettings(whiteBalance = WhiteBalancePreset.FLUORESCENT)),
        ShootingModeDefinition("mode_document", "Document", ModeCategory.STANDARD, "High edge-contrast capture optimized for crisp legible pages."),
        ShootingModeDefinition("mode_selfie", "Selfie", ModeCategory.STANDARD, "Front camera natural skin-tone metering with mirror toggle."),
        ShootingModeDefinition("mode_group", "Group Photo", ModeCategory.STANDARD, "Balanced wide-frame metering with 3s timer support."),
        ShootingModeDefinition("mode_pet", "Pet", ModeCategory.STANDARD, "Fast shutter freeze to capture moving pets cleanly.", recommendedPro = ProCameraSettings(manualEnabled = true, shutterSpeedNs = 3_333_333L)),
        ShootingModeDefinition("mode_flower", "Flower", ModeCategory.STANDARD, "Close focus and vibrant natural petal saturation."),
        ShootingModeDefinition("mode_beach", "Beach", ModeCategory.STANDARD, "Bright sand/water highlight protection (+0.3 EV compensation).", recommendedPro = ProCameraSettings(exposureCompensationIndex = 1, whiteBalance = WhiteBalancePreset.DAYLIGHT)),
        ShootingModeDefinition("mode_snow", "Snow", ModeCategory.STANDARD, "Prevents underexposure on snow by lifting target exposure.", recommendedPro = ProCameraSettings(exposureCompensationIndex = 2, whiteBalance = WhiteBalancePreset.CLOUDY)),

        // Advanced 21..40
        ShootingModeDefinition("mode_astro", "Astro", ModeCategory.ADVANCED, "Long-shutter low-noise night sky stacking (tripod recommended).", requiresManualSensor = true, requiresMultiFrame = true, requiresOisOrTripod = true, recommendedPro = ProCameraSettings(manualEnabled = true, iso = 1600, shutterSpeedNs = 500_000_000L)),
        ShootingModeDefinition("mode_moon", "Moon", ModeCategory.ADVANCED, "Spot highlight metering (-2 EV) for bright lunar detail at high zoom.", requiresManualSensor = true, requiresMultiFrame = true, recommendedPro = ProCameraSettings(manualEnabled = true, iso = 100, shutterSpeedNs = 4_000_000L, exposureCompensationIndex = -4)),
        ShootingModeDefinition("mode_star_trail", "Star Trail", ModeCategory.ADVANCED, "Interval multi-frame capture tuned for night sky trails.", requiresManualSensor = true, requiresOisOrTripod = true),
        ShootingModeDefinition("mode_long_exposure", "Long Exposure", ModeCategory.ADVANCED, "Extended shutter time for silky water and light streaks.", requiresManualSensor = true, requiresOisOrTripod = true, recommendedPro = ProCameraSettings(manualEnabled = true, iso = 100, shutterSpeedNs = 250_000_000L)),
        ShootingModeDefinition("mode_light_painting", "Light Painting", ModeCategory.ADVANCED, "Dark-scene light trail accumulation with low base ISO.", requiresManualSensor = true, requiresOisOrTripod = true, recommendedPro = ProCameraSettings(manualEnabled = true, iso = 100, shutterSpeedNs = 300_000_000L)),
        ShootingModeDefinition("mode_motion_blur", "Motion Blur", ModeCategory.ADVANCED, "1/15s shutter bias for intentional panning motion blur.", requiresManualSensor = true, recommendedPro = ProCameraSettings(manualEnabled = true, iso = 100, shutterSpeedNs = 66_666_666L)),
        ShootingModeDefinition("mode_freeze_motion", "Freeze Motion", ModeCategory.ADVANCED, "1/1000s high shutter speed to freeze fast movement.", requiresManualSensor = true, recommendedPro = ProCameraSettings(manualEnabled = true, iso = 800, shutterSpeedNs = 1_000_000L)),
        ShootingModeDefinition("mode_double_exposure", "Double Exposure", ModeCategory.ADVANCED, "Dual-frame blend workflow combining two exposures."),
        ShootingModeDefinition("mode_hdr", "HDR", ModeCategory.ADVANCED, "3-frame computational fusion with highlight and shadow recovery.", requiresMultiFrame = true),
        ShootingModeDefinition("mode_super_res", "Super Resolution", ModeCategory.ADVANCED, "Multi-frame sub-pixel fusion and conservative detail upscale.", requiresMultiFrame = true),
        ShootingModeDefinition("mode_focus_stack", "Focus Stack", ModeCategory.ADVANCED, "Near-to-far focus bracket sequence for macro sharpness.", requiresManualSensor = true, requiresOisOrTripod = true),
        ShootingModeDefinition("mode_exposure_stack", "Exposure Stack", ModeCategory.ADVANCED, "Multi-EV bracket fusion for clean shadows.", requiresMultiFrame = true),
        ShootingModeDefinition("mode_interval", "Interval", ModeCategory.ADVANCED, "Automated timed interval capture sequence."),
        ShootingModeDefinition("mode_bracketing", "Bracketing", ModeCategory.ADVANCED, "AEB bracket capture across -1 / 0 / +1 EV stops.", requiresMultiFrame = true),
        ShootingModeDefinition("mode_silhouette", "Silhouette", ModeCategory.ADVANCED, "Underexpose shadows intentionally against bright sky.", recommendedPro = ProCameraSettings(exposureCompensationIndex = -3)),
        ShootingModeDefinition("mode_bw", "Black and White", ModeCategory.ADVANCED, "High-contrast monochrome tonal preview and export."),
        ShootingModeDefinition("mode_golden_hour", "Golden Hour", ModeCategory.ADVANCED, "Warm daylight balance preserving sunset amber highlights.", recommendedPro = ProCameraSettings(whiteBalance = WhiteBalancePreset.SHADE)),
        ShootingModeDefinition("mode_blue_hour", "Blue Hour", ModeCategory.ADVANCED, "Cool twilight balance with multi-frame shadow noise control.", requiresMultiFrame = true, recommendedPro = ProCameraSettings(whiteBalance = WhiteBalancePreset.TUNGSTEN)),
        ShootingModeDefinition("mode_backlit_portrait", "Backlit Portrait", ModeCategory.ADVANCED, "Protects background sky while lifting foreground subject.", requiresMultiFrame = true, recommendedPro = ProCameraSettings(exposureCompensationIndex = 1)),
        ShootingModeDefinition("mode_night_portrait", "Night Portrait", ModeCategory.ADVANCED, "Balanced low-light portrait skin tones + ambient bokeh.", requiresMultiFrame = true, requiresOisOrTripod = true),

        // Creative & Video 41..54
        ShootingModeDefinition("mode_cinematic_photo", "Cinematic Photo", ModeCategory.CREATIVE, "16:9 widescreen framing with cinema contrast curve."),
        ShootingModeDefinition("mode_vintage_film", "Vintage Film", ModeCategory.CREATIVE, "Analog film tone curve with gentle shadow fade."),
        ShootingModeDefinition("mode_retro", "Retro", ModeCategory.CREATIVE, "Warm nostalgic color bias and tactile grain aesthetic."),
        ShootingModeDefinition("mode_miniature", "Miniature Effect", ModeCategory.CREATIVE, "Selective focal plane blur for tilt-shift scale look."),
        ShootingModeDefinition("mode_tilt_shift", "Tilt Shift", ModeCategory.CREATIVE, "Architectural perspective + selective plane blur in Studio."),
        ShootingModeDefinition("mode_reflection", "Reflection", ModeCategory.CREATIVE, "Symmetry grid overlay and highlight retention for water/glass."),
        ShootingModeDefinition("mode_mirror", "Mirror", ModeCategory.CREATIVE, "Center axis composition guide for symmetrical frames."),
        ShootingModeDefinition("mode_creative_pano", "Creative Panorama", ModeCategory.CREATIVE, "Ultra-wide horizon-locked creative sweep."),
        ShootingModeDefinition("mode_motion_photo", "Motion Photo", ModeCategory.CREATIVE, "Still + short pre/post burst frame workflow."),
        ShootingModeDefinition("mode_ai_creative", "AI Creative", ModeCategory.CREATIVE, "Connects captured photo directly to NexAI Studio tools."),
        ShootingModeDefinition("mode_raw_dng", "RAW + JPEG", ModeCategory.CREATIVE, "Simultaneous DNG sensor capture where Camera2 RAW is exposed.", requiresRaw = true),
        ShootingModeDefinition("mode_dual_cam", "Dual Camera", ModeCategory.CREATIVE, "Simultaneous front+rear recording when hardware allows concurrent streams.", requiresConcurrentCamera = true),

        // Video Modes
        ShootingModeDefinition("mode_pro_video", "Pro Video", ModeCategory.VIDEO, "Stabilized video with bitrate, quality selector, and audio control.", captureTab = CaptureTab.VIDEO),
        ShootingModeDefinition("mode_slow_mo", "Slow Motion", ModeCategory.VIDEO, "High-framerate video capture when device FPS ranges support >=60fps.", captureTab = CaptureTab.VIDEO),
        ShootingModeDefinition("mode_timelapse", "Time-Lapse", ModeCategory.VIDEO, "Interval capture accelerated in Video Studio.", captureTab = CaptureTab.VIDEO)
    )
}
