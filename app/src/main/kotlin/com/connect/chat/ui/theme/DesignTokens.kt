package com.connect.chat.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
    val pill: Dp = 28.dp

    val cardShape = RoundedCornerShape(lg)
    val elevatedCardShape = RoundedCornerShape(xl)
    val chipShape = RoundedCornerShape(sm)
    val buttonShape = RoundedCornerShape(14.dp)
    val navBarShape = RoundedCornerShape(pill)
}

@Immutable
data class ZeroTraceThemeTokens(
    val isDark: Boolean = true,
    val mainBg: Color = ZeroTraceMainBg,
    val secondaryBg: Color = ZeroTraceSecondaryBg,
    val surface: Color = ZeroTraceSurface,
    val elevatedSurface: Color = ZeroTraceElevatedSurface,
    val primaryAccent: Color = ZeroTracePrimaryEmerald,
    val secondaryAccent: Color = ZeroTraceSecondaryEmerald,
    val primaryText: Color = ZeroTracePrimaryText,
    val secondaryText: Color = ZeroTraceSecondaryText,
    val divider: Color = ZeroTraceDivider,
    val error: Color = ZeroTraceError,
    val warning: Color = ZeroTraceWarning
)

val DarkZeroTraceTokens = ZeroTraceThemeTokens(
    isDark = true,
    mainBg = ZeroTraceMainBg,
    secondaryBg = ZeroTraceSecondaryBg,
    surface = ZeroTraceSurface,
    elevatedSurface = ZeroTraceElevatedSurface,
    primaryAccent = ZeroTracePrimaryEmerald,
    secondaryAccent = ZeroTraceSecondaryEmerald,
    primaryText = ZeroTracePrimaryText,
    secondaryText = ZeroTraceSecondaryText,
    divider = ZeroTraceDivider,
    error = ZeroTraceError,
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
    primaryText = ZeroTraceLightPrimaryText,
    secondaryText = ZeroTraceLightSecondaryText,
    divider = ZeroTraceLightDivider,
    error = ZeroTraceError,
    warning = ZeroTraceWarning
)

val LocalZeroTraceTokens = staticCompositionLocalOf { DarkZeroTraceTokens }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalChatWallpaper = staticCompositionLocalOf { ChatWallpaperOption.AMBIENT_TEAL }

fun Modifier.emeraldGlow(
    color: Color = ZeroTracePrimaryEmerald,
    alpha: Float = 0.22f,
    radiusScale: Float = 0.9f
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
