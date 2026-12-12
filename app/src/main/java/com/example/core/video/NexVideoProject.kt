package com.example.core.video

import kotlin.math.ceil
import kotlin.math.min

/** One caption shown on the exported movie between [startMs] and [endMs]. */
data class Subtitle(val startMs: Long, val endMs: Long, val text: String)

enum class MovieTransition(val label: String, val fadeMs: Long) {
    NONE("No transition", 0L),
    FADE("Fade through black", 500L),
    SLOW_FADE("Slow fade through black", 1000L)
}

/** Colour-look presets for video. All are simple per-channel / saturation / contrast maths. */
enum class MovieLook(
    val label: String,
    val saturation: Float,
    val contrast: Float,
    val brightness: Float,
    val red: Float,
    val green: Float,
    val blue: Float
) {
    NONE("Original", 0f, 0f, 0f, 1f, 1f, 1f),
    VIVID("Vivid", 35f, 0.15f, 0f, 1f, 1f, 1f),
    WARM("Warm", 5f, 0.05f, 0.02f, 1.10f, 1.0f, 0.88f),
    COOL("Cool", 0f, 0.05f, 0f, 0.90f, 1.0f, 1.12f),
    BW("Black & white", -100f, 0.15f, 0f, 1f, 1f, 1f),
    FADED("Faded film", -25f, -0.18f, 0.06f, 1.02f, 1f, 0.98f),
    CINEMA("Cinematic", -5f, 0.20f, -0.02f, 1.08f, 0.98f, 0.92f),
    DREAMY("Dreamy", 15f, -0.10f, 0.08f, 1.04f, 1.0f, 1.06f)
}

enum class MovieResolution(val label: String, val height: Int) {
    ORIGINAL("Original", 0),
    P480("480p", 480),
    P720("720p", 720),
    P1080("1080p", 1080)
}

enum class MovieCodec(val label: String) { AUTO("Auto"), H264("H.264"), HEVC("HEVC / H.265") }

enum class MovieBitrate(val label: String, val bps: Int) {
    AUTO("Auto", 0),
    LOW("4 Mbps", 4_000_000),
    MID("10 Mbps", 10_000_000),
    HIGH("20 Mbps", 20_000_000)
}

object NexVideoProject {
    const val MAX_CLIPS = 10
    const val REVERSE_MAX_MS = 12_000L
    const val REVERSE_FPS = 12

    /** The caption visible at [timeUs], or null. */
    fun subtitleAt(list: List<Subtitle>, timeUs: Long): Subtitle? {
        val ms = timeUs / 1000L
        return list.firstOrNull { ms >= it.startMs && ms < it.endMs && it.text.isNotBlank() }
    }

    /**
     * Brightness multiplier 0..1 for a clip that fades in at its start and out at its end.
     * Used for "fade through black" transitions between clips.
     */
    fun fadeFactor(timeUs: Long, durationUs: Long, fadeUs: Long): Float {
        if (fadeUs <= 0L || durationUs <= 0L) return 1f
        val f = min(fadeUs, durationUs / 2)
        if (f <= 0L) return 1f
        val t = timeUs.coerceIn(0L, durationUs)
        val inF = if (t < f) t.toFloat() / f else 1f
        val outF = if (t > durationUs - f) (durationUs - t).toFloat() / f else 1f
        return min(inF, outF).coerceIn(0f, 1f)
    }

    /** Timestamps (µs) to grab for a reversed clip, newest frame first. */
    fun reverseFramePlan(durationMs: Long, fps: Int = REVERSE_FPS, maxMs: Long = REVERSE_MAX_MS): List<Long> {
        if (durationMs <= 0L || fps <= 0) return emptyList()
        val usable = min(durationMs, maxMs)
        val count = ceil(usable * fps / 1000.0).toInt().coerceAtLeast(1)
        val stepUs = 1_000_000L / fps
        val lastUs = (usable * 1000L - 1L).coerceAtLeast(0L)
        return (0 until count).map { i -> min(i * stepUs, lastUs) }.reversed()
    }

    /** Warning lines for the user, e.g. things that will be dropped. Empty = nothing to warn about. */
    fun warnings(
        clipCount: Int,
        reverse: Boolean,
        totalMs: Long,
        hasMusicOrVoice: Boolean,
        speedSomewhere: Boolean
    ): List<String> = buildList {
        if (clipCount > MAX_CLIPS) add("At most $MAX_CLIPS clips.")
        if (reverse) {
            add("Reverse is built from frames: 12 fps, first ${REVERSE_MAX_MS / 1000} s of the whole movie, original sound is dropped.")
            if (totalMs > REVERSE_MAX_MS) add("Movie is longer than ${REVERSE_MAX_MS / 1000} s, so only that part is reversed.")
        }
        if (speedSomewhere && hasMusicOrVoice) add("Music is added after retiming; original sound stays off.")
    }
}

/** Parser for Adobe/Resolve `.cube` 3D LUT text files. */
object NexCubeLut {
    class Cube(val size: Int, val argb: IntArray) {
        /** cube[r][g][b] as ARGB ints, the layout Media3 SingleColorLut.createFromCube expects. */
        fun toArray3d(): Array<Array<IntArray>> =
            Array(size) { r -> Array(size) { g -> IntArray(size) { b -> argb[(b * size + g) * size + r] } } }
    }

    const val MAX_SIZE = 65

    fun parse(text: String): Cube? {
        var size = 0
        val values = ArrayList<Float>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(Regex("\\s+"))
            when {
                parts[0] == "LUT_3D_SIZE" -> size = parts.getOrNull(1)?.toIntOrNull() ?: return null
                parts[0] == "LUT_1D_SIZE" -> return null
                parts[0] == "TITLE" || parts[0] == "DOMAIN_MIN" || parts[0] == "DOMAIN_MAX" ||
                    parts[0] == "LUT_3D_INPUT_RANGE" || parts[0] == "LUT_1D_INPUT_RANGE" -> Unit
                parts.size >= 3 -> {
                    val r = parts[0].toFloatOrNull() ?: continue
                    val g = parts[1].toFloatOrNull() ?: continue
                    val b = parts[2].toFloatOrNull() ?: continue
                    values += r; values += g; values += b
                }
            }
        }
        if (size < 2 || size > MAX_SIZE) return null
        if (values.size != size * size * size * 3) return null
        val out = IntArray(size * size * size) { i ->
            fun c(v: Float) = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            (0xFF shl 24) or (c(values[i * 3]) shl 16) or (c(values[i * 3 + 1]) shl 8) or c(values[i * 3 + 2])
        }
        return Cube(size, out)
    }
}
