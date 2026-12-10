package com.connect.chat.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.connect.chat.data.local.FontScaleOption
import com.connect.chat.data.local.ThemeModeOption

enum class ZeroTraceThemeId(
    val id: String,
    val displayName: String,
    val tagline: String
) {
    DYNAMIC_PRO(
        id = "dynamic_pro",
        displayName = "Dynamic Pro",
        tagline = "Deep navy glass, electric cyan-blue & purple glow"
    ),
    CLASSIC_BLUE(
        id = "classic_blue",
        displayName = "Classic Blue",
        tagline = "Clean ZeroTrace navy with subtle outlines"
    ),
    AMOLED(
        id = "amoled",
        displayName = "AMOLED",
        tagline = "True black battery-conscious dark surfaces"
    ),
    MIDNIGHT(
        id = "midnight",
        displayName = "Midnight",
        tagline = "Deep navy & indigo-purple atmospheric gradients"
    );

    companion object {
        fun fromId(raw: String?): ZeroTraceThemeId {
            if (raw.isNullOrBlank()) return DYNAMIC_PRO
            return entries.firstOrNull {
                it.id.equals(raw.trim(), ignoreCase = true) ||
                    it.name.equals(raw.trim(), ignoreCase = true)
            } ?: DYNAMIC_PRO
        }
    }
}

enum class AnimationLevel(
    val id: String,
    val label: String,
    val summary: String
) {
    OFF("off", "Off", "No decorative continuous animations; essential feedback kept"),
    SUBTLE("subtle", "Subtle", "Small fades, minimal movement, light selection feedback"),
    PREMIUM("premium", "Premium", "Animated gradients, staggered entrance, pulses & smooth swipe"),
    CINEMATIC("cinematic", "Cinematic", "Expressive transitions and richer gradient motion");

    companion object {
        fun fromId(raw: String?): AnimationLevel {
            if (raw.isNullOrBlank()) return PREMIUM
            return entries.firstOrNull {
                it.id.equals(raw.trim(), ignoreCase = true) ||
                    it.name.equals(raw.trim(), ignoreCase = true)
            } ?: PREMIUM
        }
    }
}

enum class LayoutDensity(
    val id: String,
    val label: String,
    val summary: String
) {
    COMPACT("compact", "Compact", "Tighter card spacing with more visible chats"),
    BALANCED("balanced", "Balanced", "Medium spacing for comfortable reading"),
    SPACIOUS("spacious", "Spacious", "Larger cards and generous visual breathing room");

    companion object {
        fun fromId(raw: String?): LayoutDensity {
            if (raw.isNullOrBlank()) return COMPACT
            return entries.firstOrNull {
                it.id.equals(raw.trim(), ignoreCase = true) ||
                    it.name.equals(raw.trim(), ignoreCase = true)
            } ?: COMPACT
        }
    }
}

enum class GlowIntensity(
    val id: String,
    val label: String
) {
    OFF("off", "Off"),
    SUBTLE("subtle", "Subtle"),
    MEDIUM("medium", "Medium"),
    STRONG("strong", "Strong");

    companion object {
        fun fromId(raw: String?): GlowIntensity {
            if (raw.isNullOrBlank()) return STRONG
            return entries.firstOrNull {
                it.id.equals(raw.trim(), ignoreCase = true) ||
                    it.name.equals(raw.trim(), ignoreCase = true)
            } ?: STRONG
        }
    }
}

enum class BackgroundEffect(
    val id: String,
    val label: String
) {
    STATIC("static", "Static"),
    ANIMATED_GRADIENT("animated_gradient", "Animated Gradient"),
    ANIMATED_WAVE("animated_wave", "Animated Light Wave");

    companion object {
        fun fromId(raw: String?): BackgroundEffect {
            if (raw.isNullOrBlank()) return ANIMATED_GRADIENT
            return entries.firstOrNull {
                it.id.equals(raw.trim(), ignoreCase = true) ||
                    it.name.equals(raw.trim(), ignoreCase = true)
            } ?: ANIMATED_GRADIENT
        }
    }
}

enum class BorderIntensity(
    val id: String,
    val label: String
) {
    SUBTLE("subtle", "Subtle"),
    MEDIUM("medium", "Medium"),
    NEON("neon", "Neon");

    companion object {
        fun fromId(raw: String?): BorderIntensity {
            if (raw.isNullOrBlank()) return NEON
            return entries.firstOrNull {
                it.id.equals(raw.trim(), ignoreCase = true) ||
                    it.name.equals(raw.trim(), ignoreCase = true)
            } ?: NEON
        }
    }
}

@Immutable
data class ThemeCustomization(
    val themeId: ZeroTraceThemeId = ZeroTraceThemeId.DYNAMIC_PRO,
    val themeMode: ThemeModeOption = ThemeModeOption.DARK,
    val animationLevel: AnimationLevel = AnimationLevel.PREMIUM,
    val density: LayoutDensity = LayoutDensity.COMPACT,
    val customAccentEnabled: Boolean = true,
    val primaryAccentArgb: Long = ThemeDefaults.DEFAULT_PRIMARY_BLUE_ARGB,
    val secondaryAccentArgb: Long = ThemeDefaults.DEFAULT_SECONDARY_CYAN_ARGB,
    val tertiaryAccentArgb: Long = ThemeDefaults.DEFAULT_TERTIARY_BLUE_ARGB,
    val customGlowEnabled: Boolean = true,
    val glowColorArgb: Long = ThemeDefaults.DEFAULT_PRIMARY_BLUE_ARGB,
    val glowIntensity: GlowIntensity = GlowIntensity.STRONG,
    val backgroundAnimationEnabled: Boolean = true,
    val backgroundEffect: BackgroundEffect = BackgroundEffect.ANIMATED_GRADIENT,
    val borderIntensity: BorderIntensity = BorderIntensity.NEON,
    val fontScale: FontScaleOption = FontScaleOption.DEFAULT,
    val systemReduceMotionOverride: Boolean = false,
    // Independent Phase 10 motion sub-toggles
    val headerWaveEnabled: Boolean = true,
    val chatEntranceAnimationEnabled: Boolean = true,
    val onlinePulseEnabled: Boolean = true,
    val unreadBadgeAnimationEnabled: Boolean = true,
    val fabGlowAnimationEnabled: Boolean = true,
    val navigationTransitionEnabled: Boolean = true,
    val chatWallpaperPath: String? = null,
    val chatWallpaperDimAlpha: Float = ThemeDefaults.DEFAULT_CHAT_WALLPAPER_DIM_ALPHA,
    val customMessageBackgroundEnabled: Boolean = false,
    val customOutgoingBubbleArgb: Long? = null,
    val customIncomingBubbleArgb: Long? = null
) {
    val primaryAccentColor: Color get() = Color(primaryAccentArgb)
    val secondaryAccentColor: Color get() = Color(secondaryAccentArgb)
    val tertiaryAccentColor: Color get() = Color(tertiaryAccentArgb)
    val glowColor: Color get() = Color(glowColorArgb)
    val hasLocalChatWallpaper: Boolean get() = !chatWallpaperPath.isNullOrBlank()
    val hasCustomMessageBackground: Boolean
        get() = customMessageBackgroundEnabled &&
            (customOutgoingBubbleArgb != null || customIncomingBubbleArgb != null)
}

@Immutable
data class ThemeConfig(
    val themeId: ZeroTraceThemeId,
    val customization: ThemeCustomization,
    val colors: ZeroTraceThemeColors,
    val gradients: ThemeGradients,
    val dimensions: ThemeDimensions,
    val shapes: ThemeShapes,
    val typography: ThemeTypography,
    val effects: ThemeEffects,
    val animations: ThemeAnimations
)
