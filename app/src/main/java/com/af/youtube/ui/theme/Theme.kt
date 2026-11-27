package com.af.youtube.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.af.youtube.data.AppThemeMode

private val OledDarkColorScheme = darkColorScheme(
    primary = AccentCrimson,
    onPrimary = Color.White,
    primaryContainer = AccentCrimsonDark,
    secondary = ShieldEmerald,
    onSecondary = Color.Black,
    background = OledBlack,
    onBackground = TextPrimaryDark,
    surface = DarkSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = TextSecondaryDark,
    outline = DarkBorder
)

private val StandardDarkColorScheme = darkColorScheme(
    primary = AccentCrimson,
    onPrimary = Color.White,
    primaryContainer = AccentCrimsonDark,
    secondary = ShieldEmerald,
    onSecondary = Color.Black,
    background = DarkBackground,
    onBackground = TextPrimaryDark,
    surface = DarkSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    outline = DarkBorder
)

private val LightColorScheme = lightColorScheme(
    primary = AccentCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5EA),
    secondary = ShieldEmeraldDeep,
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightBorder
)

@Composable
fun AFYouTubeTheme(
    themeMode: AppThemeMode = AppThemeMode.OLED_DARK,
    content: @Composable () -> Unit
) {
    val systemInDark = isSystemInDarkTheme()
    val colorScheme = when (themeMode) {
        AppThemeMode.OLED_DARK -> OledDarkColorScheme
        AppThemeMode.DARK -> StandardDarkColorScheme
        AppThemeMode.LIGHT -> LightColorScheme
        AppThemeMode.SYSTEM -> if (systemInDark) OledDarkColorScheme else LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
