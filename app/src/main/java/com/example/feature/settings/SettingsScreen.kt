package com.example.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.registry.FeatureRuntimeStatus
import com.example.feature.studio.NexCamViewModel
import com.example.ui.theme.nexScreenBackground
import com.example.ui.theme.BadgeTone
import com.example.ui.theme.NexCapabilityBadge
import com.example.ui.theme.NexCyan
import com.example.ui.theme.NexGlassCard
import com.example.ui.theme.NexGlassPill
import com.example.ui.theme.NexSectionHeader
import com.example.ui.theme.nexString
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: NexCamViewModel,
    onLanguageChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val capReport by viewModel.capabilityManager.report.collectAsStateWithLifecycle()

    var showCapabilityDialog by remember { mutableStateOf(false) }
    var showRegistryDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    // Re-evaluated on resume and after each permission result so badges never go stale.
    var permTick by remember { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { permTick++ }

    val locPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch { viewModel.prefsRepo.setAllowLocationExif(granted) }
    }
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> permTick++ }

    val hasCamera = permTick >= 0 && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val hasMic = permTick >= 0 && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val hasLoc = permTick >= 0 && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nexScreenBackground()
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(Modifier.height(10.dp))
            NexSectionHeader(
                title = nexString(R.string.nav_settings),
                subtitle = nexString(R.string.developer_credit)
            )
        }

        item { LmcProfilesCard(viewModel) }
        item { SecurityCard(viewModel) }
        item { ExportSettingsCard(viewModel) }
        item { com.example.feature.tools.PhotoToolsCard(viewModel) }

        // Language & Theme
        item {
            NexGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Appearance & Localization", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexGlassPill(
                        text = "English",
                        selected = prefs.appLanguageCode == "en",
                        onClick = {
                            scope.launch { viewModel.prefsRepo.setLanguage("en") }
                            onLanguageChanged("en")
                        },
                        modifier = Modifier.testTag("lang_en")
                    )
                    NexGlassPill(
                        text = "বাংলা (Bangla)",
                        selected = prefs.appLanguageCode == "bn",
                        onClick = {
                            scope.launch { viewModel.prefsRepo.setLanguage("bn") }
                            onLanguageChanged("bn")
                        },
                        modifier = Modifier.testTag("lang_bn")
                    )
                }
                Spacer(Modifier.height(10.dp))
                SettingToggleRow("Dark Theme (Studio/Gallery/AI)", prefs.darkThemeForSecondaryScreens) {
                    scope.launch { viewModel.prefsRepo.setDarkTheme(it) }
                }
                SettingToggleRow("Reduced-Effects Mode (Battery & Low-RAM)", prefs.reducedEffectsMode) {
                    scope.launch { viewModel.prefsRepo.setReducedEffects(it) }
                }
            }
        }

        // Camera & Privacy
        item {
            NexGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(nexString(R.string.privacy_policy_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                SettingToggleRow("Selfie Mirror Front Captures", prefs.selfieMirror) {
                    scope.launch { viewModel.prefsRepo.setSelfieMirror(it) }
                }
                SettingToggleRow("Remember Last Camera Settings", prefs.rememberCameraSettings) {
                    scope.launch { viewModel.prefsRepo.setRememberCameraSettings(it) }
                }
                SettingToggleRow("Zero Cloud Retention Preference", prefs.zeroCloudRetention) {
                    scope.launch { viewModel.prefsRepo.setZeroCloudRetention(it) }
                }
                SettingToggleRow("Embed Coarse Location in EXIF (Opt-In)", prefs.allowLocationExif) { enable ->
                    if (enable && !hasLoc) {
                        locPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    } else {
                        scope.launch { viewModel.prefsRepo.setAllowLocationExif(enable) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "NexCam never requires an account for local photography, never silently uploads media, and disables model training on user photos.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Permissions Overview
        item {
            NexGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Runtime Permissions", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Camera", style = MaterialTheme.typography.bodyMedium)
                    NexCapabilityBadge(if (hasCamera) "Granted" else "Needed", if (hasCamera) BadgeTone.AVAILABLE else BadgeTone.LIMITED)
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Microphone (Video/Voice)", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        NexCapabilityBadge(if (hasMic) "Granted" else "Optional", if (hasMic) BadgeTone.AVAILABLE else BadgeTone.LIMITED)
                        if (!hasMic) {
                            OutlinedButton(onClick = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Allow") }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Media Import", style = MaterialTheme.typography.bodyMedium)
                    NexCapabilityBadge("Photo Picker (Zero-Perm)", BadgeTone.AVAILABLE)
                }
            }
        }

        // Diagnostics & Registries
        item {
            NexGlassCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                Text(nexString(R.string.capability_report_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${capReport.manufacturer} ${capReport.model} · API ${capReport.apiLevel} · ${capReport.detectedLensesSummary}",
                    style = MaterialTheme.typography.labelMedium,
                    color = NexCyan
                )
                Text(
                    "RAM: ${capReport.availableRamMb}MB free / ${capReport.totalRamMb}MB | Thermal: ${capReport.thermalStatusLabel}",
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.capabilityManager.refresh()
                            showCapabilityDialog = true
                        },
                        modifier = Modifier.weight(1f).testTag("open_capability_report")
                    ) { Text("Inspect Hardware") }
                    OutlinedButton(
                        onClick = { showRegistryDialog = true },
                        modifier = Modifier.weight(1f).testTag("open_feature_registry")
                    ) { Text("Registry (${viewModel.featureEntries.size})") }
                }
            }
        }

        // About & Licenses
        item {
            NexGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("About NexCam · Capture Beyond Limits.", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Brand: NexBrand · Developer: Nabil Rahman · Package: com.nabil.nexcam · Tagline: Capture Beyond Limits.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { showLicensesDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open-Source Licenses & Backend Notice")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showCapabilityDialog) {
        val reportText = capReport.toExportableText()
        AlertDialog(
            onDismissRequest = { showCapabilityDialog = false },
            title = { Text(nexString(R.string.capability_report_title)) },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    item {
                        Text(reportText, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, reportText)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Capability Report"))
                    }
                }) { Text("Share") }
            },
            dismissButton = {
                TextButton(onClick = { showCapabilityDialog = false }) { Text("Close") }
            }
        )
    }

    if (showRegistryDialog) {
        var search by remember { mutableStateOf("") }
        val evaluated = remember(capReport, search) {
            viewModel.featureEntries.filter {
                search.isBlank() || it.name.contains(search, true) || it.category.contains(search, true)
            }.map { it to it.availabilityEvaluator(capReport) }
        }
        val availCount = evaluated.count { it.second.first == FeatureRuntimeStatus.AVAILABLE }
        val limCount = evaluated.count { it.second.first == FeatureRuntimeStatus.LIMITED }
        val unsupCount = evaluated.count { it.second.first == FeatureRuntimeStatus.UNSUPPORTED }

        AlertDialog(
            onDismissRequest = { showRegistryDialog = false },
            title = { Text("Feature Registry (${evaluated.size})") },
            text = {
                Column(modifier = Modifier.height(380.dp)) {
                    Text("Available: $availCount · Limited: $limCount · Unsupported: $unsupCount", style = MaterialTheme.typography.labelMedium, color = NexCyan)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Filter features…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(evaluated, key = { it.first.id }) { (entry, evalResult) ->
                            val (status, reason) = evalResult
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(entry.name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                    NexCapabilityBadge(
                                        label = status.label,
                                        tone = when (status) {
                                            FeatureRuntimeStatus.AVAILABLE -> BadgeTone.AVAILABLE
                                            FeatureRuntimeStatus.LIMITED -> BadgeTone.LIMITED
                                            FeatureRuntimeStatus.UNSUPPORTED -> BadgeTone.UNSUPPORTED
                                        }
                                    )
                                }
                                Text("${entry.category} · ${entry.implState.label}", style = MaterialTheme.typography.labelSmall)
                                if (reason != null) Text(reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRegistryDialog = false }) { Text("Close") }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Licenses & Cloud Notice") },
            text = {
                Text(
                    "Bundled Apache-2.0 / OFL libraries & fonts:\n" +
                        "• Jetpack Compose, CameraX, Media3, Room, DataStore, Navigation (Apache-2.0)\n" +
                        "• Coil, OkHttp, Retrofit, Moshi (Apache-2.0)\n" +
                        "• Firebase AI Logic & App Check (Apache-2.0)\n" +
                        "• Space Grotesk, Plus Jakarta Sans, JetBrains Mono, Playfair Display (SIL OFL 1.1)\n\n" +
                        "Self-Hosted NexCloud Note: Optional custom GPU REST endpoints (NexCloudRestApi) require server deployment and credentials; built-in Firebase AI Logic works via App Check.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
