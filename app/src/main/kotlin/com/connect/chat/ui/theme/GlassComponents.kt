package com.connect.chat.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.connect.chat.data.local.ChatWallpaperOption
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun isConnectDarkTheme(): Boolean = LocalZeroTraceTokens.current.isDark

@Composable
fun glassSurfaceColor(isDark: Boolean, elevated: Boolean = false): Color {
    val colors = LocalThemeColors.current
    return when {
        isDark && elevated -> colors.elevatedSurface.copy(alpha = (colors.cardAlpha + 0.05f).coerceAtMost(0.98f))
        isDark -> colors.surfaceContainer.copy(alpha = colors.cardAlpha)
        elevated -> ConnectGlassElevatedLight
        else -> ConnectGlassSurfaceLight
    }
}

@Composable
fun glassHeaderColor(isDark: Boolean): Color {
    val colors = LocalThemeColors.current
    return if (isDark) colors.headerTop else ConnectGlassHeaderLight
}

@Composable
fun glassBorderBrush(isDark: Boolean, selected: Boolean = false): Brush {
    val gradients = LocalThemeGradients.current
    return when {
        selected -> gradients.cardSelectedBorderBrush
        isDark -> gradients.cardBorderBrush
        else -> Brush.linearGradient(listOf(ConnectGlassBorderTopLight, ConnectGlassBorderBottomLight))
    }
}

@Composable
fun ConnectAmbientBackground(
    modifier: Modifier = Modifier,
    wallpaper: ChatWallpaperOption = LocalChatWallpaper.current,
    forceStatic: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val config = LocalThemeConfig.current
    val colors = config.colors
    val effects = config.effects
    val animations = config.animations
    val isDark = colors.isDark

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isScreenVisible = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val shouldAnimate = !forceStatic &&
        isScreenVisible &&
        animations.backgroundGradientAnimated &&
        effects.backgroundAnimationEnabled &&
        effects.ambientGlowAlpha > 0f

    val phaseState: State<Float>? = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "ambientGradientPhase")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = animations.gradientCycleDurationMs.coerceAtLeast(4500),
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "ambientAngle"
        )
    } else {
        null
    }

    val wallpaperAlphaFactor = when (wallpaper) {
        ChatWallpaperOption.MINIMAL_MATTE -> 0.45f
        ChatWallpaperOption.DEEP_SPACE -> 0.72f
        ChatWallpaperOption.BLUE_HORIZON -> 1.18f
        ChatWallpaperOption.MIDNIGHT_NAVY -> 1.0f
    }
    val glowAlpha = (effects.ambientGlowAlpha * wallpaperAlphaFactor).coerceIn(0f, 0.24f)
    val isWave = effects.backgroundEffect == BackgroundEffect.ANIMATED_WAVE

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(config.gradients.backgroundBrush)
            .drawWithCache {
                if (glowAlpha <= 0f) {
                    onDrawBehind {}
                } else {
                    val primaryRadius = (size.maxDimension * 0.46f).coerceAtLeast(1f)
                    val primaryBrush = Brush.radialGradient(
                        colors = listOf(colors.primaryAccent.copy(alpha = glowAlpha), Color.Transparent),
                        center = Offset.Zero,
                        radius = primaryRadius
                    )
                    val secondaryRadius = (size.maxDimension * 0.36f).coerceAtLeast(1f)
                    val secondaryBrush = Brush.radialGradient(
                        colors = listOf(colors.secondaryAccent.copy(alpha = glowAlpha * 0.45f), Color.Transparent),
                        center = Offset.Zero,
                        radius = secondaryRadius
                    )
                    val tertiaryRadius = (size.maxDimension * 0.40f).coerceAtLeast(1f)
                    val tertiaryBrush = Brush.radialGradient(
                        colors = listOf(colors.headerHighlightAccent.copy(alpha = glowAlpha * 0.52f), Color.Transparent),
                        center = Offset.Zero,
                        radius = tertiaryRadius
                    )
                    val waveBrush = if (isWave && isDark) {
                        Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                colors.secondaryAccent.copy(alpha = glowAlpha * 0.38f),
                                colors.headerHighlightAccent.copy(alpha = glowAlpha * 0.32f),
                                Color.Transparent
                            ),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height * 0.22f)
                        )
                    } else {
                        null
                    }

                    onDrawBehind {
                        val phase = phaseState?.value ?: 0f
                        val driftX = if (phaseState != null) cos(phase) * (size.width * 0.06f) else 0f
                        val driftY = if (phaseState != null) sin(phase) * (size.height * 0.04f) else 0f

                        translate(
                            left = size.width * 0.88f + driftX,
                            top = size.height * 0.08f + driftY
                        ) {
                            drawCircle(brush = primaryBrush, radius = primaryRadius, center = Offset.Zero)
                        }
                        translate(
                            left = size.width * 0.08f - driftX * 0.8f,
                            top = size.height * 0.44f - driftY
                        ) {
                            drawCircle(brush = secondaryBrush, radius = secondaryRadius, center = Offset.Zero)
                        }
                        translate(
                            left = size.width * 0.84f + driftY * 0.6f,
                            top = size.height * 0.88f
                        ) {
                            drawCircle(brush = tertiaryBrush, radius = tertiaryRadius, center = Offset.Zero)
                        }
                        if (waveBrush != null) {
                            val waveY = size.height * (0.20f + (sin(phase) * 0.05f))
                            translate(left = 0f, top = waveY) {
                                drawRect(
                                    brush = waveBrush,
                                    size = size.copy(height = size.height - waveY)
                                )
                            }
                        }
                    }
                }
            },
        content = content
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    elevated: Boolean = false,
    selected: Boolean = false,
    tintColor: Color? = null,
    borderWidth: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val config = LocalThemeConfig.current
    val colors = config.colors
    val effects = config.effects
    val isDark = colors.isDark
    val resolvedShape = shape ?: if (elevated) config.shapes.elevatedCardShape else config.shapes.cardShape

    val resolvedTint = tintColor ?: when {
        isDark && elevated -> colors.elevatedSurface.copy(alpha = (colors.cardAlpha + 0.06f).coerceAtMost(0.98f))
        isDark -> colors.surfaceContainer.copy(alpha = colors.cardAlpha)
        elevated -> ConnectGlassElevatedLight
        else -> ConnectGlassSurfaceLight
    }
    val sheenBrush = remember(isDark, elevated) {
        if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (elevated) 0.048f else 0.025f),
                    Color.Transparent,
                    Color.Black.copy(alpha = 0.09f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)
            )
        }
    }

    val cardElevation = when {
        config.themeId == ZeroTraceThemeId.AMOLED && !selected && !elevated -> 0.dp
        elevated -> effects.elevatedCardElevation
        selected -> (effects.cardElevation + 2.dp)
        else -> effects.cardElevation
    }
    val shadowTone = if (isDark) {
        if ((selected || elevated) && effects.isGlowEnabled) {
            colors.glowColor.copy(alpha = (effects.componentGlowAlpha * 1.1f).coerceIn(0.08f, 0.40f))
        } else {
            Color.Black.copy(alpha = 0.45f)
        }
    } else {
        Color.Black.copy(alpha = 0.14f)
    }
    val resolvedBorderWidth = borderWidth ?: if (selected) {
        effects.selectedCardBorderWidth
    } else {
        effects.cardBorderWidth
    }

    Surface(
        modifier = modifier.shadow(
            elevation = cardElevation,
            shape = resolvedShape,
            ambientColor = shadowTone,
            spotColor = shadowTone
        ),
        shape = resolvedShape,
        color = resolvedTint,
        border = BorderStroke(resolvedBorderWidth, glassBorderBrush(isDark, selected = selected)),
        shadowElevation = cardElevation
    ) {
        Column(
            modifier = Modifier.background(sheenBrush),
            content = content
        )
    }
}
