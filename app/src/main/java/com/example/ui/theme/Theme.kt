package com.example.ui.theme

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

val LocalReducedEffects = staticCompositionLocalOf { false }
val LocalLocalizedContext = staticCompositionLocalOf<Context?> { null }

@Composable
@ReadOnlyComposable
fun nexString(@StringRes id: Int): String {
    val ctx = LocalLocalizedContext.current ?: LocalContext.current
    return ctx.getString(id)
}

private val NexDarkColorScheme = darkColorScheme(
    primary = NexElectricBlue,
    onPrimary = NexTextPrimary,
    primaryContainer = NexElevatedSurface,
    onPrimaryContainer = NexElectricBlueBright,
    secondary = NexViolet,
    onSecondary = NexTextPrimary,
    secondaryContainer = NexGlassSurface,
    onSecondaryContainer = NexVioletSoft,
    tertiary = NexCyan,
    onTertiary = NexObsidian,
    background = NexObsidian,
    onBackground = NexTextPrimary,
    surface = NexDeepCharcoal,
    onSurface = NexTextPrimary,
    surfaceVariant = NexGlassSurface,
    onSurfaceVariant = NexTextSecondary,
    outline = NexBorderSubtle,
    error = NexCrimson,
    onError = NexTextPrimary
)

private val NexLightColorScheme = lightColorScheme(
    primary = NexElectricBlue,
    onPrimary = NexLightSurface,
    primaryContainer = NexLightSurfaceVariant,
    onPrimaryContainer = NexElectricBlue,
    secondary = NexViolet,
    onSecondary = NexLightSurface,
    secondaryContainer = NexLightSurfaceVariant,
    onSecondaryContainer = NexViolet,
    tertiary = NexCyan,
    onTertiary = NexLightSurface,
    background = NexLightBg,
    onBackground = NexLightText,
    surface = NexLightSurface,
    onSurface = NexLightText,
    surfaceVariant = NexLightSurfaceVariant,
    onSurfaceVariant = NexLightTextSecondary,
    outline = NexBorderSubtle.copy(alpha = 0.25f),
    error = NexCrimson,
    onError = NexLightSurface
)

val NexShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun NexCamTheme(
    darkTheme: Boolean = true,
    reducedEffects: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NexDarkColorScheme else NexLightColorScheme
    CompositionLocalProvider(LocalReducedEffects provides reducedEffects) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NexTypography,
            shapes = NexShapes,
            content = content
        )
    }
}
