package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = IceTint,
    onPrimaryContainer = NavyPrimary,
    secondary = NavyLight,
    onSecondary = Color.White,
    secondaryContainer = SurfaceVariantLight,
    onSecondaryContainer = InkDark,
    tertiary = GoodGreen,
    onTertiary = Color.White,
    tertiaryContainer = GoodGreenContainer,
    onTertiaryContainer = GoodGreen,
    error = BadRed,
    onError = Color.White,
    errorContainer = BadRedContainer,
    onErrorContainer = BadRed,
    background = CanvasLight,
    onBackground = InkDark,
    surface = SurfaceWhite,
    onSurface = InkDark,
    surfaceVariant = IceTint,
    onSurfaceVariant = InkMuted,
    outline = IceBorder,
    outlineVariant = Color(0xFFE1EAF1),
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = Color(0xFFF9FBFD),
    surfaceContainer = IceTint,
    surfaceContainerHigh = Color(0xFFE3EDF5),
    surfaceContainerHighest = Color(0xFFD8E4EE)
)

private val DarkColors = darkColorScheme(
    primary = AccentSkyDark,
    onPrimary = NavyDark,
    primaryContainer = Color(0xFF1D3550),
    onPrimaryContainer = InkLight,
    secondary = Color(0xFF7FA6C9),
    onSecondary = NavyDark,
    secondaryContainer = SurfaceElevatedDark,
    onSecondaryContainer = InkLight,
    tertiary = GoodGreenDark,
    onTertiary = Color(0xFF0A2414),
    tertiaryContainer = GoodGreenContainerDark,
    onTertiaryContainer = GoodGreenDark,
    error = BadRedDark,
    onError = Color(0xFF330A0A),
    errorContainer = BadRedContainerDark,
    onErrorContainer = BadRedDark,
    background = CanvasDark,
    onBackground = InkLight,
    surface = SurfaceDark,
    onSurface = InkLight,
    surfaceVariant = SurfaceElevatedDark,
    onSurfaceVariant = InkMutedDark,
    outline = BorderDark,
    outlineVariant = Color(0xFF213347),
    surfaceContainerLowest = Color(0xFF0A121B),
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = Color(0xFF172636),
    surfaceContainerHigh = SurfaceElevatedDark,
    surfaceContainerHighest = Color(0xFF23374C)
)

@Immutable
data class InspectionSemanticColors(
    val good: Color,
    val goodContainer: Color,
    val bad: Color,
    val badContainer: Color,
    val warn: Color,
    val warnContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val banner: Color,
    val onBanner: Color,
    val alternatingRow: Color
)

private val LightSemanticColors = InspectionSemanticColors(
    good = GoodGreen,
    goodContainer = GoodGreenContainer,
    bad = BadRed,
    badContainer = BadRedContainer,
    warn = WarnAmber,
    warnContainer = WarnAmberContainer,
    info = InfoBlue,
    infoContainer = InfoBlueContainer,
    banner = NavyPrimary,
    onBanner = Color.White,
    alternatingRow = IceTint
)

private val DarkSemanticColors = InspectionSemanticColors(
    good = GoodGreenDark,
    goodContainer = GoodGreenContainerDark,
    bad = BadRedDark,
    badContainer = BadRedContainerDark,
    warn = WarnAmberDark,
    warnContainer = WarnAmberContainerDark,
    info = InfoBlueDark,
    infoContainer = InfoBlueContainerDark,
    banner = Color(0xFF16324F),
    onBanner = Color.White,
    alternatingRow = Color(0xFF182838)
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }

val UnitCheckShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun UnitCheckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = UnitCheckTypography,
            shapes = UnitCheckShapes,
            content = content
        )
    }
}
