package com.example.feature.gallery

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.ui.theme.NexGlassPill

object NexSlideshow {
    fun next(index: Int, count: Int): Int = if (count <= 0) 0 else (index + 1) % count
    fun previous(index: Int, count: Int): Int = if (count <= 0) 0 else (index - 1 + count) % count
}

/** Full-screen photo slideshow: crossfade plus a slow zoom. Photos only, no music. */
@Composable
fun SlideshowDialog(uris: List<String>, onClose: () -> Unit) {
    if (uris.isEmpty()) { onClose(); return }
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(4) }
    val zoom = remember { Animatable(1f) }

    LaunchedEffect(index, paused, seconds) {
        zoom.snapTo(1f)
        zoom.animateTo(1.08f, tween(seconds * 1000, easing = LinearEasing))
        if (!paused) index = NexSlideshow.next(index, uris.size)
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable { paused = !paused }) {
            Crossfade(targetState = index, animationSpec = tween(700), label = "slide") { i ->
                AsyncImage(
                    model = uris[i.coerceIn(0, uris.lastIndex)],
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().clipToBounds().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value }
                )
            }
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NexGlassPill(text = "Prev", onClick = { index = NexSlideshow.previous(index, uris.size) })
                NexGlassPill(text = if (paused) "Play" else "Pause", onClick = { paused = !paused })
                NexGlassPill(text = "Next", onClick = { index = NexSlideshow.next(index, uris.size) })
                NexGlassPill(text = "${seconds}s", onClick = { seconds = if (seconds >= 8) 2 else seconds + 2 })
                NexGlassPill(text = "Close", onClick = onClose)
            }
            Text("${index + 1} / ${uris.size}", color = Color.White, modifier = Modifier.align(Alignment.TopCenter).padding(16.dp))
        }
    }
}
