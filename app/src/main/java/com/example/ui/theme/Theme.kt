package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val Mp3AlbumDarkColorScheme = darkColorScheme(
    primary = AccentOrange,
    onPrimary = Color.White,
    primaryContainer = AccentOrangeSoft,
    onPrimaryContainer = AccentOrangeLight,
    secondary = AccentOrangeLight,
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
    surfaceContainerLow = NavBarDark,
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
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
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
