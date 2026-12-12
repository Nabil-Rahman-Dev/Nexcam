package com.example.feature.studio

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VideoEditConfig(
    val sourceUri: String,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 15_000L,
    val rotationDegrees: Float = 0f,
    val speedFactor: Float = 1.0f,
    val muteAudio: Boolean = false,
    val squareCrop: Boolean = false
)

sealed interface VideoExportState {
    data object Idle : VideoExportState
    data class Exporting(val progressPercent: Int) : VideoExportState
    data class Success(val outputUri: String, val message: String) : VideoExportState
    data class Error(val message: String) : VideoExportState
}

class VideoTransformerHelper(private val context: Context) {
    private var activeTransformer: Transformer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressRunnable: Runnable? = null

    @OptIn(UnstableApi::class)
    fun startExport(
        config: VideoEditConfig,
        onState: (VideoExportState) -> Unit
    ) {
        cancelExport()
        val tempOut = File(context.cacheDir, "nex_vid_export_${System.currentTimeMillis()}.mp4")
        if (tempOut.exists()) tempOut.delete()

        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(config.trimStartMs.coerceAtLeast(0L))
            .apply {
                if (config.trimEndMs > config.trimStartMs) {
                    setEndPositionMs(config.trimEndMs)
                }
            }
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(config.sourceUri))
            .setClippingConfiguration(clipping)
            .build()

        val videoEffects = mutableListOf<Effect>()
        if (config.rotationDegrees != 0f) {
            videoEffects += ScaleAndRotateTransformation.Builder()
                .setRotationDegrees(config.rotationDegrees)
                .build()
        }
        if (config.squareCrop) {
            // True 1:1 center crop regardless of the source aspect ratio.
            videoEffects += Presentation.createForAspectRatio(1f, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
        }
        if (config.speedFactor != 1.0f) {
            videoEffects += SpeedChangeEffect(config.speedFactor)
            // Fast speed-ups would otherwise stack hundreds of frames per second into the encoder.
            if (config.speedFactor > 1.5f) {
                videoEffects += FrameDropEffect.createDefaultFrameDropEffect(30f)
            }
        }

        val audioProcessors = emptyList<AudioProcessor>()
        val editedBuilder = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(audioProcessors, videoEffects))
        // SpeedChangeEffect only retimes video frames. Keeping the untouched audio track would
        // desynchronise sound and picture, so audio is dropped whenever speed is changed.
        if (config.muteAudio || config.speedFactor != 1.0f) {
            editedBuilder.setRemoveAudio(true)
        }

        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                stopPolling()
                // Copying a large video into MediaStore must not block the main thread.
                Thread {
                    val savedUri = publishVideoToMediaStore(tempOut)
                    tempOut.delete()
                    mainHandler.post {
                        if (savedUri != null) {
                            onState(VideoExportState.Success(savedUri.toString(), "Video exported to DCIM/NexCam"))
                        } else {
                            onState(VideoExportState.Error("Failed saving exported video to MediaStore"))
                        }
                    }
                }.start()
            }

            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                stopPolling()
                tempOut.delete()
                onState(VideoExportState.Error(exportException.localizedMessage ?: "Video export failed"))
            }
        }

        val transformer = Transformer.Builder(context)
            .addListener(listener)
            .build()
        activeTransformer = transformer

        onState(VideoExportState.Exporting(0))
        transformer.start(editedBuilder.build(), tempOut.absolutePath)

        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val t = activeTransformer ?: return
                val state = t.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onState(VideoExportState.Exporting(holder.progress))
                }
                mainHandler.postDelayed(this, 250L)
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, 250L)
    }

    @OptIn(UnstableApi::class)
    fun cancelExport() {
        stopPolling()
        activeTransformer?.cancel()
        activeTransformer = null
    }

    private fun stopPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun publishVideoToMediaStore(file: File): Uri? {
        if (!file.exists()) return null
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "NEX_VID_EDIT_$timestamp.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/NexCam")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }
}
