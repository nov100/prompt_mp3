package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val Mp3AlbumDarkColorScheme = darkColorScheme(
    primary = AccentViolet,
    onPrimary = TextPrimary,
    primaryContainer = AccentVioletSoft,
    onPrimaryContainer = AccentVioletLight,
    secondary = AccentVioletLight,
    onSecondary = BgDark,
    secondaryContainer = CardElevatedDark,
    onSecondaryContainer = TextPrimary,
    tertiary = StatusReadyGreen,
    onTertiary = BgDark,
    background = BgDark,
    onBackground = TextPrimary,
    surface = CardDark,
    onSurface = TextPrimary,
    surfaceVariant = CardElevatedDark,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = BgDark,
    surfaceContainerLow = BgDark,
    surfaceContainer = CardDark,
    surfaceContainerHigh = CardElevatedDark,
    surfaceContainerHighest = BorderDark,
    outline = BorderDark,
    outlineVariant = BorderDark,
    error = StatusErrorRed,
    onError = BgDark,
    errorContainer = StatusErrorRedBg,
    onErrorContainer = StatusErrorRed,
)

private val Mp3AlbumShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun Mp3AlbumTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = Mp3AlbumDarkColorScheme,
        typography = AppTypography,
        shapes = Mp3AlbumShapes,
        content = content,
    )
}
