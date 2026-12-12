package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MediaVaultDarkColorScheme = darkColorScheme(
    primary = NeonViolet,
    onPrimary = Color.White,
    primaryContainer = SoftCrimsonContainer,
    onPrimaryContainer = OnSoftCrimsonContainer,
    secondary = ElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = ObsidianCardElevated,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = BrightAzure,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardElevated,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF20274A),
    error = ErrorRed,
    onError = Color.White
)

private val MediaVaultLightColorScheme = lightColorScheme(
    primary = Color(0xFF7C3AED),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = ElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = LightCard,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightCard,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainer = LightCard,
    surfaceContainerHigh = Color(0xFFE4EAF7),
    outline = LightOutline,
    outlineVariant = Color(0xFFCBD5E1),
    error = ErrorRed,
    onError = Color.White
)

val MediaVaultShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object MediaVaultGradients {
    val PrimaryAccent = Brush.linearGradient(
        colors = listOf(VividPurple, NeonViolet, ElectricBlue)
    )
    val HorizontalAccent = Brush.horizontalGradient(
        colors = listOf(VividPurple, NeonViolet, ElectricBlue)
    )
    val HeroSurface = Brush.linearGradient(
        colors = listOf(
            Color(0xFF2C1354),
            Color(0xFF14193E),
            Color(0xFF0C2459)
        )
    )
    val MusicCard = Brush.horizontalGradient(
        colors = listOf(Color(0xFF7C2AE8), Color(0xFF5B21B6))
    )
    val VideoCard = Brush.horizontalGradient(
        colors = listOf(Color(0xFF2563EB), Color(0xFF0EA5E9))
    )
    val AudioArtwork = Brush.linearGradient(
        colors = listOf(Color(0xFF1B103B), Color(0xFF0D1330), Color(0xFF091B3A))
    )
}

@Composable
fun MediaVaultTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MediaVaultDarkColorScheme else MediaVaultLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MediaVaultTypography,
        shapes = MediaVaultShapes,
        content = content
    )
}
