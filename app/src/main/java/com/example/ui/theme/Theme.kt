package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VyroDarkColorScheme = darkColorScheme(
    primary = VyroVioletBright,
    onPrimary = Color(0xFF150B2E),
    primaryContainer = Color(0xFF3B1D7A),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = VyroElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF172D6B),
    onSecondaryContainer = Color(0xFFDCE6FF),
    tertiary = VyroMagenta,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF5C153B),
    onTertiaryContainer = Color(0xFFFFD8EC),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF2A2545),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = VyroErrorDark,
    onError = Color(0xFF3E0713),
)

private val VyroLightColorScheme = lightColorScheme(
    primary = VyroViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE7FF),
    onPrimaryContainer = Color(0xFF2E0F6B),
    secondary = VyroElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF122C6E),
    tertiary = VyroMagenta,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCE7F3),
    onTertiaryContainer = Color(0xFF6B0F3D),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFDDD6F3),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = VyroErrorLight,
    onError = Color.White,
)

val VyroShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

object VyroBrushes {
    val primaryGradient: Brush = Brush.linearGradient(
        colors = listOf(VyroViolet, VyroElectricBlue, VyroMagenta)
    )

    val storyRingGradient: Brush = Brush.sweepGradient(
        colors = listOf(VyroMagenta, VyroViolet, VyroElectricBlue, VyroCyanGlow, VyroMagenta)
    )

    fun accentGradient(key: String): Brush = when (key) {
        "electric_cyan" -> Brush.linearGradient(listOf(Color(0xFF1D4ED8), Color(0xFF06B6D4), Color(0xFF7C3AED)))
        "aurora_magenta" -> Brush.linearGradient(listOf(Color(0xFF9333EA), Color(0xFFEC4899), Color(0xFFF43F5E)))
        "midnight_indigo" -> Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF4338CA), Color(0xFF2563EB)))
        "sunset_prism" -> Brush.linearGradient(listOf(Color(0xFFEC4899), Color(0xFFF97316), Color(0xFF8B5CF6)))
        "emerald_wave" -> Brush.linearGradient(listOf(Color(0xFF0F766E), Color(0xFF2563EB), Color(0xFF7C3AED)))
        else -> Brush.linearGradient(listOf(Color(0xFF6D28D9), Color(0xFF2563EB), Color(0xFFDB2777)))
    }
}

@Composable
fun VyroTheme(
    themeMode: String = "dark",
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) VyroDarkColorScheme else VyroLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VyroTypography,
        shapes = VyroShapes,
        content = content,
    )
}
