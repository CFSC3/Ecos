package com.app.ecos.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val EcosColorScheme = darkColorScheme(
    primary = EcosPalette.AuraCyan,
    onPrimary = EcosPalette.DeepNight,
    secondary = EcosPalette.AuraViolet,
    onSecondary = EcosPalette.MistWhite,
    tertiary = EcosPalette.AuraPink,
    onTertiary = EcosPalette.MistWhite,
    background = EcosPalette.DeepNight,
    onBackground = EcosPalette.MistWhite,
    surface = EcosPalette.IndigoSurface,
    onSurface = EcosPalette.MistWhite,
    surfaceVariant = EcosPalette.ElevatedSurface,
    onSurfaceVariant = EcosPalette.LavenderMuted,
    error = EcosPalette.ErrorRose,
    onError = EcosPalette.MistWhite
)

@Composable
fun EcosTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = EcosColorScheme,
        typography = Typography,
        content = content
    )
}