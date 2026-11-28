package com.af.youtube.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.af.youtube.data.AppThemeMode

@Immutable
data class AFSemanticColors(
    val isDark: Boolean,
    val crimson: Color,
    val shieldGreen: Color,
    val shieldGreenContainer: Color,
    val trackerInfo: Color,
    val sponsorAmber: Color,
    val hairline: Color
)

private val DarkSemanticColors = AFSemanticColors(
    isDark = true,
    crimson = AccentCrimson,
    shieldGreen = ShieldEmerald,
    shieldGreenContainer = Color(0xFF102216),
    trackerInfo = TrackerInfoDark,
    sponsorAmber = SponsorAmberDark,
    hairline = DarkBorder
)

private val LightSemanticColors = AFSemanticColors(
    isDark = false,
    crimson = AccentCrimsonAccessibleLight,
    shieldGreen = ShieldEmeraldAccessibleLight,
    shieldGreenContainer = Color(0xFFEDF8F1),
    trackerInfo = TrackerInfoLight,
    sponsorAmber = SponsorAmberLight,
    hairline = LightBorder
)

val LocalAFSemanticColors = staticCompositionLocalOf { DarkSemanticColors }

private val OledDarkColorScheme = darkColorScheme(
    primary = AccentCrimson,
    onPrimary = Color.White,
    primaryContainer = AccentCrimsonDark,
    secondary = ShieldEmerald,
    onSecondary = Color.Black,
    background = OledBlack,
    onBackground = TextPrimaryDark,
    surface = OledBlack,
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
    primary = AccentCrimsonAccessibleLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE7EC),
    secondary = ShieldEmeraldAccessibleLight,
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
    dynamicColorEnabled: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemInDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        AppThemeMode.OLED_DARK, AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemInDark
    }

    val colorScheme = if (dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) {
            val dynamic = dynamicDarkColorScheme(context)
            if (themeMode == AppThemeMode.OLED_DARK) {
                dynamic.copy(background = OledBlack, surface = OledBlack)
            } else {
                dynamic
            }
        } else {
            dynamicLightColorScheme(context)
        }
    } else {
        when (themeMode) {
            AppThemeMode.OLED_DARK -> OledDarkColorScheme
            AppThemeMode.DARK -> StandardDarkColorScheme
            AppThemeMode.LIGHT -> LightColorScheme
            AppThemeMode.SYSTEM -> if (systemInDark) OledDarkColorScheme else LightColorScheme
        }
    }

    val semanticColors = if (isDark) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalAFSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
