package com.vellum.reader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color

@Composable
fun VellumTheme(
    appearance: VellumAppearance = VellumAppearance.Midnight,
    font: VellumFont = VellumFont.Default,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useLight = appearance == VellumAppearance.Light ||
        (appearance == VellumAppearance.System && !systemDark)
    val palette = when {
        useLight -> LightPalette
        appearance == VellumAppearance.Midnight -> MidnightPalette
        else -> DarkPalette
    }
    VellumColors.apply(palette)
    VellumFonts.apply(font)
    val scheme = if (useLight) {
        lightColorScheme(
            primary = palette.gold,
            onPrimary = VellumColors.OnGold,
            primaryContainer = palette.goldDim,
            onPrimaryContainer = palette.ivory,
            secondary = palette.goldBright,
            onSecondary = VellumColors.OnGold,
            secondaryContainer = palette.navy,
            onSecondaryContainer = palette.ivory,
            tertiary = palette.ivoryMuted,
            onTertiary = palette.ink,
            background = palette.ink,
            onBackground = palette.ivory,
            surface = palette.surface,
            onSurface = palette.ivory,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.ivoryMuted,
            outline = palette.outline,
            outlineVariant = palette.outline,
            error = palette.error,
            onError = Color.White,
            scrim = Color(0xFF000000),
        )
    } else {
        darkColorScheme(
            primary = palette.gold,
            onPrimary = VellumColors.OnGold,
            primaryContainer = palette.goldDim,
            onPrimaryContainer = palette.ivory,
            secondary = palette.goldBright,
            onSecondary = VellumColors.OnGold,
            secondaryContainer = palette.navy,
            onSecondaryContainer = palette.ivory,
            tertiary = palette.ivoryMuted,
            onTertiary = VellumColors.OnGold,
            background = palette.ink,
            onBackground = palette.ivory,
            surface = palette.surface,
            onSurface = palette.ivory,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.ivoryMuted,
            outline = palette.outline,
            outlineVariant = palette.outline,
            error = palette.error,
            onError = VellumColors.OnGold,
            scrim = palette.ink,
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = vellumTypography(),
        shapes = VellumShapes,
    ) {
        // Re-key on the resolved palette/font so every screen re-reads colours and typography.
        key(palette, font) { content() }
    }
}
