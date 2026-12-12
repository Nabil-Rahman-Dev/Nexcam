package com.example.core.camera

import kotlin.math.log10

/** Target frame rate the user asks for. [fps] = 0 means "let the device decide". */
enum class VideoFps(val label: String, val fps: Int) {
    AUTO("FPS Auto", 0),
    FPS24("24 fps", 24),
    FPS30("30 fps", 30),
    FPS60("60 fps", 60)
}

/** Target encoder bitrate. [bps] = 0 means the CameraX default for the chosen quality. */
enum class VideoBitrate(val label: String, val bps: Int) {
    AUTO("Bitrate Auto", 0),
    LOW("Low 8 Mbps", 8_000_000),
    MEDIUM("Medium 16 Mbps", 16_000_000),
    HIGH("High 32 Mbps", 32_000_000),
    MAX("Max 50 Mbps", 50_000_000)
}

/**
 * Software speed modes. Real high-speed (120/240 fps) recording needs a Camera2 constrained
 * high-speed session that CameraX does not expose, so slow-motion here is recorded normally and
 * stretched afterwards. Time-lapse is recorded normally and sped up afterwards.
 */
enum class VideoSpecial(val label: String, val speed: Float, val note: String) {
    NORMAL("Normal", 1f, ""),
    SLOW_2X("Slow 2x", 0.5f, "Software slow-motion. Smooth only when 60 fps is available. No sound."),
    SLOW_4X("Slow 4x", 0.25f, "Software slow-motion. Frames are stretched, so it looks choppy. No sound."),
    TIMELAPSE_8X("Time-lapse 8x", 8f, "Recorded normally then sped up. No sound."),
    TIMELAPSE_15X("Time-lapse 15x", 15f, "Recorded normally then sped up. No sound."),
    TIMELAPSE_30X("Time-lapse 30x", 30f, "Recorded normally then sped up. No sound.");

    val isSlow get() = speed < 1f
    val isTimelapse get() = speed > 1f
}

object NexVideoOptions {
    /** Frame rates the camera reports as supported; [ranges] are (lower, upper) pairs. */
    fun supportedFps(ranges: List<Pair<Int, Int>>): List<VideoFps> =
        VideoFps.entries.filter { opt ->
            opt == VideoFps.AUTO || ranges.any { opt.fps in it.first..it.second }
        }

    /** Slow-motion asks for 60 fps when the user left FPS on Auto and the device can do it. */
    fun effectiveFps(selected: VideoFps, special: VideoSpecial, supported: List<VideoFps>): Int = when {
        selected != VideoFps.AUTO -> if (selected in supported) selected.fps else 0
        special.isSlow && VideoFps.FPS60 in supported -> 60
        else -> 0
    }

    /** Amplitude from CameraX may be 0..1 or the older 0..32767 range; returns 0..1. */
    fun normaliseAmplitude(raw: Double): Float {
        if (raw.isNaN() || raw < 0.0) return 0f
        val v = if (raw > 1.0) raw / 32767.0 else raw
        return v.coerceIn(0.0, 1.0).toFloat()
    }

    /** Meter position 0..1 on a -60..0 dBFS scale, so quiet sounds still move the bar. */
    fun meterPosition(level: Float): Float {
        if (level <= 0f) return 0f
        val db = 20.0 * log10(level.toDouble())
        return ((db + 60.0) / 60.0).coerceIn(0.0, 1.0).toFloat()
    }

    fun outputDurationSec(inputSec: Float, special: VideoSpecial): Float = inputSec / special.speed
}
