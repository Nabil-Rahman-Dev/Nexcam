package com.example.feature.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.core.imaging.CurveChannel
import com.example.core.imaging.DetailEdit
import com.example.core.imaging.HslBand
import com.example.core.imaging.NexStyleCatalog
import com.example.core.imaging.NexTemplateCatalog
import com.example.ui.theme.nexScreenBackground
import com.example.ui.theme.BadgeTone
import com.example.ui.theme.NexCapabilityBadge
import com.example.ui.theme.NexCyan
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexGlassCard
import com.example.ui.theme.NexGlassPill
import com.example.ui.theme.NexSectionHeader
import java.io.BufferedReader
import java.io.InputStreamReader

private enum class StudioSubTab(val label: String) {
    PHOTO("Photo Adjust"),
    LOCAL("Masks"),
    PORTRAIT("Portrait"),
    RETOUCH("Retouch"),
    LAYERS("Layers"),
    COLLAGE("Collage"),
    STYLES("Styles (106)"),
    TEMPLATES("Templates (52)"),
    VIDEO("Video Editor"),
    MOVIE("Movie Maker")
}

@Composable
fun StudioScreen(viewModel: NexCamViewModel) {
    val context = LocalContext.current
    val photoState by viewModel.studioPhoto.collectAsStateWithLifecycle()
    val gallery by viewModel.galleryItems.collectAsStateWithLifecycle()
    val customPresets by viewModel.customPresets.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val videoCfg by viewModel.videoEditConfig.collectAsStateWithLifecycle()
    val videoExport by viewModel.videoExportState.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(StudioSubTab.PHOTO) }
    var showOriginalCompare by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.importMediaViaPicker(uri)
            viewModel.openPhotoInStudio(uri.toString())
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.importMediaViaPicker(uri)
            viewModel.openVideoInStudio(uri.toString())
            activeTab = StudioSubTab.VIDEO
        }
    }
    val lutPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val text = BufferedReader(InputStreamReader(stream)).readText()
                    viewModel.applyCubeLut(uri.lastPathSegment ?: "Custom.cube", text)
                }
            } catch (_: Exception) {
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nexScreenBackground()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        NexSectionHeader(
            title = "NexStudio",
            subtitle = "Non-destructive Photo, Styles, Templates & Media3 Video",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("studio_pick_photo")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Pick photo for Studio")
                    }
                    IconButton(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier.testTag("studio_pick_video")
                    ) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = "Pick video for Studio")
                    }
                }
            }
        )

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioSubTab.entries.forEach { tab ->
                NexGlassPill(
                    text = tab.label,
                    selected = activeTab == tab,
                    onClick = {
                        if (tab != StudioSubTab.LOCAL && tab != StudioSubTab.RETOUCH && tab != StudioSubTab.LAYERS) {
                            viewModel.setStudioTool(StudioTool.NONE)
                        }
                        activeTab = tab
                    },
                    modifier = Modifier.testTag("studio_tab_${tab.name.lowercase()}")
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        if (activeTab == StudioSubTab.VIDEO) {
            VideoEditorPane(
                videoCfg = videoCfg,
                exportState = videoExport,
                recentVideos = gallery.filter { it.isVideo && !it.isTrashed },
                onSelectVideo = { viewModel.openVideoInStudio(it) },
                onPickVideo = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                onUpdateConfig = { viewModel.updateVideoEditConfig(it) },
                onExport = { viewModel.exportEditedVideo() },
                onCancel = { viewModel.cancelVideoExport() }
            )
            return
        }

        if (activeTab == StudioSubTab.MOVIE) {
            MoviePane(viewModel = viewModel)
            return
        }

        if (activeTab == StudioSubTab.COLLAGE) {
            CollagePane(viewModel = viewModel)
            return
        }

        // Photo Preview Canvas + Quick Recent Strip
        val recentPhotos = gallery.filter { !it.isVideo && !it.isTrashed }
        if (photoState.originalBitmap == null) {
            StudioEmptyPhotoCard(
                recentPhotos = recentPhotos.take(6),
                onPickPhoto = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onSelectUri = { viewModel.openPhotoInStudio(it) }
            )
            return
        }

        // Active Photo Preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val shown = if (showOriginalCompare) photoState.originalBitmap else (photoState.previewBitmap ?: photoState.originalBitmap)
            if (shown != null) {
                var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
                // Maps a touch position to 0..1 on the photo (the image is letter-boxed with ContentScale.Fit).
                fun toPhoto(x: Float, y: Float): Pair<Float, Float>? {
                    if (boxSize.width == 0 || boxSize.height == 0) return null
                    val s = minOf(boxSize.width / shown.width.toFloat(), boxSize.height / shown.height.toFloat())
                    val dw = shown.width * s
                    val dh = shown.height * s
                    val nx = (x - (boxSize.width - dw) / 2f) / dw
                    val ny = (y - (boxSize.height - dh) / 2f) / dh
                    return if (nx in 0f..1f && ny in 0f..1f) nx to ny else null
                }
                val toolActive = photoState.tool != StudioTool.NONE && !showOriginalCompare
                Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = "Studio edited preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { boxSize = it }
                        .pointerInput(photoState.tool, toolActive, shown.width, shown.height) {
                            if (toolActive) detectTapGestures { o -> toPhoto(o.x, o.y)?.let { viewModel.studioTap(it.first, it.second) } }
                        }
                        .pointerInput(photoState.tool, toolActive, shown.width, shown.height) {
                            if (toolActive) detectDragGestures(
                                onDragStart = { o -> toPhoto(o.x, o.y)?.let { viewModel.studioDragStart(it.first, it.second) } },
                                onDrag = { change, _ -> toPhoto(change.position.x, change.position.y)?.let { viewModel.studioDragMove(it.first, it.second) } },
                                onDragEnd = { viewModel.studioDragEnd() },
                                onDragCancel = { viewModel.studioDragEnd() }
                            )
                        }
                )
            }
            if (photoState.isRendering) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NexGlassPill(
                    text = if (showOriginalCompare) "Original" else "Edited",
                    icon = Icons.Default.Compare,
                    selected = showOriginalCompare,
                    onClick = { showOriginalCompare = !showOriginalCompare }
                )
            }
        }

        // Action Bar (Undo / Redo / Reset / Export)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row {
                IconButton(onClick = { viewModel.undoStudioEdit() }, enabled = photoState.undoStack.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = { viewModel.redoStudioEdit() }, enabled = photoState.redoStack.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                }
                IconButton(onClick = { viewModel.resetStudioEdits() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reset edits")
                }
            }
            Button(
                onClick = {
                    if (activeTab == StudioSubTab.TEMPLATES) viewModel.renderAndExportTemplate()
                    else viewModel.exportEditedPhoto()
                },
                modifier = Modifier.testTag("studio_export_button")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (activeTab == StudioSubTab.TEMPLATES) "Export Template" else "Export Copy")
            }
        }

        photoState.statusMessage?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelMedium, color = NexCyan)
            Spacer(Modifier.height(4.dp))
        }

        // Sub-Tab Content
        when (activeTab) {
            StudioSubTab.PHOTO -> PhotoAdjustPane(viewModel = viewModel, photoState = photoState)
            StudioSubTab.LOCAL -> LocalMaskPane(viewModel = viewModel, photoState = photoState)
            StudioSubTab.PORTRAIT -> PortraitPane(viewModel = viewModel, photoState = photoState)
            StudioSubTab.RETOUCH -> RetouchPane(viewModel = viewModel, photoState = photoState)
            StudioSubTab.LAYERS -> LayersPane(viewModel = viewModel, photoState = photoState)
            StudioSubTab.COLLAGE -> Unit
            StudioSubTab.STYLES -> StylesBrowserPane(
                viewModel = viewModel,
                photoState = photoState,
                customPresets = customPresets,
                favorites = favorites,
                onImportLut = { lutPicker.launch(arrayOf("*/*")) }
            )
            StudioSubTab.TEMPLATES -> TemplatesBrowserPane(viewModel = viewModel, photoState = photoState)
            StudioSubTab.VIDEO, StudioSubTab.MOVIE -> Unit
        }
    }
}

@Composable
private fun StudioEmptyPhotoCard(
    recentPhotos: List<com.example.core.data.GalleryMediaItem>,
    onPickPhoto: () -> Unit,
    onSelectUri: (String) -> Unit
) {
    NexGlassCard(modifier = Modifier.fillMaxWidth()) {
        Image(
            painter = androidx.compose.ui.res.painterResource(id = R.drawable.img_studio_backdrop_1796804060272),
            contentDescription = "NexStudio optical glass artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(14.dp))
        )
        Spacer(Modifier.height(12.dp))
        Text("Open a Photo in NexStudio", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Non-destructive color grading, 106 parameterized NexStyles, 3D .cube LUTs, and 52 editable templates.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = onPickPhoto, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Choose Photo via Android Photo Picker")
        }
        if (recentPhotos.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("Recent Captures", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                recentPhotos.forEach { item ->
                    AsyncImage(
                        model = item.uri,
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectUri(item.uri) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoAdjustPane(viewModel: NexCamViewModel, photoState: StudioPhotoState) {
    val g = photoState.gradeParams
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NexGlassPill(text = "Rotate +90°", onClick = { viewModel.setRotationAndCrop((photoState.rotationDeg + 90f) % 360f, photoState.cropFraction) })
            NexGlassPill(text = "Crop 100%", selected = photoState.cropFraction > 0.98f, onClick = { viewModel.setRotationAndCrop(photoState.rotationDeg, 1.0f) })
            NexGlassPill(text = "Crop 80%", selected = photoState.cropFraction in 0.75f..0.85f, onClick = { viewModel.setRotationAndCrop(photoState.rotationDeg, 0.8f) })
            NexGlassPill(text = "Crop 60%", selected = photoState.cropFraction < 0.7f, onClick = { viewModel.setRotationAndCrop(photoState.rotationDeg, 0.6f) })
        }

        StudioSlider("Exposure EV", g.exposureEv, -2f..2f) { v -> viewModel.updateGradeParams { it.copy(exposureEv = v) } }
        StudioSlider("Contrast", g.contrast, -1f..1f) { v -> viewModel.updateGradeParams { it.copy(contrast = v) } }
        StudioSlider("Highlights", g.highlights, -1f..1f) { v -> viewModel.updateGradeParams { it.copy(highlights = v) } }
        StudioSlider("Shadows", g.shadows, -1f..1f) { v -> viewModel.updateGradeParams { it.copy(shadows = v) } }
        StudioSlider("Whites", g.whites, -1f..1f) { v -> viewModel.updateGradeParams { it.copy(whites = v) } }
        StudioSlider("Blacks", g.blacks, -1f..1f) { v -> viewModel.updateGradeParams { it.copy(blacks = v) } }
        StudioSlider("Saturation", g.saturation, -1f..1f) { v -> viewModel.updateGradeParams { it.copy(saturation = v) } }
        StudioSlider("Vibrance", g.vibrance, -1f..1f) { v -> viewModel.updateGradeParams { it.copy(vibrance = v) } }
        StudioSlider("Warmth", g.warmth, -1f..1f) { v -> viewModel.updateGradeParams { it.copy(warmth = v) } }
        StudioSlider("Tint", g.tint, -1f..1f) { v -> viewModel.updateGradeParams { it.copy(tint = v) } }
        StudioSlider("Clarity", g.clarity, 0f..1f) { v -> viewModel.updateGradeParams { it.copy(clarity = v) } }
        StudioSlider("Sharpness", g.sharpness, 0f..1f) { v -> viewModel.updateGradeParams { it.copy(sharpness = v) } }
        StudioSlider("Denoise", g.noiseReduction, 0f..1f) { v -> viewModel.updateGradeParams { it.copy(noiseReduction = v) } }
        StudioSlider("Fade", g.fade, 0f..1f) { v -> viewModel.updateGradeParams { it.copy(fade = v) } }
        StudioSlider("Vignette", g.vignette, 0f..1f) { v -> viewModel.updateGradeParams { it.copy(vignette = v) } }
        StudioSlider("Grain", g.grain, 0f..1f) { v -> viewModel.updateGradeParams { it.copy(grain = v) } }

        DetailTools(viewModel, photoState.detail)
    }
}

/** HSL, tone curves, dehaze, texture and geometry. These are not part of undo/redo; "Reset detail" clears them. */
@Composable
private fun DetailTools(viewModel: NexCamViewModel, d: DetailEdit) {
    var bandIndex by rememberSaveable { mutableStateOf(0) }
    var channelIndex by rememberSaveable { mutableStateOf(0) }
    val band = bandIndex.coerceIn(0, HslBand.entries.lastIndex)
    val channel = CurveChannel.entries[channelIndex.coerceIn(0, CurveChannel.entries.lastIndex)]
    val labels = listOf("Black", "Shadows", "Mids", "Lights", "White")

    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text("Detail tools", style = MaterialTheme.typography.titleSmall)
        NexGlassPill(text = "Reset detail", onClick = { viewModel.resetDetail() })
    }

    Text("Clarity & texture", style = MaterialTheme.typography.labelLarge)
    StudioSlider("Dehaze", d.dehaze, 0f..1f) { v -> viewModel.updateDetail { it.copy(dehaze = v) } }
    StudioSlider("Texture", d.texture, -1f..1f) { v -> viewModel.updateDetail { it.copy(texture = v) } }

    Text("HSL colour mixer", style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        HslBand.entries.forEachIndexed { i, b ->
            NexGlassPill(text = b.label, selected = i == band, onClick = { bandIndex = i })
        }
    }
    StudioSlider("Hue", d.hue[band], -1f..1f) { v -> viewModel.updateDetail { it.copy(hue = it.hue.toMutableList().also { l -> l[band] = v }) } }
    StudioSlider("Saturation", d.sat[band], -1f..1f) { v -> viewModel.updateDetail { it.copy(sat = it.sat.toMutableList().also { l -> l[band] = v }) } }
    StudioSlider("Luminance", d.lum[band], -1f..1f) { v -> viewModel.updateDetail { it.copy(lum = it.lum.toMutableList().also { l -> l[band] = v }) } }

    Text("Tone curve", style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CurveChannel.entries.forEachIndexed { i, c ->
            NexGlassPill(text = c.label, selected = i == channelIndex, onClick = { channelIndex = i })
        }
    }
    val pts = d.curve(channel)
    labels.forEachIndexed { i, name ->
        StudioSlider(name, pts[i], 0f..1f) { v ->
            viewModel.updateDetail { e ->
                val next = e.curve(channel).toMutableList()
                next[i] = v
                e.withCurve(channel, next)
            }
        }
    }

    Text("Geometry", style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NexGlassPill(text = "Flip H", selected = d.flipH, onClick = { viewModel.updateDetail { it.copy(flipH = !it.flipH) } })
        NexGlassPill(text = "Flip V", selected = d.flipV, onClick = { viewModel.updateDetail { it.copy(flipV = !it.flipV) } })
    }
    StudioSlider("Straighten", d.straightenDeg, -15f..15f) { v -> viewModel.updateDetail { it.copy(straightenDeg = v) } }
    StudioSlider("Perspective V", d.perspectiveV, -1f..1f) { v -> viewModel.updateDetail { it.copy(perspectiveV = v) } }
    StudioSlider("Perspective H", d.perspectiveH, -1f..1f) { v -> viewModel.updateDetail { it.copy(perspectiveH = v) } }
}

@Composable
internal fun StudioSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val safeStart = range.start
    val safeEnd = maxOf(range.endInclusive, safeStart + 0.01f)
    val safeValue = value.takeIf { it.isFinite() }?.coerceIn(safeStart, safeEnd) ?: safeStart
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(96.dp))
        Slider(value = safeValue, onValueChange = onValueChange, valueRange = safeStart..safeEnd, modifier = Modifier.weight(1f).height(28.dp))
        Text(String.format("%.2f", safeValue), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(44.dp))
    }
}

@Composable
private fun StylesBrowserPane(
    viewModel: NexCamViewModel,
    photoState: StudioPhotoState,
    customPresets: List<com.example.core.data.CustomPresetEntity>,
    favorites: Set<String>,
    onImportLut: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf("All") }
    var customName by remember { mutableStateOf("") }

    val filtered = remember(query, selectedCat) {
        NexStyleCatalog.allPresets.filter { p ->
            (selectedCat == "All" || p.category == selectedCat) &&
                (query.isBlank() || p.name.contains(query, true) || p.category.contains(query, true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search 106 styles…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = onImportLut) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(".CUBE LUT")
                }
            }
        }
        item {
            StudioSlider("Intensity", photoState.presetIntensity, 0f..1f) { viewModel.setPresetIntensity(it) }
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NexStyleCatalog.categories.forEach { cat ->
                    NexGlassPill(text = cat, selected = selectedCat == cat, onClick = { selectedCat = cat })
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    placeholder = { Text("Save current look as preset…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { viewModel.saveCustomPreset(customName); customName = "" }) {
                    Text("Save")
                }
            }
            if (customPresets.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    customPresets.forEach { cp ->
                        NexGlassPill(text = cp.name, icon = Icons.Default.Star, onClick = { viewModel.applyCustomPreset(cp) })
                    }
                }
            }
        }
        items(filtered.size, key = { filtered[it].id }) { idx ->
            val preset = filtered[idx]
            val selected = photoState.selectedPreset?.id == preset.id
            val isFav = "style:${preset.id}" in favorites
            NexGlassCard(
                accentBorder = selected,
                onClick = { viewModel.selectPreset(preset) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${preset.name} · ${preset.category}", style = MaterialTheme.typography.titleMedium)
                        Text(preset.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { viewModel.toggleFavorite("style:${preset.id}", "style") }) {
                        Icon(Icons.Default.Star, contentDescription = "Favorite preset", tint = if (isFav) NexCyan else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplatesBrowserPane(viewModel: NexCamViewModel, photoState: StudioPhotoState) {
    var selectedCat by remember { mutableStateOf("All") }
    val filtered = remember(selectedCat) {
        NexTemplateCatalog.allTemplates.filter { selectedCat == "All" || it.category == selectedCat }
    }
    val edit = photoState.templateEdit

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            NexGlassCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                Text("Editable Template: ${photoState.selectedTemplate.name}", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = edit.headline,
                    onValueChange = { v -> viewModel.updateTemplateEdit { it.copy(headline = v) } },
                    label = { Text("Headline") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = edit.subtitle,
                    onValueChange = { v -> viewModel.updateTemplateEdit { it.copy(subtitle = v) } },
                    label = { Text("Subtitle") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Space Grotesk", "Playfair Display", "JetBrains Mono", "Plus Jakarta Sans").forEach { font ->
                        NexGlassPill(text = font, selected = edit.fontStyle == font, onClick = { viewModel.updateTemplateEdit { it.copy(fontStyle = font) } })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("4:5", "1:1", "3:4", "16:9", "9:16").forEach { ratio ->
                        NexGlassPill(text = ratio, selected = edit.aspectRatio == ratio, onClick = { viewModel.updateTemplateEdit { it.copy(aspectRatio = ratio) } })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Show EXIF / Frame Badge", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = edit.showMetadataFooter, onCheckedChange = { c -> viewModel.updateTemplateEdit { it.copy(showMetadataFooter = c) } })
                }
            }
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NexTemplateCatalog.categories.forEach { cat ->
                    NexGlassPill(text = cat, selected = selectedCat == cat, onClick = { selectedCat = cat })
                }
            }
        }
        items(filtered.size, key = { filtered[it].id }) { idx ->
            val tpl = filtered[idx]
            NexGlassCard(
                accentBorder = photoState.selectedTemplate.id == tpl.id,
                onClick = { viewModel.selectTemplate(tpl) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${tpl.name} (${tpl.category})", style = MaterialTheme.typography.titleMedium)
                        Text(tpl.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    NexCapabilityBadge(label = tpl.defaultEdit.aspectRatio, tone = BadgeTone.AI)
                }
            }
        }
    }
}

@Composable
private fun VideoEditorPane(
    videoCfg: VideoEditConfig?,
    exportState: VideoExportState,
    recentVideos: List<com.example.core.data.GalleryMediaItem>,
    onSelectVideo: (String) -> Unit,
    onPickVideo: () -> Unit,
    onUpdateConfig: ((VideoEditConfig) -> VideoEditConfig) -> Unit,
    onExport: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    if (videoCfg == null) {
        NexGlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Media3 Video Editor", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text("Trim, rotate, crop, mute audio, and adjust speed using Jetpack Media3 Transformer.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            Button(onClick = onPickVideo, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Movie, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Select Video via Photo Picker")
            }
            if (recentVideos.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                recentVideos.take(4).forEach { vid ->
                    NexGlassPill(text = vid.displayName, onClick = { onSelectVideo(vid.uri) }, modifier = Modifier.padding(vertical = 3.dp))
                }
            }
        }
        return
    }

    val exoPlayer = remember(videoCfg.sourceUri) {
        runCatching {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.parse(videoCfg.sourceUri)))
                prepare()
            }
        }.getOrNull()
    }
    DisposableEffect(exoPlayer) {
        onDispose { runCatching { exoPlayer?.release() } }
    }

    // Real clip length drives the trim sliders (they used to be hard-coded to 30s / 60s).
    var durationMs by remember(videoCfg.sourceUri) { mutableStateOf(0L) }
    DisposableEffect(exoPlayer) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val d = exoPlayer?.duration ?: return
                if (playbackState == androidx.media3.common.Player.STATE_READY && d > 0L && d != durationMs) {
                    durationMs = d
                    onUpdateConfig { cfg ->
                        cfg.copy(
                            trimStartMs = cfg.trimStartMs.coerceIn(0L, (d - 500L).coerceAtLeast(0L)),
                            trimEndMs = if (cfg.trimEndMs > d || cfg.trimEndMs <= cfg.trimStartMs) d else cfg.trimEndMs
                        )
                    }
                }
            }
        }
        exoPlayer?.addListener(listener)
        onDispose { runCatching { exoPlayer?.removeListener(listener) } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply { player = exoPlayer }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
            )
        } else {
            NexGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Video preview unavailable for this URI. You can still configure trim or select another clip.", style = MaterialTheme.typography.bodyMedium)
            }
        }

        NexGlassCard(modifier = Modifier.fillMaxWidth()) {
            val maxMs = (if (durationMs > 1000L) durationMs else 60_000L).toFloat()
            Text(
                "Trim ${"%.1f".format(java.util.Locale.US, videoCfg.trimStartMs / 1000f)}s → ${"%.1f".format(java.util.Locale.US, videoCfg.trimEndMs / 1000f)}s  (clip ${"%.1f".format(java.util.Locale.US, maxMs / 1000f)}s)",
                style = MaterialTheme.typography.labelMedium
            )
            Slider(
                value = videoCfg.trimStartMs.toFloat().coerceIn(0f, maxMs),
                onValueChange = { s -> onUpdateConfig { it.copy(trimStartMs = s.toLong().coerceAtMost(it.trimEndMs - 500L).coerceAtLeast(0L)) } },
                valueRange = 0f..maxMs
            )
            Slider(
                value = videoCfg.trimEndMs.toFloat().coerceIn(0f, maxMs),
                onValueChange = { e -> onUpdateConfig { it.copy(trimEndMs = e.toLong().coerceAtLeast(it.trimStartMs + 500L).coerceAtMost(maxMs.toLong())) } },
                valueRange = 0f..maxMs
            )
            if (videoCfg.speedFactor != 1.0f) {
                Text("Note: audio is removed when speed is changed.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NexGlassPill(text = "Rotate ${videoCfg.rotationDegrees.toInt()}°", onClick = {
                    onUpdateConfig { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) }
                })
                listOf(0.5f to "0.5x Slow", 1.0f to "1.0x Normal", 2.0f to "2.0x Fast").forEach { (spd, lbl) ->
                    NexGlassPill(text = lbl, selected = videoCfg.speedFactor == spd, onClick = {
                        onUpdateConfig { it.copy(speedFactor = spd) }
                    })
                }
                NexGlassPill(text = if (videoCfg.muteAudio) "Audio Muted" else "Keep Audio", selected = videoCfg.muteAudio, onClick = {
                    onUpdateConfig { it.copy(muteAudio = !it.muteAudio) }
                })
                NexGlassPill(text = "Square Crop", selected = videoCfg.squareCrop, onClick = {
                    onUpdateConfig { it.copy(squareCrop = !it.squareCrop) }
                })
            }

            Spacer(Modifier.height(10.dp))
            when (exportState) {
                is VideoExportState.Idle -> {
                    Button(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
                        Text("Export Edited Video (Media3)")
                    }
                }
                is VideoExportState.Exporting -> {
                    Text("Exporting ${exportState.progressPercent}%…", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { exportState.progressPercent / 100f }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel Export") }
                }
                is VideoExportState.Success -> {
                    Text(exportState.message, color = NexEmerald, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text("Export Again") }
                }
                is VideoExportState.Error -> {
                    Text(exportState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text("Retry Export") }
                }
            }
        }
    }
}
