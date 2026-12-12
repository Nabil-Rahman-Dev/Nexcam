package com.example.feature.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.imaging.BgMode
import com.example.core.imaging.CollageLayout
import com.example.core.imaging.FrameStyle
import com.example.core.imaging.MaskKind
import com.example.core.imaging.NexOverlays
import com.example.core.imaging.OverlayKind
import com.example.ui.theme.NexCyan
import com.example.ui.theme.NexGlassPill

@Composable
private fun PillScroller(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { content() }
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Local adjustments with linear, radial and brush masks. Tilt-shift = linear band + Invert + Blur. */
@Composable
internal fun LocalMaskPane(viewModel: NexCamViewModel, photoState: StudioPhotoState) {
    val locals = photoState.locals
    val sel = photoState.selectedLocal
    val l = locals.getOrNull(sel)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PillScroller {
            MaskKind.entries.forEach { k ->
                NexGlassPill(text = "+ ${k.label}", onClick = { if (locals.size < 6) viewModel.addLocal(k) })
            }
        }
        Hint("Each mask changes only the area it covers. For a tilt-shift look: Linear band, turn on Invert, raise Blur.")
        if (locals.isNotEmpty()) {
            PillScroller {
                locals.forEachIndexed { i, m ->
                    NexGlassPill(text = "${i + 1} ${m.kind.label}", selected = i == sel, onClick = { viewModel.selectLocal(i) })
                }
            }
        }
        if (l != null) {
            val i = sel
            if (l.kind == MaskKind.BRUSH) {
                Hint("Paint on the preview with your finger. Strokes: ${l.strokes.size}")
                StudioSlider("Brush size", l.brushRadius, 0.02f..0.2f) { v -> viewModel.updateLocal(i) { it.copy(brushRadius = v) } }
                NexGlassPill(text = "Clear strokes", onClick = { viewModel.updateLocal(i) { it.copy(strokes = emptyList()) } })
            } else {
                StudioSlider("Centre X", l.cx, 0f..1f) { v -> viewModel.updateLocal(i) { it.copy(cx = v) } }
                StudioSlider("Centre Y", l.cy, 0f..1f) { v -> viewModel.updateLocal(i) { it.copy(cy = v) } }
                if (l.kind == MaskKind.LINEAR) {
                    StudioSlider("Angle", l.angleDeg, -90f..90f) { v -> viewModel.updateLocal(i) { it.copy(angleDeg = v) } }
                }
                StudioSlider("Size", l.size, 0.03f..0.8f) { v -> viewModel.updateLocal(i) { it.copy(size = v) } }
            }
            StudioSlider("Feather", l.feather, 0f..1f) { v -> viewModel.updateLocal(i) { it.copy(feather = v) } }
            PillScroller {
                NexGlassPill(text = "Invert", selected = l.invert, onClick = { viewModel.updateLocal(i) { it.copy(invert = !it.invert) } })
                NexGlassPill(text = "Delete mask", onClick = { viewModel.removeLocal(i) })
            }
            StudioSlider("Exposure", l.exposure, -2f..2f) { v -> viewModel.updateLocal(i) { it.copy(exposure = v) } }
            StudioSlider("Contrast", l.contrast, -1f..1f) { v -> viewModel.updateLocal(i) { it.copy(contrast = v) } }
            StudioSlider("Saturation", l.saturation, -1f..1f) { v -> viewModel.updateLocal(i) { it.copy(saturation = v) } }
            StudioSlider("Warmth", l.warmth, -1f..1f) { v -> viewModel.updateLocal(i) { it.copy(warmth = v) } }
            StudioSlider("Blur", l.blur, 0f..1f) { v -> viewModel.updateLocal(i) { it.copy(blur = v) } }
        }
    }
}

/** Heal, clone and erase spots on the uncropped photo. */
@Composable
internal fun RetouchPane(viewModel: NexCamViewModel, photoState: StudioPhotoState) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PillScroller {
            NexGlassPill(text = "Heal spot", selected = photoState.tool == StudioTool.HEAL, onClick = { viewModel.setStudioTool(StudioTool.HEAL) })
            NexGlassPill(text = "Erase brush", selected = photoState.tool == StudioTool.ERASE, onClick = { viewModel.setStudioTool(StudioTool.ERASE) })
            NexGlassPill(
                text = if (photoState.cloneSource == null) "Clone: set source" else "Clone: new source",
                selected = photoState.tool == StudioTool.CLONE_SOURCE,
                onClick = { viewModel.setStudioTool(StudioTool.CLONE_SOURCE) }
            )
            if (photoState.cloneSource != null) {
                NexGlassPill(text = "Clone paint", selected = photoState.tool == StudioTool.CLONE, onClick = { viewModel.setStudioTool(StudioTool.CLONE) })
            }
            NexGlassPill(text = "Off", selected = photoState.tool == StudioTool.NONE, onClick = { viewModel.setStudioTool(StudioTool.NONE) })
        }
        StudioSlider("Brush size", photoState.retouchRadius, 0.01f..0.12f) { v -> viewModel.setRetouchRadius(v) }
        PillScroller {
            NexGlassPill(text = "Undo last", onClick = { viewModel.undoRetouch() })
            NexGlassPill(text = "Clear retouch", onClick = { viewModel.clearRetouch() })
        }
        Text("Retouch spots: ${photoState.retouchOps.size}", style = MaterialTheme.typography.labelMedium, color = NexCyan)
        Hint(
            "Heal fills a spot from the best matching nearby area. Erase brush is a row of heal spots, so it works for dust, " +
                "wires and small objects, not large ones. Retouch before rotating or cropping."
        )
    }
}

/** Text, emoji stickers, frames and the layer list. */
@Composable
internal fun LayersPane(viewModel: NexCamViewModel, photoState: StudioPhotoState) {
    var draft by remember { mutableStateOf("") }
    val selected = photoState.overlays.firstOrNull { it.id == photoState.selectedOverlayId }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(60) },
                label = { Text("Text") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            NexGlassPill(text = "Add", onClick = {
                if (draft.isNotBlank()) { viewModel.addOverlay(OverlayKind.TEXT, draft.trim()); draft = "" }
            })
        }
        Text("Stickers", style = MaterialTheme.typography.labelLarge)
        PillScroller {
            NexOverlays.STICKERS.forEach { s -> NexGlassPill(text = s, onClick = { viewModel.addOverlay(OverlayKind.STICKER, s) }) }
        }
        Text("Frame", style = MaterialTheme.typography.labelLarge)
        PillScroller {
            FrameStyle.entries.forEach { f -> NexGlassPill(text = f.label, selected = photoState.frame == f, onClick = { viewModel.setFrame(f) }) }
        }
        Text("Layers (top first)", style = MaterialTheme.typography.labelLarge)
        if (photoState.overlays.isEmpty()) Hint("No layers yet. Text and stickers you add appear here.")
        photoState.overlays.reversed().forEach { o ->
            PillScroller {
                NexGlassPill(
                    text = (if (o.kind == OverlayKind.TEXT) "T " else "") + o.text.take(14),
                    selected = o.id == photoState.selectedOverlayId,
                    onClick = { viewModel.selectOverlay(o.id) }
                )
                NexGlassPill(text = if (o.visible) "Hide" else "Show", onClick = { viewModel.updateOverlay(o.id) { it.copy(visible = !it.visible) } })
                NexGlassPill(text = "Up", onClick = { viewModel.moveOverlayLayer(o.id, +1) })
                NexGlassPill(text = "Down", onClick = { viewModel.moveOverlayLayer(o.id, -1) })
                NexGlassPill(text = "Delete", onClick = { viewModel.removeOverlay(o.id) })
            }
        }
        if (selected != null) {
            PillScroller {
                NexGlassPill(
                    text = "Move: tap preview",
                    selected = photoState.tool == StudioTool.MOVE_OVERLAY,
                    onClick = { viewModel.setStudioTool(if (photoState.tool == StudioTool.MOVE_OVERLAY) StudioTool.NONE else StudioTool.MOVE_OVERLAY) }
                )
                if (selected.kind == OverlayKind.TEXT) {
                    listOf(0xFFFFFFFF, 0xFF000000, 0xFFFFE600, 0xFFFF4D4D, 0xFF4DD0FF).forEach { c ->
                        NexGlassPill(
                            text = when (c) { 0xFFFFFFFFL -> "White"; 0xFF000000L -> "Black"; 0xFFFFE600L -> "Yellow"; 0xFFFF4D4DL -> "Red"; else -> "Cyan" },
                            selected = selected.colorArgb == c.toInt(),
                            onClick = { viewModel.updateOverlay(selected.id) { it.copy(colorArgb = c.toInt()) } }
                        )
                    }
                }
            }
            StudioSlider("Size", selected.sizeFrac, 0.03f..0.4f) { v -> viewModel.updateOverlay(selected.id) { it.copy(sizeFrac = v) } }
            StudioSlider("Rotation", selected.rotationDeg, -180f..180f) { v -> viewModel.updateOverlay(selected.id) { it.copy(rotationDeg = v) } }
            StudioSlider("Position X", selected.x, 0f..1f) { v -> viewModel.updateOverlay(selected.id) { it.copy(x = v) } }
            StudioSlider("Position Y", selected.y, 0f..1f) { v -> viewModel.updateOverlay(selected.id) { it.copy(y = v) } }
        }
        Hint("Layers here are text and sticker layers. There are no pixel layers or blend modes.")
    }
}

@Composable
internal fun CollagePane(viewModel: NexCamViewModel) {
    val c by viewModel.collage.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris ->
        if (uris.isNotEmpty()) viewModel.setCollageImages(uris.map { it.toString() })
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text(if (c.uris.isEmpty()) "Pick up to 6 photos" else "Change photos (${c.uris.size})")
        }
        PillScroller {
            CollageLayout.entries.forEach { l ->
                NexGlassPill(text = l.label, selected = c.layout == l, onClick = { viewModel.updateCollage { it.copy(layout = l) } })
            }
        }
        StudioSlider("Spacing", c.gapFrac, 0f..0.06f) { v -> viewModel.updateCollage { it.copy(gapFrac = v) } }
        PillScroller {
            listOf("White" to 0xFFFFFFFFL, "Black" to 0xFF000000L, "Grey" to 0xFF808080L, "Navy" to 0xFF0B0F19L).forEach { (name, col) ->
                NexGlassPill(text = name, selected = c.background == col.toInt(), onClick = { viewModel.updateCollage { it.copy(background = col.toInt()) } })
            }
        }
        c.preview?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Collage preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(280.dp)
            )
        }
        if (c.uris.size > c.layout.slots) Hint("This layout shows the first ${c.layout.slots} photos.")
        Button(onClick = { viewModel.exportCollage() }, enabled = c.uris.isNotEmpty() && !c.busy) { Text("Export collage") }
        c.message?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = NexCyan) }
        Spacer(Modifier.height(8.dp))
    }
}

/** Faces, skin, teeth, red-eye and background. Everything runs on the phone with ML Kit. */
@Composable
internal fun PortraitPane(viewModel: NexCamViewModel, photoState: StudioPhotoState) {
    val p = photoState.portrait
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Button(onClick = { viewModel.analysePortrait() }, enabled = !photoState.portraitBusy) {
            Text(if (photoState.analysed) "Analyse people again" else "Analyse people")
        }
        Hint("Runs on your phone. Finds faces, eyes, smiles and the person outline. It does not recognise who anyone is.")
        photoState.faces.forEachIndexed { i, f ->
            fun pct(v: Float?) = if (v == null) "?" else "${(v * 100).toInt()}%"
            Text(
                "Face ${i + 1}: smile ${pct(f.smile)}, eyes open ${pct(f.leftEyeOpen)} / ${pct(f.rightEyeOpen)}",
                style = MaterialTheme.typography.labelMedium
            )
        }
        if (photoState.analysed) {
            StudioSlider("Skin smoothing", p.skinSmooth, 0f..1f) { v -> viewModel.updatePortrait { it.copy(skinSmooth = v) } }
            StudioSlider("Teeth whitening", p.teethWhiten, 0f..1f) { v -> viewModel.updatePortrait { it.copy(teethWhiten = v) } }
            PillScroller {
                NexGlassPill(text = "Red-eye fix", selected = p.redEye, onClick = { viewModel.updatePortrait { it.copy(redEye = !it.redEye) } })
            }
            Text("Background", style = MaterialTheme.typography.labelLarge)
            if (photoState.personMask == null) {
                Hint("Background tools are not available: no person outline could be found.")
            } else {
                PillScroller {
                    BgMode.entries.forEach { m ->
                        NexGlassPill(text = m.label, selected = p.bgMode == m, onClick = { viewModel.updatePortrait { it.copy(bgMode = m) } })
                    }
                }
                if (p.bgMode == BgMode.BLUR) {
                    StudioSlider("Blur", p.bgBlur, 0.1f..1f) { v -> viewModel.updatePortrait { it.copy(bgBlur = v) } }
                }
                if (p.bgMode == BgMode.COLOR) {
                    PillScroller {
                        listOf("White" to 0xFFFFFFFFL, "Black" to 0xFF000000L, "Grey" to 0xFF808080L, "Navy" to 0xFF0B0F19L, "Green" to 0xFF1E8E3E).forEach { (n, c) ->
                            NexGlassPill(text = n, selected = p.bgColor == c.toInt(), onClick = { viewModel.updatePortrait { it.copy(bgColor = c.toInt()) } })
                        }
                    }
                }
                NexGlassPill(text = "Save cut-out PNG", onClick = { viewModel.saveCutOut() })
            }
            Hint("Edits are not part of undo. Portrait tools apply before rotation and crop; positions come from the first analysis.")
        }
    }
}
