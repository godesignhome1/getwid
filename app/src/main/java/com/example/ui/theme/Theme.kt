package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FramePlayDarkColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = AmberOnPrimary,
    primaryContainer = AmberContainer,
    onPrimaryContainer = AmberOnContainer,
    secondary = GoldSecondary,
    onSecondary = GoldOnSecondary,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = GoldOnContainer,
    tertiary = TerracottaTertiary,
    background = ObsidianBackground,
    onBackground = WarmIvoryText,
    surface = StudioSurface,
    onSurface = WarmIvoryText,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = WarmStoneMuted,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceHigh,
    surfaceContainerHigh = StudioSurfaceHighest,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle
)

private val FramePlayShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun FramePlayTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FramePlayDarkColorScheme,
        typography = FramePlayTypography,
        shapes = FramePlayShapes,
        content = content
    )
}
