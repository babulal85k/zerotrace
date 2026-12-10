package com.connect.chat.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min

@Immutable
data class ZeroTraceThemeColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceContainer: Color,
    val elevatedSurface: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val tertiaryAccent: Color,
    val headerHighlightAccent: Color,
    val glowColor: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val outline: Color,
    val error: Color,
    val success: Color,
    val warning: Color,
    val outgoingBubbleStart: Color,
    val outgoingBubbleEnd: Color,
    val incomingBubble: Color,
    val headerTop: Color,
    val headerBottom: Color,
    val navBarBackground: Color,
    val cardAlpha: Float
) {
    val onAccent: Color
        get() = if (primaryAccent.luminance() > 0.42f) Color(0xFF041426) else Color.White

    val onSecondaryAccent: Color
        get() = if (secondaryAccent.luminance() > 0.46f) Color(0xFF041426) else Color.White

    val onOutgoingBubble: Color
        get() = ThemeColorUtils.bubblePrimaryTextColor(
            ThemeColorUtils.blend(outgoingBubbleStart, outgoingBubbleEnd, 0.5f)
        )

    val onOutgoingBubbleSecondary: Color
        get() = ThemeColorUtils.bubbleSecondaryTextColor(
            ThemeColorUtils.blend(outgoingBubbleStart, outgoingBubbleEnd, 0.5f)
        )

    val onIncomingBubble: Color
        get() = ThemeColorUtils.bubblePrimaryTextColor(incomingBubble)

    val onIncomingBubbleSecondary: Color
        get() = ThemeColorUtils.bubbleSecondaryTextColor(incomingBubble)
}

object ThemeColorUtils {

    /**
     * Parses `#RRGGBB`, `RRGGBB`, `#AARRGGBB`, or `AARRGGBB` into an opaque/ARGB Color.
     * Rejects non-hex or wrong-length strings safely by returning null.
     */
    fun parseHexColorOrNull(input: String): Color? {
        val clean = input.trim().removePrefix("#")
        if (clean.length != 6 && clean.length != 8) return null
        if (!clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        val parsed = clean.toLongOrNull(16) ?: return null
        val argb = if (clean.length == 6) (0xFF000000L or parsed) else parsed
        return Color(argb.toInt())
    }

    fun formatColorHex(color: Color): String {
        val rgb = color.toArgb() and 0x00FFFFFF
        return "#%06X".format(rgb)
    }

    fun formatArgbHex(argb: Long): String {
        val rgb = (argb and 0x00FFFFFFL).toInt()
        return "#%06X".format(rgb)
    }

    fun contrastRatio(foreground: Color, background: Color): Float {
        val l1 = foreground.luminance()
        val l2 = background.luminance()
        val lighter = max(l1, l2) + 0.05f
        val darker = min(l1, l2) + 0.05f
        return lighter / darker
    }

    fun hasReadableAccentContrast(
        accent: Color,
        surface: Color
    ): Boolean {
        // Ensure accent stands out clearly against the card/surface AND against its own foreground label.
        val againstSurface = contrastRatio(accent, surface)
        val onAccentColor = if (accent.luminance() > 0.42f) Color(0xFF041426) else Color.White
        val labelContrast = contrastRatio(onAccentColor, accent)
        return againstSurface >= 2.2f && labelContrast >= 3.0f
    }

    fun bubblePrimaryTextColor(bubbleBackground: Color): Color {
        return if (bubbleBackground.luminance() > 0.42f) Color(0xFF0A1A2E) else Color(0xFFF0F6FF)
    }

    fun bubbleSecondaryTextColor(bubbleBackground: Color): Color {
        return if (bubbleBackground.luminance() > 0.42f) Color(0xFF475B73) else Color(0xFFB4C6DB)
    }

    fun hasReadableBubbleContrast(
        bubbleColor: Color,
        chatBackground: Color
    ): Boolean {
        val separation = contrastRatio(bubbleColor, chatBackground)
        val textColor = bubblePrimaryTextColor(bubbleColor)
        val textContrast = contrastRatio(textColor, bubbleColor)
        return separation >= 1.25f && textContrast >= 4.5f
    }

    fun blend(a: Color, b: Color, fraction: Float): Color {
        val t = fraction.coerceIn(0f, 1f)
        return Color(
            red = a.red + (b.red - a.red) * t,
            green = a.green + (b.green - a.green) * t,
            blue = a.blue + (b.blue - a.blue) * t,
            alpha = a.alpha + (b.alpha - a.alpha) * t
        )
    }

    fun resolveColors(customization: ThemeCustomization): ZeroTraceThemeColors {
        val preset = ThemeDefaults.presetPalette(
            themeId = customization.themeId,
            themeMode = customization.themeMode
        )
        val applyCustomAccents = customization.customAccentEnabled
        val primary = if (applyCustomAccents) {
            customization.primaryAccentColor
        } else {
            preset.primaryAccent
        }
        val secondary = if (applyCustomAccents) {
            customization.secondaryAccentColor
        } else {
            preset.secondaryAccent
        }
        val tertiary = if (applyCustomAccents) {
            customization.tertiaryAccentColor
        } else {
            preset.tertiaryAccent
        }
        val glow = if (customization.customGlowEnabled) {
            customization.glowColor
        } else {
            primary
        }

        val defaultOutgoingStart = if (preset.isDark) {
            blend(preset.surfaceContainer, primary, 0.38f)
        } else {
            blend(Color.White, primary, 0.16f)
        }
        val defaultOutgoingEnd = if (preset.isDark) {
            blend(preset.elevatedSurface, primary, 0.52f)
        } else {
            blend(Color.White, primary, 0.22f)
        }

        val customOutgoing = if (customization.customMessageBackgroundEnabled) {
            customization.customOutgoingBubbleArgb?.let { Color(it) }
        } else {
            null
        }
        val outgoingStart = customOutgoing ?: defaultOutgoingStart
        val outgoingEnd = if (customOutgoing != null) {
            if (customOutgoing.luminance() > 0.42f) {
                blend(customOutgoing, Color.Black, 0.06f)
            } else {
                blend(customOutgoing, Color.White, 0.10f)
            }
        } else {
            defaultOutgoingEnd
        }

        val incoming = if (customization.customMessageBackgroundEnabled) {
            customization.customIncomingBubbleArgb?.let { Color(it) } ?: preset.incomingBubble
        } else {
            preset.incomingBubble
        }

        return preset.copy(
            primaryAccent = primary,
            secondaryAccent = secondary,
            tertiaryAccent = tertiary,
            glowColor = glow,
            outgoingBubbleStart = outgoingStart,
            outgoingBubbleEnd = outgoingEnd,
            incomingBubble = incoming
        )
    }
}
