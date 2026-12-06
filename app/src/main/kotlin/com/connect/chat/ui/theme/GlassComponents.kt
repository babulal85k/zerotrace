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
    isDark && elevated -> ZeroTraceElevatedSurface.copy(alpha = 0.94f)
    isDark -> ZeroTraceSurface.copy(alpha = 0.90f)
    elevated -> ConnectGlassElevatedLight
    else -> ConnectGlassSurfaceLight
}

fun glassHeaderColor(isDark: Boolean): Color =
    if (isDark) ZeroTraceSecondaryBg.copy(alpha = 0.96f) else ConnectGlassHeaderLight

fun glassBorderBrush(isDark: Boolean, selected: Boolean = false): Brush = Brush.linearGradient(
    colors = when {
        selected -> listOf(
            ZeroTracePrimaryEmerald.copy(alpha = 0.65f),
            ZeroTraceSecondaryEmerald.copy(alpha = 0.30f)
        )
        isDark -> listOf(
            ZeroTraceDivider.copy(alpha = 0.95f),
            ZeroTraceDivider.copy(alpha = 0.45f)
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
                Color(0xFFE7F3F1)
            )
        )
    } else {
        when (wallpaper) {
            ChatWallpaperOption.PURE_OBSIDIAN -> Brush.verticalGradient(
                colors = listOf(Color(0xFF040D11), Color(0xFF061318), Color(0xFF050E12))
            )
            ChatWallpaperOption.MINIMAL_MATTE -> Brush.verticalGradient(
                colors = listOf(ZeroTraceMainBg, ZeroTraceMainBg)
            )
            ChatWallpaperOption.AMBIENT_TEAL, ChatWallpaperOption.EMERALD_GLOW -> Brush.verticalGradient(
                colors = listOf(ZeroTraceMainBg, ZeroTraceSecondaryBg, ZeroTraceMainBg)
            )
        }
    }

    val glowAlpha = when {
        !isDark -> 0.14f
        wallpaper == ChatWallpaperOption.MINIMAL_MATTE -> 0.0f
        wallpaper == ChatWallpaperOption.EMERALD_GLOW -> 0.18f
        wallpaper == ChatWallpaperOption.PURE_OBSIDIAN -> 0.07f
        else -> 0.11f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseGradient)
            .drawBehind {
                if (glowAlpha > 0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = glowAlpha), Color.Transparent),
                            center = Offset(size.width * 0.88f, size.height * 0.10f),
                            radius = size.maxDimension * 0.44f
                        ),
                        radius = size.maxDimension * 0.44f,
                        center = Offset(size.width * 0.88f, size.height * 0.10f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(ZeroTraceSecondaryEmerald.copy(alpha = glowAlpha * 0.7f), Color.Transparent),
                            center = Offset(size.width * 0.10f, size.height * 0.85f),
                            radius = size.maxDimension * 0.46f
                        ),
                        radius = size.maxDimension * 0.46f,
                        center = Offset(size.width * 0.10f, size.height * 0.85f)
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
    borderWidth: Dp = 1.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = isConnectDarkTheme()
    val tokens = LocalZeroTraceTokens.current
    val resolvedTint = tintColor ?: when {
        isDark && elevated -> tokens.elevatedSurface
        isDark -> tokens.surface
        elevated -> ConnectGlassElevatedLight
        else -> ConnectGlassSurfaceLight
    }
    Surface(
        modifier = modifier,
        shape = shape,
        color = resolvedTint,
        border = BorderStroke(borderWidth, glassBorderBrush(isDark, selected = selected)),
        shadowElevation = if (selected) 4.dp else 0.dp
    ) {
        Column(content = content)
    }
}
