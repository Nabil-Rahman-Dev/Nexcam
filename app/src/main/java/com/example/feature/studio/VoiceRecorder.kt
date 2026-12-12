package com.example.feature.studio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/** Records a voice-over to an AAC .m4a file in the cache. Needs RECORD_AUDIO already granted. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    val isRecording get() = recorder != null

    fun start(): Boolean {
        stop()
        val out = File(context.cacheDir, "nex_voice_${System.currentTimeMillis()}.m4a")
        return try {
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(128_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(out.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            file = out
            true
        } catch (_: Exception) {
            runCatching { recorder?.release() }
            recorder = null
            out.delete()
            false
        }
    }

    /** Stops and returns the recorded file, or null when nothing usable was captured. */
    fun stop(): File? {
        val r = recorder ?: return null
        recorder = null
        val f = file
        file = null
        val ok = runCatching { r.stop() }.isSuccess
        runCatching { r.release() }
        return if (ok && f != null && f.length() > 0L) f else { f?.delete(); null }
    }
}
