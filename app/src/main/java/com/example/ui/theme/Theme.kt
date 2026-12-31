package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorBorderCompat = androidx.compose.ui.graphics.Color(0xFF343A47)

private val PeaStudioColorScheme = darkColorScheme(
    primary = PeaEmerald,
    onPrimary = OnPeaEmerald,
    primaryContainer = PeaEmeraldContainer,
    onPrimaryContainer = PeaEmeraldLight,
    secondary = StudioAmber,
    onSecondary = ObsidianBackground,
    secondaryContainer = StudioAmberContainer,
    onSecondaryContainer = StudioAmber,
    tertiary = StudioCyan,
    onTertiary = ObsidianBackground,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = StudioChrome,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = StudioChrome,
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = ColorBorderCompat,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    error = StudioCoral,
    onError = ObsidianBackground,
    errorContainer = StudioCoralContainer,
    onErrorContainer = StudioCoral
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PeaStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PeaStudioColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
