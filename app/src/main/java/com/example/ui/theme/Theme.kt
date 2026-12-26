package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val RavanDarkColorScheme = darkColorScheme(
    primary = RavanBlue,
    onPrimary = RavanBgDeep,
    primaryContainer = RavanSurfaceHigh,
    onPrimaryContainer = RavanCyan,
    secondary = RavanBlueSoft,
    onSecondary = RavanBgDeep,
    secondaryContainer = RavanSurfaceElevated,
    onSecondaryContainer = RavanTextPrimary,
    tertiary = RavanGreen,
    onTertiary = RavanBgDeep,
    background = RavanBgDeep,
    onBackground = RavanTextPrimary,
    surface = RavanSurface,
    onSurface = RavanTextPrimary,
    surfaceVariant = RavanSurfaceElevated,
    onSurfaceVariant = RavanTextSecondary,
    surfaceContainerLowest = RavanBgDeep,
    surfaceContainerLow = RavanBgNavy,
    surfaceContainer = RavanSurface,
    surfaceContainerHigh = RavanSurfaceElevated,
    surfaceContainerHighest = RavanSurfaceHigh,
    outline = RavanBorderSubtle,
    outlineVariant = RavanBorderSubtle.copy(alpha = 0.6f),
    error = RavanRed,
    onError = RavanTextPrimary,
    errorContainer = RavanRedBg,
    onErrorContainer = RavanRed
)

val RavanShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RavanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RavanDarkColorScheme,
        typography = RavanTypography,
        shapes = RavanShapes,
        content = content
    )
}
