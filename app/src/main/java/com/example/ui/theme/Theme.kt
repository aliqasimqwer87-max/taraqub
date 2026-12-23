package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TaraqqubDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnCyanDark,
    primaryContainer = SurfaceElevated,
    onPrimaryContainer = ElectricCyan,
    secondary = LiveCoral,
    onSecondary = TextPrimary,
    secondaryContainer = LiveCoralContainer,
    onSecondaryContainer = LiveCoral,
    tertiary = RankGold,
    onTertiary = OnCyanDark,
    tertiaryContainer = RankGoldContainer,
    onTertiaryContainer = RankGold,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = SurfaceCardBorder,
    outlineVariant = DividerSubtle,
    error = LiveCoral,
    onError = TextPrimary,
    errorContainer = LiveCoralContainer,
    onErrorContainer = LiveCoral
)

val TaraqqubShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TaraqqubTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TaraqqubDarkColorScheme,
        typography = TaraqqubTypography,
        shapes = TaraqqubShapes,
        content = content
    )
}
