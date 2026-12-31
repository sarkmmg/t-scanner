package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val TScannerDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianBackground,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyanOnContainer,
    secondary = CriticalRed,
    onSecondary = TextPrimary,
    secondaryContainer = CriticalRedContainer,
    onSecondaryContainer = CriticalRedText,
    tertiary = BenignGreen,
    onTertiary = ObsidianBackground,
    tertiaryContainer = BenignGreenContainer,
    onTertiaryContainer = BenignGreenText,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = CardSurface,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = ElevatedSurface,
    surfaceContainerHighest = SurfaceHighlight,
    outline = BorderSubtle,
    outlineVariant = BorderSubtle,
    error = CriticalRed,
    onError = TextPrimary,
    errorContainer = CriticalRedContainer,
    onErrorContainer = CriticalRedText
)

private val TScannerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TScannerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TScannerDarkColorScheme,
        typography = TScannerTypography,
        shapes = TScannerShapes,
        content = content
    )
}
