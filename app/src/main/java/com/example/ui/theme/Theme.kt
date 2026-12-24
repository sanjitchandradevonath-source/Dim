package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

data class LedgerSemanticColors(
    val profit: Color,
    val profitContainer: Color,
    val onProfitContainer: Color,
    val due: Color,
    val dueContainer: Color,
    val onDueContainer: Color,
    val regularSector: Color,
    val regularSectorContainer: Color,
    val hatchingSector: Color,
    val hatchingSectorContainer: Color,
    val warning: Color,
    val warningContainer: Color,
)

private val LightSemanticColors = LedgerSemanticColors(
    profit = ProfitGreen,
    profitContainer = ProfitGreenContainer,
    onProfitContainer = OnProfitGreenContainer,
    due = DueRed,
    dueContainer = DueRedContainer,
    onDueContainer = OnDueRedContainer,
    regularSector = AmberSecondary,
    regularSectorContainer = AmberContainer,
    hatchingSector = TealTertiary,
    hatchingSectorContainer = TealContainer,
    warning = WarningAmber,
    warningContainer = WarningAmberContainer,
)

private val DarkSemanticColors = LedgerSemanticColors(
    profit = DarkEmeraldPrimary,
    profitContainer = DarkEmeraldContainer,
    onProfitContainer = DarkInk,
    due = DarkDueRed,
    dueContainer = DarkDueRedContainer,
    onDueContainer = DarkInk,
    regularSector = DarkAmberSecondary,
    regularSectorContainer = DarkAmberContainer,
    hatchingSector = DarkTealTertiary,
    hatchingSectorContainer = DarkTealContainer,
    warning = DarkAmberSecondary,
    warningContainer = DarkAmberContainer,
)

val LocalLedgerColors = staticCompositionLocalOf { LightSemanticColors }

private val DarkColorScheme = darkColorScheme(
    primary = DarkEmeraldPrimary,
    onPrimary = Color(0xFF042619),
    primaryContainer = DarkEmeraldContainer,
    onPrimaryContainer = DarkInk,
    secondary = DarkAmberSecondary,
    onSecondary = Color(0xFF331D00),
    secondaryContainer = DarkAmberContainer,
    onSecondaryContainer = DarkInk,
    tertiary = DarkTealTertiary,
    onTertiary = Color(0xFF042330),
    tertiaryContainer = DarkTealContainer,
    onTertiaryContainer = DarkInk,
    background = DarkBackground,
    onBackground = DarkInk,
    surface = DarkBackground,
    onSurface = DarkInk,
    surfaceContainerLowest = Color(0xFF0C110E),
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF314238),
    surfaceVariant = DarkSurface,
    onSurfaceVariant = DarkInkMuted,
    outline = DarkOutline,
    outlineVariant = Color(0xFF2B3A31),
    error = DarkDueRed,
    onError = Color(0xFF3F0704),
    errorContainer = DarkDueRedContainer,
    onErrorContainer = DarkInk,
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = AmberSecondary,
    onSecondary = Color.White,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = OnAmberContainer,
    tertiary = TealTertiary,
    onTertiary = Color.White,
    tertiaryContainer = TealContainer,
    onTertiaryContainer = OnTealContainer,
    background = EggshellBackground,
    onBackground = InkDark,
    surface = EggshellBackground,
    onSurface = InkDark,
    surfaceContainerLowest = CardWhite,
    surfaceContainerLow = EggshellSurfaceLow,
    surfaceContainer = EggshellSurface,
    surfaceContainerHigh = EggshellSurfaceHigh,
    surfaceContainerHighest = Color(0xFFDBD0BE),
    surfaceVariant = EggshellSurfaceLow,
    onSurfaceVariant = InkMuted,
    outline = OutlineWarm,
    outlineVariant = OutlineSubtle,
    error = DueRed,
    onError = Color.White,
    errorContainer = DueRedContainer,
    onErrorContainer = OnDueRedContainer,
)

val LedgerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun DimHisabTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Use intentional branded palette for crisp financial hierarchy (not random wallpaper colors)
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalLedgerColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = LedgerShapes,
            content = content,
        )
    }
}
