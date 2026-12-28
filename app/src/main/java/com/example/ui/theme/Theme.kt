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

private val ZoyaDarkColorScheme = darkColorScheme(
    primary = RoseGoldPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = RoseGoldContainer,
    onPrimaryContainer = RoseGoldLight,
    secondary = OrchidSecondary,
    onSecondary = ObsidianBg,
    secondaryContainer = OrchidContainer,
    onSecondaryContainer = OrchidLight,
    tertiary = EmberTertiary,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = ObsidianHairline,
    outline = ObsidianHairline,
    outlineVariant = ObsidianElevated,
    error = StatusError,
    onError = ObsidianBg
)

val ZoyaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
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
        colorScheme = ZoyaDarkColorScheme,
        typography = Typography,
        shapes = ZoyaShapes,
        content = content
    )
}
