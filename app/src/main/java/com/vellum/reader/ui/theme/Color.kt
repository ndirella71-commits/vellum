package com.vellum.reader.ui.theme

import androidx.compose.ui.graphics.Color

/** One concrete Vellum palette (Midnight, Dark or Light). */
data class VellumPalette(
    val ink: Color,
    val midnight: Color,
    val navy: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceGlass: Color,
    val gold: Color,
    val goldBright: Color,
    val goldDim: Color,
    val ivory: Color,
    val ivoryMuted: Color,
    val slate: Color,
    val outline: Color,
    val error: Color,
    val success: Color,
)

enum class VellumAppearance(val key: String, val label: String) {
    Light("light", "Light"),
    Dark("dark", "Dark"),
    Midnight("midnight", "Midnight"),
    System("system", "System");

    companion object {
        fun fromKey(key: String?): VellumAppearance = entries.firstOrNull { it.key == key } ?: Midnight
    }
}

val MidnightPalette = VellumPalette(
    ink = Color(0xFF07080C),
    midnight = Color(0xFF0B0E17),
    navy = Color(0xFF101728),
    surface = Color(0xFF12141C),
    surfaceElevated = Color(0xFF181B25),
    surfaceGlass = Color(0xCC141824),
    gold = Color(0xFFD9B36C),
    goldBright = Color(0xFFE8C98A),
    goldDim = Color(0xFF8C7448),
    ivory = Color(0xFFF3EBDD),
    ivoryMuted = Color(0xFFB9B2A4),
    slate = Color(0xFF8A8F9C),
    outline = Color(0xFF262A36),
    error = Color(0xFFE07A6A),
    success = Color(0xFF7FB58A),
)

val DarkPalette = VellumPalette(
    ink = Color(0xFF101012),
    midnight = Color(0xFF151517),
    navy = Color(0xFF1C1C20),
    surface = Color(0xFF1D1D21),
    surfaceElevated = Color(0xFF27272C),
    surfaceGlass = Color(0xCC222227),
    gold = Color(0xFFD9B36C),
    goldBright = Color(0xFFE8C98A),
    goldDim = Color(0xFF8C7448),
    ivory = Color(0xFFF2F2F2),
    ivoryMuted = Color(0xFFBDBDC2),
    slate = Color(0xFF8E8E93),
    outline = Color(0xFF34343A),
    error = Color(0xFFE07A6A),
    success = Color(0xFF7FB58A),
)

val LightPalette = VellumPalette(
    ink = Color(0xFFF5F1E8),
    midnight = Color(0xFFEEE8DB),
    navy = Color(0xFFE4DCCB),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFBF8F1),
    surfaceGlass = Color(0xE6FFFFFF),
    gold = Color(0xFFA6762A),
    goldBright = Color(0xFFC2933F),
    goldDim = Color(0xFFD9C49A),
    ivory = Color(0xFF1E1B16),
    ivoryMuted = Color(0xFF4C473E),
    slate = Color(0xFF7B756A),
    outline = Color(0xFFDCD5C7),
    error = Color(0xFFB3453A),
    success = Color(0xFF3F7A4E),
)

/** Dynamic Vellum palette; updated by [VellumTheme] from the Appearance preference. */
object VellumColors {
    private var current: VellumPalette = MidnightPalette

    internal fun apply(palette: VellumPalette) {
        current = palette
    }

    val Ink: Color get() = current.ink
    val Midnight: Color get() = current.midnight
    val Navy: Color get() = current.navy
    val Surface: Color get() = current.surface
    val SurfaceElevated: Color get() = current.surfaceElevated
    val SurfaceGlass: Color get() = current.surfaceGlass
    val Gold: Color get() = current.gold
    val GoldBright: Color get() = current.goldBright
    val GoldDim: Color get() = current.goldDim
    val Ivory: Color get() = current.ivory
    val IvoryMuted: Color get() = current.ivoryMuted
    val Slate: Color get() = current.slate
    val Outline: Color get() = current.outline
    val Error: Color get() = current.error
    val Success: Color get() = current.success

    /** Text/icon colour placed on top of gold fills; stays dark in every appearance. */
    val OnGold: Color = Color(0xFF14110A)
}
