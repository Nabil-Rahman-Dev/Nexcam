package com.example.feature.camera

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import com.example.core.imaging.ColorGradeParams
import com.example.core.camera.NexCameraFilters
import com.example.core.camera.CameraFilter
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.camera.CameraHudState
import com.example.core.camera.CameraLooks
import com.example.core.camera.CameraStyle
import com.example.core.camera.DriveMode
import com.example.core.camera.MeteringMode
import com.example.core.camera.NexCameraController
import com.example.core.camera.SmoothZoomSpeed
import com.example.feature.studio.NexCamViewModel
import com.example.ui.theme.NexAmber
import com.example.ui.theme.NexCyan
import com.example.ui.theme.NexElectricBlue
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexGlassPill
import com.example.ui.theme.NexViolet
import com.example.ui.theme.nexGlass
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

/** Segmented glass switch between the Nex, DSLR and iCam viewfinders. */
@Composable
fun CameraStyleSwitcher(
    selected: CameraStyle,
    onSelect: (CameraStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .nexGlass(shape, baseAlpha = 0.45f)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        CameraStyle.entries.forEach { style ->
            val isSelected = style == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) NexElectricBlue.copy(alpha = 0.85f) else Color.Transparent,
                animationSpec = tween(180),
                label = "styleBg"
            )
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(bg, shape)
                    .clickable { onSelect(style) }
                    .padding(horizontal = 18.dp, vertical = 7.dp)
                    .testTag("style_${style.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = style.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.75f),
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun GlassPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .nexGlass(RoundedCornerShape(20.dp), baseAlpha = 0.50f)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(Locale.US),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.6f)
    )
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { content() }
}

/** Smooth-zoom switch, glide speed and one-tap 10x / 20x / 30x targets. */
@Composable
fun SmoothZoomRow(hud: CameraHudState, controller: NexCameraController) {
    ChipRow {
        NexGlassPill(
            text = if (hud.smoothZoomEnabled) "Smooth zoom ON" else "Smooth zoom",
            icon = Icons.Default.SlowMotionVideo,
            selected = hud.smoothZoomEnabled,
            onClick = { controller.setSmoothZoomEnabled(!hud.smoothZoomEnabled) },
            modifier = Modifier.testTag("smooth_zoom_toggle")
        )
        if (hud.smoothZoomEnabled) {
            SmoothZoomSpeed.entries.forEach { speed ->
                NexGlassPill(
                    text = speed.label,
                    selected = hud.smoothZoomSpeed == speed,
                    onClick = { controller.setSmoothZoomSpeed(speed) }
                )
            }
        }
        listOf(10f, 20f, 30f).filter { it <= hud.uiMaxZoom + 0.01f }.forEach { z ->
            NexGlassPill(
                text = "${z.toInt()}x",
                selected = abs(hud.zoomTargetRatio - z) < 0.5f,
                onClick = { controller.animateZoomTo(z) }
            )
        }
    }
}

/** Import LMC .xml configs, pick the active profile and set how strongly it is applied. */
@Composable
fun LmcQuickRow(viewModel: NexCamViewModel) {
    val profiles by viewModel.lmcProfiles.collectAsStateWithLifecycle()
    val prefs by viewModel.lookPrefs.collectAsStateWithLifecycle()
    val message by viewModel.lmcMessage.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importLmcConfig(uri)
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(7000)
            viewModel.clearLmcMessage()
        }
    }

    SectionLabel("LMC config")
    ChipRow {
        NexGlassPill(
            text = "Import XML",
            icon = Icons.Default.UploadFile,
            onClick = { picker.launch(arrayOf("text/xml", "application/xml", "text/plain", "application/octet-stream", "*/*")) },
            modifier = Modifier.testTag("lmc_import_button")
        )
        if (profiles.isNotEmpty()) {
            NexGlassPill(
                text = "Off",
                selected = prefs.lmcName == null,
                onClick = { viewModel.selectLmcProfile(null) }
            )
            profiles.forEach { profile ->
                NexGlassPill(
                    text = profile.name,
                    selected = prefs.lmcName == profile.name,
                    onClick = { viewModel.selectLmcProfile(profile.name) }
                )
            }
        }
    }
    if (prefs.lmcName != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Strength ${prefs.lmcStrengthPct}%", style = MaterialTheme.typography.labelSmall, color = Color.White)
            Slider(
                value = prefs.lmcStrengthPct.toFloat(),
                onValueChange = { viewModel.setLmcStrength(it.toInt()) },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(thumbColor = NexElectricBlue, activeTrackColor = NexViolet),
                modifier = Modifier
                    .height(24.dp)
                    .weight(1f)
                    .padding(start = 8.dp)
            )
        }
    }
    message?.let {
        Text(it, style = MaterialTheme.typography.labelSmall, color = NexCyan)
    }
}

/** DSLR viewfinder: top-LCD readout, picture styles, drive, metering and exposure aids. */
@Composable
fun DslrPanel(viewModel: NexCamViewModel, hud: CameraHudState, previewView: androidx.camera.view.PreviewView?) {
    val prefs by viewModel.lookPrefs.collectAsStateWithLifecycle()
    val controller = viewModel.cameraController
    val p = hud.proSettings
    val iso = if (p.manualEnabled) "ISO ${p.iso}" else "ISO AUTO"
    val shutter = if (p.manualEnabled) formatShutter(p.shutterSpeedNs) else "AUTO"
    val lcd = String.format(
        Locale.US, "%s   %s   EV %+d   %s   %s   %.1fx",
        iso, shutter, p.exposureCompensationIndex,
        hud.meteringMode.label.uppercase(Locale.US),
        if (p.manualEnabled) "M" else "P",
        hud.zoomRatio
    )

    GlassPanel {
        Text(
            text = lcd,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = NexEmerald,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("dslr_lcd")
        )

        SectionLabel("Picture style")
        ChipRow {
            CameraLooks.dslrStyles.forEach { look ->
                NexGlassPill(
                    text = look.name,
                    icon = Icons.Default.Palette,
                    selected = prefs.dslrStyleId == look.id,
                    onClick = { viewModel.setDslrStyle(look.id) }
                )
            }
        }

        SectionLabel("Drive")
        ChipRow {
            DriveMode.entries.forEach { mode ->
                NexGlassPill(
                    text = mode.label,
                    selected = hud.driveMode == mode,
                    onClick = { controller.setDriveMode(mode) }
                )
            }
        }

        SectionLabel("Metering")
        ChipRow {
            MeteringMode.entries.forEach { mode ->
                NexGlassPill(
                    text = mode.label,
                    selected = hud.meteringMode == mode,
                    onClick = { controller.setMeteringMode(mode) }
                )
            }
        }

        SectionLabel("Aids")
        ChipRow {
            NexGlassPill(
                text = if (p.aeLocked) "AE-L ON" else "AE-L",
                selected = p.aeLocked,
                onClick = { controller.updateProSettings { it.copy(aeLocked = !it.aeLocked) } }
            )
            NexGlassPill(
                text = if (p.awbLocked) "AWB-L ON" else "AWB-L",
                selected = p.awbLocked,
                onClick = { controller.toggleAwbLock() }
            )
            NexGlassPill(
                text = if (hud.afLocked) "AF-L ON" else "AF-L",
                selected = hud.afLocked,
                onClick = { controller.toggleAfLock(previewView) }
            )
            NexGlassPill(text = "False colour", selected = hud.showFalseColor, onClick = { controller.toggleFalseColor() })
            NexGlassPill(text = "RGB", selected = hud.showRgbHistogram, onClick = { controller.toggleRgbHistogram() })
            NexGlassPill(text = "Peaking", selected = hud.showFocusPeaking, onClick = { controller.toggleFocusPeaking() })
            NexGlassPill(text = "Zebra", selected = hud.showZebraClipping, onClick = { controller.toggleZebraClipping() })
            NexGlassPill(text = "Histogram", selected = hud.showHistogram, onClick = { controller.toggleHistogram() })
            NexGlassPill(text = "Level", selected = hud.showHorizonLevel, onClick = { controller.toggleHorizonLevel() })
        }

        SectionLabel(
            "Aperture blur  " + if (hud.apertureBlur < 0.03f) "Off"
            else String.format(Locale.US, "f/%.1f", 16f - 14.4f * hud.apertureBlur)
        )
        Slider(
            value = hud.apertureBlur,
            onValueChange = { controller.setApertureBlur(it) },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NexCyan),
            modifier = Modifier.height(24.dp).testTag("aperture_slider")
        )
        Text(
            "Blurs the background around the point you tap to focus. Applied to the saved photo.",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.6f)
        )

        SectionLabel("Sharpness  ${prefs.sharpnessPct}%")
        Slider(
            value = prefs.sharpnessPct.toFloat(),
            onValueChange = { viewModel.setDslrSharpness(it.toInt()) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NexEmerald),
            modifier = Modifier.height(24.dp).testTag("sharpness_slider")
        )

        ChipRow {
            NexGlassPill(
                text = "Keep original",
                selected = hud.saveOriginalToo,
                onClick = { controller.setSaveOriginalToo(!hud.saveOriginalToo) }
            )
        }

        LmcQuickRow(viewModel)
    }
}

/** iCam viewfinder: Photographic Styles with tone / warmth, Smart HDR, Night and burst. */
@Composable
fun IcamPanel(viewModel: NexCamViewModel, hud: CameraHudState) {
    val prefs by viewModel.lookPrefs.collectAsStateWithLifecycle()
    val controller = viewModel.cameraController
    val selected = CameraLooks.findIphone(prefs.iphoneStyleId)
    val nightOn = hud.activeModeId == "mode_night"

    GlassPanel {
        SectionLabel("Photographic styles")
        ChipRow {
            CameraLooks.iphoneStyles.forEach { look ->
                NexGlassPill(
                    text = look.name,
                    selected = prefs.iphoneStyleId == look.id,
                    onClick = { viewModel.setIphoneStyle(look.id) }
                )
            }
        }
        selected?.let {
            Text(it.blurb, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tone", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.width(52.dp))
            Slider(
                value = prefs.tonePct.toFloat(),
                onValueChange = { viewModel.setIcamTone(it.toInt()) },
                valueRange = -100f..100f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NexAmber),
                modifier = Modifier.height(24.dp).weight(1f)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Warmth", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.width(52.dp))
            Slider(
                value = prefs.warmthPct.toFloat(),
                onValueChange = { viewModel.setIcamWarmth(it.toInt()) },
                valueRange = -100f..100f,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = NexAmber),
                modifier = Modifier.height(24.dp).weight(1f)
            )
        }

        ChipRow {
            NexGlassPill(
                text = "Smart HDR",
                selected = hud.hdrComputationalEnabled,
                onClick = { controller.toggleHdrComputational() }
            )
            NexGlassPill(
                text = "Night",
                selected = nightOn,
                onClick = {
                    if (nightOn) controller.setActiveMode("mode_auto", "Auto")
                    else controller.setActiveMode("mode_night", "Night")
                }
            )
            NexGlassPill(
                text = "Burst",
                selected = hud.driveMode == DriveMode.BURST,
                onClick = { controller.setDriveMode(if (hud.driveMode == DriveMode.BURST) DriveMode.SINGLE else DriveMode.BURST) }
            )
            NexGlassPill(
                text = "Mirror selfie",
                selected = hud.selfieMirror,
                onClick = { controller.setSelfieMirror(!hud.selfieMirror) }
            )
            NexGlassPill(
                text = "Reset",
                onClick = { viewModel.setIcamTone(0); viewModel.setIcamWarmth(0); viewModel.setIphoneStyle("ip_standard") }
            )
        }

        LmcQuickRow(viewModel)
    }
}

/** 75 colour filters in six families, with an intensity slider. Works in every viewfinder style. */
@Composable
fun FilterPicker(viewModel: NexCamViewModel) {
    val prefs by viewModel.lookPrefs.collectAsStateWithLifecycle()
    var category by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(NexCameraFilters.find(prefs.filterId)?.category ?: NexCameraFilters.categories.first())
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("filter_picker")) {
        SectionLabel("Filters · ${NexCameraFilters.all.size}")
        ChipRow {
            NexGlassPill(
                text = "None",
                selected = prefs.filterId == null,
                onClick = { viewModel.selectFilter(null) }
            )
            NexCameraFilters.categories.forEach { cat ->
                NexGlassPill(
                    text = cat,
                    selected = category == cat,
                    onClick = { category = cat }
                )
            }
        }
        ChipRow {
            NexCameraFilters.inCategory(category).forEach { filter ->
                FilterChip(
                    filter = filter,
                    selected = prefs.filterId == filter.id,
                    onClick = { viewModel.selectFilter(filter.id) }
                )
            }
        }
        if (prefs.filterId != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Intensity ${prefs.filterIntensityPct}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.width(96.dp)
                )
                Slider(
                    value = prefs.filterIntensityPct.toFloat(),
                    onValueChange = { viewModel.setFilterIntensity(it.toInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = NexElectricBlue, activeTrackColor = NexViolet),
                    modifier = Modifier.height(24.dp).weight(1f)
                )
            }
        }
        Text(
            "The live preview approximates the colours. The saved photo gets the full filter (tone, grain, vignette).",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun FilterChip(filter: CameraFilter, selected: Boolean, onClick: () -> Unit) {
    val (dark, light) = swatchColors(filter.params)
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .width(78.dp)
            .clip(shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) NexElectricBlue else Color.White.copy(alpha = 0.16f), shape)
            .clickable { onClick() }
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(dark, light)))
        )
        Text(
            text = filter.name,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 2,
            textAlign = TextAlign.Center
        )
    }
}

/** Two representative colours (shadow and highlight side) used for the filter chip swatch. */
private fun swatchColors(p: ColorGradeParams): Pair<Color, Color> {
    val chroma = if (p.monochrome) 0f else ((1f + p.saturation + p.vibrance * 0.5f).coerceIn(0f, 2.5f) * 2f)
    fun mk(r: Float, g: Float, b: Float): Color {
        val lum = 0.3f * r + 0.59f * g + 0.11f * b
        return Color(
            (lum + (r - lum) * chroma).coerceIn(0f, 1f),
            (lum + (g - lum) * chroma).coerceIn(0f, 1f),
            (lum + (b - lum) * chroma).coerceIn(0f, 1f)
        )
    }
    val w = p.warmth
    val dark = mk(0.22f + 0.5f * p.shadowTintR + w * 0.10f, 0.22f - p.tint * 0.05f, 0.30f + 0.5f * p.shadowTintB - w * 0.10f)
    val light = mk(0.78f + p.highlightTintR * 0.8f + w * 0.35f, 0.76f - p.tint * 0.25f, 0.74f + p.highlightTintB * 0.8f - w * 0.35f)
    return dark to light
}


/** Creative capture engines: interval, long exposure, light painting, star trails, double exposure, focus series, panorama. */
@Composable
fun CreativePanel(hud: CameraHudState, controller: NexCameraController) {
    val engine = hud.captureEngine
    SectionLabel("Creative capture")
    ChipRow {
        com.example.core.camera.CaptureEngine.entries.forEach { e ->
            NexGlassPill(
                text = e.label,
                selected = engine == e,
                onClick = { controller.setCaptureEngine(e) }
            )
        }
    }
    if (engine != com.example.core.camera.CaptureEngine.OFF) {
        Text(
            text = engine.hint,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.8f)
        )
        if (engine != com.example.core.camera.CaptureEngine.DOUBLE_EXPOSURE) {
            SectionLabel("Frames")
            ChipRow {
                listOf(4, 8, 12, 20, 40).forEach { n ->
                    NexGlassPill(
                        text = "$n",
                        selected = hud.engineFrames == n,
                        onClick = { controller.setEngineFrames(n) }
                    )
                }
            }
        }
        if (engine in setOf(
                com.example.core.camera.CaptureEngine.INTERVAL,
                com.example.core.camera.CaptureEngine.LONG_EXPOSURE,
                com.example.core.camera.CaptureEngine.LIGHT_PAINTING,
                com.example.core.camera.CaptureEngine.STAR_TRAIL
            )
        ) {
            SectionLabel("Gap between frames")
            ChipRow {
                listOf(0, 1, 2, 5, 10, 30).forEach { s ->
                    NexGlassPill(
                        text = if (s == 0) "None" else "${s}s",
                        selected = hud.engineIntervalSec == s,
                        onClick = { controller.setEngineIntervalSec(s) }
                    )
                }
            }
        }
        Text(
            text = "Each frame is a normal photo, so exposure per frame is short. Tap the shutter while it runs to finish early.",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.6f)
        )
    }
}
