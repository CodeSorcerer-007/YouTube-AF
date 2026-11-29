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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = Color(0xFF0A0A0D),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = DarkElevatedCard,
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
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkElevatedCard,
    surfaceContainerHighest = Color(0xFF2B2B32),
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
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFE5E5EA),
    surfaceContainerHighest = Color(0xFFDCDCE2),
    outline = LightBorder
)

private val NoOpHapticFeedback = object : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@Composable
fun AFYouTubeTheme(
    themeMode: AppThemeMode = AppThemeMode.OLED_DARK,
    dynamicColorEnabled: Boolean = false,
    hapticFeedbackEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemInDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        AppThemeMode.OLED_DARK, AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemInDark
    }

    val useDynamic = dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = if (useDynamic) {
        if (isDark) {
            val dynamic = dynamicDarkColorScheme(context)
            if (themeMode == AppThemeMode.OLED_DARK) {
                dynamic.copy(
                    background = OledBlack,
                    surface = OledBlack,
                    surfaceContainerLowest = OledBlack
                )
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

    val baseSemanticColors = if (isDark) DarkSemanticColors else LightSemanticColors
    val semanticColors = if (useDynamic) {
        baseSemanticColors.copy(crimson = colorScheme.primary)
    } else {
        baseSemanticColors
    }
    val baseHaptic = LocalHapticFeedback.current
    val effectiveHaptic = remember(hapticFeedbackEnabled, baseHaptic) {
        if (hapticFeedbackEnabled) baseHaptic else NoOpHapticFeedback
    }

    CompositionLocalProvider(
        LocalAFSemanticColors provides semanticColors,
        LocalHapticFeedback provides effectiveHaptic
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
