package com.vellum.reader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val VellumDarkColors = darkColorScheme(
    primary = VellumColors.Gold,
    onPrimary = VellumColors.Ink,
    primaryContainer = VellumColors.GoldDim,
    onPrimaryContainer = VellumColors.Ivory,
    secondary = VellumColors.GoldBright,
    onSecondary = VellumColors.Ink,
    secondaryContainer = VellumColors.Navy,
    onSecondaryContainer = VellumColors.Ivory,
    tertiary = VellumColors.IvoryMuted,
    onTertiary = VellumColors.Ink,
    background = VellumColors.Ink,
    onBackground = VellumColors.Ivory,
    surface = VellumColors.Surface,
    onSurface = VellumColors.Ivory,
    surfaceVariant = VellumColors.SurfaceElevated,
    onSurfaceVariant = VellumColors.IvoryMuted,
    outline = VellumColors.Outline,
    outlineVariant = VellumColors.Outline,
    error = VellumColors.Error,
    onError = VellumColors.Ink,
    scrim = VellumColors.Ink,
)

@Composable
fun VellumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VellumDarkColors,
        typography = VellumTypography,
        shapes = VellumShapes,
        content = content,
    )
}
