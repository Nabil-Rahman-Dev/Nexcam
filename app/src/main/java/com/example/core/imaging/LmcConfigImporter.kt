package com.example.core.imaging

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory

/** One setting of an imported LMC config that was translated into a colour adjustment. */
data class LmcMappedSetting(val key: String, val rawValue: String, val effect: String)

data class LmcProfile(
    val name: String,
    val totalSettings: Int,
    val mapped: List<LmcMappedSetting>,
    val params: ColorGradeParams
) {
    val recognizedCount: Int get() = mapped.size
}

/**
 * Reads LMC / GCam-port config files (an Android SharedPreferences style XML:
 * `<map><int name=".." value=".."/><string name="..">..</string>…</map>`).
 *
 * Honest scope: those configs mostly tune Google's native HDR+ pipeline, which cannot run inside
 * CameraX. Only settings that describe the *look* (saturation, contrast, sharpness, shadows,
 * highlights, brightness, noise reduction, vignette, warmth, tint) are recognised and translated
 * into a colour grade. Everything else is counted but ignored, and the profile screen says so.
 */
object LmcConfigImporter {

    const val MAX_BYTES = 2 * 1024 * 1024

    class LmcParseException(message: String) : Exception(message)

    fun parse(stream: InputStream, fallbackName: String): LmcProfile {
        val bytes = stream.use { it.readNBytesCapped(MAX_BYTES) }
        return parse(bytes, fallbackName)
    }

    fun parse(bytes: ByteArray, fallbackName: String): LmcProfile {
        if (bytes.isEmpty()) throw LmcParseException("The file is empty")
        val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.UTF_8)
        // Config files never need DTDs; refusing them closes the XXE / entity-expansion door.
        if (head.contains("<!DOCTYPE", ignoreCase = true) || head.contains("<!ENTITY", ignoreCase = true)) {
            throw LmcParseException("DOCTYPE/ENTITY declarations are not allowed in config files")
        }

        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val doc = try {
            factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        } catch (e: Exception) {
            throw LmcParseException("This is not a valid XML file")
        }

        val entries = LinkedHashMap<String, String>()
        collect(doc.documentElement, entries)
        if (entries.isEmpty()) throw LmcParseException("No settings found in this file")

        val mapped = ArrayList<LmcMappedSetting>()
        val acc = Accumulator()
        for ((key, value) in entries) {
            val num = value.trim().toFloatOrNull()?.takeIf { it.isFinite() } ?: continue
            val m = mapKey(key.lowercase(), num) ?: continue
            acc.add(m.first, m.second)
            mapped += LmcMappedSetting(key, value.trim(), "${m.first.label} ${formatSigned(m.second)}")
        }
        return LmcProfile(
            name = fallbackName.take(40).ifBlank { "LMC profile" },
            totalSettings = entries.size,
            mapped = mapped,
            params = acc.build()
        )
    }

    // ---- XML walking -------------------------------------------------------------------------

    private fun collect(root: Element, out: MutableMap<String, String>) {
        val stack = ArrayDeque<Element>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < 20_000) {
            val el = stack.removeLast()
            visited++
            val name = el.getAttribute("name")
            if (name.isNotBlank() && !out.containsKey(name)) {
                val v = if (el.hasAttribute("value")) el.getAttribute("value") else el.textContent.orEmpty()
                if (v.length <= 256) out[name] = v
            }
            val kids = el.childNodes
            for (i in kids.length - 1 downTo 0) {
                (kids.item(i) as? Element)?.let { stack.addLast(it) }
            }
        }
    }

    private fun java.io.InputStream.readNBytesCapped(max: Int): ByteArray {
        val buf = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val n = read(chunk)
            if (n <= 0) break
            buf.write(chunk, 0, n)
            if (buf.size() > max) throw LmcParseException("File is too large for a config (max 2 MB)")
        }
        return buf.toByteArray()
    }

    // ---- key → adjustment mapping ------------------------------------------------------------

    internal enum class Target(val label: String) {
        SATURATION("Saturation"), CONTRAST("Contrast"), SHARPNESS("Sharpness"), SHADOWS("Shadows"),
        HIGHLIGHTS("Highlights"), EXPOSURE("Brightness"), NOISE("Noise reduction"),
        VIGNETTE("Vignette"), WARMTH("Warmth"), TINT("Tint")
    }

    private val rules: List<Pair<List<String>, Target>> = listOf(
        listOf("saturat") to Target.SATURATION,
        listOf("contrast") to Target.CONTRAST,
        listOf("sharp") to Target.SHARPNESS,
        listOf("shadow") to Target.SHADOWS,
        listOf("highlight") to Target.HIGHLIGHTS,
        listOf("brightness", "exposure") to Target.EXPOSURE,
        listOf("noise", "denois") to Target.NOISE,
        listOf("vignet") to Target.VIGNETTE,
        listOf("warmth", "temperature", "color_temp") to Target.WARMTH,
        listOf("tint") to Target.TINT
    )

    /**
     * Value scales differ between config versions, so we accept the common ones:
     *  - 0.3 … 3.0  multiplier around 1.0      → (v − 1) × 0.8
     *  - −1 … 0.3   signed fraction            → v
     *  - 3 … 100    percent slider, 50 = none  → (v − 50) / 100
     *  - −100 … −1  signed percent             → v / 100
     */
    internal fun normalize(v: Float): Float? = when {
        v in 0.3f..3.0f -> (v - 1f) * 0.8f
        v in -1f..0.3f -> v
        v > 3f && v <= 100f -> (v - 50f) / 100f
        v < -1f && v >= -100f -> v / 100f
        else -> null
    }

    internal fun mapKey(lowerKey: String, value: Float): Pair<Target, Float>? {
        // Skip flags such as "pref_saturation_enabled".
        if (lowerKey.endsWith("_enabled") || lowerKey.endsWith("_enable") || lowerKey.contains("_switch")) return null
        val target = rules.firstOrNull { (words, _) -> words.any { lowerKey.contains(it) } }?.second ?: return null
        val n = normalize(value) ?: return null
        return target to n
    }

    private class Accumulator {
        private val sums = HashMap<Target, Float>()
        fun add(t: Target, v: Float) { sums[t] = (sums[t] ?: 0f) + v }
        private fun signed(t: Target) = (sums[t] ?: 0f).coerceIn(-0.4f, 0.4f)
        private fun positive(t: Target) = (sums[t] ?: 0f).coerceIn(0f, 0.6f)
        fun build() = ColorGradeParams(
            saturation = signed(Target.SATURATION),
            contrast = signed(Target.CONTRAST),
            sharpness = positive(Target.SHARPNESS),
            shadows = signed(Target.SHADOWS),
            highlights = signed(Target.HIGHLIGHTS),
            exposureEv = signed(Target.EXPOSURE) * 1.0f,
            noiseReduction = positive(Target.NOISE),
            vignette = positive(Target.VIGNETTE),
            warmth = signed(Target.WARMTH),
            tint = signed(Target.TINT)
        )
    }

    private fun formatSigned(v: Float): String = String.format(java.util.Locale.US, "%+.2f", v)
}
