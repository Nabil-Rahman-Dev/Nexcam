package com.example.core.capabilities

import android.app.ActivityManager
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.MediaCodecList
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.util.Range
import android.util.Size
import android.util.SizeF
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

data class CameraHardwareInfo(
    val cameraId: String,
    val facing: String,
    val isBack: Boolean,
    val isFront: Boolean,
    val hardwareLevel: String,
    val focalLengthsMm: List<Float>,
    val apertures: List<Float>,
    val sensorSizeMm: SizeF?,
    val maxPhotoSize: Size?,
    val maxPhotoMegapixels: Double,
    val supportsRaw: Boolean,
    val supportsManualSensor: Boolean,
    val supportsManualPostProcessing: Boolean,
    val supportsBurst: Boolean,
    val supportsLogicalMultiCamera: Boolean,
    val physicalCameraIds: List<String>,
    val supportsOis: Boolean,
    val supportsEis: Boolean,
    val supportsFlash: Boolean,
    val supportsTenBitHdr: Boolean,
    val isoRange: Range<Int>?,
    val exposureTimeRangeNs: Range<Long>?,
    val minFocusDistanceDiopters: Float,
    val evRange: Range<Int>?,
    val supportedFpsRanges: List<Range<Int>>
)

data class VideoEncoderCapability(
    val mimeType: String,
    val codecName: String,
    val isHardwareAccelerated: Boolean
)

data class DeviceCapabilityReport(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val apiLevel: Int,
    val cameras: List<CameraHardwareInfo>,
    val supportsConcurrentCameras: Boolean,
    val videoEncoders: List<VideoEncoderCapability>,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val isLowRamDevice: Boolean,
    val availableStorageMb: Long,
    val thermalStatusLabel: String,
    val isThermalThrottled: Boolean,
    val detectedLensesSummary: String,
    val generatedAtEpochMs: Long
) {
    val primaryBackCamera: CameraHardwareInfo?
        get() = cameras.firstOrNull { it.isBack } ?: cameras.firstOrNull()

    val primaryFrontCamera: CameraHardwareInfo?
        get() = cameras.firstOrNull { it.isFront }

    val anySupportsRaw: Boolean
        get() = cameras.any { it.supportsRaw }

    val anySupportsManualControls: Boolean
        get() = cameras.any { it.supportsManualSensor }

    val anySupportsOisOrEis: Boolean
        get() = cameras.any { it.supportsOis || it.supportsEis }

    val anySupportsTenBitHdr: Boolean
        get() = cameras.any { it.supportsTenBitHdr }

    fun toExportableText(): String = buildString {
        appendLine("NexCam Device Camera Capability Report")
        appendLine("Device: $manufacturer $model (Android $androidVersion, API $apiLevel)")
        appendLine("RAM: ${availableRamMb}MB free / ${totalRamMb}MB total (lowRam=$isLowRamDevice)")
        appendLine("Storage Free: ${availableStorageMb}MB | Thermal: $thermalStatusLabel")
        appendLine("Concurrent Cameras: $supportsConcurrentCameras")
        appendLine("Lenses: $detectedLensesSummary")
        appendLine()
        cameras.forEach { cam ->
            appendLine("Camera ${cam.cameraId} [${cam.facing}] - Level: ${cam.hardwareLevel}")
            appendLine("  Max Photo: ${cam.maxPhotoSize?.width ?: 0}x${cam.maxPhotoSize?.height ?: 0} (${String.format("%.1f", cam.maxPhotoMegapixels)} MP)")
            appendLine("  Focal Lengths: ${cam.focalLengthsMm.joinToString { "${it}mm" }} | Apertures: ${cam.apertures.joinToString { "f/$it" }}")
            appendLine("  RAW: ${cam.supportsRaw} | Manual Sensor: ${cam.supportsManualSensor} | OIS: ${cam.supportsOis} | EIS: ${cam.supportsEis}")
            appendLine("  Flash: ${cam.supportsFlash} | 10-bit HDR: ${cam.supportsTenBitHdr} | Burst: ${cam.supportsBurst}")
            appendLine("  ISO: ${cam.isoRange ?: "Auto"} | Shutter(ns): ${cam.exposureTimeRangeNs ?: "Auto"}")
            appendLine("  FPS Ranges: ${cam.supportedFpsRanges.joinToString()}")
        }
        appendLine()
        appendLine("Video Encoders:")
        videoEncoders.take(10).forEach { enc ->
            appendLine("  ${enc.mimeType} -> ${enc.codecName} (HW=${enc.isHardwareAccelerated})")
        }
    }
}

class DeviceCapabilityManager(private val context: Context) {
    private val _report = MutableStateFlow(inspectDevice())
    val report: StateFlow<DeviceCapabilityReport> = _report.asStateFlow()

    fun refresh() {
        _report.value = inspectDevice()
    }

    fun inspectDevice(): DeviceCapabilityReport {
        val cameras = inspectCameras()
        val concurrent = inspectConcurrentSupport()
        val encoders = inspectVideoEncoders()
        val memInfo = ActivityManager.MemoryInfo()
        val activityManager = runCatching {
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        }.getOrNull()
        runCatching { activityManager?.getMemoryInfo(memInfo) }

        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val isLowRam = runCatching { activityManager?.isLowRamDevice }.getOrNull() ?: false

        val availStorageMb = runCatching {
            val statFs = StatFs(Environment.getDataDirectory().path)
            (statFs.availableBlocksLong * statFs.blockSizeLong) / (1024L * 1024L)
        }.getOrDefault(0L)

        val (thermalLabel, isThrottled) = inspectThermalStatus()

        val lensTags = buildList {
            val back = cameras.firstOrNull { it.isBack }
            val focalCount = back?.focalLengthsMm?.distinct()?.size ?: 0
            if (cameras.any { it.isBack }) add("Rear")
            if (cameras.any { it.isFront }) add("Front")
            if ((back?.physicalCameraIds?.size ?: 0) > 1 || focalCount > 1) add("Multi-Lens ($focalCount focal lengths)")
            if (cameras.any { it.supportsRaw }) add("RAW/DNG")
        }.ifEmpty { listOf("No hardware cameras reported") }.joinToString(" · ")

        return DeviceCapabilityReport(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            apiLevel = Build.VERSION.SDK_INT,
            cameras = cameras,
            supportsConcurrentCameras = concurrent,
            videoEncoders = encoders,
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            isLowRamDevice = isLowRam,
            availableStorageMb = availStorageMb,
            thermalStatusLabel = thermalLabel,
            isThermalThrottled = isThrottled,
            detectedLensesSummary = lensTags,
            generatedAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun inspectCameras(): List<CameraHardwareInfo> {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return emptyList()
        return try {
            manager.cameraIdList.mapNotNull { id ->
                try {
                    val chars = manager.getCameraCharacteristics(id)
                    val facingInt = chars.get(CameraCharacteristics.LENS_FACING)
                    val facing = when (facingInt) {
                        CameraCharacteristics.LENS_FACING_BACK -> "Rear"
                        CameraCharacteristics.LENS_FACING_FRONT -> "Front"
                        CameraCharacteristics.LENS_FACING_EXTERNAL -> "External"
                        else -> "Unknown"
                    }
                    val levelInt = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
                    val level = when (levelInt) {
                        CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
                        CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                        CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                        CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                        CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
                        else -> "UNKNOWN"
                    }
                    val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toSet().orEmpty()
                    val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()
                    val maxSize = jpegSizes.maxByOrNull { it.width.toLong() * it.height.toLong() }
                    val maxMp = if (maxSize != null) (maxSize.width.toDouble() * maxSize.height.toDouble()) / 1_000_000.0 else 0.0

                    val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)?.toList().orEmpty()
                    val eisModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)?.toList().orEmpty()
                    val physicalIds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        chars.physicalCameraIds.toList()
                    } else emptyList()

                    val supportsTenBit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_DYNAMIC_RANGE_TEN_BIT)
                    } else false

                    CameraHardwareInfo(
                        cameraId = id,
                        facing = facing,
                        isBack = facingInt == CameraCharacteristics.LENS_FACING_BACK,
                        isFront = facingInt == CameraCharacteristics.LENS_FACING_FRONT,
                        hardwareLevel = level,
                        focalLengthsMm = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList().orEmpty(),
                        apertures = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.toList().orEmpty(),
                        sensorSizeMm = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE),
                        maxPhotoSize = maxSize,
                        maxPhotoMegapixels = (maxMp * 10.0).roundToInt() / 10.0,
                        supportsRaw = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW),
                        supportsManualSensor = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR),
                        supportsManualPostProcessing = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING),
                        supportsBurst = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE),
                        supportsLogicalMultiCamera = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
                        } else false,
                        physicalCameraIds = physicalIds,
                        supportsOis = oisModes.any { it == CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON },
                        supportsEis = eisModes.any { it != CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF },
                        supportsFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true,
                        supportsTenBitHdr = supportsTenBit,
                        isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
                        exposureTimeRangeNs = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
                        minFocusDistanceDiopters = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
                        evRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE),
                        supportedFpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.toList().orEmpty()
                    )
                } catch (_: Exception) {
                    null
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun inspectConcurrentSupport(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        return try {
            manager.concurrentCameraIds.isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    private fun inspectVideoEncoders(): List<VideoEncoderCapability> {
        return try {
            val targetMimes = setOf("video/avc", "video/hevc", "video/av01")
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { it.isEncoder }
                .flatMap { info ->
                    info.supportedTypes
                        .filter { it.lowercase() in targetMimes }
                        .map { mime ->
                            val hw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                info.isHardwareAccelerated
                            } else {
                                !info.name.startsWith("OMX.google.") && !info.name.startsWith("c2.android.")
                            }
                            VideoEncoderCapability(mime, info.name, hw)
                        }
                }
                .distinctBy { "${it.mimeType}:${it.codecName}" }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun inspectThermalStatus(): Pair<String, Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "Normal (API <29)" to false
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return "Unknown" to false
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal" to false
                PowerManager.THERMAL_STATUS_LIGHT -> "Light Warmth" to false
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate Heat" to true
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe Thermal Load" to true
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical Thermal Load" to true
                PowerManager.THERMAL_STATUS_EMERGENCY, PowerManager.THERMAL_STATUS_SHUTDOWN -> "Emergency Thermal" to true
                else -> "Nominal" to false
            }
        } catch (_: Exception) {
            "Unknown" to false
        }
    }
}
