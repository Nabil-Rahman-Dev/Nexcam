package com.example.feature.settings

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.imaging.ExportFormat
import com.example.core.imaging.MetadataMode
import com.example.core.imaging.WatermarkPosition
import com.example.core.security.NexAppLock
import com.example.core.security.findFragmentActivity
import com.example.feature.studio.NexCamViewModel
import com.example.ui.theme.NexGlassCard
import com.example.ui.theme.NexGlassPill
import kotlinx.coroutines.launch

/** App lock + screenshot protection, and the export defaults used by Studio and the gallery. */
@Composable
fun SecurityCard(viewModel: NexCamViewModel) {
    val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    NexGlassCard(modifier = Modifier.fillMaxWidth().testTag("security_card")) {
        Text("App security", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        ToggleLine("Lock NexCam (fingerprint, face or screen lock)", prefs.appLockEnabled) { enable ->
            val activity = context.findFragmentActivity()
            if (!NexAppLock.canAuthenticate(context) || activity == null) {
                Toast.makeText(context, "Set up a fingerprint, face or screen lock in Android settings first", Toast.LENGTH_LONG).show()
            } else {
                // Confirm the owner can unlock before turning the lock on or off.
                NexAppLock.authenticate(
                    activity = activity,
                    title = if (enable) "Confirm to turn on app lock" else "Confirm to turn off app lock",
                    onSuccess = { scope.launch { viewModel.prefsRepo.setAppLockEnabled(enable) } },
                    onFailure = { }
                )
            }
        }
        ToggleLine("Block screenshots and hide app preview in recents", prefs.screenshotProtection) {
            scope.launch { viewModel.prefsRepo.setScreenshotProtection(it) }
        }
        Text(
            "Uses Android's own lock screen prompt and window protection. This also blocks your own screenshots and screen recordings of NexCam.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ExportSettingsCard(viewModel: NexCamViewModel) {
    val o by viewModel.exportOptions.collectAsStateWithLifecycle()

    NexGlassCard(modifier = Modifier.fillMaxWidth().testTag("export_card")) {
        Text("Export", style = MaterialTheme.typography.titleMedium)
        Text(
            "Used by Studio exports and the gallery Export button. Photos taken with the camera are saved as you shot them.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Label("Format")
        PillRow {
            ExportFormat.entries.forEach { f ->
                NexGlassPill(text = f.label, selected = o.format == f, onClick = { viewModel.updateExportOptions { it.copy(format = f) } })
            }
        }
        if (o.format != ExportFormat.PNG) {
            Label("Quality ${o.quality}%")
            Slider(
                value = o.quality.toFloat(),
                onValueChange = { v -> viewModel.updateExportOptions { it.copy(quality = v.toInt().coerceIn(40, 100)) } },
                valueRange = 40f..100f
            )
        }
        Label("Largest side")
        PillRow {
            listOf(0 to "Original", 4096 to "4096 px", 2048 to "2048 px", 1080 to "1080 px").forEach { (px, name) ->
                NexGlassPill(text = name, selected = o.maxSide == px, onClick = { viewModel.updateExportOptions { it.copy(maxSide = px) } })
            }
        }
        Label("Metadata")
        PillRow {
            MetadataMode.entries.forEach { m ->
                NexGlassPill(text = m.label, selected = o.metadata == m, onClick = { viewModel.updateExportOptions { it.copy(metadata = m) } })
            }
        }
        Text(
            "Metadata is only written to JPEG. PNG and WebP exports never carry EXIF.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Label("Watermark text (empty = none)")
        OutlinedTextField(
            value = o.watermarkText,
            onValueChange = { t -> viewModel.updateExportOptions { it.copy(watermarkText = t.take(60)) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (o.watermarkText.isNotBlank()) {
            PillRow {
                WatermarkPosition.entries.forEach { p ->
                    NexGlassPill(text = p.label, selected = o.watermarkPosition == p, onClick = { viewModel.updateExportOptions { it.copy(watermarkPosition = p) } })
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Spacer(Modifier.height(6.dp))
    Text(text, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun PillRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { content() }
}

@Composable
private fun ToggleLine(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
