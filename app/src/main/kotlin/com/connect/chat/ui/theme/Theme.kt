package com.connect.chat.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.connect.chat.data.local.AccentColorOption
import com.connect.chat.data.local.ChatWallpaperOption
import com.connect.chat.data.local.FontScaleOption
import com.connect.chat.data.local.ThemeModeOption

private fun buildDarkColorScheme(accent: Color, secondary: Color) = darkColorScheme(
    primary = accent,
    onPrimary = if (accent.luminance() > 0.42f) Color(0xFF041426) else onPrimaryDark,
    primaryContainer = primaryContainerDark,
    onPrimaryContainer = onPrimaryContainerDark,
    secondary = secondary,
    onSecondary = onSecondaryDark,
    secondaryContainer = surfaceContainerDark,
    onSecondaryContainer = onSurfaceDark,
    tertiary = tertiaryDark,
    onTertiary = onTertiaryDark,
    background = backgroundDark,
    onBackground = onSurfaceDark,
    surface = surfaceDark,
    onSurface = onSurfaceDark,
    surfaceVariant = surfaceVariantDark,
    onSurfaceVariant = onSurfaceVariantDark,
    surfaceContainerLowest = surfaceContainerLowestDark,
    surfaceContainerLow = surfaceContainerLowDark,
    surfaceContainer = surfaceContainerDark,
    surfaceContainerHigh = surfaceContainerHighDark,
    surfaceContainerHighest = surfaceContainerHighestDark,
    outline = outlineDark,
    outlineVariant = outlineDark,
    error = ZeroTraceError,
    onError = Color(0xFF28060E)
)

private fun buildLightColorScheme(accent: Color, secondary: Color) = lightColorScheme(
    primary = accent,
    onPrimary = onPrimaryLight,
    primaryContainer = primaryContainerLight,
    onPrimaryContainer = onPrimaryContainerLight,
    secondary = secondary,
    tertiary = tertiaryLight,
    background = backgroundLight,
    onBackground = onSurfaceLight,
    surface = surfaceLight,
    onSurface = onSurfaceLight,
    surfaceVariant = surfaceVariantLight,
    onSurfaceVariant = onSurfaceVariantLight,
    surfaceContainerLowest = surfaceContainerLowestLight,
    surfaceContainerLow = surfaceContainerLowLight,
    surfaceContainerHighest = surfaceContainerHighestLight,
    outline = outlineLight,
    outlineVariant = outlineLight,
    error = ZeroTraceError
)

@Composable
fun ConnectTheme(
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
    val useDark = darkTheme ?: when (themeMode) {
        ThemeModeOption.DARK -> true
        ThemeModeOption.LIGHT -> false
        ThemeModeOption.SYSTEM -> systemDark
    }

    val primaryAccent = if (useDark) Color(accentOption.hex) else primaryLight
    val secondaryAccent = if (useDark) {
        if (accentOption == AccentColorOption.ELECTRIC_BLUE) ZeroTraceSecondaryCyan else ZeroTraceTertiaryBlue
    } else {
        secondaryLight
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> buildDarkColorScheme(primaryAccent, secondaryAccent)
        else -> buildLightColorScheme(primaryAccent, secondaryAccent)
    }

    val tokens = if (useDark) {
        DarkZeroTraceTokens.copy(
            primaryAccent = primaryAccent,
            secondaryAccent = secondaryAccent
        )
    } else {
        LightZeroTraceTokens
    }

    val systemAnimatorScale = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
    }
    val reduceMotion = reduceAnimationsPref || systemAnimatorScale == 0f

    val typography = remember(fontScaleOption) {
        zeroTraceTypography(fontScaleOption.scale)
    }

    CompositionLocalProvider(
        LocalZeroTraceTokens provides tokens,
        LocalReduceMotion provides reduceMotion,
        LocalChatWallpaper provides wallpaperOption
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
