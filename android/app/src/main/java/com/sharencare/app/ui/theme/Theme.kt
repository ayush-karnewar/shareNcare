package com.sharencare.app.ui.theme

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

// Design tokens
val ElectricBlue = Color(0xFF2979FF)
val ElectricBlueLight = Color(0xFF5393FF)
val ElectricBlueDark = Color(0xFF0046CA)

val BackgroundDark = Color(0xFF111318)
val SurfaceDark = Color(0xFF1A1D24)
val SurfaceVariantDark = Color(0xFF22262E)
val CardDark = Color(0xFF1E2129)

val BackgroundLight = Color(0xFFF4F5F7)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFECEDF0)
val CardLight = Color(0xFFFFFFFF)

val OnBackgroundDark = Color(0xFFE8EAED)
val OnSurfaceDark = Color(0xFFE8EAED)
val OnSurfaceVariantDark = Color(0xFF9AA0AC)

val OnBackgroundLight = Color(0xFF1A1D24)
val OnSurfaceLight = Color(0xFF1A1D24)
val OnSurfaceVariantLight = Color(0xFF5F6368)

val ErrorRed = Color(0xFFCF6679)
val SuccessGreen = Color(0xFF4CAF50)
val WarningAmber = Color(0xFFFFB300)

private val DarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = ElectricBlueDark,
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFF7B9EEB),
    onSecondary = Color(0xFF0D1E45),
    secondaryContainer = Color(0xFF1E3464),
    onSecondaryContainer = Color(0xFFD6E4FF),
    tertiary = Color(0xFF54C4B8),
    onTertiary = Color(0xFF00201D),
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = Color(0xFF44474E),
    outlineVariant = Color(0xFF2E3038),
    error = ErrorRed,
    onError = Color.White,
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFE2E2E9),
    inverseOnSurface = Color(0xFF2F3038),
    inversePrimary = ElectricBlueDark,
    scrim = Color(0xFF000000)
)

private val LightColorScheme = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = ElectricBlueDark,
    secondary = Color(0xFF3356A3),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E4FF),
    onSecondaryContainer = Color(0xFF0D1E45),
    tertiary = Color(0xFF006A62),
    onTertiary = Color.White,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = Color(0xFF73777F),
    outlineVariant = Color(0xFFC3C6CF),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

@Composable
fun ShareNCareTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ShareNCareTypography,
        shapes = ShareNCareShapes,
        content = content
    )
}
