package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CampusLightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = OnCobaltContainer,
    secondary = CoralSecondary,
    onSecondary = Color.White,
    secondaryContainer = CoralContainer,
    onSecondaryContainer = OnCoralContainer,
    tertiary = AmberTertiary,
    onTertiary = OnAmberContainer,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    background = IvoryCanvas,
    onBackground = InkPrimary,
    surface = SurfaceWhite,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceSubtle,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = Color(0xFFFBFBFE),
    surfaceContainer = SurfaceSubtle,
    surfaceContainerHigh = SurfaceVariantTint,
    surfaceContainerHighest = OutlineSoft,
    outline = OutlineSoft,
    outlineVariant = OutlineSubtle,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainer,
    onErrorContainer = Color(0xFF7F1D1D),
)

val CampusShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CampusVaultTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CampusLightColorScheme,
        typography = AppTypography,
        shapes = CampusShapes,
        content = content,
    )
}
