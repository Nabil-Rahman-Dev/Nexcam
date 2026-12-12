package com.example.feature.studio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.SpannableString
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.SingleColorLut
import androidx.media3.effect.TextOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.core.video.MovieBitrate
import com.example.core.video.MovieCodec
import com.example.core.video.MovieLook
import com.example.core.video.MovieResolution
import com.example.core.video.MovieTransition
import com.example.core.video.NexCubeLut
import com.example.core.video.NexVideoProject
import com.example.core.video.Subtitle
import com.google.common.collect.ImmutableList
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

data class MovieClip(val uri: String, val durationMs: Long)

data class MovieProject(
    val clips: List<MovieClip> = emptyList(),
    val reverse: Boolean = false,
    val transition: MovieTransition = MovieTransition.NONE,
    val look: MovieLook = MovieLook.NONE,
    val cubeLut: NexCubeLut.Cube? = null,
    val cubeLutName: String? = null,
    val subtitles: List<Subtitle> = emptyList(),
    val musicUri: String? = null,
    val musicName: String? = null,
    val musicVolume: Float = 0.8f,
    val voicePath: String? = null,
    val voiceVolume: Float = 1.0f,
    val originalVolume: Float = 1.0f,
    val resolution: MovieResolution = MovieResolution.ORIGINAL,
    val codec: MovieCodec = MovieCodec.AUTO,
    val bitrate: MovieBitrate = MovieBitrate.AUTO
) {
    val totalMs: Long get() = clips.sumOf { it.durationMs }
}

/** Builds and runs a Media3 Composition for a [MovieProject]. Output is saved to DCIM/NexCam. */
class MovieExporter(private val context: Context) {
    private var transformer: Transformer? = null
    private val main = Handler(Looper.getMainLooper())
    private var poll: Runnable? = null

    fun cancel() {
        poll?.let { main.removeCallbacks(it) }
        poll = null
        transformer?.cancel()
        transformer = null
    }

    fun clipDurationMs(uri: String): Long = runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, Uri.parse(uri))
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            r.release()
        }
    }.getOrDefault(0L)

    @OptIn(UnstableApi::class)
    fun export(project: MovieProject, onState: (VideoExportState) -> Unit) {
        cancel()
        if (project.clips.isEmpty()) {
            onState(VideoExportState.Error("Add at least one clip"))
            return
        }
        onState(VideoExportState.Exporting(0))
        // Frame extraction for reverse can take a while, so keep it off the main thread.
        Thread {
            val tempFrames = ArrayList<File>()
            val result = runCatching { buildComposition(project, tempFrames) }
            main.post {
                result.onSuccess { (composition, outFile) -> start(project, composition, outFile, tempFrames, onState) }
                    .onFailure {
                        tempFrames.forEach { f -> f.delete() }
                        onState(VideoExportState.Error(it.localizedMessage ?: "Could not build the movie"))
                    }
            }
        }.start()
    }

    @OptIn(UnstableApi::class)
    private fun start(
        project: MovieProject,
        composition: Composition,
        outFile: File,
        tempFrames: List<File>,
        onState: (VideoExportState) -> Unit
    ) {
        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                stopPoll()
                Thread {
                    val saved = publish(outFile)
                    outFile.delete()
                    tempFrames.forEach { it.delete() }
                    main.post {
                        if (saved != null) onState(VideoExportState.Success(saved.toString(), "Movie saved to DCIM/NexCam"))
                        else onState(VideoExportState.Error("Could not save the movie"))
                    }
                }.start()
            }

            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                stopPoll()
                outFile.delete()
                tempFrames.forEach { it.delete() }
                onState(VideoExportState.Error(exportException.localizedMessage ?: "Movie export failed"))
            }
        }
        val builder = Transformer.Builder(context).addListener(listener)
        when (project.codec) {
            MovieCodec.H264 -> builder.setVideoMimeType(MimeTypes.VIDEO_H264)
            MovieCodec.HEVC -> builder.setVideoMimeType(MimeTypes.VIDEO_H265)
            MovieCodec.AUTO -> Unit
        }
        if (project.bitrate.bps > 0) {
            builder.setEncoderFactory(
                DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(project.bitrate.bps).build())
                    .build()
            )
        }
        val t = builder.build()
        transformer = t
        t.start(composition, outFile.absolutePath)

        val holder = ProgressHolder()
        val r = object : Runnable {
            override fun run() {
                val cur = transformer ?: return
                if (cur.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onState(VideoExportState.Exporting(holder.progress))
                }
                main.postDelayed(this, 300L)
            }
        }
        poll = r
        main.postDelayed(r, 300L)
    }

    private fun stopPoll() {
        poll?.let { main.removeCallbacks(it) }
        poll = null
    }

    @OptIn(UnstableApi::class)
    private fun buildComposition(project: MovieProject, tempFrames: MutableList<File>): Pair<Composition, File> {
        val out = File(context.cacheDir, "nex_movie_${System.currentTimeMillis()}.mp4")
        val items = ArrayList<EditedMediaItem>()
        var totalUs = 0L

        if (project.reverse) {
            // No reverse effect exists in Media3: grab frames backwards and rebuild them as a slideshow at 12 fps.
            val ordered = project.clips.reversed()
            var budgetMs = NexVideoProject.REVERSE_MAX_MS
            val frameDurUs = 1_000_000L / NexVideoProject.REVERSE_FPS
            for (clip in ordered) {
                if (budgetMs <= 0L) break
                val useMs = minOf(clip.durationMs, budgetMs)
                val plan = NexVideoProject.reverseFramePlan(clip.durationMs, NexVideoProject.REVERSE_FPS, useMs)
                // plan is newest-first within the first useMs of the clip; shift so the END of the clip is used first
                val shift = (clip.durationMs - useMs) * 1000L
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(context, Uri.parse(clip.uri))
                    for (ts in plan) {
                        val bmp = r.getFrameAtTime(ts + shift, MediaMetadataRetriever.OPTION_CLOSEST) ?: continue
                        val scaled = scaleDown(bmp, 720)
                        val f = File(context.cacheDir, "nex_rev_${System.nanoTime()}.jpg")
                        FileOutputStream(f).use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                        if (scaled !== bmp) scaled.recycle()
                        bmp.recycle()
                        tempFrames += f
                        items += EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(f)))
                            .setDurationUs(frameDurUs)
                            .setFrameRate(NexVideoProject.REVERSE_FPS)
                            .build()
                        totalUs += frameDurUs
                    }
                } finally {
                    r.release()
                }
                budgetMs -= useMs
            }
            if (items.isEmpty()) throw IllegalStateException("No frames could be read for reverse")
        } else {
            val fadeUs = project.transition.fadeMs * 1000L
            for (clip in project.clips) {
                val durUs = clip.durationMs * 1000L
                val effects = ArrayList<Effect>()
                if (fadeUs > 0L && project.clips.size > 1) {
                    effects += object : RgbMatrix {
                        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
                            val k = NexVideoProject.fadeFactor(presentationTimeUs, durUs, fadeUs)
                            return floatArrayOf(k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, 1f)
                        }
                    }
                }
                val vol = project.originalVolume
                val audio = if (vol < 0.999f) listOf<AudioProcessor>(volumeProcessor(vol)) else emptyList()
                items += EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(clip.uri)))
                    .setEffects(Effects(audio, effects))
                    .setRemoveAudio(project.originalVolume <= 0.001f)
                    .build()
                totalUs += durUs
            }
        }

        val sequences = ArrayList<EditedMediaItemSequence>()
        sequences += EditedMediaItemSequence.Builder(*items.toTypedArray()).build()

        // Music and voice-over are separate audio-only sequences, mixed with the clip sound by Media3.
        project.musicUri?.let { sequences += audioSequence(Uri.parse(it), project.musicVolume, totalUs) }
        project.voicePath?.let { p ->
            val f = File(p)
            if (f.exists()) sequences += audioSequence(Uri.fromFile(f), project.voiceVolume, totalUs)
        }

        val globalEffects = ArrayList<Effect>()
        project.cubeLut?.let { cube ->
            runCatching { SingleColorLut.createFromCube(cube.toArray3d()) }.getOrNull()?.let { globalEffects += it }
        }
        if (project.cubeLut == null && project.look != MovieLook.NONE) globalEffects += lookEffects(project.look)
        if (project.subtitles.isNotEmpty()) globalEffects += subtitleOverlay(project.subtitles)
        if (project.resolution.height > 0) globalEffects += Presentation.createForHeight(project.resolution.height)

        val composition = Composition.Builder(sequences)
            .setEffects(Effects(emptyList<AudioProcessor>(), globalEffects))
            .build()
        return composition to out
    }

    @OptIn(UnstableApi::class)
    private fun audioSequence(uri: Uri, volume: Float, videoUs: Long): EditedMediaItemSequence {
        val clip = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(0L)
            .apply { if (videoUs > 0L) setEndPositionMs(max(1L, videoUs / 1000L)) }
            .build()
        val item = EditedMediaItem.Builder(MediaItem.Builder().setUri(uri).setClippingConfiguration(clip).build())
            .setRemoveVideo(true)
            .setEffects(Effects(listOf<AudioProcessor>(volumeProcessor(volume)), emptyList<Effect>()))
            .build()
        return EditedMediaItemSequence.Builder(item).build()
    }

    @OptIn(UnstableApi::class)
    private fun volumeProcessor(volume: Float): AudioProcessor {
        val p = ChannelMixingAudioProcessor()
        val v = volume.coerceIn(0f, 2f)
        p.putChannelMixingMatrix(ChannelMixingMatrix.create(1, 1).scaleBy(v))
        p.putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2).scaleBy(v))
        return p
    }

    @OptIn(UnstableApi::class)
    private fun lookEffects(look: MovieLook): List<Effect> = buildList {
        if (look.red != 1f || look.green != 1f || look.blue != 1f) {
            add(RgbAdjustment.Builder().setRedScale(look.red).setGreenScale(look.green).setBlueScale(look.blue).build())
        }
        if (look.saturation != 0f) add(HslAdjustment.Builder().adjustSaturation(look.saturation).build())
        if (look.contrast != 0f) add(Contrast(look.contrast))
        if (look.brightness != 0f) add(Brightness(look.brightness))
    }

    @OptIn(UnstableApi::class)
    private fun subtitleOverlay(subs: List<Subtitle>): Effect {
        val overlay = object : TextOverlay() {
            override fun getText(presentationTimeUs: Long): SpannableString {
                val s = NexVideoProject.subtitleAt(subs, presentationTimeUs)
                val text = SpannableString(s?.text ?: " ")
                if (s != null) {
                    text.setSpan(ForegroundColorSpan(Color.WHITE), 0, text.length, 0)
                    text.setSpan(BackgroundColorSpan(Color.argb(150, 0, 0, 0)), 0, text.length, 0)
                    text.setSpan(AbsoluteSizeSpan(44), 0, text.length, 0)
                }
                return text
            }

            override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings =
                OverlaySettings.Builder().setBackgroundFrameAnchor(0f, -0.78f).build()
        }
        return OverlayEffect(ImmutableList.of<androidx.media3.effect.TextureOverlay>(overlay))
    }

    private fun scaleDown(b: Bitmap, maxSide: Int): Bitmap {
        val m = max(b.width, b.height)
        if (m <= maxSide) return b
        val k = maxSide.toFloat() / m
        return Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(2) and 1.inv(), (b.height * k).toInt().coerceAtLeast(2) and 1.inv(), true)
    }

    private fun publish(file: File): Uri? {
        if (!file.exists()) return null
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "NEX_MOVIE_$stamp.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/NexCam")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { o -> file.inputStream().use { it.copyTo(o) } }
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
