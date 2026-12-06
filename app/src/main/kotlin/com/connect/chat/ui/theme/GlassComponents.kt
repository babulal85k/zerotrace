package com.connect.chat.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.connect.chat.data.local.ChatWallpaperOption

@Composable
fun isConnectDarkTheme(): Boolean = LocalZeroTraceTokens.current.isDark

fun glassSurfaceColor(isDark: Boolean, elevated: Boolean = false): Color = when {
    isDark && elevated -> ZeroTraceElevatedSurface.copy(alpha = 0.92f)
    isDark -> ZeroTraceSurface.copy(alpha = 0.88f)
    elevated -> ConnectGlassElevatedLight
    else -> ConnectGlassSurfaceLight
}

fun glassHeaderColor(isDark: Boolean): Color =
    if (isDark) ZeroTraceSecondaryBg.copy(alpha = 0.96f) else ConnectGlassHeaderLight

fun glassBorderBrush(isDark: Boolean, selected: Boolean = false): Brush = Brush.linearGradient(
    colors = when {
        selected -> listOf(
            ZeroTraceSecondaryCyan.copy(alpha = 0.62f),
            ZeroTracePrimaryBlue.copy(alpha = 0.36f),
            ZeroTraceDivider.copy(alpha = 0.45f)
        )
        isDark -> listOf(
            Color.White.copy(alpha = 0.10f),
            ZeroTraceDivider.copy(alpha = 0.78f),
            ZeroTraceDivider.copy(alpha = 0.34f)
        )
        else -> listOf(ConnectGlassBorderTopLight, ConnectGlassBorderBottomLight)
    }
)

@Composable
fun ConnectAmbientBackground(
    modifier: Modifier = Modifier,
    wallpaper: ChatWallpaperOption = LocalChatWallpaper.current,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val isDark = tokens.isDark
    val accent = tokens.primaryAccent

    val baseGradient = if (!isDark) {
        Brush.verticalGradient(
            colors = listOf(
                ZeroTraceLightMainBg,
                ZeroTraceLightSecondaryBg,
                Color(0xFFE7EFFA)
            )
        )
    } else {
        when (wallpaper) {
            ChatWallpaperOption.DEEP_SPACE -> Brush.verticalGradient(
                colors = listOf(Color(0xFF030B17), Color(0xFF051122), Color(0xFF040D1B))
            )
            ChatWallpaperOption.MINIMAL_MATTE -> Brush.verticalGradient(
                colors = listOf(ZeroTraceMainBg, ZeroTraceMainBg)
            )
            ChatWallpaperOption.MIDNIGHT_NAVY, ChatWallpaperOption.BLUE_HORIZON -> Brush.verticalGradient(
                colors = listOf(
                    ZeroTraceMainBg,
                    ZeroTraceSecondaryBg,
                    Color(0xFF08192E),
                    ZeroTraceMainBg
                )
            )
        }
    }

    val glowAlpha = when {
        !isDark -> 0.10f
        wallpaper == ChatWallpaperOption.MINIMAL_MATTE -> 0.0f
        wallpaper == ChatWallpaperOption.BLUE_HORIZON -> 0.16f
        wallpaper == ChatWallpaperOption.DEEP_SPACE -> 0.06f
        else -> 0.11f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseGradient)
            .drawBehind {
                if (glowAlpha > 0f) {
                    // Upper-right architectural electric blue sheen
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = glowAlpha), Color.Transparent),
                            center = Offset(size.width * 0.92f, size.height * 0.06f),
                            radius = size.maxDimension * 0.42f
                        ),
                        radius = size.maxDimension * 0.42f,
                        center = Offset(size.width * 0.92f, size.height * 0.06f)
                    )
                    // Mid-left subtle cyan atmospheric layer
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(ZeroTraceSecondaryCyan.copy(alpha = glowAlpha * 0.45f), Color.Transparent),
                            center = Offset(size.width * 0.05f, size.height * 0.48f),
                            radius = size.maxDimension * 0.36f
                        ),
                        radius = size.maxDimension * 0.36f,
                        center = Offset(size.width * 0.05f, size.height * 0.48f)
                    )
                    // Lower-right subtle balance
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(ZeroTraceTertiaryBlue.copy(alpha = glowAlpha * 0.42f), Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.92f),
                            radius = size.maxDimension * 0.38f
                        ),
                        radius = size.maxDimension * 0.38f,
                        center = Offset(size.width * 0.85f, size.height * 0.92f)
                    )
                }
            },
        content = content
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ZeroTraceRadius.lg),
    elevated: Boolean = false,
    selected: Boolean = false,
    tintColor: Color? = null,
    borderWidth: Dp = 0.85.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = isConnectDarkTheme()
    val tokens = LocalZeroTraceTokens.current
    val resolvedTint = tintColor ?: when {
        isDark && elevated -> tokens.elevatedSurface.copy(alpha = 0.92f)
        isDark -> tokens.surface.copy(alpha = 0.88f)
        elevated -> ConnectGlassElevatedLight
        else -> ConnectGlassSurfaceLight
    }
    val sheenBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (elevated) 0.045f else 0.025f),
                Color.Transparent,
                Color.Black.copy(alpha = 0.08f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)
        )
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = resolvedTint,
        border = BorderStroke(borderWidth, glassBorderBrush(isDark, selected = selected)),
        shadowElevation = if (selected || elevated) 6.dp else 1.dp
    ) {
        Column(
            modifier = Modifier.background(sheenBrush),
            content = content
        )
    }
}
