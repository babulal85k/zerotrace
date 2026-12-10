package com.connect.chat.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class ThemeEffects(
    val glowIntensity: GlowIntensity,
    val borderIntensity: BorderIntensity,
    val backgroundEffect: BackgroundEffect,
    val backgroundAnimationEnabled: Boolean,
    val customGlowEnabled: Boolean,
    val ambientGlowAlpha: Float,
    val componentGlowAlpha: Float,
    val fabGlowAlpha: Float,
    val cardBorderWidth: Dp,
    val selectedCardBorderWidth: Dp,
    val idleAccentBorderAlpha: Float,
    val outlineBorderAlpha: Float,
    val selectedBorderAlpha: Float,
    val cardElevation: Dp,
    val elevatedCardElevation: Dp
) {
    val isGlowEnabled: Boolean
        get() = customGlowEnabled && glowIntensity != GlowIntensity.OFF

    companion object {
        fun resolve(customization: ThemeCustomization): ThemeEffects {
            val effectiveGlow = if (!customization.customGlowEnabled) {
                GlowIntensity.OFF
            } else {
                customization.glowIntensity
            }

            val ambientGlowAlpha = when (effectiveGlow) {
                GlowIntensity.OFF -> 0f
                GlowIntensity.SUBTLE -> when (customization.themeId) {
                    ZeroTraceThemeId.AMOLED -> 0.03f
                    else -> 0.055f
                }
                GlowIntensity.MEDIUM -> when (customization.themeId) {
                    ZeroTraceThemeId.AMOLED -> 0.05f
                    else -> 0.09f
                }
                GlowIntensity.STRONG -> when (customization.themeId) {
                    ZeroTraceThemeId.AMOLED -> 0.065f
                    ZeroTraceThemeId.CLASSIC_BLUE -> 0.085f
                    else -> 0.135f
                }
            }

            val componentGlowAlpha = when (effectiveGlow) {
                GlowIntensity.OFF -> 0f
                GlowIntensity.SUBTLE -> 0.10f
                GlowIntensity.MEDIUM -> 0.18f
                GlowIntensity.STRONG -> 0.27f
            }

            val fabGlowAlpha = when (effectiveGlow) {
                GlowIntensity.OFF -> 0f
                GlowIntensity.SUBTLE -> 0.14f
                GlowIntensity.MEDIUM -> 0.24f
                GlowIntensity.STRONG -> 0.34f
            }

            val (cardBorderWidth, selectedBorderWidth, idleAccentAlpha, outlineAlpha, selectedAlpha) =
                when (customization.borderIntensity) {
                    BorderIntensity.SUBTLE -> Tuple5(0.7.dp, 0.95.dp, 0.08f, 0.48f, 0.42f)
                    BorderIntensity.MEDIUM -> Tuple5(0.85.dp, 1.1.dp, 0.18f, 0.70f, 0.60f)
                    BorderIntensity.NEON -> Tuple5(1.0.dp, 1.35.dp, 0.34f, 0.85f, 0.88f)
                }

            val baseElev = when (effectiveGlow) {
                GlowIntensity.OFF -> 1.dp
                GlowIntensity.SUBTLE -> 2.dp
                GlowIntensity.MEDIUM -> 4.dp
                GlowIntensity.STRONG -> 6.dp
            }
            val highElev = when (effectiveGlow) {
                GlowIntensity.OFF -> 3.dp
                GlowIntensity.SUBTLE -> 5.dp
                GlowIntensity.MEDIUM -> 8.dp
                GlowIntensity.STRONG -> 10.dp
            }

            return ThemeEffects(
                glowIntensity = effectiveGlow,
                borderIntensity = customization.borderIntensity,
                backgroundEffect = customization.backgroundEffect,
                backgroundAnimationEnabled = customization.backgroundAnimationEnabled &&
                    customization.backgroundEffect != BackgroundEffect.STATIC,
                customGlowEnabled = customization.customGlowEnabled,
                ambientGlowAlpha = ambientGlowAlpha,
                componentGlowAlpha = componentGlowAlpha,
                fabGlowAlpha = fabGlowAlpha,
                cardBorderWidth = cardBorderWidth,
                selectedCardBorderWidth = selectedBorderWidth,
                idleAccentBorderAlpha = idleAccentAlpha,
                outlineBorderAlpha = outlineAlpha,
                selectedBorderAlpha = selectedAlpha,
                cardElevation = baseElev,
                elevatedCardElevation = highElev
            )
        }
    }
}

private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E
)

fun Modifier.themeGlow(
    color: Color,
    alpha: Float,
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
