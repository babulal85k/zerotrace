package com.connect.chat

import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.connect.chat.data.local.FontScaleOption
import com.connect.chat.data.local.ThemeModeOption
import com.connect.chat.data.preferences.ThemePreferences
import com.connect.chat.ui.theme.AnimationLevel
import com.connect.chat.ui.theme.BackgroundEffect
import com.connect.chat.ui.theme.BorderIntensity
import com.connect.chat.ui.theme.GlowIntensity
import com.connect.chat.ui.theme.LayoutDensity
import com.connect.chat.ui.theme.ThemeAnimations
import com.connect.chat.ui.theme.ThemeColorUtils
import com.connect.chat.ui.theme.ThemeCustomization
import com.connect.chat.ui.theme.ThemeDefaults
import com.connect.chat.ui.theme.ThemeDimensions
import com.connect.chat.ui.theme.ThemeEffects
import com.connect.chat.ui.theme.ThemeManager
import com.connect.chat.ui.theme.ZeroTraceThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeEngineUnitTest {

    private class InMemorySharedPreferences : SharedPreferences {
        val data = linkedMapOf<String, Any?>()
        private val listeners = linkedSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int =
            (data[key] as? Int) ?: defValue

        override fun getLong(key: String?, defValue: Long): Long =
            (data[key] as? Long) ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float =
            (data[key] as? Float) ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = values?.toSet()
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = REMOVE_SENTINEL
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearAll = true
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) {
                    data.clear()
                }
                pending.forEach { (k, v) ->
                    if (v === REMOVE_SENTINEL) {
                        data.remove(k)
                    } else {
                        data[k] = v
                    }
                }
            }
        }

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
            if (listener != null) listeners.add(listener)
        }

        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
            if (listener != null) listeners.remove(listener)
        }

        private companion object {
            val REMOVE_SENTINEL = Any()
        }
    }

    private class FakePrefsContext : ContextWrapper(null) {
        val stores = linkedMapOf<String, InMemorySharedPreferences>()

        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
            val key = name ?: "default"
            return stores.getOrPut(key) { InMemorySharedPreferences() }
        }
    }

    @Test
    fun phase3DefaultConfiguration_andColorPalette_matchSpecification() {
        val manager = ThemeManager()
        val config = manager.themeConfig.value
        val custom = config.customization
        val colors = config.colors

        // Mandatory initial state
        assertEquals(ZeroTraceThemeId.DYNAMIC_PRO, config.themeId)
        assertEquals(AnimationLevel.PREMIUM, custom.animationLevel)
        assertEquals(LayoutDensity.COMPACT, custom.density)
        assertTrue(custom.customAccentEnabled)
        assertTrue(custom.customGlowEnabled)
        assertTrue(custom.backgroundAnimationEnabled)

        // Mandatory Phase 3 default color palette hexes
        assertEquals("#061426", ThemeColorUtils.formatColorHex(colors.background))
        assertEquals("#0B2038", ThemeColorUtils.formatColorHex(colors.surface))
        assertEquals("#102B46", ThemeColorUtils.formatColorHex(colors.surfaceContainer))
        assertEquals("#183B5B", ThemeColorUtils.formatColorHex(colors.elevatedSurface))
        assertEquals("#0878F9", ThemeColorUtils.formatColorHex(colors.primaryAccent))
        assertEquals("#19C8FF", ThemeColorUtils.formatColorHex(colors.secondaryAccent))
        assertEquals("#56A9FF", ThemeColorUtils.formatColorHex(colors.tertiaryAccent))
        assertEquals("#F0F6FF", ThemeColorUtils.formatColorHex(colors.primaryText))
        assertEquals("#9CB2C9", ThemeColorUtils.formatColorHex(colors.secondaryText))
        assertEquals("#294966", ThemeColorUtils.formatColorHex(colors.outline))
        assertEquals("#FF647C", ThemeColorUtils.formatColorHex(colors.error))
        assertEquals("#35D6A0", ThemeColorUtils.formatColorHex(colors.success))

        // Purple is an additional highlight accent, never replacing primary blue
        assertEquals("#7C5CFF", ThemeColorUtils.formatColorHex(colors.headerHighlightAccent))
        assertNotEquals(colors.primaryAccent, colors.headerHighlightAccent)
    }

    @Test
    fun builtInThemeSwitching_preservesIndependentAnimationAndDensity() {
        val manager = ThemeManager()
        manager.setAnimationLevel(AnimationLevel.CINEMATIC)
        manager.setLayoutDensity(LayoutDensity.SPACIOUS)

        // Switch through all 4 built-in themes
        manager.selectTheme(ZeroTraceThemeId.AMOLED, preserveIndependentSettings = true)
        var config = manager.themeConfig.value
        assertEquals(ZeroTraceThemeId.AMOLED, config.themeId)
        assertEquals(Color(0xFF000000), config.colors.background)
        assertEquals(AnimationLevel.CINEMATIC, config.customization.animationLevel)
        assertEquals(LayoutDensity.SPACIOUS, config.customization.density)

        manager.selectTheme(ZeroTraceThemeId.MIDNIGHT, preserveIndependentSettings = true)
        config = manager.themeConfig.value
        assertEquals(ZeroTraceThemeId.MIDNIGHT, config.themeId)
        assertEquals("#070A1D", ThemeColorUtils.formatColorHex(config.colors.background))
        assertEquals("#9B6DFF", ThemeColorUtils.formatColorHex(config.colors.headerHighlightAccent))
        assertEquals(AnimationLevel.CINEMATIC, config.customization.animationLevel)
        assertEquals(LayoutDensity.SPACIOUS, config.customization.density)

        manager.selectTheme(ZeroTraceThemeId.CLASSIC_BLUE, preserveIndependentSettings = true)
        config = manager.themeConfig.value
        assertEquals(ZeroTraceThemeId.CLASSIC_BLUE, config.themeId)
        assertEquals("#061426", ThemeColorUtils.formatColorHex(config.colors.background))
        assertEquals(AnimationLevel.CINEMATIC, config.customization.animationLevel)
        assertEquals(LayoutDensity.SPACIOUS, config.customization.density)
    }

    @Test
    fun animationEngine_levelsReducedMotionAndIndependentMotionChannels() {
        val base = ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO)

        // OFF disables all decorative & continuous animations
        val offAnim = ThemeAnimations.resolve(base.copy(animationLevel = AnimationLevel.OFF), systemReducedMotion = false)
        assertTrue(offAnim.isReducedOrOff)
        assertEquals(0, offAnim.chatEntranceDurationMs)
        assertFalse(offAnim.backgroundGradientAnimated)
        assertFalse(offAnim.headerWaveAnimated)
        assertFalse(offAnim.chatEntranceAnimated)
        assertFalse(offAnim.onlinePulseAnimated)
        assertFalse(offAnim.unreadBadgeAnimated)
        assertFalse(offAnim.fabGlowAnimated)
        assertFalse(offAnim.navigationTransitionAnimated)

        // SUBTLE keeps gentle transition timing, disables continuous loops
        val subtleAnim = ThemeAnimations.resolve(base.copy(animationLevel = AnimationLevel.SUBTLE), systemReducedMotion = false)
        assertFalse(subtleAnim.isReducedOrOff)
        assertTrue(subtleAnim.navigationTransitionMs > 0)
        assertFalse(subtleAnim.onlinePulseAnimated)
        assertFalse(subtleAnim.fabGlowAnimated)

        // CINEMATIC enables richer gradient & wave motion
        val cinematicAnim = ThemeAnimations.resolve(base.copy(animationLevel = AnimationLevel.CINEMATIC), systemReducedMotion = false)
        assertEquals(AnimationLevel.CINEMATIC, cinematicAnim.effectiveLevel)
        assertTrue(cinematicAnim.backgroundGradientAnimated)
        assertTrue(cinematicAnim.headerWaveAnimated)
        assertTrue(cinematicAnim.fabGlowAnimated)
        assertTrue(cinematicAnim.navigationTransitionMs > subtleAnim.navigationTransitionMs)

        // System Reduced Motion overrides PREMIUM/CINEMATIC cleanly and restores when turned off
        val manager = ThemeManager(initialSystemReducedMotion = false)
        manager.setAnimationLevel(AnimationLevel.CINEMATIC)
        assertEquals(AnimationLevel.CINEMATIC, manager.themeConfig.value.animations.effectiveLevel)

        manager.updateSystemReducedMotion(true)
        assertTrue(manager.themeConfig.value.animations.reducedMotionActive)
        assertEquals(AnimationLevel.OFF, manager.themeConfig.value.animations.effectiveLevel)
        assertFalse(manager.themeConfig.value.animations.fabGlowAnimated)

        manager.updateSystemReducedMotion(false)
        assertFalse(manager.themeConfig.value.animations.reducedMotionActive)
        assertEquals(AnimationLevel.CINEMATIC, manager.themeConfig.value.animations.effectiveLevel)

        // Independent Phase 10 motion flags
        manager.setPhase10MotionControls(
            headerWaveEnabled = false,
            chatEntranceEnabled = false,
            onlinePulseEnabled = true,
            unreadBadgeEnabled = false,
            fabGlowEnabled = true,
            navigationTransitionEnabled = false
        )
        val afterChannels = manager.themeConfig.value.animations
        assertFalse(afterChannels.headerWaveAnimated)
        assertFalse(afterChannels.chatEntranceAnimated)
        assertTrue(afterChannels.onlinePulseAnimated)
        assertFalse(afterChannels.unreadBadgeAnimated)
        assertTrue(afterChannels.fabGlowAnimated)
        assertFalse(afterChannels.navigationTransitionAnimated)
    }

    @Test
    fun layoutDensity_scalesDimensionsMonotonically_andPreservesMinTouchTarget() {
        val compact = ThemeDimensions.forDensity(LayoutDensity.COMPACT)
        val balanced = ThemeDimensions.forDensity(LayoutDensity.BALANCED)
        val spacious = ThemeDimensions.forDensity(LayoutDensity.SPACIOUS)

        assertTrue(compact.cardVerticalSpacing < balanced.cardVerticalSpacing)
        assertTrue(balanced.cardVerticalSpacing < spacious.cardVerticalSpacing)

        assertTrue(compact.chatRowPaddingTopBottom < balanced.chatRowPaddingTopBottom)
        assertTrue(balanced.chatRowPaddingTopBottom < spacious.chatRowPaddingTopBottom)

        assertTrue(compact.chatAvatarSize < balanced.chatAvatarSize)
        assertTrue(balanced.chatAvatarSize < spacious.chatAvatarSize)

        assertTrue(compact.bottomNavHeight < balanced.bottomNavHeight)
        assertTrue(balanced.bottomNavHeight < spacious.bottomNavHeight)

        assertTrue(compact.minTouchTarget >= 48.dp)
        assertTrue(balanced.minTouchTarget >= 48.dp)
        assertTrue(spacious.minTouchTarget >= 48.dp)
    }

    @Test
    fun hexColorUtils_validatesInputsAndChecksContrast() {
        val parsed6 = ThemeColorUtils.parseHexColorOrNull("#19C8FF")
        assertNotNull(parsed6)
        assertEquals("#19C8FF", ThemeColorUtils.formatColorHex(parsed6!!))

        val parsedNoHash = ThemeColorUtils.parseHexColorOrNull("0878f9")
        assertNotNull(parsedNoHash)
        assertEquals("#0878F9", ThemeColorUtils.formatColorHex(parsedNoHash!!))

        val parsed8 = ThemeColorUtils.parseHexColorOrNull("#800878F9")
        assertNotNull(parsed8)

        assertNull(ThemeColorUtils.parseHexColorOrNull(""))
        assertNull(ThemeColorUtils.parseHexColorOrNull("#12345"))
        assertNull(ThemeColorUtils.parseHexColorOrNull("#1234567"))
        assertNull(ThemeColorUtils.parseHexColorOrNull("#GGGGGG"))
        assertNull(ThemeColorUtils.parseHexColorOrNull("not-a-hex"))

        val surface = Color(0xFF102B46)
        assertTrue(ThemeColorUtils.hasReadableAccentContrast(Color(0xFF0878F9), surface))
        assertTrue(ThemeColorUtils.hasReadableAccentContrast(Color(0xFF19C8FF), surface))
        assertFalse(ThemeColorUtils.hasReadableAccentContrast(Color(0xFF0B2038), surface))
    }

    @Test
    fun effectsResolution_controlsGlowAndBorderIntensities() {
        val base = ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO)

        val glowOff = ThemeEffects.resolve(base.copy(customGlowEnabled = false, glowIntensity = GlowIntensity.STRONG))
        assertFalse(glowOff.isGlowEnabled)
        assertEquals(0f, glowOff.ambientGlowAlpha, 0.0001f)
        assertEquals(0f, glowOff.componentGlowAlpha, 0.0001f)
        assertEquals(0f, glowOff.fabGlowAlpha, 0.0001f)

        val subtleBorder = ThemeEffects.resolve(base.copy(borderIntensity = BorderIntensity.SUBTLE))
        val mediumBorder = ThemeEffects.resolve(base.copy(borderIntensity = BorderIntensity.MEDIUM))
        val neonBorder = ThemeEffects.resolve(base.copy(borderIntensity = BorderIntensity.NEON))

        assertTrue(subtleBorder.cardBorderWidth < mediumBorder.cardBorderWidth)
        assertTrue(mediumBorder.cardBorderWidth < neonBorder.cardBorderWidth)
        assertTrue(subtleBorder.selectedBorderAlpha < neonBorder.selectedBorderAlpha)
    }

    @Test
    fun themePreferences_persistsRestoresAndHandlesInvalidValues_withoutSecrets() {
        val context = FakePrefsContext()
        val prefs = ThemePreferences(context)
        val manager = ThemeManager(prefs)

        val custom = ThemeCustomization(
            themeId = ZeroTraceThemeId.MIDNIGHT,
            themeMode = ThemeModeOption.DARK,
            animationLevel = AnimationLevel.CINEMATIC,
            density = LayoutDensity.SPACIOUS,
            customAccentEnabled = true,
            primaryAccentArgb = 0xFF19C8FF,
            secondaryAccentArgb = 0xFF56A9FF,
            tertiaryAccentArgb = 0xFFA78BFA,
            customGlowEnabled = true,
            glowColorArgb = 0xFF7C5CFF,
            glowIntensity = GlowIntensity.MEDIUM,
            backgroundAnimationEnabled = true,
            backgroundEffect = BackgroundEffect.ANIMATED_WAVE,
            borderIntensity = BorderIntensity.NEON,
            fontScale = FontScaleOption.LARGE,
            systemReduceMotionOverride = false,
            headerWaveEnabled = false,
            chatEntranceAnimationEnabled = true,
            onlinePulseEnabled = false,
            unreadBadgeAnimationEnabled = true,
            fabGlowAnimationEnabled = false,
            navigationTransitionEnabled = true,
            chatWallpaperPath = "/data/user/0/com.zerotrace.chat/files/theme_wallpapers/chat_wallpaper_test.jpg",
            chatWallpaperDimAlpha = 0.52f
        )

        manager.applyCustomization(custom)

        // Reload with a fresh ThemePreferences & ThemeManager instance
        val reloadedManager = ThemeManager(ThemePreferences(context))
        val restored = reloadedManager.customization.value
        assertEquals(custom, restored)

        // Ensure zero secrets or SQLCipher/Firebase keys exist in ThemePreferences store
        val rawMap = context.stores[ThemePreferences.DEFAULT_PREFS_NAME]!!.data
        assertFalse(rawMap.keys.any {
            it.contains("key", ignoreCase = true) ||
                it.contains("secret", ignoreCase = true) ||
                it.contains("token", ignoreCase = true) ||
                it.contains("pin", ignoreCase = true) ||
                it.contains("password", ignoreCase = true)
        })

        // Corrupt persisted values cleanly fall back without crashing
        rawMap["theme_id_v1"] = "UNKNOWN_CORRUPTED_THEME"
        rawMap["animation_level_v1"] = "INVALID_ANIM"
        rawMap["layout_density_v1"] = "INVALID_DENSITY"
        rawMap["primary_accent_argb_v1"] = "not-a-color"

        val recovered = ThemePreferences(context).load()
        assertEquals(ZeroTraceThemeId.DYNAMIC_PRO, recovered.themeId)
        assertEquals(AnimationLevel.PREMIUM, recovered.animationLevel)
        assertEquals(LayoutDensity.COMPACT, recovered.density)
        assertEquals(ThemeDefaults.DEFAULT_PRIMARY_BLUE_ARGB, recovered.primaryAccentArgb)

        // Reset restores Dynamic Pro defaults
        reloadedManager.resetToDefaults()
        val afterReset = reloadedManager.customization.value
        assertEquals(ZeroTraceThemeId.DYNAMIC_PRO, afterReset.themeId)
        assertEquals(AnimationLevel.PREMIUM, afterReset.animationLevel)
        assertEquals(LayoutDensity.COMPACT, afterReset.density)
        assertEquals(ThemeDefaults.DEFAULT_PRIMARY_BLUE_ARGB, afterReset.primaryAccentArgb)
    }

    @Test
    fun colorConversion_roundTripArgbMatchesHex() {
        val color = Color(0xFF0878F9)
        val argb = color.toArgb().toLong() and 0xFFFFFFFFL
        assertEquals(0xFF0878F9L, argb)
        assertEquals("#0878F9", ThemeColorUtils.formatArgbHex(argb))
    }

    @Test
    fun localChatWallpaper_preservesAcrossThemeSwitchesAndClampsDim() {
        val context = FakePrefsContext()
        val prefs = ThemePreferences(context)
        val manager = ThemeManager(prefs)

        assertNull(manager.customization.value.chatWallpaperPath)
        assertEquals(
            ThemeDefaults.DEFAULT_CHAT_WALLPAPER_DIM_ALPHA,
            manager.customization.value.chatWallpaperDimAlpha,
            0.0001f
        )

        val wallpaperPath = "/tmp/zerotrace/theme_wallpapers/chat_wallpaper_1.jpg"
        manager.setLocalChatWallpaper(wallpaperPath, dimAlpha = 0.45f)
        assertEquals(wallpaperPath, manager.customization.value.chatWallpaperPath)
        assertTrue(manager.customization.value.hasLocalChatWallpaper)
        assertEquals(0.45f, manager.customization.value.chatWallpaperDimAlpha, 0.0001f)

        // Switching theme preset preserves the local chat wallpaper
        manager.selectTheme(ZeroTraceThemeId.AMOLED, preserveIndependentSettings = true)
        assertEquals(ZeroTraceThemeId.AMOLED, manager.customization.value.themeId)
        assertEquals(wallpaperPath, manager.customization.value.chatWallpaperPath)
        assertEquals(0.45f, manager.customization.value.chatWallpaperDimAlpha, 0.0001f)

        // Dimming clamps cleanly within [MIN, MAX] and rejects NaN
        manager.setChatWallpaperDimAlpha(2.0f)
        assertEquals(ThemeDefaults.MAX_CHAT_WALLPAPER_DIM_ALPHA, manager.customization.value.chatWallpaperDimAlpha, 0.0001f)
        manager.setChatWallpaperDimAlpha(-1.0f)
        assertEquals(ThemeDefaults.MIN_CHAT_WALLPAPER_DIM_ALPHA, manager.customization.value.chatWallpaperDimAlpha, 0.0001f)
        manager.setChatWallpaperDimAlpha(Float.NaN)
        assertEquals(ThemeDefaults.DEFAULT_CHAT_WALLPAPER_DIM_ALPHA, manager.customization.value.chatWallpaperDimAlpha, 0.0001f)

        // Clear restores null path & default dim
        manager.clearLocalChatWallpaper()
        assertNull(manager.customization.value.chatWallpaperPath)
        assertFalse(manager.customization.value.hasLocalChatWallpaper)
        assertEquals(ThemeDefaults.DEFAULT_CHAT_WALLPAPER_DIM_ALPHA, manager.customization.value.chatWallpaperDimAlpha, 0.0001f)
    }

    @Test
    fun customMessageBackground_resolvesContrastingTextPersistsAndResets() {
        val context = FakePrefsContext()
        val prefs = ThemePreferences(context)
        val manager = ThemeManager(prefs)

        // Disabled by default
        assertFalse(manager.customization.value.customMessageBackgroundEnabled)
        assertNull(manager.customization.value.customOutgoingBubbleArgb)
        assertNull(manager.customization.value.customIncomingBubbleArgb)
        assertFalse(manager.customization.value.hasCustomMessageBackground)

        // Customize bright outgoing bubble (#D6E9FF) and dark incoming bubble (#1E1B42)
        val lightSkyArgb = 0xFFD6E9FFL
        val midnightPlumArgb = 0xFF1E1B42L
        manager.setCustomOutgoingBubbleColor(lightSkyArgb)
        manager.setCustomIncomingBubbleColor(midnightPlumArgb)

        var config = manager.themeConfig.value
        assertTrue(config.customization.customMessageBackgroundEnabled)
        assertTrue(config.customization.hasCustomMessageBackground)
        assertEquals(Color(lightSkyArgb), config.colors.outgoingBubbleStart)
        assertEquals(Color(midnightPlumArgb), config.colors.incomingBubble)

        // Contrast-aware ink colors: dark ink on bright bubble, light ink on dark bubble
        assertEquals(Color(0xFF0A1A2E), config.colors.onOutgoingBubble)
        assertEquals(Color(0xFFF0F6FF), config.colors.onIncomingBubble)

        // Contrast helper rejects a bubble color that blends with dark chat background (#061426)
        assertFalse(ThemeColorUtils.hasReadableBubbleContrast(Color(0xFF071628), Color(0xFF061426)))
        assertTrue(ThemeColorUtils.hasReadableBubbleContrast(Color(lightSkyArgb), Color(0xFF061426)))

        // Switching built-in theme preserves custom message bubble colors
        manager.selectTheme(ZeroTraceThemeId.AMOLED, preserveIndependentSettings = true)
        config = manager.themeConfig.value
        assertEquals(ZeroTraceThemeId.AMOLED, config.themeId)
        assertTrue(config.customization.customMessageBackgroundEnabled)
        assertEquals(Color(lightSkyArgb), config.colors.outgoingBubbleStart)
        assertEquals(Color(midnightPlumArgb), config.colors.incomingBubble)

        // Persistence across ThemePreferences + ThemeManager reload
        val reloadedManager = ThemeManager(ThemePreferences(context))
        assertEquals(lightSkyArgb, reloadedManager.customization.value.customOutgoingBubbleArgb)
        assertEquals(midnightPlumArgb, reloadedManager.customization.value.customIncomingBubbleArgb)
        assertTrue(reloadedManager.customization.value.customMessageBackgroundEnabled)

        // Toggling customMessageBackgroundEnabled off restores preset bubbles without losing saved colors
        reloadedManager.setCustomMessageBackgroundEnabled(false)
        assertFalse(reloadedManager.customization.value.customMessageBackgroundEnabled)
        assertNotEquals(Color(lightSkyArgb), reloadedManager.themeConfig.value.colors.outgoingBubbleStart)
        assertEquals(lightSkyArgb, reloadedManager.customization.value.customOutgoingBubbleArgb)

        // Reset message background colors clears overrides
        reloadedManager.resetMessageBackgroundColors()
        assertFalse(reloadedManager.customization.value.customMessageBackgroundEnabled)
        assertNull(reloadedManager.customization.value.customOutgoingBubbleArgb)
        assertNull(reloadedManager.customization.value.customIncomingBubbleArgb)

        // Reset colors to theme defaults also clears custom bubble colors
        reloadedManager.setCustomOutgoingBubbleColor(0xFF3F3D9EL)
        assertTrue(reloadedManager.customization.value.customMessageBackgroundEnabled)
        reloadedManager.resetColorsToThemeDefaults()
        assertFalse(reloadedManager.customization.value.customMessageBackgroundEnabled)
        assertNull(reloadedManager.customization.value.customOutgoingBubbleArgb)
        assertNull(reloadedManager.customization.value.customIncomingBubbleArgb)
    }
}
