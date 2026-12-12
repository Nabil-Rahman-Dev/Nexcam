package com.example.feature.ai

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.ai.CloudAiEditTool
import com.example.core.ai.OfflineAiTool
import com.example.core.registry.NexModeCatalog
import com.example.feature.studio.NexCamViewModel
import com.example.feature.studio.PendingCloudAction
import com.example.ui.theme.nexScreenBackground
import com.example.ui.theme.BadgeTone
import com.example.ui.theme.NexAmber
import com.example.ui.theme.NexCapabilityBadge
import com.example.ui.theme.NexCrimson
import com.example.ui.theme.NexCyan
import com.example.ui.theme.NexGlassCard
import com.example.ui.theme.NexGlassPill
import com.example.ui.theme.NexSectionHeader
import com.example.ui.theme.nexString

private enum class AiSubTab(val label: String) {
    OFFLINE("Offline AI"),
    NEXBRAIN("NexBrain Chat"),
    CLOUD_LAB("Cloud Studio"),
    HISTORY("History")
}

@Composable
fun AiScreen(
    viewModel: NexCamViewModel,
    onApplySuggestedModeAndOpenCamera: () -> Unit
) {
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val gallery by viewModel.galleryItems.collectAsStateWithLifecycle()
    val history by viewModel.aiHistory.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(AiSubTab.OFFLINE) }
    var showBeforeCompare by remember { mutableStateOf(false) }
    var chatInput by remember { mutableStateOf("") }
    var includePhotoInChat by remember { mutableStateOf(true) }
    var customCloudPrompt by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.importMediaViaPicker(uri)
            viewModel.selectPhotoForAi(uri.toString())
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
            title = "NexAI Hybrid Studio",
            subtitle = "On-device tools offline · Firebase AI Logic opt-in cloud",
            trailing = {
                Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Photo")
                }
            }
        )

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AiSubTab.entries.forEach { tab ->
                NexGlassPill(
                    text = tab.label,
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    modifier = Modifier.testTag("ai_tab_${tab.name.lowercase()}")
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        // Quick photo strip if user hasn't picked one yet
        val recentPhotos = gallery.filter { !it.isVideo && !it.isTrashed }.take(6)
        if (aiState.sourceBitmap == null && recentPhotos.isNotEmpty() && activeTab != AiSubTab.NEXBRAIN && activeTab != AiSubTab.HISTORY) {
            Text("Select a recent capture:", style = MaterialTheme.typography.labelMedium)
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
                            .clickable { viewModel.selectPhotoForAi(item.uri) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // Photo preview & comparison card when photo selected
        if (aiState.sourceBitmap != null && (activeTab == AiSubTab.OFFLINE || activeTab == AiSubTab.CLOUD_LAB)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val displayBmp = if (showBeforeCompare || aiState.processedBitmap == null) aiState.sourceBitmap else aiState.processedBitmap
                if (displayBmp != null) {
                    Image(
                        bitmap = displayBmp.asImageBitmap(),
                        contentDescription = "AI preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (aiState.isProcessing) {
                    CircularProgressIndicator(modifier = Modifier.size(34.dp))
                }
                if (aiState.isAiReconstructed && !showBeforeCompare && aiState.processedBitmap != null) {
                    NexCapabilityBadge(
                        label = "AI Reconstructed",
                        tone = BadgeTone.CLOUD,
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                    )
                }
                if (aiState.processedBitmap != null) {
                    Row(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NexGlassPill(
                            text = if (showBeforeCompare) "Original" else "Result",
                            icon = Icons.Default.Compare,
                            selected = showBeforeCompare,
                            onClick = { showBeforeCompare = !showBeforeCompare }
                        )
                        NexGlassPill(
                            text = "Save",
                            icon = Icons.Default.Save,
                            onClick = { viewModel.saveAiProcessedResult() }
                        )
                    }
                }
            }
            aiState.processedLabel?.let { lbl ->
                Spacer(Modifier.height(4.dp))
                Text(lbl, style = MaterialTheme.typography.labelMedium, color = NexCyan)
            }
            Spacer(Modifier.height(8.dp))
        }

        aiState.errorMessage?.let { err ->
            NexGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("AI Error: $err", color = NexCrimson, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
        }

        when (activeTab) {
            AiSubTab.OFFLINE -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    aiState.offlineAudit?.let { audit ->
                        item {
                            NexGlassCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.OfflineBolt, contentDescription = null, tint = NexCyan)
                                    Text("NexVision Offline Audit", style = MaterialTheme.typography.titleMedium)
                                    NexCapabilityBadge("Offline", BadgeTone.AVAILABLE)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text("${audit.lightingLabel} · ${audit.contrastLabel} · ${audit.colorCastLabel}", style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(audit.recommendation, style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = {
                                    NexModeCatalog.allModes.find { it.id == audit.suggestedModeId }?.let { mode ->
                                        viewModel.activateShootingMode(mode)
                                        onApplySuggestedModeAndOpenCamera()
                                    }
                                }) {
                                    Text("Apply ${audit.suggestedModeName} Mode")
                                }
                            }
                        }
                    }

                    items(OfflineAiTool.entries) { tool ->
                        NexGlassCard(
                            onClick = { if (aiState.sourceBitmap != null) viewModel.runOfflineAiTool(tool) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tool.title, style = MaterialTheme.typography.titleMedium)
                                    Text(tool.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                NexCapabilityBadge(if (aiState.sourceBitmap == null) "Pick Photo" else "Run Local", BadgeTone.AVAILABLE)
                            }
                        }
                    }
                }
            }

            AiSubTab.NEXBRAIN -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(aiState.chatMessages, key = { it.id }) { msg ->
                            NexGlassCard(
                                accentBorder = !msg.isUser,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (msg.isUser) "You" else "NexBrain (Gemini)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (msg.isUser) NexCyan else MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                if (msg.suggestedModeId != null) {
                                    val mode = NexModeCatalog.allModes.find { it.id == msg.suggestedModeId }
                                    if (mode != null) {
                                        Spacer(Modifier.height(6.dp))
                                        OutlinedButton(onClick = {
                                            viewModel.activateShootingMode(mode)
                                            onApplySuggestedModeAndOpenCamera()
                                        }) {
                                            Text("Use ${mode.name} in Camera")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (aiState.sourceBitmap != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexGlassPill(
                                text = if (includePhotoInChat) "Photo Attached (Opt-In)" else "Text Only",
                                selected = includePhotoInChat,
                                onClick = { includePhotoInChat = !includePhotoInChat }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it },
                            placeholder = { Text("Ask NexBrain about settings or framing…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("nexbrain_input")
                        )
                        IconButton(
                            enabled = chatInput.isNotBlank() && !aiState.isProcessing,
                            onClick = {
                                val text = chatInput.trim()
                                chatInput = ""
                                viewModel.requestCloudAction(PendingCloudAction.Chat(text, includePhotoInChat && aiState.sourceBitmap != null))
                            },
                            modifier = Modifier.testTag("nexbrain_send")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send to NexBrain")
                        }
                    }
                }
            }

            AiSubTab.CLOUD_LAB -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        NexGlassCard(accentBorder = true, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = NexCyan)
                                Text("NexVision Cloud Critique", style = MaterialTheme.typography.titleMedium)
                                NexCapabilityBadge("Opt-In Cloud", BadgeTone.CLOUD)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Structured composition, lighting, ISO & shutter suggestions powered by Gemini 3.5 Flash.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            aiState.cloudCritique?.let { c ->
                                Spacer(Modifier.height(8.dp))
                                Text("Scene: ${c.sceneType} · Mode: ${c.recommendedMode}", style = MaterialTheme.typography.labelLarge, color = NexCyan)
                                Text("Lighting: ${c.lightingAssessment}", style = MaterialTheme.typography.bodyMedium)
                                Text("Composition: ${c.compositionFeedback}", style = MaterialTheme.typography.bodyMedium)
                                Text("Settings: ISO ${c.suggestedIso} · Shutter ${c.suggestedShutter}", style = MaterialTheme.typography.labelMedium)
                                Text("Tip: ${c.quickTip}", style = MaterialTheme.typography.bodyMedium, color = NexAmber)
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                enabled = aiState.sourceBitmap != null && !aiState.isProcessing,
                                onClick = { viewModel.requestCloudAction(PendingCloudAction.VisionCritique) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Analyze Photo with Cloud Vision")
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = customCloudPrompt,
                            onValueChange = { customCloudPrompt = it },
                            label = { Text("Optional custom instruction for NexErase / Generative Studio") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    items(CloudAiEditTool.entries) { tool ->
                        NexGlassCard(
                            onClick = {
                                if (aiState.sourceBitmap != null && !aiState.isProcessing) {
                                    val prompt = customCloudPrompt.ifBlank { tool.defaultPrompt }
                                    viewModel.requestCloudAction(PendingCloudAction.ImageEdit(tool, prompt))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tool.title, style = MaterialTheme.typography.titleMedium)
                                    Text(tool.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                NexCapabilityBadge("Gemini Image", BadgeTone.CLOUD)
                            }
                        }
                    }
                }
            }

            AiSubTab.HISTORY -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (history.isNotEmpty()) {
                        item {
                            OutlinedButton(onClick = { viewModel.clearAllAiHistory() }, modifier = Modifier.fillMaxWidth()) {
                                Text("Clear AI Processing History")
                            }
                        }
                    }
                    items(history, key = { it.id }) { job ->
                        NexGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(job.engineName, style = MaterialTheme.typography.titleMedium)
                                        NexCapabilityBadge(if (job.isCloud) "Cloud" else "Offline", if (job.isCloud) BadgeTone.CLOUD else BadgeTone.AVAILABLE)
                                    }
                                    Text(job.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { viewModel.deleteAiHistoryItem(job.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete history entry")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Explicit Upload Consent Modal before any Cloud AI network call
    aiState.pendingCloudAction?.let { pending ->
        val actionDesc = when (pending) {
            is PendingCloudAction.Chat -> if (pending.includeImage) "Chat prompt + attached photo" else "Text chat prompt only"
            PendingCloudAction.VisionCritique -> "Selected photo for scene & lighting critique"
            is PendingCloudAction.ImageEdit -> "Selected photo + instruction (${pending.tool.title})"
        }
        AlertDialog(
            onDismissRequest = { viewModel.dismissCloudConsent() },
            icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
            title = { Text(nexString(R.string.cloud_consent_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(nexString(R.string.cloud_consent_body))
                    Text("Payload: $actionDesc", style = MaterialTheme.typography.labelMedium, color = NexCyan)
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmAndExecuteCloudAction() },
                    modifier = Modifier.testTag("confirm_cloud_upload")
                ) {
                    Text(nexString(R.string.cloud_consent_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCloudConsent() }) {
                    Text(nexString(R.string.cloud_consent_cancel))
                }
            }
        )
    }
}
