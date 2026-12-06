package com.connect.chat.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
    val warning: Color = ZeroTraceWarning
) {
    /**
     * Subtle Electric Blue gradient tuned so [onAccent] text maintains crisp readability.
     */
    val accentGradient: Brush
        get() {
            val endTone = if (primaryAccent == ZeroTracePrimaryBlue) {
                Color(0xFF1A8EFF)
            } else {
                primaryAccent.copy(alpha = 0.86f)
            }
            return Brush.linearGradient(listOf(primaryAccent, endTone))
        }

    /**
     * High-contrast Cyan-to-Blue gradient reserved for thin rings, borders, and indicator bars.
     */
    val highlightGradient: Brush
        get() = Brush.linearGradient(listOf(primaryAccent, secondaryAccent))

    val onAccent: Color
        get() = if (primaryAccent.luminance() > 0.42f) Color(0xFF041426) else Color.White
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

val LocalZeroTraceTokens = staticCompositionLocalOf { DarkZeroTraceTokens }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalChatWallpaper = staticCompositionLocalOf { ChatWallpaperOption.MIDNIGHT_NAVY }

fun Modifier.blueGlow(
    color: Color = ZeroTracePrimaryBlue,
    alpha: Float = 0.22f,
    radiusScale: Float = 0.95f
): Modifier = drawBehind {
    val radius = (size.maxDimension * radiusScale).coerceAtLeast(1f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}
