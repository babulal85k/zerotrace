package com.connect.chat.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

@Immutable
data class ThemeGradients(
    val backgroundBrush: Brush,
    val headerBrush: Brush,
    val accentBrush: Brush,
    val highlightBrush: Brush,
    val outgoingBubbleBrush: Brush,
    val incomingBubbleBrush: Brush,
    val cardSelectedBorderBrush: Brush,
    val cardBorderBrush: Brush,
    val swipePinBrush: Brush,
    val swipeMuteBrush: Brush
) {
    companion object {
        fun build(
            colors: ZeroTraceThemeColors,
            effects: ThemeEffects,
            customization: ThemeCustomization
        ): ThemeGradients {
            val isDark = colors.isDark
            val bgColors = when (customization.themeId) {
                ZeroTraceThemeId.AMOLED -> if (isDark) {
                    listOf(Color.Black, Color(0xFF03070D), Color.Black)
                } else {
                    listOf(colors.background, colors.surface, colors.background)
                }
                ZeroTraceThemeId.MIDNIGHT -> if (isDark) {
                    listOf(
                        colors.background,
                        Color(0xFF0E1334),
                        Color(0xFF151942),
                        colors.background
                    )
                } else {
                    listOf(colors.background, colors.surfaceContainer, colors.background)
                }
                ZeroTraceThemeId.CLASSIC_BLUE -> if (isDark) {
                    listOf(colors.background, colors.surface, colors.background)
                } else {
                    listOf(colors.background, colors.surfaceContainer, colors.background)
                }
                ZeroTraceThemeId.DYNAMIC_PRO -> if (isDark) {
                    listOf(
                        colors.background,
                        Color(0xFF081B34),
                        Color(0xFF0E1D42),
                        colors.surface,
                        colors.background
                    )
                } else {
                    listOf(colors.background, colors.surfaceContainer, Color(0xFFE7EFFA))
                }
            }

            val headerBrush = when (customization.themeId) {
                ZeroTraceThemeId.DYNAMIC_PRO -> Brush.linearGradient(
                    colors = listOf(
                        colors.headerTop,
                        ThemeColorUtils.blend(colors.headerTop, colors.headerHighlightAccent, if (isDark) 0.16f else 0.08f),
                        colors.headerBottom
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 240f)
                )
                ZeroTraceThemeId.MIDNIGHT -> Brush.linearGradient(
                    colors = listOf(
                        colors.headerTop,
                        ThemeColorUtils.blend(colors.headerTop, colors.headerHighlightAccent, if (isDark) 0.22f else 0.10f),
                        colors.headerBottom
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 240f)
                )
                else -> Brush.verticalGradient(listOf(colors.headerTop, colors.headerBottom))
            }

            val accentEnd = ThemeColorUtils.blend(colors.primaryAccent, colors.secondaryAccent, 0.35f)
            val accentBrush = Brush.linearGradient(listOf(colors.primaryAccent, accentEnd))
            val highlightBrush = Brush.linearGradient(
                listOf(colors.primaryAccent, colors.secondaryAccent, colors.headerHighlightAccent)
            )

            val selectedBorderBrush = Brush.linearGradient(
                colors = listOf(
                    colors.primaryAccent.copy(alpha = effects.selectedBorderAlpha),
                    colors.secondaryAccent.copy(alpha = (effects.selectedBorderAlpha * 0.78f).coerceIn(0f, 1f)),
                    colors.headerHighlightAccent.copy(alpha = (effects.selectedBorderAlpha * 0.52f).coerceIn(0f, 1f))
                )
            )
            val normalBorderBrush = Brush.linearGradient(
                colors = if (isDark) {
                    listOf(
                        colors.primaryAccent.copy(alpha = effects.idleAccentBorderAlpha),
                        colors.outline.copy(alpha = effects.outlineBorderAlpha),
                        colors.headerHighlightAccent.copy(alpha = effects.idleAccentBorderAlpha * 0.75f)
                    )
                } else {
                    listOf(ConnectGlassBorderTopLight, ConnectGlassBorderBottomLight)
                }
            )

            return ThemeGradients(
                backgroundBrush = Brush.verticalGradient(bgColors),
                headerBrush = headerBrush,
                accentBrush = accentBrush,
                highlightBrush = highlightBrush,
                outgoingBubbleBrush = Brush.linearGradient(listOf(colors.outgoingBubbleStart, colors.outgoingBubbleEnd)),
                incomingBubbleBrush = Brush.linearGradient(listOf(colors.incomingBubble, colors.incomingBubble)),
                cardSelectedBorderBrush = selectedBorderBrush,
                cardBorderBrush = normalBorderBrush,
                swipePinBrush = Brush.horizontalGradient(
                    listOf(colors.primaryAccent.copy(alpha = 0.28f), colors.primaryAccent.copy(alpha = 0.14f))
                ),
                swipeMuteBrush = Brush.horizontalGradient(
                    listOf(colors.warning.copy(alpha = 0.14f), colors.warning.copy(alpha = 0.28f))
                )
            )
        }
    }
}
