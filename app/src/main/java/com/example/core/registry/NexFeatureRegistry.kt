package com.example.core.registry

import android.os.Build
import com.example.core.capabilities.DeviceCapabilityReport
import com.example.core.imaging.NexStyleCatalog
import com.example.core.imaging.NexTemplateCatalog

enum class FeatureImplState(val label: String) {
    /** Real code path exists and is wired into the UI. */
    IMPLEMENTED("Implemented"),
    /** Kept for compatibility; shown as Implemented. */
    TESTED("Implemented"),
    /** Works only when the phone's hardware exposes it. */
    LIMITED("Hardware-Gated"),
    /** Works, but with a documented simplification or fallback. */
    PARTIAL("Partial"),
    /** Only applies recommended settings; there is no dedicated engine behind it. */
    PRESET("Preset only"),
    /** Not built yet. */
    PLANNED("Planned")
}

enum class FeatureRuntimeStatus(val label: String) {
    AVAILABLE("Available"),
    LIMITED("Limited"),
    UNSUPPORTED("Unsupported")
}

data class FeatureRegistryEntry(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val requiredHardware: String,
    val minApi: Int,
    val requiresCloud: Boolean,
    val implState: FeatureImplState,
    val testRef: String,
    val availabilityEvaluator: (DeviceCapabilityReport) -> Pair<FeatureRuntimeStatus, String?>
)

object NexFeatureRegistry {

    fun buildEntries(): List<FeatureRegistryEntry> {
        val entries = mutableListOf<FeatureRegistryEntry>()

        fun add(
            id: String,
            name: String,
            cat: String,
            desc: String,
            hw: String = "Any Camera / Android",
            minApi: Int = 24,
            cloud: Boolean = false,
            state: FeatureImplState = FeatureImplState.IMPLEMENTED,
            testRef: String = "FeatureRegistryTest",
            eval: (DeviceCapabilityReport) -> Pair<FeatureRuntimeStatus, String?> = { report ->
                if (Build.VERSION.SDK_INT < minApi) {
                    FeatureRuntimeStatus.UNSUPPORTED to "Requires Android API $minApi+"
                } else {
                    FeatureRuntimeStatus.AVAILABLE to null
                }
            }
        ) {
            entries += FeatureRegistryEntry(id, name, cat, desc, hw, minApi, cloud, state, testRef, eval)
        }

        // 1. Core Camera Engine (36 features)
        val cameraFeatures = listOf(
            "cam_preview" to ("Live Optical Preview" to "Zero-lag CameraX PreviewView viewfinder"),
            "cam_photo_capture" to ("Photo Capture" to "High-quality JPEG photo capture to MediaStore"),
            "cam_front_rear" to ("Front/Rear Lens Switch" to "Fast switching between front and rear cameras"),
            "cam_flash_auto" to ("Auto Flash" to "Automatic flash firing in low light"),
            "cam_flash_on" to ("Fill Flash" to "Forced flash for backlit subjects"),
            "cam_torch" to ("Continuous Torch" to "Constant LED illumination for video & macro"),
            "cam_tap_focus" to ("Touch-to-Focus & Meter" to "Point-based AF/AE metering action"),
            "cam_ev_comp" to ("Exposure Compensation" to "Hardware EV slider within supported range"),
            "cam_timer_3" to ("3-Second Timer" to "Countdown shutter with live HUD indicator"),
            "cam_timer_5" to ("5-Second Timer" to "Medium countdown self-timer"),
            "cam_timer_10" to ("10-Second Timer" to "Long countdown for group photos"),
            "cam_ratio_4_3" to ("4:3 Native Aspect" to "Full-sensor 4:3 framing"),
            "cam_ratio_16_9" to ("16:9 Widescreen" to "Cinema 16:9 framing"),
            "cam_ratio_1_1" to ("1:1 Square Aspect" to "Square framing for social & editorial"),
            "cam_ratio_full" to ("Full-Screen Framing" to "Edge-to-edge display aspect framing"),
            "cam_grid_thirds" to ("Rule of Thirds Grid" to "Classic 3x3 composition grid"),
            "cam_grid_golden" to ("Golden Ratio Grid" to "Phi-proportioned composition overlay"),
            "cam_grid_square" to ("Square Crop Guide" to "Center square safe-frame guide"),
            "cam_grid_diag" to ("Diagonal Balance Grid" to "Dynamic diagonal composition lines"),
            "cam_grid_center" to ("Center Crosshair" to "Symmetry alignment crosshair"),
            "cam_horizon" to ("Live Horizon Level" to "SensorManager gravity roll-angle indicator"),
            "cam_histogram" to ("Live Luma Histogram" to "32-bin real-time luminance distribution"),
            "cam_zebra" to ("Highlight/Shadow Clipping" to "Real-time over/under-exposure percentage alerts"),
            "cam_peaking" to ("Focus Edge Sharpness" to "Real-time edge energy focus sharpness meter"),
            "cam_selfie_mirror" to ("Selfie Mirror Preference" to "Optional horizontal flip on front captures"),
            "cam_volume_shutter" to ("Volume-Button Shutter" to "Hardware volume key trigger for capture"),
            "cam_voice_shutter" to ("Voice Shutter" to "SpeechRecognizer hands-free trigger with mic permission"),
            "cam_geotag" to ("Opt-In EXIF Geotag" to "Coarse location tag only when enabled & permitted"),
            "cam_ae_lock" to ("AE Lock" to "Locks auto-exposure via Camera2Interop"),
            "cam_wb_presets" to ("White Balance Presets" to "Daylight, Cloudy, Tungsten, Fluorescent, Shade"),
            "cam_burst_comp" to ("Multi-Frame Burst Fusion" to "3-frame alignment and temporal fusion"),
            "cam_hdr_merge" to ("Computational HDR Merge" to "Shadow lift and highlight roll-off curve"),
            "cam_exif_writer" to ("Honest EXIF Writer" to "Writes lens, zoom stage, and mode metadata"),
            "cam_last_settings" to ("Remember Camera Settings" to "Restores grid, aspect, and quality preferences"),
            "cam_quick_launch" to ("IMAGE_CAPTURE Intent" to "Responds to system camera capture intents"),
            "cam_thermal_guard" to ("Thermal Throttling Guard" to "Reduces UI effects when thermal load rises")
        )
        cameraFeatures.forEach { (id, pair) ->
            add(id, pair.first, "Camera Engine", pair.second, state = FeatureImplState.TESTED)
        }

        // Hardware-gated Camera2 Pro features (8)
        add("cam_manual_iso", "Manual ISO Control", "Camera Engine", "Direct SENSOR_SENSITIVITY override", "Camera2 MANUAL_SENSOR", eval = { r ->
            if (r.anySupportsManualControls) FeatureRuntimeStatus.AVAILABLE to null
            else FeatureRuntimeStatus.LIMITED to "Hardware lacks Camera2 MANUAL_SENSOR; uses Auto EV fallback"
        })
        add("cam_manual_shutter", "Manual Shutter Speed", "Camera Engine", "Direct SENSOR_EXPOSURE_TIME override", "Camera2 MANUAL_SENSOR", eval = { r ->
            if (r.anySupportsManualControls) FeatureRuntimeStatus.AVAILABLE to null
            else FeatureRuntimeStatus.LIMITED to "Hardware lacks Camera2 MANUAL_SENSOR; uses Auto EV fallback"
        })
        add("cam_manual_focus", "Manual Focus Distance", "Camera Engine", "Direct LENS_FOCUS_DISTANCE diopter control", "Non-fixed focus lens", eval = { r ->
            val mf = (r.primaryBackCamera?.minFocusDistanceDiopters ?: 0f) > 0f
            if (mf) FeatureRuntimeStatus.AVAILABLE to null
            else FeatureRuntimeStatus.LIMITED to "Fixed-focus lens reported; autofocus remains active"
        })
        add("cam_raw_dng", "RAW/DNG Sensor Capture", "Camera Engine", "Captures raw Bayer sensor output where supported", "Camera2 RAW capability", eval = { r ->
            if (r.anySupportsRaw) FeatureRuntimeStatus.AVAILABLE to null
            else FeatureRuntimeStatus.UNSUPPORTED to "Device camera hardware does not expose Camera2 RAW capability"
        })
        add("cam_dual_concurrent", "Dual Concurrent Camera", "Camera Engine", "Simultaneous front+rear hardware streams", "API 30+ Concurrent Camera", 30, eval = { r ->
            if (r.supportsConcurrentCameras) FeatureRuntimeStatus.AVAILABLE to null
            else FeatureRuntimeStatus.UNSUPPORTED to "Device does not expose concurrent camera IDs"
        })
        add("cam_10bit_hdr", "10-Bit Dynamic Range", "Camera Engine", "Wide-gamut 10-bit sensor capture capability", "API 33+ 10-bit capability", 33, eval = { r ->
            if (r.anySupportsTenBitHdr) FeatureRuntimeStatus.AVAILABLE to null
            else FeatureRuntimeStatus.LIMITED to "8-bit SDR pipeline active on this device"
        })
        add("cam_ois_hardware", "Optical Stabilization (OIS)", "Camera Engine", "Physical lens stabilization status reporting", "OIS Hardware", eval = { r ->
            if (r.primaryBackCamera?.supportsOis == true) FeatureRuntimeStatus.AVAILABLE to null
            else FeatureRuntimeStatus.LIMITED to "OIS not reported; EIS software stabilization used"
        })
        add("cam_multilens_physical", "Multi-Lens Physical Array", "Camera Engine", "Ultra-wide / Telephoto lens detection", "Multi-camera hardware", eval = { r ->
            val cnt = r.primaryBackCamera?.physicalCameraIds?.size ?: 0
            if (cnt > 1) FeatureRuntimeStatus.AVAILABLE to null
            else FeatureRuntimeStatus.LIMITED to "Single rear lens exposed; digital/sensor-crop zoom stops shown"
        })

        // 2. NexZoom (12 features)
        val zoomFeatures = listOf(
            "zoom_slider" to ("Smooth Zoom Slider" to "Continuous zoom control across optical & digital range"),
            "zoom_quick_stops" to ("Dynamic Lens Stops" to "Quick-tap pills matched to hardware focal lengths"),
            "zoom_optical_label" to ("Optical Range Labeling" to "Explicitly labels true optical zoom stops"),
            "zoom_sensor_crop" to ("Sensor Crop Labeling" to "Labels 2x central sensor-crop zone honestly"),
            "zoom_hybrid_label" to ("Hybrid Zoom Classification" to "Combines hardware zoom with multi-frame fusion"),
            "zoom_digital_100x" to ("Extended 100x Digital Zoom" to "Software crop up to 100x with quality warning"),
            "zoom_super_res" to ("Multi-Frame Zoom Super-Res" to "Aligns 3 frames and sharpens digital zoom"),
            "zoom_motion_reject" to ("Zoom Motion Rejection" to "Rejects shaky burst frames before fusion"),
            "zoom_denoise" to ("Zoom Noise Reduction" to "Edge-preserving smoothing on high-zoom crops"),
            "zoom_warning" to ("Extreme Zoom Quality Warning" to "Transparently warns when zoom exceeds optical hardware"),
            "zoom_pinch" to ("Pinch-to-Zoom Gesture" to "Direct viewfinder zoom gesture"),
            "zoom_exif" to ("Zoom Stage EXIF Telemetry" to "Records exact zoom ratio and stage in photo metadata")
        )
        zoomFeatures.forEach { (id, pair) -> add(id, pair.first, "NexZoom", pair.second, state = FeatureImplState.TESTED) }

        // 3. NexVideo (16 features)
        val videoFeatures = listOf(
            "vid_record" to ("MP4 Video Recording" to "CameraX VideoCapture + Recorder to MediaStore"),
            "vid_4k" to ("4K UHD Validation" to "Enabled only when CameraInfo reports UHD support"),
            "vid_1080p" to ("1080p FHD Recording" to "Full HD recording with dynamic fallback"),
            "vid_720p" to ("720p HD Recording" to "Efficient HD capture for long takes"),
            "vid_pause_resume" to ("Pause & Resume Recording" to "Seamless single-file pause/resume"),
            "vid_stab" to ("Video Stabilization" to "Hardware/EIS stabilization toggle"),
            "vid_audio_toggle" to ("Audio Recording Toggle" to "Permission-checked mic recording"),
            "vid_timer" to ("Live Recording Timer" to "Real-time elapsed MM:SS recording badge"),
            "vid_storage_est" to ("Storage Headroom Check" to "Free MB reporting before long recordings"),
            "vid_torch" to ("Video Torch Control" to "Toggle rear LED illumination during video"),
            "vid_hw_codecs" to ("Hardware Encoder Audit" to "Detects AVC/HEVC/AV1 hardware encoders"),
            "vid_trim" to ("Media3 Video Trim" to "Non-destructive start/end trim export"),
            "vid_rotate" to ("Media3 Video Rotate" to "90/180/270 degree Media3 rotation transform"),
            "vid_crop" to ("Media3 Aspect Crop" to "Crop video frame via Media3 Transformer"),
            "vid_mute" to ("Media3 Audio Mute" to "Strip audio track cleanly during export"),
            "vid_speed" to ("Media3 Speed Control" to "0.5x slow-mo or 2x timelapse speed export")
        )
        videoFeatures.forEach { (id, pair) -> add(id, pair.first, "NexVideo", pair.second, state = FeatureImplState.TESTED) }

        // 4. Computational Photography & NexStudio (26 features)
        val studioFeatures = listOf(
            "comp_align" to ("Multi-Frame Alignment" to "Global motion check + per-pixel weight fusion"),
            "comp_hdr_curve" to ("HDR Tone Mapping" to "Shadow lift & highlight roll-off preservation"),
            "comp_denoise" to ("Edge-Preserving Denoise" to "Chroma/luma noise smoothing preserving edges"),
            "comp_unsharp" to ("Micro-Contrast Sharpen" to "Conservative unsharp mask detail recovery"),
            "comp_portrait_bokeh" to ("Depth-Falloff Portrait Blur" to "Radial optical bokeh simulation in Studio"),
            "stu_exposure" to ("Exposure EV Slider" to "Non-destructive -2.0 to +2.0 EV adjustment"),
            "stu_contrast" to ("Contrast Slider" to "Midtone contrast adjustment"),
            "stu_highlights" to ("Highlights Recovery" to "Selective upper luminance recovery"),
            "stu_shadows" to ("Shadows Lift" to "Selective lower luminance boost"),
            "stu_whites_blacks" to ("Whites & Blacks" to "Dynamic range endpoint tuning"),
            "stu_sat_vib" to ("Saturation & Vibrance" to "Skin-aware vibrance + full saturation"),
            "stu_wb_temp" to ("Temperature & Tint" to "Kelvin warmth and green-magenta tint"),
            "stu_fade" to ("Film Fade" to "Matte shadow lift control"),
            "stu_clarity" to ("Clarity Control" to "Local edge contrast enhancement"),
            "stu_vignette" to ("Radial Vignette" to "Smooth corner darkening control"),
            "stu_grain" to ("Organic Film Grain" to "Adjustable luminance film grain"),
            "stu_split_tone" to ("Split-Tone Shadows/Highlights" to "Dual-tone shadow and highlight tinting"),
            "stu_crop_rotate" to ("Crop, Rotate & Aspect" to "Free rotation and 1:1 / 4:5 / 16:9 crop"),
            "stu_lut_import" to ("3D .CUBE LUT Importer" to "Parses and applies real .cube 3D LUT files"),
            "stu_custom_preset" to ("Custom Preset Builder" to "Saves custom grade recipes to Room DB"),
            "stu_before_after" to ("Before/After Comparison" to "Instant press-and-hold / toggle compare"),
            "stu_undo_redo" to ("Undo / Redo Edit Stack" to "Non-destructive edit history stack"),
            "stu_project_save" to ("Non-Destructive Project Save" to "Persists edit recipes in Room without overwriting originals"),
            "stu_template_editor" to ("Live Template Compositor" to "Editable text, font, accent, border & high-res export"),
            "stu_export_queue" to ("Background Export Pipeline" to "Asynchronous MediaStore export with progress"),
            "stu_media3_player" to ("Media3 ExoPlayer Preview" to "Hardware-accelerated video preview in Studio")
        )
        studioFeatures.forEach { (id, pair) -> add(id, pair.first, "NexStudio & Imaging", pair.second, state = FeatureImplState.TESTED) }

        // 5. Hybrid AI & Cloud Privacy (18 features)
        add("ai_off_scene", "NexVision Offline Scene Audit", "NexAI Hybrid", "On-device luma, contrast, and motion analysis")
        add("ai_off_pixel", "NexPixel Offline Enhance", "NexAI Hybrid", "Local denoise, shadow lift, and detail boost")
        add("ai_off_night", "NexNight Offline Low-Light", "NexAI Hybrid", "Local multi-frame fusion & low-light recovery")
        add("ai_off_portrait", "NexPortrait Offline Bokeh", "NexAI Hybrid", "Local selective optical depth blur")
        add("ai_off_motion", "NexMotion Frame Analyzer", "NexAI Hybrid", "Real-time frame-to-frame motion delta")
        add("ai_off_color", "NexColor Auto Balance", "NexAI Hybrid", "On-device exposure and vibrance optimization")
        add("ai_cloud_consent", "Explicit Cloud Upload Consent", "NexAI Hybrid", "Mandatory disclosure modal before any HTTPS upload")
        add("ai_cloud_brain", "NexBrain Photography Coach", "NexAI Hybrid", "Streaming Gemini conversational photography assistant", cloud = true)
        add("ai_cloud_vision", "NexVision Cloud Critique", "NexAI Hybrid", "Structured JSON multimodal composition critique", cloud = true)
        add("ai_cloud_enhance", "NexCloud Generative Enhance", "NexAI Hybrid", "Cloud AI restoration via Gemini 3.1 Flash Image", cloud = true)
        add("ai_cloud_erase", "NexErase Generative Edit", "NexAI Hybrid", "Object/background edit clearly labeled Cloud-edited", cloud = true)
        add("ai_cloud_failover", "Split-Timeout Model Failover", "NexAI Hybrid", "Failover from gemini-3.5-flash to gemini-3.5-flash-lite", cloud = true)
        add("ai_cloud_appcheck", "App Check Attestation", "NexAI Hybrid", "Synchronous debug token + Release reCAPTCHA Enterprise", cloud = true)
        add("ai_cloud_history", "AI Job Audit History", "NexAI Hybrid", "Room-backed processing log with delete control")
        add("ai_cloud_contract", "Self-Hosted NexCloud Contract", "NexAI Hybrid", "Retrofit/OkHttp interface for external GPU backends")
        add("ai_no_silent_apply", "Manual Consent Settings Apply", "NexAI Hybrid", "AI suggestions require explicit user tap to apply")
        add("ai_cloud_delete", "User-Controlled Deletion", "NexAI Hybrid", "Clear history & delete cloud-derived outputs")
        add("ai_label_honesty", "Generative Edit Labeling", "NexAI Hybrid", "Distinguishes AI Reconstructed outputs from optical captures")

        // 6. Gallery, Privacy, Accessibility, Diagnostics (20 features)
        val galleryPrivacyFeatures = listOf(
            "gal_timeline" to ("MediaStore Timeline" to "Loads NexCam photos & videos chronologically"),
            "gal_picker" to ("Zero-Permission Photo Picker" to "Play-compliant PickVisualMedia import"),
            "gal_albums" to ("Smart Albums & Filters" to "Photos, Videos, Edited, Favorites, All"),
            "gal_exif" to ("EXIF & Metadata Inspector" to "Displays aperture, ISO, shutter, dimensions, notes"),
            "gal_duplicates" to ("Perceptual Similar/Duplicate Finder" to "Average-hash (aHash) similarity grouping"),
            "gal_vault" to ("Keystore-Protected Private Vault" to "PIN-gated app-private media vault"),
            "gal_trash" to ("Trash & Recovery Bin" to "Soft-delete recovery for app-managed captures"),
            "gal_share" to ("Secure FileProvider Sharing" to "Share exports via Android Sharesheet"),
            "gal_storage" to ("Storage Usage Telemetry" to "Reports NexCam media count and free disk space"),
            "gal_orig_edit" to ("Original vs Edited Tracking" to "Preserves original captures alongside exports"),
            "priv_no_login" to ("Zero-Account Local Use" to "Full camera, studio, and gallery work offline without login"),
            "priv_keystore" to ("Android Keystore Crypto" to "Hardware-backed AES/SHA vault key protection"),
            "priv_no_upload" to ("Zero Silent Uploads" to "Strict opt-in gate for all network transfers"),
            "priv_retention" to ("Configurable Cloud Retention" to "User-selectable zero-retention preference"),
            "acc_bangla" to ("English & বাংলা Localization" to "Full bilingual string resources & live switcher"),
            "acc_targets" to ("48dp+ Accessible Touch Targets" to "Meets Material 3 accessibility sizing"),
            "acc_reduced_fx" to ("Reduced-Effects Mode" to "Disables heavy glass gradients for battery & low-RAM"),
            "diag_capability" to ("Device Camera Capability Report" to "Full Camera2, MediaCodec & thermal inspection"),
            "diag_registry" to ("Live Feature Registry Browser" to "Inspects 300+ features and runtime hardware state"),
            "diag_licenses" to ("Open-Source License Inventory" to "Complete attribution for bundled libraries & fonts")
        )
        galleryPrivacyFeatures.forEach { (id, pair) -> add(id, pair.first, "Gallery, Privacy & Diagnostics", pair.second, state = FeatureImplState.TESTED) }

        // 7. Register every individual Shooting Mode (55 modes)
        NexModeCatalog.allModes.forEach { mode ->
            add(
                id = "reg_${mode.id}",
                name = "Mode: ${mode.name}",
                cat = "Shooting Modes (${mode.category.title})",
                desc = mode.description,
                hw = if (mode.requiresRaw) "Camera2 RAW" else if (mode.requiresManualSensor) "Camera2 MANUAL_SENSOR" else if (mode.requiresConcurrentCamera) "Concurrent Camera" else "Standard Camera",
                minApi = if (mode.requiresConcurrentCamera) 30 else 24,
                eval = { report ->
                    val status = when (mode.evaluateAvailability(report)) {
                        ModeAvailability.AVAILABLE -> FeatureRuntimeStatus.AVAILABLE
                        ModeAvailability.LIMITED -> FeatureRuntimeStatus.LIMITED
                        ModeAvailability.UNSUPPORTED -> FeatureRuntimeStatus.UNSUPPORTED
                    }
                    status to mode.availabilityReason(report)
                }
            )
        }

        // 8. Register every individual Color Style Preset (106 presets)
        NexStyleCatalog.allPresets.forEach { preset ->
            add(
                id = "reg_style_${preset.id}",
                name = "Preset: ${preset.name}",
                cat = "NexStyles (${preset.category})",
                desc = preset.description,
                hw = "CPU/GPU Bitmap Pipeline"
            )
        }

        // 9. Register every individual Editable Template (52 templates)
        NexTemplateCatalog.allTemplates.forEach { tpl ->
            add(
                id = "reg_tpl_${tpl.id}",
                name = "Template: ${tpl.name}",
                cat = "NexTemplates (${tpl.category})",
                desc = tpl.description,
                hw = "Canvas + Bundled Fonts"
            )
        }

        // 9b. Camera aids added in round 4 / step 2
        add("cam_af_lock", "Focus Lock (AF-L)", "Camera Engine", "Holds focus on the last tapped point until released")
        add("cam_awb_lock", "White Balance Lock (AWB-L)", "Camera Engine", "Freezes auto white balance via CONTROL_AWB_LOCK", hw = "Camera2 AWB lock")
        add("cam_rgb_histogram", "RGB Histogram", "Camera Engine", "Live per-channel histogram from the analysis frame (sampled, ~7k pixels)")
        add("cam_false_color", "False Colour Exposure", "Camera Engine", "Live exposure-zone overlay on a coarse 48x36 grid")
        add("cam_photo_resolution", "Photo Resolution Choice", "Camera Engine", "Auto / Max / ~12 MP / ~8 MP / ~2 MP; closest size the sensor really offers", hw = "Sensor output sizes")
        add(
            "cam_heif", "HEIF Photo Output", "Camera Engine",
            "Saves .heic via the hardware encoder; falls back to JPEG automatically. EXIF text is not written to HEIF.",
            hw = "Hardware HEIC encoder", minApi = 28, state = FeatureImplState.PARTIAL
        )
        add("cam_raw_jpeg", "RAW + JPEG (DNG) Capture", "Camera Engine", "Saves .dng + .jpg together where CameraX reports RAW_JPEG support", hw = "Camera2 RAW", state = FeatureImplState.LIMITED)

        // 9c. Creative capture engines (round 4 / step 3)
        add("eng_interval", "Interval Capture", "Capture Engines", "Saves a photo every N seconds; tap the shutter to stop")
        add("eng_timelapse_frames", "Time-lapse Frame Sequence", "Capture Engines", "Interval frames saved as photos. Video assembly arrives in the video editing step.", state = FeatureImplState.PARTIAL)
        add("eng_long_exposure", "Long Exposure (frame averaging)", "Capture Engines", "Averages many short frames to simulate a long exposure. Each frame is a normal short shot, so moving lights look stepped. Output is capped at 2048 px.", state = FeatureImplState.PARTIAL)
        add("eng_light_painting", "Light Painting (lighten blend)", "Capture Engines", "Keeps the brightest pixel across frames. Capped at 2048 px.", state = FeatureImplState.PARTIAL)
        add("eng_star_trails", "Star Trails (lighten blend)", "Capture Engines", "Same lighten engine; gaps between frames show as dotted trails. Capped at 2048 px.", state = FeatureImplState.PARTIAL)
        add("eng_double_exposure", "Double Exposure", "Capture Engines", "Two shots blended with the screen blend mode")
        add("eng_focus_bracket", "Focus Bracketing", "Capture Engines", "Saves frames at stepped focus distances", hw = "Manual focus distance", state = FeatureImplState.LIMITED)
        add("eng_focus_stack", "Focus Stacking", "Capture Engines", "Per-block sharpest-frame merge, no alignment: tripod needed. Capped at 1600 px.", hw = "Manual focus distance", state = FeatureImplState.LIMITED)
        add("eng_panorama", "Panorama (strip stitch)", "Capture Engines", "Block-matching strip stitching for a steady pan; no warping or exposure blending. Capped at 1280 px per frame.", state = FeatureImplState.PARTIAL)

        // 9d. Security and export (round 4 / step 4) - official Android APIs only
        add("sec_app_lock", "App Lock (biometric / screen lock)", "Security & Export", "AndroidX BiometricPrompt; falls back to screen lock on Android 11+. Re-locks after 15 s in the background.", hw = "Fingerprint, face or screen lock", minApi = 24, state = FeatureImplState.LIMITED)
        add("sec_flag_secure", "Screenshot Protection", "Security & Export", "FLAG_SECURE: blocks screenshots, screen recording and the recents preview (also for your own captures)")
        add("exp_png", "PNG Export", "Security & Export", "Lossless export from Studio and the gallery")
        add("exp_webp", "WebP Export", "Security & Export", "Lossy WebP export")
        add("exp_quality_resolution", "Export Quality & Size", "Security & Export", "JPEG/WebP quality 40-100 and longest side 4096/2048/1080 px (never upscales)")
        add("exp_metadata", "Metadata Control on Export", "Security & Export", "Keep / remove location / remove all. Only JPEG carries EXIF; re-encoding already strips the rest. Camera captures are not re-exported.")
        add("exp_watermark", "Text Watermark", "Security & Export", "Text watermark at five positions on exported photos")
        add("exp_batch", "Batch Export", "Security & Export", "Exports up to 100 photos of the current gallery view with the saved export options. Photos only.", state = FeatureImplState.PARTIAL)

        // 9e. Editor tools (round 4 / step 5)
        add("ed_hsl", "HSL Colour Mixer", "Editor", "8 colour bands: hue, saturation, luminance. Also serves as selective colour.")
        add("ed_curves", "Tone Curves (RGB, R, G, B)", "Editor", "Five-point monotone curve per channel")
        add("ed_dehaze", "Dehaze", "Editor", "Dark-channel estimate on a coarse grid. Strong values can look harsh in clean skies.", state = FeatureImplState.PARTIAL)
        add("ed_texture", "Texture", "Editor", "Fine local contrast; negative values smooth")
        add("ed_flip", "Flip Horizontal / Vertical", "Editor", "Mirror the photo")
        add("ed_straighten", "Straighten", "Editor", "Free rotation up to 15 degrees with automatic fill")
        add("ed_perspective", "Perspective / Keystone", "Editor", "Vertical and horizontal keystone sliders with auto crop. Manual sliders only, no automatic detection.", state = FeatureImplState.PARTIAL)

        // 9f. Editor part 2 (round 4 / step 6)
        add("ed_mask_linear", "Linear Mask", "Editor", "Band mask with feather and invert; local exposure, contrast, saturation, warmth, blur")
        add("ed_mask_radial", "Radial Mask", "Editor", "Circular mask with feather and invert; same local adjustments")
        add("ed_mask_brush", "Brush Mask", "Editor", "Paint a mask with your finger. Mask is stored at quarter resolution, so edges are soft.")
        add("ed_tilt_shift", "Tilt-Shift / Miniature", "Editor", "Linear band + invert + blur. Blur is a box blur, not lens-accurate bokeh.", state = FeatureImplState.PARTIAL)
        add("ed_heal", "Healing Spot", "Editor", "Borrows the best-matching nearby patch and matches its tone. Good for blemishes and dust.", state = FeatureImplState.PARTIAL)
        add("ed_clone", "Clone Stamp", "Editor", "Copies from a source point with a feathered brush")
        add("ed_eraser", "Object Eraser (small objects)", "Editor", "A row of heal spots along your stroke. Not generative: large objects will look smeared.", state = FeatureImplState.PARTIAL)
        add("ed_text_overlay", "Text Overlay", "Editor", "Text with colour, size, rotation and position")
        add("ed_stickers", "Emoji Stickers", "Editor", "Emoji stickers drawn with the phone's emoji font; no sticker packs")
        add("ed_frames", "Photo Frames", "Editor", "White, black, polaroid and rounded frames")
        add("ed_layers", "Text / Sticker Layers", "Editor", "Reorder, hide and delete text and sticker layers. No pixel layers or blend modes.", state = FeatureImplState.PARTIAL)
        add("ed_collage", "Collage Maker", "Editor", "Up to 6 photos in 6 layouts with spacing and background; exports 2400 px")

        // 9g. On-device AI (round 4 / step 7) - ML Kit bundled models, no cloud
        add("ai_face_detect", "Face Detection", "On-device AI", "ML Kit face boxes and landmarks, fully on the phone", hw = "ML Kit model runs on CPU/GPU")
        add("ai_eye_smile", "Eye-Open and Smile Detection", "On-device AI", "Shown per face in Studio > Portrait. Not used as an automatic shutter.", state = FeatureImplState.PARTIAL)
        add("ai_skin_smooth", "Skin Smoothing", "On-device AI", "Edge-preserving blur limited to skin-coloured pixels inside the face. Works on detected faces only.", state = FeatureImplState.PARTIAL)
        add("ai_teeth_redeye", "Teeth Whitening and Red-Eye Fix", "On-device AI", "Landmark-based colour correction; may miss in unusual lighting", state = FeatureImplState.PARTIAL)
        add("ai_bg_blur", "Background Blur (person segmentation)", "On-device AI", "ML Kit selfie segmentation. People only; pets and objects are not separated. Beta model.", state = FeatureImplState.PARTIAL)
        add("ai_bg_replace", "Background Colour and Cut-out PNG", "On-device AI", "Solid colour background or transparent PNG of the person. Beta model.", state = FeatureImplState.PARTIAL)
        add("ai_people_filter", "Photos With Faces (gallery)", "On-device AI", "Scans the newest 150 photos and lists those that contain faces. It cannot recognise or group by person.", state = FeatureImplState.PARTIAL)

        // 9h. Video capture (round 4 / step 8)
        add("vid_fps", "Frame-rate Target (24/30/60)", "Video Capture", "Requested via CameraX target frame rate. The device picks the nearest range it supports, so it is a target, not a guarantee.", state = FeatureImplState.PARTIAL)
        add("vid_bitrate", "Video Bitrate Control", "Video Capture", "Target encoder bitrate 8-50 Mbps. The encoder may clamp it to what the hardware allows.", state = FeatureImplState.PARTIAL)
        add("vid_hdr_hevc", "HDR 10-bit Video (HLG)", "Video Capture", "Shown only when the camera reports HLG 10-bit support. Usually encodes as HEVC. Codec is chosen by the device; H.264/HEVC cannot be forced.", hw = "Needs 10-bit HDR camera + encoder")
        add("vid_slowmo", "Slow Motion (software)", "Video Capture", "Recorded normally, then retimed 2x or 4x. Real 120/240 fps high-speed capture is not exposed by CameraX. Result has no sound.", state = FeatureImplState.PARTIAL)
        add("vid_timelapse", "Time-lapse Video (speed-up)", "Video Capture", "Recorded normally, then sped up 8x/15x/30x with frame dropping. Not interval-frame capture. Result has no sound.", state = FeatureImplState.PARTIAL)
        add("vid_audio_meter", "Live Audio Meter", "Video Capture", "Level from CameraX recording stats while recording", state = FeatureImplState.IMPLEMENTED)
        add("vid_ext_mic", "External Microphone", "Video Capture", "Shows which input Android uses (wired, USB, Bluetooth or phone). Android routes the mic automatically; the app cannot force a choice.", state = FeatureImplState.PARTIAL)
        add("vid_snapshot", "Snapshot While Recording", "Video Capture", "Saves the viewfinder frame at preview resolution while video keeps recording. Not a full-sensor photo.", state = FeatureImplState.PARTIAL)

        // 9i. Video editing / Movie Maker (round 4 / step 9)
        add("mov_merge", "Merge Clips", "Video Editing", "Up to 10 clips joined in order with Media3. Clips with very different size or frame rate may be rescaled.", state = FeatureImplState.PARTIAL)
        add("mov_reverse", "Reverse Video", "Video Editing", "Built from frames, not a true reverse: 12 fps, first 12 s of the movie, no sound. Media3 has no reverse effect.", state = FeatureImplState.PARTIAL)
        add("mov_transitions", "Transitions (fade)", "Video Editing", "Fade through black only. Cross-dissolve and wipes are not available in Media3.", state = FeatureImplState.PARTIAL)
        add("mov_text", "Text and Subtitles", "Video Editing", "Timed captions burned into the video at the bottom. One style; no manual drag positioning and no .srt import.", state = FeatureImplState.PARTIAL)
        add("mov_music", "Background Music", "Video Editing", "Any audio file you pick, cut to movie length, with volume control. No beat sync or fade.", state = FeatureImplState.PARTIAL)
        add("mov_voiceover", "Voice-over Recording", "Video Editing", "Records with the microphone and mixes in on export. Recorded separately, not while the video plays.", state = FeatureImplState.PARTIAL)
        add("mov_audio_edit", "Audio Volume Mixing", "Video Editing", "Separate volume for original sound, music and voice-over. No equaliser or noise removal.", state = FeatureImplState.PARTIAL)
        add("mov_filters", "Video Filters (8 looks)", "Video Editing", "Colour looks built from saturation, contrast and channel gain", state = FeatureImplState.IMPLEMENTED)
        add("mov_lut", "Video LUT (.cube import)", "Video Editing", "3D .cube LUTs up to size 65. 1D LUTs are rejected.", state = FeatureImplState.IMPLEMENTED)
        add("mov_export", "Video Export Settings", "Video Editing", "Resolution 480/720/1080p, bitrate 4-20 Mbps, H.264 or HEVC. The phone's encoder decides what actually works.", state = FeatureImplState.PARTIAL)

        // 9j. Tools, gallery and customisation (round 4 / step 10)
        add("exp_meter", "Live Exposure Meter", "Camera Engine", "Shows how far the preview is from middle grey in EV. Reads the image after the camera's own exposure; it is not a calibrated spot meter.", state = FeatureImplState.PARTIAL)
        add("remote_shutter", "Remote Shutter (key based)", "Capture Engines", "Works with Bluetooth remotes and earphone buttons that send volume, camera or headset-hook keys. Not a custom Bluetooth protocol; remotes that use other keys will not work.", state = FeatureImplState.PARTIAL)
        add("slideshow", "Photo Slideshow", "Gallery & Tools", "Full-screen crossfade with slow zoom, 2 to 8 s per photo. No music or transitions menu.", state = FeatureImplState.PARTIAL)
        add("calc_dof", "Depth of Field and Field-of-View Calculator", "Gallery & Tools", "Standard optics formulas. You enter the real focal length and crop factor; the app does not read them from the camera.", state = FeatureImplState.IMPLEMENTED)
        add("calc_hyperfocal", "Hyperfocal and Exposure Calculator", "Gallery & Tools", "Hyperfocal distance, EV100, equivalent shutter and the Sunny 16 rule", state = FeatureImplState.IMPLEMENTED)
        add("sun_moon", "Golden Hour, Blue Hour and Moon Phase", "Gallery & Tools", "Sun times from a standard solar formula (a few minutes accurate) and moon phase. Uses last known location or typed coordinates. No moonrise/moonset and no AR overlay.", state = FeatureImplState.PARTIAL)
        add("tutorials", "Photography Tutorials", "Gallery & Tools", "10 short offline guides. Text only, no video lessons.", state = FeatureImplState.PARTIAL)
        add("social_templates", "Social Size Export", "Gallery & Tools", "7 fixed sizes (Instagram, Story/TikTok, YouTube, Facebook, X, Pinterest) with crop or fit. Saved to your gallery; no direct posting.", state = FeatureImplState.PARTIAL)
        add("custom_template", "Custom Look Presets", "Gallery & Tools", "Your own colour looks can be saved and reused. A freeform template or frame builder is not included.", state = FeatureImplState.PARTIAL)
        add("widget", "Home-screen Widget", "Customisation", "One-tap widget that opens the camera. It does not shoot from the widget.", state = FeatureImplState.PARTIAL)
        add("export_history", "Export History", "Security & Export", "Last 60 exports made by NexCam (time, kind, format). Not a file browser.", state = FeatureImplState.PARTIAL)

        // 10. Features on the roadmap that are NOT built yet. They are listed so the registry never overstates.
        NexPlannedFeatures.items.forEach { (id, name, cat, step) ->
            add(
                id = "plan_$id",
                name = name,
                cat = cat,
                desc = "Not built yet. Planned for step $step.",
                state = FeatureImplState.PLANNED,
                eval = { FeatureRuntimeStatus.UNSUPPORTED to "Planned for step $step" }
            )
        }

        return honest(entries)
    }

    /** Engine-backed shooting modes. Every other mode only applies recommended exposure / white balance settings. */
    private val engineModes = setOf(
        "mode_auto", "mode_pro", "mode_manual", "mode_hdr", "mode_night", "mode_super_res",
        "mode_astro", "mode_exposure_stack", "mode_raw_dng"
    )

    private val partialNotes = mapOf(
        "zoom_digital_100x" to "Software crop is capped at 8x beyond the lens range; quality drops quickly.",
        "comp_portrait_bokeh" to "Blur is centred on the focus point, not depth based.",
        "ai_off_portrait" to "Blur is centred on the focus point, not depth based.",
        "ai_cloud_enhance" to "Needs Firebase AI Logic and valid model names in your project.",
        "ai_cloud_erase" to "Needs Firebase AI Logic and valid model names in your project.",
        "ai_cloud_vision" to "Needs Firebase AI Logic and valid model names in your project.",
        "ai_cloud_brain" to "Needs Firebase AI Logic and valid model names in your project."
    )

    /** Final honesty pass: the default state must never claim more than the code does. */
    private fun honest(list: List<FeatureRegistryEntry>): List<FeatureRegistryEntry> = list.map { e ->
        when {
            e.id.startsWith("reg_mode_") -> {
                val modeId = e.id.removePrefix("reg_")
                if (modeId in engineModes) e.copy(implState = FeatureImplState.IMPLEMENTED)
                else e.copy(
                    implState = FeatureImplState.PRESET,
                    description = e.description + " (Applies recommended settings; no dedicated engine yet.)"
                )
            }
            e.id == "cam_raw_dng" -> e.copy(implState = FeatureImplState.LIMITED)
            e.id in partialNotes -> e.copy(
                implState = FeatureImplState.PARTIAL,
                description = e.description + " " + partialNotes.getValue(e.id)
            )
            else -> e
        }
    }
}
