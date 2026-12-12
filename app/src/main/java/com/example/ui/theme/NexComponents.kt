package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag

/**
 * Frosted-glass surface: dark tinted base, a soft top sheen and a light-catching hairline border.
 * Falls back to a flat opaque surface when "reduced effects" is on.
 */
fun Modifier.nexGlass(
    shape: androidx.compose.ui.graphics.Shape,
    base: Color = NexObsidian,
    baseAlpha: Float = 0.60f,
    highlight: Float = 0.30f
): Modifier = composed {
    if (LocalReducedEffects.current) {
        this.clip(shape).background(base.copy(alpha = 0.94f), shape)
    } else {
        this
            .clip(shape)
            .background(base.copy(alpha = baseAlpha), shape)
            .background(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.03f))),
                shape
            )
            .border(
                BorderStroke(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = highlight),
                            Color.White.copy(alpha = 0.04f),
                            Color.White.copy(alpha = highlight * 0.45f)
                        )
                    )
                ),
                shape
            )
    }
}

/** Soft coloured light blobs behind the glass so the frosted surfaces have something to catch. */
fun Modifier.nexScreenBackground(): Modifier = composed {
    val bg = MaterialTheme.colorScheme.background
    if (LocalReducedEffects.current) {
        this.background(bg)
    } else {
        val dark = bg.luminance() < 0.5f
        val k = if (dark) 1f else 0.7f
        this
            .background(bg)
            .drawBehind {
                fun orb(color: Color, cx: Float, cy: Float, r: Float, a: Float) {
                    val c = Offset(size.width * cx, size.height * cy)
                    val rad = size.width * r
                    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = a * k), Color.Transparent), center = c, radius = rad), radius = rad, center = c)
                }
                orb(NexCyan, 0.88f, 0.08f, 0.80f, 0.24f)
                orb(NexViolet, 0.04f, 0.42f, 0.85f, 0.20f)
                orb(NexElectricBlue, 0.92f, 0.88f, 0.95f, 0.22f)
            }
    }
}

/** Raised, light-catching glass card. Presses down and tilts slightly when tapped. */
@Composable
fun NexGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    accentBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val reduced = LocalReducedEffects.current
    val shape = RoundedCornerShape(cornerRadius)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, tween(110), label = "cardPress")
    val density = LocalDensity.current.density
    val surface = MaterialTheme.colorScheme.surfaceVariant
    val base = MaterialTheme.colorScheme.surface

    val bgBrush = if (reduced) {
        Brush.linearGradient(listOf(surface, surface))
    } else {
        Brush.linearGradient(listOf(surface.copy(alpha = 0.72f), base.copy(alpha = 0.82f)))
    }
    val borderBrush = if (accentBorder && !reduced) {
        Brush.linearGradient(listOf(NexElectricBlue.copy(alpha = 0.80f), NexViolet.copy(alpha = 0.70f)))
    } else if (reduced) {
        Brush.linearGradient(listOf(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)))
    } else {
        // light from the top-left: bright rim on top, dim rim at the bottom
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.06f), NexCyan.copy(alpha = 0.16f)))
    }

    val lifted = modifier
        .graphicsLayer {
            if (!reduced) {
                val sc = 1f - 0.03f * press
                scaleX = sc
                scaleY = sc
                rotationX = 5f * press
                cameraDistance = 16f * density
            }
        }
        .then(
            if (reduced) Modifier
            else Modifier.shadow(
                elevation = (14f - 8f * press).dp,
                shape = shape,
                ambientColor = NexElectricBlue.copy(alpha = 0.30f),
                spotColor = Color.Black
            )
        )

    val baseMod = lifted
        .clip(shape)
        .background(bgBrush, shape)
        .then(
            if (reduced) Modifier
            else Modifier.background(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.11f), Color.Transparent, Color.Black.copy(alpha = 0.10f))),
                shape
            )
        )
        .border(BorderStroke(1.dp, borderBrush), shape)
        .then(
            if (onClick != null) Modifier.clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
            else Modifier
        )

    Column(
        modifier = baseMod.padding(16.dp),
        content = content
    )
}

/** Rounded glass button with a bevel. Selected pills glow in the accent colour. */
@Composable
fun NexGlassPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val reduced = LocalReducedEffects.current
    val shape = CircleShape
    val accent = MaterialTheme.colorScheme.primary
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, tween(90), label = "pillPress")
    val density = LocalDensity.current.density

    val fill = if (selected) {
        Brush.verticalGradient(listOf(accent.copy(alpha = 0.46f), accent.copy(alpha = 0.20f)))
    } else {
        Brush.verticalGradient(listOf(containerColor.copy(alpha = 0.78f), containerColor.copy(alpha = 0.50f)))
    }
    val rim = if (selected) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), accent))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.06f)))
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                if (!reduced) {
                    val sc = 1f - 0.06f * press
                    scaleX = sc
                    scaleY = sc
                    rotationX = 8f * press
                    cameraDistance = 12f * density
                }
            }
            .then(
                if (reduced) Modifier
                else Modifier.shadow(
                    elevation = if (selected) (9f - 5f * press).dp else (3f - 2f * press).dp,
                    shape = shape,
                    ambientColor = if (selected) accent.copy(alpha = 0.55f) else Color.Black,
                    spotColor = if (selected) accent else Color.Black
                )
            )
            .defaultMinSize(minHeight = 36.dp)
            .clip(shape)
            .background(fill, shape)
            .then(
                if (reduced) Modifier
                else Modifier.background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent)), shape)
            )
            .border(BorderStroke(1.dp, rim), shape)
            .then(
                if (onClick != null) Modifier.clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
                else Modifier
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accent else contentColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) accent else contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

data class NexNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

/** Floating glass tab bar. The selected tab rises out of the bar on a glowing pad. */
@Composable
fun NexGlassNavBar(
    items: List<NexNavItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduced = LocalReducedEffects.current
    val shape = RoundedCornerShape(30.dp)
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (reduced) Modifier
                else Modifier.shadow(18.dp, shape, ambientColor = NexCyan.copy(alpha = 0.25f), spotColor = Color.Black)
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(NexGlassSurface.copy(alpha = 0.94f), NexObsidian.copy(alpha = 0.97f))), shape)
            .then(
                if (reduced) Modifier
                else Modifier.background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent)), shape)
            )
            .border(BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.05f)))), shape)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            val selected = item.route == selectedRoute
            val lift by animateFloatAsState(if (selected) 1f else 0f, tween(220), label = "navLift")
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onSelect(item.route) }
                    .testTag("nav_${item.route}")
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationY = -6f * lift * density
                            scaleX = 1f + 0.12f * lift
                            scaleY = 1f + 0.12f * lift
                        }
                        .then(
                            if (selected && !reduced) Modifier.shadow(10.dp, CircleShape, ambientColor = accent, spotColor = accent)
                            else Modifier
                        )
                        .clip(CircleShape)
                        .then(
                            if (selected) Modifier
                                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), NexViolet.copy(alpha = 0.30f))), CircleShape)
                                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), accent.copy(alpha = 0.5f))), CircleShape)
                            else Modifier
                        )
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun NexCapabilityBadge(
    label: String,
    tone: BadgeTone,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (tone) {
        BadgeTone.AVAILABLE -> NexEmerald.copy(alpha = 0.18f) to NexEmerald
        BadgeTone.LIMITED -> NexAmber.copy(alpha = 0.18f) to NexAmber
        BadgeTone.UNSUPPORTED -> NexCrimson.copy(alpha = 0.18f) to NexCrimson
        BadgeTone.CLOUD -> NexViolet.copy(alpha = 0.20f) to NexVioletSoft
        BadgeTone.AI -> NexElectricBlue.copy(alpha = 0.20f) to NexElectricBlueBright
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .semantics(mergeDescendants = true) {}
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}

enum class BadgeTone { AVAILABLE, LIMITED, UNSUPPORTED, CLOUD, AI }

@Composable
fun NexSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}
