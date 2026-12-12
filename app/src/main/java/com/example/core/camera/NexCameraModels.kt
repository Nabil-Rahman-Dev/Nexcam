package com.example.core.camera

enum class CaptureTab { PHOTO, VIDEO }

enum class FlashSetting(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On"),
    TORCH("Torch")
}

/** Photo output size. Sizes are targets: CameraX picks the closest size the sensor really offers. */
enum class PhotoResolution(val label: String, val width: Int, val height: Int) {
    AUTO("Auto", 0, 0),
    MAX("Max", 0, 0),
    HIGH("~12 MP", 4000, 3000),
    MEDIUM("~8 MP", 3264, 2448),
    LOW("~2 MP", 1600, 1200)
}

/** Creative capture engines. They combine ordinary photos in software; nothing here needs special hardware. */
enum class CaptureEngine(val label: String, val hint: String) {
    OFF("Off", ""),
    INTERVAL("Interval", "Saves one photo every few seconds. Tap the shutter to stop. Use it as a time-lapse frame sequence."),
    LONG_EXPOSURE("Long exposure", "Averages many frames for silky water and light trails. Use a tripod. Tap the shutter to finish early."),
    LIGHT_PAINTING("Light painting", "Keeps the brightest pixel of every frame. Move a light in the dark. Use a tripod."),
    STAR_TRAIL("Star trails", "Keeps the brightest pixel of every frame. Use many frames, a tripod and a dark sky."),
    DOUBLE_EXPOSURE("Double exposure", "Shoot frame 1, then frame the second subject and shoot again. The two are blended."),
    FOCUS_BRACKET("Focus bracket", "Saves a series at different focus distances. Needs a camera with manual focus."),
    FOCUS_STACK("Focus stack", "Merges a focus series into one sharp photo. Use a tripod; hand-held shots will show seams."),
    PANORAMA("Panorama", "Pan slowly and steadily to one side. Tap the shutter to finish. Simple strip stitching, no warping.")
}

enum class PhotoFormat(val label: String) {
    JPEG("JPEG"),
    HEIF("HEIF")
}

enum class AspectRatioOption(val label: String, val ratioValue: Float) {
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_1_1("1:1", 1f),
    RATIO_FULL("Full", 9f / 19.5f)
}

enum class GridOverlayType(val label: String) {
    NONE("Off"),
    THIRDS("Rule of Thirds"),
    GOLDEN("Golden Ratio"),
    SQUARE("Square"),
    DIAGONAL("Diagonal"),
    CENTER("Center Cross")
}

enum class ZoomStageType(val label: String) {
    OPTICAL("Optical"),
    SENSOR_CROP("Sensor Crop"),
    HYBRID("Hybrid"),
    DIGITAL("Digital"),
    AI_ENHANCED("AI Enhanced")
}

enum class WhiteBalancePreset(val label: String, val awbMode: Int) {
    AUTO("Auto", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_AUTO),
    DAYLIGHT("Daylight", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT),
    CLOUDY("Cloudy", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
    TUNGSTEN("Tungsten", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT),
    FLUORESCENT("Fluorescent", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT),
    SHADE("Shade", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_SHADE)
}

/** The three "personalities" of the viewfinder. */
enum class CameraStyle(val label: String) {
    NEX("Nex"),
    DSLR("DSLR"),
    ICAM("iCam")
}

enum class DriveMode(val label: String) {
    SINGLE("Single"),
    BURST("Burst x5"),
    BRACKET("Bracket ±2EV")
}

enum class MeteringMode(val label: String) {
    MATRIX("Matrix"),
    CENTER("Center"),
    SPOT("Spot")
}

/** Speed of the cinematic zoom, in octaves (doublings) per second. */
enum class SmoothZoomSpeed(val label: String, val octavesPerSec: Float) {
    SLOW("Slow", 0.30f),
    SMOOTH("Smooth", 0.60f),
    QUICK("Quick", 1.20f)
}

enum class VideoQualityOption(val label: String) {
    UHD_4K("4K UHD"),
    FHD_1080("1080p FHD"),
    HD_720("720p HD"),
    SD_480("480p SD")
}

data class LensStop(
    val label: String,
    val zoomRatio: Float,
    val stageType: ZoomStageType
)

data class ProCameraSettings(
    val manualEnabled: Boolean = false,
    val iso: Int = 200,
    val shutterSpeedNs: Long = 16_666_666L, // ~1/60s
    val focusDistance: Float = 0f, // 0 = infinity, >0 = closer
    val manualFocusEnabled: Boolean = false,
    val aeLocked: Boolean = false,
    /** Locks auto white balance at its current value (CONTROL_AWB_LOCK). */
    val awbLocked: Boolean = false,
    val whiteBalance: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val exposureCompensationIndex: Int = 0
)

data class CameraHudState(
    val captureTab: CaptureTab = CaptureTab.PHOTO,
    val activeModeId: String = "mode_auto",
    val activeModeName: String = "Auto",
    val isFrontCamera: Boolean = false,
    val flash: FlashSetting = FlashSetting.AUTO,
    val timerSeconds: Int = 0,
    val countdownRemaining: Int = 0,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val gridOverlay: GridOverlayType = GridOverlayType.THIRDS,
    val showHistogram: Boolean = true,
    val showHorizonLevel: Boolean = true,
    val showZebraClipping: Boolean = false,
    val showFocusPeaking: Boolean = false,
    val rawPlusJpeg: Boolean = false,
    val afLocked: Boolean = false,
    val captureEngine: CaptureEngine = CaptureEngine.OFF,
    val engineFrames: Int = 8,
    val engineIntervalSec: Int = 2,
    /** Instruction shown while an engine waits for you (e.g. second shot of a double exposure). */
    val engineHint: String? = null,
    val engineActive: Boolean = false,
    val showFalseColor: Boolean = false,
    val showRgbHistogram: Boolean = false,
    val photoResolution: PhotoResolution = PhotoResolution.AUTO,
    val photoFormat: PhotoFormat = PhotoFormat.JPEG,
    val hdrComputationalEnabled: Boolean = true,
    val multiFrameZoomSuperRes: Boolean = true,
    val selfieMirror: Boolean = true,
    val voiceShutterEnabled: Boolean = false,
    val voiceShutterListening: Boolean = false,
    val geotagEnabled: Boolean = false,
    val zoomRatio: Float = 1.0f,
    /** Where the zoom is heading. Equals [zoomRatio] unless smooth zoom is still gliding. */
    val zoomTargetRatio: Float = 1.0f,
    val smoothZoomEnabled: Boolean = false,
    val smoothZoomSpeed: SmoothZoomSpeed = SmoothZoomSpeed.SMOOTH,
    val cameraStyle: CameraStyle = CameraStyle.NEX,
    val driveMode: DriveMode = DriveMode.SINGLE,
    val meteringMode: MeteringMode = MeteringMode.MATRIX,
    /** Name of the colour look baked into saved photos (picture style / photographic style / LMC), if any. */
    val activeLookLabel: String? = null,
    /** DSLR aperture simulation: 0 = off, 1 = widest (strongest background blur). */
    val apertureBlur: Float = 0f,
    /** Last tap-to-focus point, normalised 0..1 in the preview. Centre of the sharp area for aperture blur. */
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    /** When a look/filter is active, also save the untouched photo next to the filtered one. */
    val saveOriginalToo: Boolean = false,
    val hardwareMinZoom: Float = 1.0f,
    val hardwareMaxZoom: Float = 8.0f,
    /** Highest zoom the UI exposes: hardware max extended by honest, capped digital crop. */
    val uiMaxZoom: Float = 20.0f,
    val zoomStageLabel: ZoomStageType = ZoomStageType.OPTICAL,
    val availableLensStops: List<LensStop> = listOf(
        LensStop("1x", 1.0f, ZoomStageType.OPTICAL),
        LensStop("2x", 2.0f, ZoomStageType.SENSOR_CROP),
        LensStop("5x", 5.0f, ZoomStageType.DIGITAL)
    ),
    val proSettings: ProCameraSettings = ProCameraSettings(),
    val showProDrawer: Boolean = false,
    val isCapturing: Boolean = false,
    val isComputationalProcessing: Boolean = false,
    val processingStatusMessage: String? = null,
    val isRecordingVideo: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val recordingElapsedSec: Long = 0L,
    val selectedVideoQuality: VideoQualityOption = VideoQualityOption.FHD_1080,
    val supportedVideoQualities: List<VideoQualityOption> = listOf(VideoQualityOption.FHD_1080, VideoQualityOption.HD_720),
    val videoStabilizationEnabled: Boolean = true,
    val videoAudioEnabled: Boolean = true,
    val videoFps: VideoFps = VideoFps.AUTO,
    val supportedVideoFps: List<VideoFps> = listOf(VideoFps.AUTO),
    val videoBitrate: VideoBitrate = VideoBitrate.AUTO,
    val videoSpecial: VideoSpecial = VideoSpecial.NORMAL,
    val videoHdr: Boolean = false,
    val videoHdrSupported: Boolean = false,
    val audioLevel: Float = 0f,
    val micSource: String = "Phone microphone",
    val videoPostStatus: String? = null,
    val snapshotBusy: Boolean = false,
    val orientationLocked: Boolean = false,
    val lastCapturedUri: String? = null,
    val lastCapturedInfo: String? = null,
    val cameraError: String? = null,
    val isCameraBound: Boolean = false
)

/** Persisted subset of [CameraHudState] restored on launch when "Remember camera settings" is on. */
data class SavedCameraSettings(
    val flash: String = FlashSetting.AUTO.name,
    val grid: String = GridOverlayType.THIRDS.name,
    val aspect: String = AspectRatioOption.RATIO_4_3.name,
    val timerSeconds: Int = 0,
    val hdr: Boolean = true,
    val histogram: Boolean = true,
    val horizon: Boolean = true,
    val zebra: Boolean = false,
    val smoothZoom: Boolean = false,
    val smoothZoomSpeed: String = SmoothZoomSpeed.SMOOTH.name,
    val cameraStyle: String = CameraStyle.NEX.name,
    val meteringMode: String = MeteringMode.MATRIX.name
)

fun CameraHudState.toSavedSettings() = SavedCameraSettings(
    flash = flash.name,
    grid = gridOverlay.name,
    aspect = aspectRatio.name,
    timerSeconds = timerSeconds,
    hdr = hdrComputationalEnabled,
    histogram = showHistogram,
    horizon = showHorizonLevel,
    zebra = showZebraClipping,
    smoothZoom = smoothZoomEnabled,
    smoothZoomSpeed = smoothZoomSpeed.name,
    cameraStyle = cameraStyle.name,
    meteringMode = meteringMode.name
)
