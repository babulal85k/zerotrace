package com.connect.chat.ui.theme

import com.connect.chat.data.local.FontScaleOption
import com.connect.chat.data.local.ThemeModeOption
import com.connect.chat.data.preferences.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single runtime source of truth for ZeroTrace's universal theme engine.
 * Mutates observable [StateFlow] configuration synchronously without Activity recreation or DB I/O.
 */
class ThemeManager(
    private val preferences: ThemePreferences? = null,
    initialSystemReducedMotion: Boolean = false
) {
    private val _systemReducedMotion = MutableStateFlow(initialSystemReducedMotion)
    val systemReducedMotion: StateFlow<Boolean> = _systemReducedMotion.asStateFlow()

    private val initialCustomization = preferences?.load()
        ?: ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO)

    private val _customization = MutableStateFlow(initialCustomization)
    val customization: StateFlow<ThemeCustomization> = _customization.asStateFlow()

    private val _themeConfig = MutableStateFlow(
        ThemeDefaults.resolveConfig(initialCustomization, initialSystemReducedMotion)
    )
    val themeConfig: StateFlow<ThemeConfig> = _themeConfig.asStateFlow()

    fun updateSystemReducedMotion(reduced: Boolean) {
        if (_systemReducedMotion.value != reduced) {
            _systemReducedMotion.value = reduced
            _themeConfig.value = ThemeDefaults.resolveConfig(_customization.value, reduced)
        }
    }

    fun selectTheme(themeId: ZeroTraceThemeId, preserveIndependentSettings: Boolean = true) {
        updateCustomization { current ->
            if (preserveIndependentSettings) {
                ThemeDefaults.applyThemePresetPreservingIndependentControls(current, themeId)
            } else {
                ThemeDefaults.defaultCustomization(themeId)
            }
        }
    }

    fun setThemeMode(mode: ThemeModeOption) {
        updateCustomization { it.copy(themeMode = mode) }
    }

    fun setAnimationLevel(level: AnimationLevel) {
        updateCustomization {
            it.copy(
                animationLevel = level,
                systemReduceMotionOverride = if (level == AnimationLevel.OFF) it.systemReduceMotionOverride else false
            )
        }
    }

    fun setLayoutDensity(density: LayoutDensity) {
        updateCustomization { it.copy(density = density) }
    }

    fun setCustomAccentEnabled(enabled: Boolean) {
        updateCustomization { it.copy(customAccentEnabled = enabled) }
    }

    fun setCustomPrimaryAccent(argb: Long) {
        updateCustomization { it.copy(customAccentEnabled = true, primaryAccentArgb = argb) }
    }

    fun setCustomSecondaryAccent(argb: Long) {
        updateCustomization { it.copy(customAccentEnabled = true, secondaryAccentArgb = argb) }
    }

    fun setCustomTertiaryAccent(argb: Long) {
        updateCustomization { it.copy(customAccentEnabled = true, tertiaryAccentArgb = argb) }
    }

    fun setCustomMessageBackgroundEnabled(enabled: Boolean) {
        updateCustomization { it.copy(customMessageBackgroundEnabled = enabled) }
    }

    fun setCustomOutgoingBubbleColor(argb: Long?) {
        updateCustomization {
            it.copy(
                customMessageBackgroundEnabled = argb != null || it.customIncomingBubbleArgb != null,
                customOutgoingBubbleArgb = argb
            )
        }
    }

    fun setCustomIncomingBubbleColor(argb: Long?) {
        updateCustomization {
            it.copy(
                customMessageBackgroundEnabled = argb != null || it.customOutgoingBubbleArgb != null,
                customIncomingBubbleArgb = argb
            )
        }
    }

    fun resetMessageBackgroundColors() {
        updateCustomization {
            it.copy(
                customMessageBackgroundEnabled = false,
                customOutgoingBubbleArgb = null,
                customIncomingBubbleArgb = null
            )
        }
    }

    fun setCustomGlowEnabled(enabled: Boolean) {
        updateCustomization { it.copy(customGlowEnabled = enabled) }
    }

    fun setGlowColor(argb: Long) {
        updateCustomization { it.copy(customGlowEnabled = true, glowColorArgb = argb) }
    }

    fun setGlowIntensity(intensity: GlowIntensity) {
        updateCustomization {
            it.copy(
                customGlowEnabled = intensity != GlowIntensity.OFF,
                glowIntensity = intensity
            )
        }
    }

    fun setBackgroundAnimationEnabled(enabled: Boolean) {
        updateCustomization {
            it.copy(
                backgroundAnimationEnabled = enabled,
                backgroundEffect = if (!enabled) {
                    BackgroundEffect.STATIC
                } else if (it.backgroundEffect == BackgroundEffect.STATIC) {
                    BackgroundEffect.ANIMATED_GRADIENT
                } else {
                    it.backgroundEffect
                }
            )
        }
    }

    fun setBackgroundEffect(effect: BackgroundEffect) {
        updateCustomization {
            it.copy(
                backgroundEffect = effect,
                backgroundAnimationEnabled = effect != BackgroundEffect.STATIC
            )
        }
    }

    fun setBorderIntensity(intensity: BorderIntensity) {
        updateCustomization { it.copy(borderIntensity = intensity) }
    }

    fun setFontScale(option: FontScaleOption) {
        updateCustomization { it.copy(fontScale = option) }
    }

    fun setReduceAnimationsOverride(reduced: Boolean) {
        updateCustomization {
            it.copy(
                systemReduceMotionOverride = reduced,
                animationLevel = if (reduced) AnimationLevel.OFF else {
                    if (it.animationLevel == AnimationLevel.OFF) AnimationLevel.PREMIUM else it.animationLevel
                }
            )
        }
    }

    fun setLocalChatWallpaper(path: String?, dimAlpha: Float? = null) {
        val sanitizedPath = path?.trim()?.takeIf { it.isNotEmpty() }
        updateCustomization { current ->
            val nextDim = (dimAlpha ?: current.chatWallpaperDimAlpha).coerceIn(
                ThemeDefaults.MIN_CHAT_WALLPAPER_DIM_ALPHA,
                ThemeDefaults.MAX_CHAT_WALLPAPER_DIM_ALPHA
            )
            current.copy(
                chatWallpaperPath = sanitizedPath,
                chatWallpaperDimAlpha = nextDim
            )
        }
    }

    fun setChatWallpaperDimAlpha(dimAlpha: Float) {
        val clamped = if (dimAlpha.isNaN()) {
            ThemeDefaults.DEFAULT_CHAT_WALLPAPER_DIM_ALPHA
        } else {
            dimAlpha.coerceIn(
                ThemeDefaults.MIN_CHAT_WALLPAPER_DIM_ALPHA,
                ThemeDefaults.MAX_CHAT_WALLPAPER_DIM_ALPHA
            )
        }
        updateCustomization { it.copy(chatWallpaperDimAlpha = clamped) }
    }

    fun clearLocalChatWallpaper() {
        updateCustomization {
            it.copy(
                chatWallpaperPath = null,
                chatWallpaperDimAlpha = ThemeDefaults.DEFAULT_CHAT_WALLPAPER_DIM_ALPHA
            )
        }
    }

    fun setPhase10MotionControls(
        headerWaveEnabled: Boolean = _customization.value.headerWaveEnabled,
        chatEntranceEnabled: Boolean = _customization.value.chatEntranceAnimationEnabled,
        onlinePulseEnabled: Boolean = _customization.value.onlinePulseEnabled,
        unreadBadgeEnabled: Boolean = _customization.value.unreadBadgeAnimationEnabled,
        fabGlowEnabled: Boolean = _customization.value.fabGlowAnimationEnabled,
        navigationTransitionEnabled: Boolean = _customization.value.navigationTransitionEnabled
    ) {
        updateCustomization {
            it.copy(
                headerWaveEnabled = headerWaveEnabled,
                chatEntranceAnimationEnabled = chatEntranceEnabled,
                onlinePulseEnabled = onlinePulseEnabled,
                unreadBadgeAnimationEnabled = unreadBadgeEnabled,
                fabGlowAnimationEnabled = fabGlowEnabled,
                navigationTransitionEnabled = navigationTransitionEnabled
            )
        }
    }

    fun applyCustomization(next: ThemeCustomization) {
        _customization.value = next
        _themeConfig.value = ThemeDefaults.resolveConfig(next, _systemReducedMotion.value)
        preferences?.save(next)
    }

    fun resetToDefaults() {
        val defaults = preferences?.clearToDefaults()
            ?: ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO)
        _customization.value = defaults
        _themeConfig.value = ThemeDefaults.resolveConfig(defaults, _systemReducedMotion.value)
    }

    fun resetColorsToThemeDefaults() {
        updateCustomization { current ->
            val preset = ThemeDefaults.defaultCustomization(current.themeId)
            current.copy(
                customAccentEnabled = true,
                primaryAccentArgb = preset.primaryAccentArgb,
                secondaryAccentArgb = preset.secondaryAccentArgb,
                tertiaryAccentArgb = preset.tertiaryAccentArgb,
                customGlowEnabled = preset.customGlowEnabled,
                glowColorArgb = preset.glowColorArgb,
                glowIntensity = preset.glowIntensity,
                borderIntensity = preset.borderIntensity,
                customMessageBackgroundEnabled = false,
                customOutgoingBubbleArgb = null,
                customIncomingBubbleArgb = null
            )
        }
    }

    fun reloadFromPreferences() {
        val loaded = preferences?.load() ?: return
        _customization.value = loaded
        _themeConfig.value = ThemeDefaults.resolveConfig(loaded, _systemReducedMotion.value)
    }

    private inline fun updateCustomization(transform: (ThemeCustomization) -> ThemeCustomization) {
        val next = transform(_customization.value)
        applyCustomization(next)
    }
}
