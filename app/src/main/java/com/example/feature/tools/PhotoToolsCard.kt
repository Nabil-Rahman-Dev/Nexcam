package com.example.feature.tools

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.tools.NexExportLog
import com.example.core.tools.NexPhotoMath
import com.example.core.tools.NexSunMoon
import com.example.core.tools.NexTutorials
import com.example.core.tools.SocialPreset
import com.example.feature.studio.NexCamViewModel
import com.example.ui.theme.NexCyan
import com.example.ui.theme.NexGlassCard
import com.example.ui.theme.NexGlassPill
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TABS = listOf("Calculators", "Sun & Moon", "Tutorials", "Social sizes", "Export history")

@Composable
fun PhotoToolsCard(viewModel: NexCamViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    NexGlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("Photo Tools", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TABS.forEachIndexed { i, t -> NexGlassPill(text = t, selected = tab == i, onClick = { tab = i }) }
        }
        Spacer(Modifier.height(8.dp))
        when (tab) {
            0 -> CalculatorsPane()
            1 -> SunMoonPane()
            2 -> TutorialsPane()
            3 -> SocialPane(viewModel)
            else -> HistoryPane()
        }
    }
}

@Composable
private fun Num(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = true, modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CalculatorsPane() {
    var focal by remember { mutableStateOf("50") }
    var aperture by remember { mutableStateOf("2.8") }
    var distance by remember { mutableStateOf("3") }
    var crop by remember { mutableStateOf("1.0") }
    var shutterDen by remember { mutableStateOf("125") }
    var iso by remember { mutableStateOf("100") }

    val f = focal.toDoubleOrNull()
    val n = aperture.toDoubleOrNull()
    val s = distance.toDoubleOrNull()
    val c = crop.toDoubleOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Depth of field, hyperfocal and field of view", style = MaterialTheme.typography.labelMedium)
        Num("Real focal length (mm)", focal) { focal = it }
        Num("Aperture (f-number)", aperture) { aperture = it }
        Num("Subject distance (m)", distance) { distance = it }
        Num("Crop factor (full frame = 1; most phones 4 to 7)", crop) { crop = it }
        if (f != null && n != null && s != null && c != null && f > 0 && n > 0 && s > 0 && c > 0) {
            val dof = NexPhotoMath.depthOfField(f, n, s, NexPhotoMath.cocMm(c))
            val fov = NexPhotoMath.fieldOfView(f, NexPhotoMath.FULL_FRAME_WIDTH_MM / c, NexPhotoMath.FULL_FRAME_HEIGHT_MM / c)
            Text("Hyperfocal: ${NexPhotoMath.formatDistance(dof.hyperfocalM)}", color = NexCyan)
            Text("In focus from ${NexPhotoMath.formatDistance(dof.nearM)} to ${NexPhotoMath.formatDistance(dof.farM)}")
            Text("Field of view: %.1f° wide, %.1f° tall, %.1f° diagonal".format(Locale.US, fov.horizontalDeg, fov.verticalDeg, fov.diagonalDeg))
            Text("35 mm equivalent focal length: %.0f mm".format(Locale.US, NexPhotoMath.equivalentFocalMm(f, c)))
        } else {
            Text("Enter positive numbers in every box.", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(6.dp))
        Text("Exposure", style = MaterialTheme.typography.labelMedium)
        Num("Shutter 1/x (x =)", shutterDen) { shutterDen = it }
        Num("ISO", iso) { iso = it }
        val d = shutterDen.toDoubleOrNull()
        val i = iso.toDoubleOrNull()
        if (n != null && d != null && i != null && n > 0 && d > 0 && i > 0) {
            Text("EV100: %.1f".format(Locale.US, NexPhotoMath.ev100(n, 1.0 / d, i)), color = NexCyan)
            val same = NexPhotoMath.equivalentShutter(n, 1.0 / d, i, n * 1.414, i)
            Text("One stop smaller aperture needs ${NexPhotoMath.formatShutter(same)} for the same brightness")
            Text("Sunny 16 shutter at this aperture and ISO: ${NexPhotoMath.formatShutter(NexPhotoMath.sunny16Shutter(n, i))}")
        }
        Text("Phone cameras have a fixed aperture, so these numbers are for planning and for learning, not settings you can apply.", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SunMoonPane() {
    val ctx = LocalContext.current
    var lat by remember { mutableStateOf("23.81") }
    var lon by remember { mutableStateOf("90.41") }
    var note by remember { mutableStateOf<String?>(null) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) fillLocation(ctx, { la, lo -> lat = "%.3f".format(Locale.US, la); lon = "%.3f".format(Locale.US, lo) }) { note = it }
        else note = "Location not allowed. Type the coordinates instead."
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Num("Latitude (north +)", lat) { lat = it }
        Num("Longitude (east +)", lon) { lon = it }
        NexGlassPill(text = "Use last known location", onClick = {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                fillLocation(ctx, { la, lo -> lat = "%.3f".format(Locale.US, la); lon = "%.3f".format(Locale.US, lo) }) { note = it }
            else perm.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        })
        note?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
        val la = lat.toDoubleOrNull()
        val lo = lon.toDoubleOrNull()
        if (la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0) {
            val now = System.currentTimeMillis()
            val t = NexSunMoon.sunTimes(now, la, lo)
            val fmt = SimpleDateFormat("HH:mm", Locale.US)
            fun f(ms: Long?) = ms?.let { fmt.format(Date(it)) } ?: "none today"
            Text("Times are in this phone's time zone. Accuracy is a few minutes.", style = MaterialTheme.typography.labelSmall)
            Text("Sunrise ${f(t.sunriseMs)}   Sunset ${f(t.sunsetMs)}", color = NexCyan)
            Text("Morning golden hour ${f(t.morningGoldenStartMs)} - ${f(t.morningGoldenEndMs)}")
            Text("Evening golden hour ${f(t.eveningGoldenStartMs)} - ${f(t.eveningGoldenEndMs)}")
            Text("Morning blue hour ${f(t.morningBlueStartMs)} - ${f(t.morningBlueEndMs)}")
            Text("Evening blue hour ${f(t.eveningBlueStartMs)} - ${f(t.eveningBlueEndMs)}")
            val moon = NexSunMoon.moon(now)
            Text("Moon: ${moon.phaseName}, ${(moon.illumination * 100).toInt()}% lit, age %.1f days".format(Locale.US, moon.age))
        } else {
            Text("Enter valid coordinates.", color = MaterialTheme.colorScheme.error)
        }
        Text("Moonrise, moonset and the sun's position on screen (AR) are not included.", style = MaterialTheme.typography.labelSmall)
    }
}

@Suppress("MissingPermission")
private fun fillLocation(ctx: Context, set: (Double, Double) -> Unit, say: (String) -> Unit) {
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    val loc = runCatching {
        listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { lm?.getLastKnownLocation(it) }.maxByOrNull { it.time }
    }.getOrNull()
    if (loc != null) set(loc.latitude, loc.longitude) else say("No stored location on this phone. Type the coordinates.")
}

@Composable
private fun TutorialsPane() {
    var open by remember { mutableIntStateOf(-1) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NexTutorials.all.forEachIndexed { i, t ->
            NexGlassPill(text = "${t.title}  (${t.tag})", selected = open == i, onClick = { open = if (open == i) -1 else i })
            if (open == i) t.steps.forEachIndexed { k, s -> Text("${k + 1}. $s") }
        }
    }
}

@Composable
private fun SocialPane(viewModel: NexCamViewModel) {
    val status by viewModel.socialStatus.collectAsStateWithLifecycle()
    var uri by remember { mutableStateOf<String?>(null) }
    var preset by remember { mutableStateOf(SocialPreset.IG_PORTRAIT) }
    var crop by remember { mutableStateOf(true) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) uri = u.toString() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NexGlassPill(text = if (uri == null) "Choose photo" else "Photo chosen (tap to change)", selected = uri != null, onClick = {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        })
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SocialPreset.entries.forEach { p -> NexGlassPill(text = p.label, selected = preset == p, onClick = { preset = p }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NexGlassPill(text = "Crop to fill", selected = crop, onClick = { crop = true })
            NexGlassPill(text = "Fit with bars", selected = !crop, onClick = { crop = false })
        }
        NexGlassPill(text = "Export ${preset.width} x ${preset.height}", onClick = { uri?.let { viewModel.exportSocial(it, preset, crop) } })
        status?.let { Text(it, color = NexCyan); NexGlassPill(text = "OK", onClick = { viewModel.clearSocialStatus() }) }
        Text("These are fixed-size exports. Posting to the apps themselves is not included; share the saved file.", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun HistoryPane() {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(NexExportLog.load(ctx)) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (list.isEmpty()) Text("No exports yet.")
        list.take(20).forEach { Text("${fmt.format(Date(it.timeMs))}  ${it.kind}  ${it.format}") }
        if (list.isNotEmpty()) NexGlassPill(text = "Clear history", onClick = { NexExportLog.clear(ctx); list = emptyList() })
        Text("Lists exports made by NexCam since this feature was installed. It does not read other apps' files.", style = MaterialTheme.typography.labelSmall)
    }
}
