package com.connect.chat.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.connect.chat.data.local.ChatWallpaperOption

object ZeroTraceSpacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
}

object ZeroTraceRadius {
    val xs: Dp = 10.dp
    val sm: Dp = 14.dp
    val md: Dp = 18.dp
    val lg: Dp = 22.dp
    val xl: Dp = 26.dp
    val pill: Dp = 30.dp

    val cardShape = RoundedCornerShape(lg)
    val elevatedCardShape = RoundedCornerShape(xl)
    val chipShape = RoundedCornerShape(sm)
    val buttonShape = RoundedCornerShape(16.dp)
    val navBarShape = RoundedCornerShape(pill)
}

@Immutable
data class ZeroTraceThemeTokens(
    val isDark: Boolean = true,
    val mainBg: Color = ZeroTraceMainBg,
    val secondaryBg: Color = ZeroTraceSecondaryBg,
    val surface: Color = ZeroTraceSurface,
    val elevatedSurface: Color = ZeroTraceElevatedSurface,
    val primaryAccent: Color = ZeroTracePrimaryBlue,
    val secondaryAccent: Color = ZeroTraceSecondaryCyan,
    val tertiaryAccent: Color = ZeroTraceTertiaryBlue,
    val primaryText: Color = ZeroTracePrimaryText,
    val secondaryText: Color = ZeroTraceSecondaryText,
    val divider: Color = ZeroTraceDivider,
    val error: Color = ZeroTraceError,
    val success: Color = ZeroTraceSuccess,
    val warning: Color = ZeroTraceWarning,
    val headerHighlightAccent: Color = Color(ThemeDefaults.DYNAMIC_PRO_PURPLE_HIGHLIGHT_ARGB),
    val glowColor: Color = ZeroTracePrimaryBlue
) {
    val accentGradient: Brush
        get() {
            val endTone = if (primaryAccent == ZeroTracePrimaryBlue) {
                Color(0xFF1A8EFF)
            } else {
                ThemeColorUtils.blend(primaryAccent, secondaryAccent, 0.25f)
            }
            return Brush.linearGradient(listOf(primaryAccent, endTone))
        }

    val highlightGradient: Brush
        get() = Brush.linearGradient(listOf(primaryAccent, secondaryAccent, headerHighlightAccent))

    val onAccent: Color
        get() = if (primaryAccent.luminance() > 0.42f) Color(0xFF041426) else Color.White

    companion object {
        fun fromColors(colors: ZeroTraceThemeColors): ZeroTraceThemeTokens = ZeroTraceThemeTokens(
            isDark = colors.isDark,
            mainBg = colors.background,
            secondaryBg = colors.surface,
            surface = colors.surfaceContainer,
            elevatedSurface = colors.elevatedSurface,
            primaryAccent = colors.primaryAccent,
            secondaryAccent = colors.secondaryAccent,
            tertiaryAccent = colors.tertiaryAccent,
            primaryText = colors.primaryText,
            secondaryText = colors.secondaryText,
            divider = colors.outline,
            error = colors.error,
            success = colors.success,
            warning = colors.warning,
            headerHighlightAccent = colors.headerHighlightAccent,
            glowColor = colors.glowColor
        )
    }
}

val DarkZeroTraceTokens = ZeroTraceThemeTokens(
    isDark = true,
    mainBg = ZeroTraceMainBg,
    secondaryBg = ZeroTraceSecondaryBg,
    surface = ZeroTraceSurface,
    elevatedSurface = ZeroTraceElevatedSurface,
    primaryAccent = ZeroTracePrimaryBlue,
    secondaryAccent = ZeroTraceSecondaryCyan,
    tertiaryAccent = ZeroTraceTertiaryBlue,
    primaryText = ZeroTracePrimaryText,
    secondaryText = ZeroTraceSecondaryText,
    divider = ZeroTraceDivider,
    error = ZeroTraceError,
    success = ZeroTraceSuccess,
    warning = ZeroTraceWarning
)

val LightZeroTraceTokens = ZeroTraceThemeTokens(
    isDark = false,
    mainBg = ZeroTraceLightMainBg,
    secondaryBg = ZeroTraceLightSecondaryBg,
    surface = ZeroTraceLightSurface,
    elevatedSurface = ZeroTraceLightElevatedSurface,
    primaryAccent = primaryLight,
    secondaryAccent = secondaryLight,
    tertiaryAccent = tertiaryLight,
    primaryText = ZeroTraceLightPrimaryText,
    secondaryText = ZeroTraceLightSecondaryText,
    divider = ZeroTraceLightDivider,
    error = ZeroTraceError,
    success = ZeroTraceSuccess,
    warning = ZeroTraceWarning
)

private val DefaultResolvedThemeConfig = ThemeDefaults.resolveConfig(
    ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO)
)

val LocalThemeConfig = staticCompositionLocalOf { DefaultResolvedThemeConfig }
val LocalThemeColors = staticCompositionLocalOf { DefaultResolvedThemeConfig.colors }
val LocalThemeDimensions = staticCompositionLocalOf { DefaultResolvedThemeConfig.dimensions }
val LocalThemeShapes = staticCompositionLocalOf { DefaultResolvedThemeConfig.shapes }
val LocalThemeGradients = staticCompositionLocalOf { DefaultResolvedThemeConfig.gradients }
val LocalThemeEffects = staticCompositionLocalOf { DefaultResolvedThemeConfig.effects }
val LocalThemeAnimations = staticCompositionLocalOf { DefaultResolvedThemeConfig.animations }

val LocalZeroTraceTokens = staticCompositionLocalOf { DarkZeroTraceTokens }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalChatWallpaper = staticCompositionLocalOf { ChatWallpaperOption.MIDNIGHT_NAVY }

fun Modifier.blueGlow(
    color: Color = ZeroTracePrimaryBlue,
    alpha: Float = 0.22f,
    radiusScale: Float = 0.95f
): Modifier {
    if (alpha <= 0.001f) return this
    return drawWithCache {
        val radius = (size.maxDimension * radiusScale).coerceAtLeast(1f)
        val centerOffset = Offset(size.width * 0.5f, size.height * 0.5f)
        val brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = centerOffset,
            radius = radius
        )
        onDrawBehind {
            drawCircle(
                brush = brush,
                radius = radius,
                center = centerOffset
            )
        }
    }
}
