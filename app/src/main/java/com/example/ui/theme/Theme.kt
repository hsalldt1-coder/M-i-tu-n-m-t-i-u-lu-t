package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CommandOfficeLightScheme = lightColorScheme(
    primary = MilitaryOlivePrimary,
    onPrimary = Color.White,
    primaryContainer = MilitarySageContainer,
    onPrimaryContainer = MilitaryDeepInk,
    secondary = SaoVangGold,
    onSecondary = SaoVangGoldInk,
    secondaryContainer = SaoVangGoldContainer,
    onSecondaryContainer = SaoVangGoldInk,
    tertiary = OfficialCrimson,
    onTertiary = Color.White,
    tertiaryContainer = OfficialCrimsonContainer,
    onTertiaryContainer = OfficialCrimsonInk,
    background = ParchmentBackground,
    onBackground = InkPrimary,
    surface = ParchmentSurface,
    onSurface = InkPrimary,
    surfaceVariant = ParchmentSurfaceLow,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ParchmentSurface,
    surfaceContainerLow = ParchmentSurfaceLow,
    surfaceContainer = ParchmentSurfaceHigh,
    outline = ParchmentOutline,
    outlineVariant = ParchmentOutlineVariant,
    error = OfficialCrimson,
    onError = Color.White,
    errorContainer = OfficialCrimsonContainer,
    onErrorContainer = OfficialCrimsonInk
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun MoiTuanMotDieuLuatTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CommandOfficeLightScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
