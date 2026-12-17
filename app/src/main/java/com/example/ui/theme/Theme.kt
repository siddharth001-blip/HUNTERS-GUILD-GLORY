package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val CyberHunterColorScheme = darkColorScheme(
    primary = GloryOrange,
    onPrimary = TextPrimary,
    primaryContainer = GloryOrangeContainer,
    onPrimaryContainer = MoltenGold,
    secondary = NeonCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = NeonCyanContainer,
    onSecondaryContainer = NeonCyan,
    tertiary = VioletSquad,
    onTertiary = TextPrimary,
    tertiaryContainer = VioletSquadContainer,
    onTertiaryContainer = VioletSquad,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = CarbonElevated,
    surfaceContainerHigh = CarbonHighlight,
    surfaceContainerHighest = BorderGlow,
    outline = BorderGlow,
    outlineVariant = ColorTokens.SubtleBorder,
    error = CrimsonStop,
    onError = TextPrimary,
    errorContainer = CrimsonStopContainer,
    onErrorContainer = CrimsonStop,
)

object ColorTokens {
    val SubtleBorder = BorderGlow.copy(alpha = 0.72f)
}

val CyberShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun GloryBotTheme(
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = CyberHunterColorScheme,
        typography = Typography,
        shapes = CyberShapes,
        content = content,
    )
}
