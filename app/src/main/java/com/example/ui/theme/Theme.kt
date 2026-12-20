package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PixeliaDarkColorScheme = darkColorScheme(
    primary = StudioCyan,
    onPrimary = OnCyan,
    primaryContainer = StudioCyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = StudioTeal,
    onSecondary = OnCyan,
    secondaryContainer = ElevatedCard,
    onSecondaryContainer = TextPrimary,
    tertiary = StudioAmber,
    onTertiary = OnCyan,
    tertiaryContainer = StudioAmberContainer,
    onTertiaryContainer = StudioAmber,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = ElevatedCard,
    surfaceContainerHigh = HigherContainer,
    surfaceContainerHighest = HigherContainer,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder.copy(alpha = 0.6f),
    error = StudioRose,
    onError = OnCyan
)

val PixeliaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PixeliaTheme(
    content: @Composable () -> Unit
) {
    // Photo editors intentionally use a dark calibrated canvas for accurate color perception.
    MaterialTheme(
        colorScheme = PixeliaDarkColorScheme,
        typography = PixeliaTypography,
        shapes = PixeliaShapes,
        content = content
    )
}
