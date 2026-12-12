package com.example.feature.studio

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.video.MovieBitrate
import com.example.core.video.MovieCodec
import com.example.core.video.MovieLook
import com.example.core.video.MovieResolution
import com.example.core.video.MovieTransition
import com.example.core.video.NexVideoProject
import com.example.ui.theme.NexCyan
import com.example.ui.theme.NexGlassPill
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

@Composable
internal fun MoviePane(viewModel: NexCamViewModel) {
    val ctx = LocalContext.current
    val m by viewModel.movie.collectAsStateWithLifecycle()
    val export by viewModel.movieExport.collectAsStateWithLifecycle()
    val recording by viewModel.voiceRecording.collectAsStateWithLifecycle()
    val notice by viewModel.movieNotice.collectAsStateWithLifecycle()

    val clipPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(NexVideoProject.MAX_CLIPS)
    ) { uris -> if (uris.isNotEmpty()) viewModel.addMovieClips(uris.map { it.toString() }) }

    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.updateMovie { it.copy(musicUri = uri.toString(), musicName = uri.lastPathSegment ?: "Music") }
        }
    }
    val lutPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { BufferedReader(InputStreamReader(it)).readText() }
            }.getOrNull()
            if (text != null) viewModel.setMovieLut(uri.lastPathSegment ?: "LUT.cube", text)
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.toggleVoiceRecording()
    }

    var subText by remember { mutableStateOf("") }
    var subStart by remember { mutableFloatStateOf(0f) }
    var subEnd by remember { mutableFloatStateOf(3f) }
    val totalSec = (m.totalMs / 1000f).coerceAtLeast(1f)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Movie Maker", style = MaterialTheme.typography.titleMedium)
        Hint("Joins clips, adds fades, text, music, voice-over and a colour look. Runs on your phone with Media3.")

        // ---- Clips
        Button(onClick = {
            clipPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
        }, modifier = Modifier.fillMaxWidth()) { Text("Add video clips (up to ${NexVideoProject.MAX_CLIPS})") }
        m.clips.forEachIndexed { i, c ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${i + 1}. ${"%.1f".format(Locale.US, c.durationMs / 1000f)} s", modifier = Modifier.padding(end = 4.dp))
                NexGlassPill(text = "Up", onClick = { viewModel.moveMovieClip(i, -1) })
                NexGlassPill(text = "Down", onClick = { viewModel.moveMovieClip(i, 1) })
                NexGlassPill(text = "Remove", onClick = { viewModel.removeMovieClip(i) })
            }
        }
        if (m.clips.isNotEmpty()) Text("Total ${"%.1f".format(Locale.US, m.totalMs / 1000f)} s", color = NexCyan)

        // ---- Transition + reverse
        Text("Transition between clips", style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MovieTransition.entries.forEach { t ->
                NexGlassPill(text = t.label, selected = m.transition == t, onClick = { viewModel.updateMovie { it.copy(transition = t) } })
            }
        }
        Hint("Cross-dissolve is not available in Media3, so transitions are fades through black.")
        NexGlassPill(
            text = if (m.reverse) "Reverse ON" else "Reverse",
            selected = m.reverse,
            onClick = { viewModel.updateMovie { it.copy(reverse = !it.reverse) } }
        )
        if (m.reverse) Hint("Reverse: 12 fps, first ${NexVideoProject.REVERSE_MAX_MS / 1000} s of the movie, no original sound.")

        // ---- Look / LUT
        Text("Filter", style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MovieLook.entries.forEach { l ->
                NexGlassPill(text = l.label, selected = m.cubeLut == null && m.look == l, onClick = {
                    viewModel.updateMovie { it.copy(look = l, cubeLut = null, cubeLutName = null) }
                })
            }
            NexGlassPill(text = m.cubeLutName?.let { "LUT: $it" } ?: "Import .cube LUT", selected = m.cubeLut != null, onClick = { lutPicker.launch(arrayOf("*/*")) })
        }

        // ---- Subtitles
        Text("Text / subtitles", style = MaterialTheme.typography.labelMedium)
        OutlinedTextField(value = subText, onValueChange = { subText = it }, label = { Text("Caption") }, modifier = Modifier.fillMaxWidth())
        Text("Show from ${"%.1f".format(Locale.US, subStart)} s to ${"%.1f".format(Locale.US, subEnd)} s")
        Slider(value = subStart.coerceAtMost(totalSec), onValueChange = { subStart = it; if (subEnd <= it) subEnd = (it + 1f).coerceAtMost(totalSec) }, valueRange = 0f..totalSec)
        Slider(value = subEnd.coerceAtMost(totalSec), onValueChange = { subEnd = it }, valueRange = 0f..totalSec)
        Button(onClick = {
            viewModel.addMovieSubtitle(subText, (subStart * 1000).toLong(), (subEnd * 1000).toLong())
            subText = ""
        }, enabled = subText.isNotBlank() && subEnd > subStart) { Text("Add caption") }
        m.subtitles.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${s.startMs / 1000}-${s.endMs / 1000}s  ${s.text}", modifier = Modifier.weight(1f))
                NexGlassPill(text = "Remove", onClick = { viewModel.removeMovieSubtitle(i) })
            }
        }

        // ---- Audio
        Text("Audio", style = MaterialTheme.typography.labelMedium)
        Text("Original sound ${(m.originalVolume * 100).toInt()}%")
        Slider(value = m.originalVolume, onValueChange = { v -> viewModel.updateMovie { it.copy(originalVolume = v) } }, valueRange = 0f..1.5f)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NexGlassPill(text = m.musicName?.let { "Music: $it" } ?: "Add music", selected = m.musicUri != null, onClick = { musicPicker.launch(arrayOf("audio/*")) })
            if (m.musicUri != null) NexGlassPill(text = "Remove music", onClick = { viewModel.updateMovie { it.copy(musicUri = null, musicName = null) } })
        }
        if (m.musicUri != null) {
            Text("Music volume ${(m.musicVolume * 100).toInt()}%")
            Slider(value = m.musicVolume, onValueChange = { v -> viewModel.updateMovie { it.copy(musicVolume = v) } }, valueRange = 0f..1.5f)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NexGlassPill(
                text = if (recording) "Stop voice-over" else "Record voice-over",
                selected = recording,
                onClick = {
                    val ok = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (ok) viewModel.toggleVoiceRecording() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            )
            if (m.voicePath != null && !recording) NexGlassPill(text = "Remove voice-over", onClick = { viewModel.updateMovie { it.copy(voicePath = null) } })
        }
        if (m.voicePath != null) Text("Voice-over ready", color = NexCyan)
        Hint("Music and voice-over are cut to the length of the movie. Volume above 100% can distort.")

        // ---- Export settings
        Text("Export settings", style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MovieResolution.entries.forEach { r -> NexGlassPill(text = r.label, selected = m.resolution == r, onClick = { viewModel.updateMovie { it.copy(resolution = r) } }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MovieBitrate.entries.forEach { b -> NexGlassPill(text = "Bitrate ${b.label}", selected = m.bitrate == b, onClick = { viewModel.updateMovie { it.copy(bitrate = b) } }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MovieCodec.entries.forEach { c -> NexGlassPill(text = c.label, selected = m.codec == c, onClick = { viewModel.updateMovie { it.copy(codec = c) } }) }
        }
        Hint("If the phone's encoder does not support the chosen codec or bitrate, Media3 may fall back or fail.")

        notice?.let { Text(it, color = MaterialTheme.colorScheme.error); NexGlassPill(text = "OK", onClick = { viewModel.clearMovieNotice() }) }

        when (val st = export) {
            is VideoExportState.Idle -> Button(
                onClick = { viewModel.exportMovie() },
                enabled = m.clips.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Export movie") }
            is VideoExportState.Exporting -> {
                Text("Exporting ${st.progressPercent}%", color = NexCyan)
                NexGlassPill(text = "Cancel", onClick = { viewModel.cancelMovieExport() })
            }
            is VideoExportState.Success -> {
                Text(st.message, color = NexCyan)
                NexGlassPill(text = "Make another export", onClick = { viewModel.cancelMovieExport() })
            }
            is VideoExportState.Error -> {
                Text(st.message, color = MaterialTheme.colorScheme.error)
                NexGlassPill(text = "Try again", onClick = { viewModel.cancelMovieExport() })
            }
        }
    }
}
