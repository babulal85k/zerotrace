package com.connect.chat.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.connect.chat.data.local.AccentColorOption
import com.connect.chat.data.local.ChatWallpaperOption
import com.connect.chat.data.local.FontScaleOption
import com.connect.chat.data.local.ThemeModeOption

private fun buildDarkColorScheme(colors: ZeroTraceThemeColors): ColorScheme = darkColorScheme(
    primary = colors.primaryAccent,
    onPrimary = colors.onAccent,
    primaryContainer = colors.elevatedSurface,
    onPrimaryContainer = colors.primaryText,
    secondary = colors.secondaryAccent,
    onSecondary = colors.onSecondaryAccent,
    secondaryContainer = colors.surfaceContainer,
    onSecondaryContainer = colors.primaryText,
    tertiary = colors.tertiaryAccent,
    onTertiary = Color(0xFF04182B),
    background = colors.background,
    onBackground = colors.primaryText,
    surface = colors.surface,
    onSurface = colors.primaryText,
    surfaceVariant = colors.surfaceContainer,
    onSurfaceVariant = colors.secondaryText,
    surfaceContainerLowest = colors.background,
    surfaceContainerLow = colors.surface,
    surfaceContainer = colors.surfaceContainer,
    surfaceContainerHigh = colors.elevatedSurface,
    surfaceContainerHighest = colors.elevatedSurface,
    outline = colors.outline,
    outlineVariant = colors.outline,
    error = colors.error,
    onError = Color(0xFF28060E)
)

private fun buildLightColorScheme(colors: ZeroTraceThemeColors): ColorScheme = lightColorScheme(
    primary = colors.primaryAccent,
    onPrimary = onPrimaryLight,
    primaryContainer = primaryContainerLight,
    onPrimaryContainer = onPrimaryContainerLight,
    secondary = colors.secondaryAccent,
    tertiary = colors.tertiaryAccent,
    background = colors.background,
    onBackground = colors.primaryText,
    surface = colors.surface,
    onSurface = colors.primaryText,
    surfaceVariant = colors.surfaceContainer,
    onSurfaceVariant = colors.secondaryText,
    surfaceContainerLowest = surfaceContainerLowestLight,
    surfaceContainerLow = surfaceContainerLowLight,
    surfaceContainerHighest = surfaceContainerHighestLight,
    outline = colors.outline,
    outlineVariant = colors.outline,
    error = colors.error
)

@Composable
fun ConnectTheme(
    themeConfig: ThemeConfig? = null,
    darkTheme: Boolean? = null,
    themeMode: ThemeModeOption = ThemeModeOption.DARK,
    accentOption: AccentColorOption = AccentColorOption.ELECTRIC_BLUE,
    fontScaleOption: FontScaleOption = FontScaleOption.DEFAULT,
    wallpaperOption: ChatWallpaperOption = ChatWallpaperOption.MIDNIGHT_NAVY,
    reduceAnimationsPref: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val systemAnimatorScale = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
    }
    val systemReducedMotion = systemAnimatorScale == 0f

    val resolvedConfig = remember(
        themeConfig,
        darkTheme,
        themeMode,
        accentOption,
        fontScaleOption,
        reduceAnimationsPref,
        systemDark,
        systemReducedMotion
    ) {
        if (themeConfig != null) {
            val resolvedMode = when (themeConfig.customization.themeMode) {
                ThemeModeOption.SYSTEM -> if (systemDark) ThemeModeOption.DARK else ThemeModeOption.LIGHT
                else -> themeConfig.customization.themeMode
            }
            if (resolvedMode == themeConfig.customization.themeMode &&
                themeConfig.animations.reducedMotionActive == (systemReducedMotion || themeConfig.customization.systemReduceMotionOverride)
            ) {
                themeConfig
            } else {
                ThemeDefaults.resolveConfig(
                    customization = themeConfig.customization.copy(themeMode = resolvedMode),
                    systemReducedMotion = systemReducedMotion
                )
            }
        } else {
            val useDark = darkTheme ?: when (themeMode) {
                ThemeModeOption.DARK -> true
                ThemeModeOption.LIGHT -> false
                ThemeModeOption.SYSTEM -> systemDark
            }
            val effectiveMode = if (useDark) ThemeModeOption.DARK else ThemeModeOption.LIGHT
            val defaultCustom = ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO).copy(
                themeMode = effectiveMode,
                primaryAccentArgb = accentOption.hex,
                secondaryAccentArgb = if (accentOption == AccentColorOption.ELECTRIC_BLUE) {
                    ThemeDefaults.DEFAULT_SECONDARY_CYAN_ARGB
                } else {
                    ThemeDefaults.DEFAULT_TERTIARY_BLUE_ARGB
                },
                fontScale = fontScaleOption,
                animationLevel = if (reduceAnimationsPref) AnimationLevel.OFF else AnimationLevel.PREMIUM,
                systemReduceMotionOverride = reduceAnimationsPref
            )
            ThemeDefaults.resolveConfig(defaultCustom, systemReducedMotion)
        }
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (resolvedConfig.colors.isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        resolvedConfig.colors.isDark -> buildDarkColorScheme(resolvedConfig.colors)
        else -> buildLightColorScheme(resolvedConfig.colors)
    }

    val tokens = remember(resolvedConfig.colors) {
        ZeroTraceThemeTokens.fromColors(resolvedConfig.colors)
    }

    val reduceMotion = resolvedConfig.animations.isReducedOrOff

    CompositionLocalProvider(
        LocalThemeConfig provides resolvedConfig,
        LocalThemeColors provides resolvedConfig.colors,
        LocalThemeDimensions provides resolvedConfig.dimensions,
        LocalThemeShapes provides resolvedConfig.shapes,
        LocalThemeGradients provides resolvedConfig.gradients,
        LocalThemeEffects provides resolvedConfig.effects,
        LocalThemeAnimations provides resolvedConfig.animations,
        LocalZeroTraceTokens provides tokens,
        LocalReduceMotion provides reduceMotion,
        LocalChatWallpaper provides wallpaperOption
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = resolvedConfig.typography.materialTypography,
            content = content
        )
    }
}
