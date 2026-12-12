package com.example.core.tools

import android.content.Context

data class ExportLogEntry(val timeMs: Long, val kind: String, val format: String, val uri: String)

/** Small on-device list of the last exports. Stored as plain text lines in SharedPreferences. */
object NexExportLog {
    private const val PREFS = "nex_export_log"
    private const val KEY = "entries"
    const val MAX = 60

    fun encode(list: List<ExportLogEntry>): String =
        list.joinToString("\n") { listOf(it.timeMs.toString(), esc(it.kind), esc(it.format), esc(it.uri)).joinToString("\t") }

    fun decode(text: String): List<ExportLogEntry> =
        text.lineSequence().mapNotNull { line ->
            val p = line.split("\t")
            val t = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            if (p.size < 4) null else ExportLogEntry(t, unesc(p[1]), unesc(p[2]), unesc(p[3]))
        }.toList()

    /** Newest first, capped at [MAX]. */
    fun append(list: List<ExportLogEntry>, entry: ExportLogEntry): List<ExportLogEntry> =
        (listOf(entry) + list).take(MAX)

    fun load(context: Context): List<ExportLogEntry> =
        decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: "")

    fun record(context: Context, kind: String, format: String, uri: String) {
        runCatching {
            val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val cur = decode(sp.getString(KEY, "") ?: "")
            sp.edit().putString(KEY, encode(append(cur, ExportLogEntry(System.currentTimeMillis(), kind, format, uri)))).apply()
        }
    }

    fun clear(context: Context) {
        runCatching { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply() }
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")
    private fun unesc(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) { 't' -> sb.append('\t'); 'n' -> sb.append('\n'); else -> sb.append(s[i + 1]) }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }
}
