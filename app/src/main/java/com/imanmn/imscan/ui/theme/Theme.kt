package com.imanmn.imscan.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColors = lightColorScheme(
    primary = ArchivalVermilion,
    onPrimary = PaperWhite,
    primaryContainer = ArchivalVermilionSoft,
    onPrimaryContainer = ArchivalVermilion,
    secondary = BlueprintCobalt,
    onSecondary = PaperWhite,
    secondaryContainer = BlueprintCobaltSoft,
    onSecondaryContainer = BlueprintCobalt,
    tertiary = ForestSuccess,
    onTertiary = PaperWhite,
    background = PaperCanvas,
    onBackground = InkCarbon,
    surface = PaperWhite,
    onSurface = InkCarbon,
    surfaceVariant = PaperLinen,
    onSurfaceVariant = InkGraphite,
    outline = PaperHairline,
    outlineVariant = PaperBorderStrong,
    error = ArchivalVermilion,
    onError = PaperWhite
)

private val DarkColors = darkColorScheme(
    primary = DarkroomVermilion,
    onPrimary = PaperWhite,
    primaryContainer = Color(0xFF3A1E1A),
    onPrimaryContainer = Color(0xFFFFDAD5),
    secondary = DarkroomCobalt,
    onSecondary = DarkroomCanvas,
    secondaryContainer = Color(0xFF1A2B3C),
    onSecondaryContainer = Color(0xFFD0E4F7),
    tertiary = Color(0xFF4CAF7D),
    onTertiary = DarkroomCanvas,
    background = DarkroomCanvas,
    onBackground = DarkroomInk,
    surface = DarkroomSurface,
    onSurface = DarkroomInk,
    surfaceVariant = DarkroomElevated,
    onSurfaceVariant = DarkroomMuted,
    outline = DarkroomHairline,
    outlineVariant = Color(0xFF3F3C37),
    error = DarkroomVermilion,
    onError = PaperWhite
)

@Composable
fun ImScanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    forceDarkStatusBar: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val barColor = if (forceDarkStatusBar) CameraBlack else colorScheme.background
                window.statusBarColor = barColor.toArgb()
                window.navigationBarColor = barColor.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme && !forceDarkStatusBar
                controller.isAppearanceLightNavigationBars = !darkTheme && !forceDarkStatusBar
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ImScanTypography,
        content = content
    )
}
