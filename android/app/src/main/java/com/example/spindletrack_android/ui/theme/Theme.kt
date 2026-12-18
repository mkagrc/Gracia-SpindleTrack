package com.example.spindletrack_android.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = DarkBluePrimary,
    onPrimary = BrandNavyDark,
    primaryContainer = DarkBlueContainer,
    onPrimaryContainer = BrandBlueLight,
    secondary = BrandTeal,
    onSecondary = BrandNavyDark,
    tertiary = BrandAccent,
    onTertiary = BrandNavyDark,
    background = DarkBlueBackground,
    onBackground = Color(0xFFF1F5F9),
    surface = DarkBlueSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF152D4D),
    onSurfaceVariant = Color(0xFFA7BCD2),
    outline = DarkBorder,
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF451A1A),
    onErrorContainer = Color(0xFFFECACA)
)

private val LightColorScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = BrandBlueLight,
    onPrimaryContainer = BrandNavy,
    secondary = BrandNavy,
    onSecondary = Color.White,
    secondaryContainer = BrandTealTint,
    onSecondaryContainer = BrandNavy,
    tertiary = BrandAccent,
    onTertiary = Color.White,
    background = IceBlueBackground,
    onBackground = BrandNavy,
    surface = SurfaceWhite,
    onSurface = BrandNavy,
    surfaceVariant = BrandTealTint,
    onSurfaceVariant = SlateMuted,
    outline = CardBorder,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = ErrorOnContainerLight
)

@Composable
fun SpindleTrackAndroidTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
