package com.example.core.data

import android.content.Context
import com.example.core.imaging.ColorGradeParams
import com.example.core.imaging.GradeParamsJson
import com.example.core.imaging.LmcMappedSetting
import com.example.core.imaging.LmcProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Keeps imported LMC profiles (already translated to colour params) as small JSON files. */
class LmcProfileStore(context: Context) {

    private val dir = File(context.filesDir, "lmc_profiles").apply { mkdirs() }

    fun list(): List<LmcProfile> =
        (dir.listFiles { f -> f.extension == "json" } ?: emptyArray())
            .sortedBy { it.name }
            .mapNotNull { read(it) }

    fun save(profile: LmcProfile): LmcProfile {
        val unique = uniqueName(profile.name)
        val named = profile.copy(name = unique)
        val json = JSONObject().apply {
            put("name", named.name)
            put("total", named.totalSettings)
            put("params", GradeParamsJson.toJsonObject(named.params))
            put("mapped", JSONArray().apply {
                named.mapped.forEach {
                    put(JSONObject().put("k", it.key).put("v", it.rawValue).put("e", it.effect))
                }
            })
        }
        fileFor(unique).writeText(json.toString())
        return named
    }

    fun delete(name: String) {
        runCatching { fileFor(name).delete() }
    }

    fun load(name: String): LmcProfile? = fileFor(name).takeIf { it.exists() }?.let { read(it) }

    private fun read(file: File): LmcProfile? = runCatching {
        val o = JSONObject(file.readText())
        val arr = o.optJSONArray("mapped") ?: JSONArray()
        LmcProfile(
            name = o.getString("name"),
            totalSettings = o.optInt("total", 0),
            mapped = (0 until arr.length()).map {
                val m = arr.getJSONObject(it)
                LmcMappedSetting(m.optString("k"), m.optString("v"), m.optString("e"))
            },
            params = o.optJSONObject("params")?.let { GradeParamsJson.fromJsonObject(it) } ?: ColorGradeParams()
        )
    }.getOrNull()

    private fun uniqueName(base: String): String {
        var candidate = base
        var n = 2
        while (fileFor(candidate).exists()) {
            candidate = "$base ($n)"
            n++
        }
        return candidate
    }

    /** File names come from user files, so only a safe, flat name is ever used on disk. */
    private fun fileFor(name: String): File {
        val safe = name.map { if (it.isLetterOrDigit() || it in " ._-") it else '_' }.joinToString("").trim().ifBlank { "profile" }
        return File(dir, "$safe.json")
    }
}
