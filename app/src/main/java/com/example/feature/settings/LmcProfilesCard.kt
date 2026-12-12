package com.example.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.feature.studio.NexCamViewModel
import com.example.ui.theme.NexCyan
import com.example.ui.theme.NexGlassCard
import com.example.ui.theme.NexGlassPill

/** Manage imported LMC configs: import, inspect what was recognised, select and delete. */
@Composable
fun LmcProfilesCard(viewModel: NexCamViewModel) {
    val profiles by viewModel.lmcProfiles.collectAsStateWithLifecycle()
    val prefs by viewModel.lookPrefs.collectAsStateWithLifecycle()
    val message by viewModel.lmcMessage.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importLmcConfig(uri)
    }

    NexGlassCard(accentBorder = prefs.lmcName != null, modifier = Modifier.fillMaxWidth().testTag("lmc_profiles_card")) {
        Text("LMC configs", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Import an LMC / GCam config (.xml). NexCam applies the settings that describe the colour look " +
                "(saturation, contrast, sharpness, shadows, highlights, brightness, noise reduction, vignette, warmth, tint) " +
                "to your saved photos. Settings for Google's native HDR+ engine cannot run here and are ignored.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        NexGlassPill(
            text = "Import config XML",
            icon = Icons.Default.UploadFile,
            onClick = { picker.launch(arrayOf("text/xml", "application/xml", "text/plain", "application/octet-stream", "*/*")) }
        )
        message?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.labelMedium, color = NexCyan)
        }

        profiles.forEach { profile ->
            Spacer(Modifier.height(10.dp))
            val active = prefs.lmcName == profile.name
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(profile.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${profile.recognizedCount} of ${profile.totalSettings} settings recognised",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                NexGlassPill(
                    text = if (active) "Active" else "Use",
                    selected = active,
                    onClick = { viewModel.selectLmcProfile(if (active) null else profile.name) }
                )
            }
            Row {
                TextButton(onClick = { expanded = if (expanded == profile.name) null else profile.name }) {
                    Text(if (expanded == profile.name) "Hide details" else "Show details")
                }
                TextButton(onClick = { viewModel.deleteLmcProfile(profile.name) }) { Text("Delete") }
            }
            if (expanded == profile.name) {
                if (profile.mapped.isEmpty()) {
                    Text("No colour-look settings found in this file.", style = MaterialTheme.typography.labelSmall)
                }
                profile.mapped.take(40).forEach { m ->
                    Text(
                        "${m.key} = ${m.rawValue}  →  ${m.effect}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
