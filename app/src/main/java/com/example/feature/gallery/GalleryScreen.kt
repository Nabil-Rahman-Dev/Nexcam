package com.example.feature.gallery

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.data.GalleryMediaItem
import com.example.core.data.MediaExifDetails
import com.example.feature.studio.NexCamViewModel
import com.example.ui.theme.nexScreenBackground
import com.example.ui.theme.BadgeTone
import com.example.ui.theme.NexCapabilityBadge
import com.example.ui.theme.NexCrimson
import com.example.ui.theme.NexGlassCard
import com.example.ui.theme.NexGlassPill
import com.example.ui.theme.NexSectionHeader
import kotlinx.coroutines.launch

private enum class GalleryFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    EDITED("Edited"),
    FAVORITES("Favorites"),
    SIMILAR("Similar"),
    PEOPLE("People"),
    VAULT("Private Vault"),
    TRASH("Trash")
}

@Composable
fun GalleryScreen(
    viewModel: NexCamViewModel,
    onEditPhotoInStudio: (String) -> Unit,
    onEditVideoInStudio: (String) -> Unit,
    onOpenInAi: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by viewModel.galleryItems.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val similarGroups by viewModel.similarGroups.collectAsStateWithLifecycle()
    val vaultEntries by viewModel.vaultEntries.collectAsStateWithLifecycle()
    val vaultLockedUntil by viewModel.vaultLockedUntilMs.collectAsStateWithLifecycle()
    val vaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()

    var activeFilter by remember { mutableStateOf(GalleryFilter.ALL) }
    var searchText by remember { mutableStateOf("") }
    var inspectedItem by remember { mutableStateOf<GalleryMediaItem?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        uris.forEach { viewModel.importMediaViaPicker(it) }
    }

    val faceCounts by viewModel.faceCounts.collectAsStateWithLifecycle()
    val faceScanStatus by viewModel.faceScanStatus.collectAsStateWithLifecycle()
    val filtered = remember(items, activeFilter, searchText, favorites, faceCounts) {
        items.filter { item ->
            val matchSearch = searchText.isBlank() || item.displayName.contains(searchText, true)
            val matchFilter = when (activeFilter) {
                GalleryFilter.ALL -> !item.isTrashed
                GalleryFilter.PHOTOS -> !item.isTrashed && !item.isVideo
                GalleryFilter.VIDEOS -> !item.isTrashed && item.isVideo
                GalleryFilter.EDITED -> !item.isTrashed && item.isEditedExport
                GalleryFilter.FAVORITES -> !item.isTrashed && "media:${item.uri}" in favorites
                GalleryFilter.TRASH -> item.isTrashed
                GalleryFilter.PEOPLE -> !item.isTrashed && !item.isVideo && (faceCounts[item.uri] ?: 0) > 0
                GalleryFilter.SIMILAR, GalleryFilter.VAULT -> false
            }
            matchSearch && matchFilter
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
            title = "NexGallery",
            subtitle = "${items.count { !it.isTrashed }} local items · Photo Picker enabled",
            trailing = {
                Button(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                    modifier = Modifier.testTag("gallery_import_button")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import")
                }
            }
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = searchText,
            onValueChange = { searchText = it },
            placeholder = { Text("Search filename or type…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GalleryFilter.entries.forEach { f ->
                NexGlassPill(
                    text = f.label,
                    selected = activeFilter == f,
                    onClick = {
                        activeFilter = f
                        if (f == GalleryFilter.SIMILAR) viewModel.scanForSimilarImages()
                    }
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        if (activeFilter == GalleryFilter.TRASH && items.any { it.isTrashed }) {
            OutlinedButton(onClick = { viewModel.emptyTrash() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Empty Trash (delete forever)")
            }
            Spacer(Modifier.height(8.dp))
        }

        when (activeFilter) {
            GalleryFilter.VAULT -> {
                VaultPane(
                    hasPinSet = prefs.vaultPinHash != null,
                    unlocked = vaultUnlocked,
                    entries = vaultEntries,
                    onSetPin = { viewModel.setVaultPin(it) },
                    onUnlock = { viewModel.unlockVault(it) },
                    onLock = { viewModel.lockVault() },
                    onDecrypt = { viewModel.decryptVaultBitmap(it) },
                    onDelete = { viewModel.deleteVaultEntry(it) },
                    lockedUntilMs = vaultLockedUntil,
                    onRestore = { name ->
                        viewModel.restoreVaultEntry(name) { ok ->
                            android.widget.Toast.makeText(
                                context,
                                if (ok) "Restored to gallery" else "Restore failed",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }
            GalleryFilter.SIMILAR -> {
                if (similarGroups.isEmpty()) {
                    NexGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No visually similar or duplicate photo groups detected.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { viewModel.scanForSimilarImages() }) { Text("Rescan Photos") }
                    }
                } else {
                    LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(similarGroups.flatten(), key = { "sim_${it.uri}" }) { item ->
                            MediaThumbTile(item, "media:${item.uri}" in favorites) { inspectedItem = item }
                        }
                    }
                }
            }
            else -> {
                val exportStatus by viewModel.exportStatus.collectAsStateWithLifecycle()
                if (activeFilter == GalleryFilter.PEOPLE) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexGlassPill(text = if (faceCounts.isEmpty()) "Scan for faces" else "Rescan", onClick = { viewModel.scanForFaces() })
                        faceScanStatus?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                val photoUris = remember(filtered) { filtered.filter { !it.isVideo }.map { it.uri } }
                var showSlideshow by remember { mutableStateOf(false) }
                if (showSlideshow) SlideshowDialog(uris = photoUris, onClose = { showSlideshow = false })
                if (photoUris.isNotEmpty() && activeFilter != GalleryFilter.TRASH) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NexGlassPill(text = "Slideshow", onClick = { showSlideshow = true })
                        NexGlassPill(
                            text = "Export ${minOf(photoUris.size, 100)} photos",
                            icon = Icons.Default.Share,
                            onClick = { viewModel.exportPhotos(photoUris) }
                        )
                        exportStatus?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = { viewModel.clearExportStatus() }) { Text("OK") }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (filtered.isEmpty()) {
                    NexGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No media in this view yet.", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Capture a photo/video in NexCam or tap Import to pick media safely using the Android Photo Picker.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.uri }) { item ->
                            MediaThumbTile(item, "media:${item.uri}" in favorites) { inspectedItem = item }
                        }
                    }
                }
            }
        }
    }

    inspectedItem?.let { item ->
        var exif by remember(item.uri) { mutableStateOf<MediaExifDetails?>(null) }
        LaunchedEffect(item.uri) {
            if (!item.isVideo) exif = viewModel.loadExif(item.uri)
        }
        AlertDialog(
            onDismissRequest = { inspectedItem = null },
            title = { Text(item.displayName, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AsyncImage(
                        model = item.uri,
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    exif?.let { e ->
                        Text("Resolution: ${e.resolution} | Device: ${e.cameraMakeModel}", style = MaterialTheme.typography.labelMedium)
                        Text("ISO: ${e.iso} | Shutter: ${e.shutter} | Focal: ${e.focalLength}", style = MaterialTheme.typography.labelSmall)
                        Text("Notes: ${e.notes}", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NexGlassPill(
                            text = if (item.isVideo) "Video Studio" else "Photo Studio",
                            icon = Icons.Default.Edit,
                            onClick = {
                                inspectedItem = null
                                if (item.isVideo) onEditVideoInStudio(item.uri) else onEditPhotoInStudio(item.uri)
                            }
                        )
                        if (!item.isVideo) {
                            NexGlassPill(
                                text = "Export",
                                icon = Icons.Default.Share,
                                onClick = {
                                    viewModel.exportPhotos(listOf(item.uri))
                                    inspectedItem = null
                                }
                            )
                            NexGlassPill(
                                text = "NexAI",
                                icon = Icons.Default.AutoAwesome,
                                onClick = {
                                    inspectedItem = null
                                    onOpenInAi(item.uri)
                                }
                            )
                            NexGlassPill(
                                text = "Vault",
                                icon = Icons.Default.Lock,
                                onClick = {
                                    viewModel.movePhotoToVault(item.uri) { ok ->
                                        android.widget.Toast.makeText(
                                            context,
                                            if (ok) "Moved to vault. Plain copy is in Trash; delete it there to remove it fully."
                                            else "Could not move to vault",
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                    }
                                    inspectedItem = null
                                }
                            )
                        }
                        NexGlassPill(
                            text = "Fav",
                            icon = if ("media:${item.uri}" in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            onClick = { viewModel.toggleFavorite("media:${item.uri}", "media") }
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        runCatching {
                            val mime = if (item.isVideo) "video/*" else "image/*"
                            val intent = viewModel.galleryRepo.createShareIntentForUri(item.uri, mime)
                            context.startActivity(android.content.Intent.createChooser(intent, "Share via NexCam"))
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                    TextButton(onClick = {
                        if (item.isTrashed) viewModel.restoreFromTrash(item.uri) else viewModel.moveToTrash(item.uri)
                        inspectedItem = null
                    }) {
                        Icon(if (item.isTrashed) Icons.Default.RestoreFromTrash else Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (item.isTrashed) "Restore" else "Trash")
                    }
                    if (item.isTrashed) {
                        TextButton(onClick = {
                            viewModel.deletePermanently(item.uri)
                            inspectedItem = null
                        }) { Text("Delete forever", color = NexCrimson) }
                    }
                    TextButton(onClick = { inspectedItem = null }) { Text("Close") }
                }
            }
        )
    }
}

@Composable
private fun MediaThumbTile(
    item: GalleryMediaItem,
    isFav: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (item.isVideo) {
            Icon(
                Icons.Default.PlayCircle,
                contentDescription = "Video",
                tint = Color.White,
                modifier = Modifier.align(Alignment.Center).size(28.dp)
            )
        }
        if (item.isEditedExport) {
            NexCapabilityBadge(
                label = "EDITED",
                tone = BadgeTone.AI,
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
            )
        }
        if (isFav) {
            Icon(
                Icons.Default.Favorite,
                contentDescription = "Favorited",
                tint = NexCrimson,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(16.dp)
            )
        }
    }
}

@Composable
private fun VaultPane(
    hasPinSet: Boolean,
    unlocked: Boolean,
    entries: List<com.example.core.data.VaultMediaEntry>,
    onSetPin: (String) -> Unit,
    onUnlock: (String) -> Boolean,
    onLock: () -> Unit,
    onDecrypt: suspend (String) -> Bitmap?,
    onDelete: (String) -> Unit,
    lockedUntilMs: Long,
    onRestore: (String) -> Unit
) {
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lockedUntilMs) {
        while (System.currentTimeMillis() < lockedUntilMs) {
            nowMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(500)
        }
        nowMs = System.currentTimeMillis()
    }
    val lockSeconds = ((lockedUntilMs - nowMs) / 1000L + 1).coerceAtLeast(0L).toInt().takeIf { lockedUntilMs > nowMs } ?: 0
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var decryptedPreview by remember { mutableStateOf<Pair<String, Bitmap>?>(null) }
    val scope = rememberCoroutineScope()

    if (!hasPinSet || !unlocked) {
        NexGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(if (hasPinSet) "Unlock Keystore Private Vault" else "Create Private Vault PIN", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Vault files are encrypted with AES-256-GCM inside Android Keystore and stored privately.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = pinInput,
                onValueChange = { v -> pinInput = v.filter { it.isDigit() }.take(12) },
                label = { Text("Enter 4+ digit PIN") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            pinError?.let { Text(it, color = NexCrimson, style = MaterialTheme.typography.labelMedium) }
            if (lockSeconds > 0) {
                Text("Too many attempts. Try again in ${lockSeconds}s.", color = NexCrimson, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    if (lockSeconds > 0) {
                        pinError = null
                    } else if (pinInput.length < 4) {
                        pinError = "PIN must be at least 4 digits"
                    } else if (!hasPinSet) {
                        onSetPin(pinInput); pinInput = ""; pinError = null
                    } else {
                        if (!onUnlock(pinInput)) pinError = "Incorrect PIN" else { pinInput = ""; pinError = null }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (hasPinSet) "Unlock Vault" else "Set PIN & Enable Vault")
            }
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${entries.size} Encrypted Items", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = onLock) {
                Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Lock Vault")
            }
        }
        entries.forEach { entry ->
            NexGlassCard(
                onClick = {
                    scope.launch {
                        val bmp = onDecrypt(entry.fileName)
                        if (bmp != null) decryptedPreview = entry.fileName to bmp
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(entry.fileName, style = MaterialTheme.typography.titleMedium)
                        Text("${entry.sizeBytes / 1024} KB · AES-GCM Encrypted", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = { onDelete(entry.fileName) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete vault item")
                    }
                }
            }
        }
    }

    decryptedPreview?.let { (name, bmp) ->
        AlertDialog(
            onDismissRequest = { decryptedPreview = null },
            title = { Text(name) },
            text = {
                Image(bitmap = bmp.asImageBitmap(), contentDescription = name, modifier = Modifier.fillMaxWidth().height(260.dp))
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { onRestore(name); decryptedPreview = null }) { Text("Restore to gallery") }
                    TextButton(onClick = { decryptedPreview = null }) { Text("Close") }
                }
            }
        )
    }
}
