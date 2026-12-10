package com.connect.chat.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import com.connect.chat.data.local.AccentColorOption
import com.connect.chat.data.local.FontScaleOption
import com.connect.chat.data.local.ThemeModeOption
import com.connect.chat.ui.theme.AnimationLevel
import com.connect.chat.ui.theme.BackgroundEffect
import com.connect.chat.ui.theme.BorderIntensity
import com.connect.chat.ui.theme.GlowIntensity
import com.connect.chat.ui.theme.LayoutDensity
import com.connect.chat.ui.theme.ThemeColorUtils
import com.connect.chat.ui.theme.ThemeCustomization
import com.connect.chat.ui.theme.ThemeDefaults
import com.connect.chat.ui.theme.ZeroTraceThemeId

/**
 * Dedicated, unencrypted SharedPreferences store strictly for non-sensitive UI appearance settings.
 * Completely isolated from SQLCipher encryption keys, Firebase tokens, Vault metadata, and messages.
 */
class ThemePreferences(
    context: Context,
    prefsName: String = DEFAULT_PREFS_NAME,
    legacyChatPrefsName: String = LEGACY_CHAT_PREFS_NAME
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val legacyPrefs: SharedPreferences =
        context.getSharedPreferences(legacyChatPrefsName, Context.MODE_PRIVATE)

    fun load(): ThemeCustomization {
        val base = ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO)
        val version = runCatching { prefs.getInt(KEY_SCHEMA_VERSION, 0) }.getOrDefault(0)
        if (version <= 0 && !prefs.contains(KEY_THEME_ID)) {
            return migrateFromLegacyOrDefault(base)
        }

        val themeId = ZeroTraceThemeId.fromId(safeString(KEY_THEME_ID, base.themeId.id))
        val themePreset = ThemeDefaults.defaultCustomization(themeId)

        val themeMode = safeEnum(KEY_THEME_MODE, ThemeModeOption.entries, base.themeMode)
        val animationLevel = AnimationLevel.fromId(safeString(KEY_ANIMATION_LEVEL, base.animationLevel.id))
        val density = LayoutDensity.fromId(safeString(KEY_LAYOUT_DENSITY, base.density.id))
        val customAccentEnabled = safeBoolean(KEY_CUSTOM_ACCENT_ENABLED, base.customAccentEnabled)
        val primaryAccent = safeColorArgb(KEY_PRIMARY_ACCENT_ARGB, themePreset.primaryAccentArgb)
        val secondaryAccent = safeColorArgb(KEY_SECONDARY_ACCENT_ARGB, themePreset.secondaryAccentArgb)
        val tertiaryAccent = safeColorArgb(KEY_TERTIARY_ACCENT_ARGB, themePreset.tertiaryAccentArgb)
        val customGlowEnabled = safeBoolean(KEY_CUSTOM_GLOW_ENABLED, themePreset.customGlowEnabled)
        val glowColor = safeColorArgb(KEY_GLOW_COLOR_ARGB, themePreset.glowColorArgb)
        val glowIntensity = GlowIntensity.fromId(safeString(KEY_GLOW_INTENSITY, themePreset.glowIntensity.id))
        val backgroundAnimationEnabled = safeBoolean(KEY_BG_ANIM_ENABLED, themePreset.backgroundAnimationEnabled)
        val backgroundEffect = BackgroundEffect.fromId(safeString(KEY_BG_EFFECT, themePreset.backgroundEffect.id))
        val borderIntensity = BorderIntensity.fromId(safeString(KEY_BORDER_INTENSITY, themePreset.borderIntensity.id))
        val fontScale = safeEnum(KEY_FONT_SCALE, FontScaleOption.entries, base.fontScale)
        val reduceMotionOverride = safeBoolean(KEY_REDUCE_MOTION_OVERRIDE, base.systemReduceMotionOverride)
        val wallpaperPath = runCatching { prefs.getString(KEY_CHAT_WALLPAPER_PATH, null) }
            .getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        val wallpaperDim = safeFloat(
            KEY_CHAT_WALLPAPER_DIM,
            base.chatWallpaperDimAlpha,
            ThemeDefaults.MIN_CHAT_WALLPAPER_DIM_ALPHA,
            ThemeDefaults.MAX_CHAT_WALLPAPER_DIM_ALPHA
        )

        return ThemeCustomization(
            themeId = themeId,
            themeMode = themeMode,
            animationLevel = animationLevel,
            density = density,
            customAccentEnabled = customAccentEnabled,
            primaryAccentArgb = primaryAccent,
            secondaryAccentArgb = secondaryAccent,
            tertiaryAccentArgb = tertiaryAccent,
            customGlowEnabled = customGlowEnabled,
            glowColorArgb = glowColor,
            glowIntensity = glowIntensity,
            backgroundAnimationEnabled = backgroundAnimationEnabled,
            backgroundEffect = backgroundEffect,
            borderIntensity = borderIntensity,
            fontScale = fontScale,
            systemReduceMotionOverride = reduceMotionOverride,
            headerWaveEnabled = safeBoolean(KEY_HEADER_WAVE_ENABLED, base.headerWaveEnabled),
            chatEntranceAnimationEnabled = safeBoolean(KEY_CHAT_ENTRANCE_ENABLED, base.chatEntranceAnimationEnabled),
            onlinePulseEnabled = safeBoolean(KEY_ONLINE_PULSE_ENABLED, base.onlinePulseEnabled),
            unreadBadgeAnimationEnabled = safeBoolean(KEY_UNREAD_BADGE_ANIM_ENABLED, base.unreadBadgeAnimationEnabled),
            fabGlowAnimationEnabled = safeBoolean(KEY_FAB_GLOW_ANIM_ENABLED, base.fabGlowAnimationEnabled),
            navigationTransitionEnabled = safeBoolean(KEY_NAV_TRANSITION_ENABLED, base.navigationTransitionEnabled),
            chatWallpaperPath = wallpaperPath,
            chatWallpaperDimAlpha = wallpaperDim,
            customMessageBackgroundEnabled = safeBoolean(
                KEY_CUSTOM_MSG_BG_ENABLED,
                base.customMessageBackgroundEnabled
            ),
            customOutgoingBubbleArgb = safeOptionalColorArgb(KEY_CUSTOM_OUTGOING_BUBBLE_ARGB),
            customIncomingBubbleArgb = safeOptionalColorArgb(KEY_CUSTOM_INCOMING_BUBBLE_ARGB)
        )
    }

    fun save(customization: ThemeCustomization) {
        prefs.edit {
            putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION)
            putString(KEY_THEME_ID, customization.themeId.id)
            putString(KEY_THEME_MODE, customization.themeMode.name)
            putString(KEY_ANIMATION_LEVEL, customization.animationLevel.id)
            putString(KEY_LAYOUT_DENSITY, customization.density.id)
            putBoolean(KEY_CUSTOM_ACCENT_ENABLED, customization.customAccentEnabled)
            putLong(KEY_PRIMARY_ACCENT_ARGB, customization.primaryAccentArgb)
            putLong(KEY_SECONDARY_ACCENT_ARGB, customization.secondaryAccentArgb)
            putLong(KEY_TERTIARY_ACCENT_ARGB, customization.tertiaryAccentArgb)
            putBoolean(KEY_CUSTOM_GLOW_ENABLED, customization.customGlowEnabled)
            putLong(KEY_GLOW_COLOR_ARGB, customization.glowColorArgb)
            putString(KEY_GLOW_INTENSITY, customization.glowIntensity.id)
            putBoolean(KEY_BG_ANIM_ENABLED, customization.backgroundAnimationEnabled)
            putString(KEY_BG_EFFECT, customization.backgroundEffect.id)
            putString(KEY_BORDER_INTENSITY, customization.borderIntensity.id)
            putString(KEY_FONT_SCALE, customization.fontScale.name)
            putBoolean(KEY_REDUCE_MOTION_OVERRIDE, customization.systemReduceMotionOverride)
            putBoolean(KEY_HEADER_WAVE_ENABLED, customization.headerWaveEnabled)
            putBoolean(KEY_CHAT_ENTRANCE_ENABLED, customization.chatEntranceAnimationEnabled)
            putBoolean(KEY_ONLINE_PULSE_ENABLED, customization.onlinePulseEnabled)
            putBoolean(KEY_UNREAD_BADGE_ANIM_ENABLED, customization.unreadBadgeAnimationEnabled)
            putBoolean(KEY_FAB_GLOW_ANIM_ENABLED, customization.fabGlowAnimationEnabled)
            putBoolean(KEY_NAV_TRANSITION_ENABLED, customization.navigationTransitionEnabled)
            val sanitizedPath = customization.chatWallpaperPath?.trim()?.takeIf { it.isNotEmpty() }
            if (sanitizedPath != null) {
                putString(KEY_CHAT_WALLPAPER_PATH, sanitizedPath)
            } else {
                remove(KEY_CHAT_WALLPAPER_PATH)
            }
            putFloat(
                KEY_CHAT_WALLPAPER_DIM,
                customization.chatWallpaperDimAlpha.coerceIn(
                    ThemeDefaults.MIN_CHAT_WALLPAPER_DIM_ALPHA,
                    ThemeDefaults.MAX_CHAT_WALLPAPER_DIM_ALPHA
                )
            )
            putBoolean(KEY_CUSTOM_MSG_BG_ENABLED, customization.customMessageBackgroundEnabled)
            if (customization.customOutgoingBubbleArgb != null) {
                putLong(KEY_CUSTOM_OUTGOING_BUBBLE_ARGB, customization.customOutgoingBubbleArgb)
            } else {
                remove(KEY_CUSTOM_OUTGOING_BUBBLE_ARGB)
            }
            if (customization.customIncomingBubbleArgb != null) {
                putLong(KEY_CUSTOM_INCOMING_BUBBLE_ARGB, customization.customIncomingBubbleArgb)
            } else {
                remove(KEY_CUSTOM_INCOMING_BUBBLE_ARGB)
            }
        }
    }

    fun clearToDefaults(): ThemeCustomization {
        val defaults = ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO)
        prefs.edit { clear() }
        save(defaults)
        return defaults
    }

    private fun migrateFromLegacyOrDefault(base: ThemeCustomization): ThemeCustomization {
        val legacyMode = runCatching {
            ThemeModeOption.valueOf(legacyPrefs.getString("theme_mode", base.themeMode.name)!!)
        }.getOrDefault(base.themeMode)
        val legacyAccent = runCatching {
            AccentColorOption.valueOf(legacyPrefs.getString("accent_color", AccentColorOption.ELECTRIC_BLUE.name)!!)
        }.getOrNull()
        val legacyFontScale = runCatching {
            FontScaleOption.valueOf(legacyPrefs.getString("font_scale", base.fontScale.name)!!)
        }.getOrDefault(base.fontScale)
        val legacyReduceAnim = runCatching {
            legacyPrefs.getBoolean("reduce_animations", false)
        }.getOrDefault(false)

        val migrated = base.copy(
            themeMode = legacyMode,
            primaryAccentArgb = legacyAccent?.hex ?: base.primaryAccentArgb,
            fontScale = legacyFontScale,
            animationLevel = if (legacyReduceAnim) AnimationLevel.OFF else base.animationLevel,
            systemReduceMotionOverride = legacyReduceAnim
        )
        save(migrated)
        return migrated
    }

    private fun safeString(key: String, default: String): String {
        return runCatching { prefs.getString(key, default) }.getOrNull()?.takeIf { it.isNotBlank() } ?: default
    }

    private fun safeBoolean(key: String, default: Boolean): Boolean {
        return runCatching { prefs.getBoolean(key, default) }.getOrDefault(default)
    }

    private fun safeOptionalColorArgb(key: String): Long? {
        val storedLong = runCatching {
            if (prefs.contains(key)) prefs.getLong(key, 0L) else null
        }.getOrNull()
        if (storedLong != null && (storedLong ushr 24) in 0x01L..0xFFL) {
            return storedLong
        }
        val storedHex = runCatching { prefs.getString(key, null) }.getOrNull()
        if (!storedHex.isNullOrBlank()) {
            ThemeColorUtils.parseHexColorOrNull(storedHex)?.let { parsed ->
                return (parsed.toArgb().toLong() and 0xFFFFFFFFL)
            }
        }
        return null
    }

    private fun safeColorArgb(key: String, default: Long): Long {
        return safeOptionalColorArgb(key) ?: default
    }

    private fun <T : Enum<T>> safeEnum(key: String, values: List<T>, default: T): T {
        val raw = runCatching { prefs.getString(key, default.name) }.getOrNull() ?: return default
        return values.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: default
    }

    private fun safeFloat(key: String, default: Float, min: Float, max: Float): Float {
        val value = runCatching {
            if (prefs.contains(key)) prefs.getFloat(key, default) else default
        }.getOrDefault(default)
        return if (value.isNaN() || value.isInfinite()) default else value.coerceIn(min, max)
    }

    companion object {
        const val DEFAULT_PREFS_NAME = "zerotrace_theme_prefs_v1"
        private const val LEGACY_CHAT_PREFS_NAME = "connect_chat_prefs"
        const val CURRENT_SCHEMA_VERSION = 1

        private const val KEY_SCHEMA_VERSION = "theme_prefs_version"
        private const val KEY_THEME_ID = "theme_id_v1"
        private const val KEY_THEME_MODE = "theme_mode_v1"
        private const val KEY_ANIMATION_LEVEL = "animation_level_v1"
        private const val KEY_LAYOUT_DENSITY = "layout_density_v1"
        private const val KEY_CUSTOM_ACCENT_ENABLED = "custom_accent_enabled_v1"
        private const val KEY_PRIMARY_ACCENT_ARGB = "primary_accent_argb_v1"
        private const val KEY_SECONDARY_ACCENT_ARGB = "secondary_accent_argb_v1"
        private const val KEY_TERTIARY_ACCENT_ARGB = "tertiary_accent_argb_v1"
        private const val KEY_CUSTOM_GLOW_ENABLED = "custom_glow_enabled_v1"
        private const val KEY_GLOW_COLOR_ARGB = "glow_color_argb_v1"
        private const val KEY_GLOW_INTENSITY = "glow_intensity_v1"
        private const val KEY_BG_ANIM_ENABLED = "background_animation_enabled_v1"
        private const val KEY_BG_EFFECT = "background_effect_v1"
        private const val KEY_BORDER_INTENSITY = "border_intensity_v1"
        private const val KEY_FONT_SCALE = "font_scale_v1"
        private const val KEY_REDUCE_MOTION_OVERRIDE = "reduce_motion_override_v1"
        private const val KEY_HEADER_WAVE_ENABLED = "header_wave_enabled_v1"
        private const val KEY_CHAT_ENTRANCE_ENABLED = "chat_entrance_enabled_v1"
        private const val KEY_ONLINE_PULSE_ENABLED = "online_pulse_enabled_v1"
        private const val KEY_UNREAD_BADGE_ANIM_ENABLED = "unread_badge_anim_enabled_v1"
        private const val KEY_FAB_GLOW_ANIM_ENABLED = "fab_glow_anim_enabled_v1"
        private const val KEY_NAV_TRANSITION_ENABLED = "nav_transition_enabled_v1"
        private const val KEY_CHAT_WALLPAPER_PATH = "chat_wallpaper_path_v1"
        private const val KEY_CHAT_WALLPAPER_DIM = "chat_wallpaper_dim_v1"
        private const val KEY_CUSTOM_MSG_BG_ENABLED = "custom_msg_bg_enabled_v1"
        private const val KEY_CUSTOM_OUTGOING_BUBBLE_ARGB = "custom_outgoing_bubble_argb_v1"
        private const val KEY_CUSTOM_INCOMING_BUBBLE_ARGB = "custom_incoming_bubble_argb_v1"
    }
}
