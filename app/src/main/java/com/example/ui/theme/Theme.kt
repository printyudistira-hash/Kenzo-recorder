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

private val StudioColorScheme = darkColorScheme(
    primary = SignalCrimson,
    onPrimary = TungstenWhite,
    primaryContainer = SignalCrimsonSoft,
    onPrimaryContainer = SignalCrimsonGlow,
    secondary = ElectricCyan,
    onSecondary = ObsidianBackground,
    secondaryContainer = ElectricCyanSoft,
    onSecondaryContainer = ElectricCyan,
    tertiary = AmberPause,
    onTertiary = ObsidianBackground,
    tertiaryContainer = AmberPauseSoft,
    onTertiaryContainer = AmberPause,
    background = ObsidianBackground,
    onBackground = TungstenWhite,
    surface = StudioSurface,
    onSurface = TungstenWhite,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = SteelMuted,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = StudioBorderSubtle,
    error = SignalCrimson,
    onError = TungstenWhite
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = StudioColorScheme,
        typography = RekamLayarTypography,
        shapes = StudioShapes,
        content = content
    )
}
