package com.example.feature.modes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.registry.ModeAvailability
import com.example.core.registry.ModeCategory
import com.example.core.registry.NexModeCatalog
import com.example.core.registry.ShootingModeDefinition
import com.example.feature.studio.NexCamViewModel
import com.example.ui.theme.nexScreenBackground
import com.example.ui.theme.BadgeTone
import com.example.ui.theme.NexAmber
import com.example.ui.theme.NexCapabilityBadge
import com.example.ui.theme.NexGlassCard
import com.example.ui.theme.NexGlassPill
import com.example.ui.theme.NexSectionHeader

@Composable
fun ModesScreen(
    viewModel: NexCamViewModel,
    onModeActivated: () -> Unit
) {
    val capReport by viewModel.capabilityManager.report.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val recentIds by viewModel.recentModeIds.collectAsStateWithLifecycle()
    val hud by viewModel.cameraController.hudState.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<ModeCategory?>(null) }
    var onlyFavorites by remember { mutableStateOf(false) }

    val filtered = remember(searchQuery, selectedCategory, onlyFavorites, favorites) {
        NexModeCatalog.allModes.filter { mode ->
            val matchesQuery = searchQuery.isBlank() ||
                mode.name.contains(searchQuery, ignoreCase = true) ||
                mode.description.contains(searchQuery, ignoreCase = true)
            val matchesCat = selectedCategory == null || mode.category == selectedCategory
            val matchesFav = !onlyFavorites || "mode:${mode.id}" in favorites
            matchesQuery && matchesCat && matchesFav
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nexScreenBackground()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        NexSectionHeader(
            title = "NexModes (${NexModeCatalog.allModes.size})",
            subtitle = "Active: ${hud.activeModeName} · Hardware-aware shooting profiles"
        )
        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search 55 shooting modes…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("modes_search_input")
        )

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NexGlassPill(
                text = "All (${NexModeCatalog.allModes.size})",
                selected = selectedCategory == null && !onlyFavorites,
                onClick = { selectedCategory = null; onlyFavorites = false }
            )
            NexGlassPill(
                text = "Favorites",
                icon = Icons.Default.Star,
                selected = onlyFavorites,
                onClick = { onlyFavorites = !onlyFavorites }
            )
            ModeCategory.entries.forEach { cat ->
                NexGlassPill(
                    text = cat.title,
                    selected = selectedCategory == cat && !onlyFavorites,
                    onClick = { selectedCategory = cat; onlyFavorites = false }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Recently used strip
        val recentModes = remember(recentIds) {
            recentIds.mapNotNull { id -> NexModeCatalog.allModes.find { it.id == id } }
        }
        if (recentModes.isNotEmpty() && searchQuery.isBlank()) {
            Text("Recently Used", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                recentModes.forEach { mode ->
                    NexGlassPill(
                        text = mode.name,
                        icon = Icons.Default.CameraAlt,
                        selected = hud.activeModeId == mode.id,
                        onClick = {
                            viewModel.activateShootingMode(mode)
                            onModeActivated()
                        }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it.id }) { mode ->
                val availability = mode.evaluateAvailability(capReport)
                val reason = mode.availabilityReason(capReport)
                val isFav = "mode:${mode.id}" in favorites
                val isActive = hud.activeModeId == mode.id

                ModeCard(
                    mode = mode,
                    availability = availability,
                    reason = reason,
                    isFav = isFav,
                    isActive = isActive,
                    onToggleFav = { viewModel.toggleFavorite("mode:${mode.id}", "mode") },
                    onSelect = {
                        if (availability != ModeAvailability.UNSUPPORTED) {
                            viewModel.activateShootingMode(mode)
                            onModeActivated()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ModeCard(
    mode: ShootingModeDefinition,
    availability: ModeAvailability,
    reason: String?,
    isFav: Boolean,
    isActive: Boolean,
    onToggleFav: () -> Unit,
    onSelect: () -> Unit
) {
    NexGlassCard(
        accentBorder = isActive,
        onClick = if (availability != ModeAvailability.UNSUPPORTED) onSelect else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mode_card_${mode.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(mode.name, style = MaterialTheme.typography.titleMedium)
                    NexCapabilityBadge(
                        label = availability.label,
                        tone = when (availability) {
                            ModeAvailability.AVAILABLE -> BadgeTone.AVAILABLE
                            ModeAvailability.LIMITED -> BadgeTone.LIMITED
                            ModeAvailability.UNSUPPORTED -> BadgeTone.UNSUPPORTED
                        }
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(mode.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (reason != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(reason, style = MaterialTheme.typography.labelSmall, color = NexAmber)
                }
            }
            IconButton(onClick = onToggleFav) {
                Icon(
                    imageVector = if (isFav) Icons.Default.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite ${mode.name}",
                    tint = if (isFav) NexAmber else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
