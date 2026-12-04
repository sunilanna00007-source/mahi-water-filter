package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = WaterBlue,
    onPrimary = Color.White,
    primaryContainer = WaterBlueContainer,
    onPrimaryContainer = OnWaterBlueContainer,
    secondary = AquaCyan,
    onSecondary = Color.White,
    secondaryContainer = AquaCyanContainer,
    onSecondaryContainer = OnAquaCyanContainer,
    tertiary = CrystalSky,
    onTertiary = Color.White,
    background = IceBackground,
    onBackground = Color(0xFF0F172A),
    surface = CrispSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = SoftBlueVariant,
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = DueCoral,
    onError = Color.White,
    errorContainer = DueCoralContainer,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColorScheme = darkColorScheme(
    primary = WaterBlueLight,
    onPrimary = Color(0xFF002D6B),
    primaryContainer = WaterBlueDark,
    onPrimaryContainer = WaterBlueContainer,
    secondary = AquaCyanLight,
    onSecondary = Color(0xFF003640),
    secondaryContainer = Color(0xFF004F5C),
    onSecondaryContainer = AquaCyanContainer,
    tertiary = CrystalSky,
    onTertiary = Color.White,
    background = DarkWaterBackground,
    onBackground = Color(0xFFE2E8F0),
    surface = DarkWaterSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = DarkWaterSurfaceVariant,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF7F1D1D),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = DueCoralContainer
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MahiWaterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
