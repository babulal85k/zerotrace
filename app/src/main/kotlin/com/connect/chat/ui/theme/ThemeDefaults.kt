package com.connect.chat.ui.theme

import androidx.compose.ui.graphics.Color
import com.connect.chat.data.local.FontScaleOption
import com.connect.chat.data.local.ThemeModeOption

object ThemeDefaults {

    // Phase 3 Mandatory Default Color Palette
    const val DEFAULT_BACKGROUND_ARGB: Long = 0xFF061426
    const val DEFAULT_SURFACE_ARGB: Long = 0xFF0B2038
    const val DEFAULT_SURFACE_CONTAINER_ARGB: Long = 0xFF102B46
    const val DEFAULT_ELEVATED_SURFACE_ARGB: Long = 0xFF183B5B
    const val DEFAULT_PRIMARY_BLUE_ARGB: Long = 0xFF0878F9
    const val DEFAULT_SECONDARY_CYAN_ARGB: Long = 0xFF19C8FF
    const val DEFAULT_TERTIARY_BLUE_ARGB: Long = 0xFF56A9FF
    const val DEFAULT_PRIMARY_TEXT_ARGB: Long = 0xFFF0F6FF
    const val DEFAULT_SECONDARY_TEXT_ARGB: Long = 0xFF9CB2C9
    const val DEFAULT_OUTLINE_ARGB: Long = 0xFF294966
    const val DEFAULT_ERROR_ARGB: Long = 0xFFFF647C
    const val DEFAULT_SUCCESS_ARGB: Long = 0xFF35D6A0
    const val DEFAULT_WARNING_ARGB: Long = 0xFFFFBE55

    const val DEFAULT_CHAT_WALLPAPER_DIM_ALPHA: Float = 0.35f
    const val MIN_CHAT_WALLPAPER_DIM_ALPHA: Float = 0.0f
    const val MAX_CHAT_WALLPAPER_DIM_ALPHA: Float = 0.78f

    // Controlled purple highlight (additional accent, never replaces primary blue)
    const val DYNAMIC_PRO_PURPLE_HIGHLIGHT_ARGB: Long = 0xFF7C5CFF
    const val MIDNIGHT_PURPLE_HIGHLIGHT_ARGB: Long = 0xFF9B6DFF

    val accentSwatches: List<Pair<String, Long>> = listOf(
        "Electric Blue" to 0xFF0878F9,
        "Cyber Cyan" to 0xFF19C8FF,
        "Cobalt Sky" to 0xFF56A9FF,
        "Neon Indigo" to 0xFF4F6DFF,
        "Ultraviolet" to 0xFF7C5CFF,
        "Emerald Mint" to 0xFF28D6A5
    )

    val secondarySwatches: List<Pair<String, Long>> = listOf(
        "Cyber Cyan" to 0xFF19C8FF,
        "Sky Tertiary" to 0xFF56A9FF,
        "Violet Pulse" to 0xFFA78BFA,
        "Ice Teal" to 0xFF4DE8D4,
        "Electric Blue" to 0xFF0878F9
    )

    val glowSwatches: List<Pair<String, Long>> = listOf(
        "Electric Blue" to 0xFF0878F9,
        "Cyber Cyan" to 0xFF19C8FF,
        "Controlled Purple" to 0xFF7C5CFF,
        "Sky Blue" to 0xFF56A9FF
    )

    val outgoingBubbleSwatches: List<Pair<String, Long>> = listOf(
        "Ocean Navy" to 0xFF0A3973,
        "Electric Blue" to 0xFF0878F9,
        "Royal Indigo" to 0xFF3F3D9E,
        "Deep Emerald" to 0xFF0E5E4F,
        "Crimson Plum" to 0xFF6B1D4A,
        "Graphite Slate" to 0xFF1F2B3D,
        "Soft Sky" to 0xFFD6E9FF,
        "Mint Frost" to 0xFFC8F7E5
    )

    val incomingBubbleSwatches: List<Pair<String, Long>> = listOf(
        "Steel Navy" to 0xFF102B46,
        "AMOLED Onyx" to 0xFF0C121D,
        "Midnight Plum" to 0xFF1E1B42,
        "Forest Pine" to 0xFF12332E,
        "Warm Charcoal" to 0xFF24262E,
        "Pure White" to 0xFFFFFFFF,
        "Soft Mist" to 0xFFEAF1FB,
        "Warm Sand" to 0xFFF5EFE6
    )

    fun defaultCustomization(themeId: ZeroTraceThemeId = ZeroTraceThemeId.DYNAMIC_PRO): ThemeCustomization {
        return when (themeId) {
            ZeroTraceThemeId.DYNAMIC_PRO -> ThemeCustomization(
                themeId = ZeroTraceThemeId.DYNAMIC_PRO,
                themeMode = ThemeModeOption.DARK,
                animationLevel = AnimationLevel.PREMIUM,
                density = LayoutDensity.COMPACT,
                customAccentEnabled = true,
                primaryAccentArgb = DEFAULT_PRIMARY_BLUE_ARGB,
                secondaryAccentArgb = DEFAULT_SECONDARY_CYAN_ARGB,
                tertiaryAccentArgb = DEFAULT_TERTIARY_BLUE_ARGB,
                customGlowEnabled = true,
                glowColorArgb = DEFAULT_PRIMARY_BLUE_ARGB,
                glowIntensity = GlowIntensity.STRONG,
                backgroundAnimationEnabled = true,
                backgroundEffect = BackgroundEffect.ANIMATED_GRADIENT,
                borderIntensity = BorderIntensity.NEON,
                fontScale = FontScaleOption.DEFAULT
            )
            ZeroTraceThemeId.CLASSIC_BLUE -> ThemeCustomization(
                themeId = ZeroTraceThemeId.CLASSIC_BLUE,
                themeMode = ThemeModeOption.DARK,
                animationLevel = AnimationLevel.SUBTLE,
                density = LayoutDensity.COMPACT,
                customAccentEnabled = true,
                primaryAccentArgb = DEFAULT_PRIMARY_BLUE_ARGB,
                secondaryAccentArgb = DEFAULT_SECONDARY_CYAN_ARGB,
                tertiaryAccentArgb = DEFAULT_TERTIARY_BLUE_ARGB,
                customGlowEnabled = true,
                glowColorArgb = DEFAULT_PRIMARY_BLUE_ARGB,
                glowIntensity = GlowIntensity.SUBTLE,
                backgroundAnimationEnabled = false,
                backgroundEffect = BackgroundEffect.STATIC,
                borderIntensity = BorderIntensity.SUBTLE,
                fontScale = FontScaleOption.DEFAULT
            )
            ZeroTraceThemeId.AMOLED -> ThemeCustomization(
                themeId = ZeroTraceThemeId.AMOLED,
                themeMode = ThemeModeOption.DARK,
                animationLevel = AnimationLevel.SUBTLE,
                density = LayoutDensity.COMPACT,
                customAccentEnabled = true,
                primaryAccentArgb = DEFAULT_PRIMARY_BLUE_ARGB,
                secondaryAccentArgb = DEFAULT_SECONDARY_CYAN_ARGB,
                tertiaryAccentArgb = DEFAULT_TERTIARY_BLUE_ARGB,
                customGlowEnabled = true,
                glowColorArgb = DEFAULT_PRIMARY_BLUE_ARGB,
                glowIntensity = GlowIntensity.SUBTLE,
                backgroundAnimationEnabled = false,
                backgroundEffect = BackgroundEffect.STATIC,
                borderIntensity = BorderIntensity.MEDIUM,
                fontScale = FontScaleOption.DEFAULT
            )
            ZeroTraceThemeId.MIDNIGHT -> ThemeCustomization(
                themeId = ZeroTraceThemeId.MIDNIGHT,
                themeMode = ThemeModeOption.DARK,
                animationLevel = AnimationLevel.PREMIUM,
                density = LayoutDensity.COMPACT,
                customAccentEnabled = true,
                primaryAccentArgb = DEFAULT_PRIMARY_BLUE_ARGB,
                secondaryAccentArgb = DEFAULT_SECONDARY_CYAN_ARGB,
                tertiaryAccentArgb = MIDNIGHT_PURPLE_HIGHLIGHT_ARGB,
                customGlowEnabled = true,
                glowColorArgb = MIDNIGHT_PURPLE_HIGHLIGHT_ARGB,
                glowIntensity = GlowIntensity.MEDIUM,
                backgroundAnimationEnabled = true,
                backgroundEffect = BackgroundEffect.ANIMATED_GRADIENT,
                borderIntensity = BorderIntensity.MEDIUM,
                fontScale = FontScaleOption.DEFAULT
            )
        }
    }

    /**
     * Switches only theme-identity defaults (or all theme visual defaults) while keeping
     * user's independent Animation Level & Layout Density untouched unless explicitly reset.
     */
    fun applyThemePresetPreservingIndependentControls(
        current: ThemeCustomization,
        targetTheme: ZeroTraceThemeId
    ): ThemeCustomization {
        val preset = defaultCustomization(targetTheme)
        return current.copy(
            themeId = targetTheme,
            glowColorArgb = preset.glowColorArgb,
            glowIntensity = preset.glowIntensity,
            backgroundEffect = preset.backgroundEffect,
            borderIntensity = preset.borderIntensity,
            tertiaryAccentArgb = if (targetTheme == ZeroTraceThemeId.MIDNIGHT) {
                MIDNIGHT_PURPLE_HIGHLIGHT_ARGB
            } else {
                DEFAULT_TERTIARY_BLUE_ARGB
            }
        )
    }

    fun presetPalette(
        themeId: ZeroTraceThemeId,
        themeMode: ThemeModeOption = ThemeModeOption.DARK
    ): ZeroTraceThemeColors {
        if (themeMode == ThemeModeOption.LIGHT) {
            return ZeroTraceThemeColors(
                isDark = false,
                background = ZeroTraceLightMainBg,
                surface = ZeroTraceLightSurface,
                surfaceContainer = ZeroTraceLightSecondaryBg,
                elevatedSurface = ZeroTraceLightElevatedSurface,
                primaryAccent = primaryLight,
                secondaryAccent = secondaryLight,
                tertiaryAccent = tertiaryLight,
                headerHighlightAccent = when (themeId) {
                    ZeroTraceThemeId.MIDNIGHT, ZeroTraceThemeId.DYNAMIC_PRO -> Color(0xFF6246EA)
                    else -> secondaryLight
                },
                glowColor = primaryLight,
                primaryText = ZeroTraceLightPrimaryText,
                secondaryText = ZeroTraceLightSecondaryText,
                outline = ZeroTraceLightDivider,
                error = Color(DEFAULT_ERROR_ARGB),
                success = Color(DEFAULT_SUCCESS_ARGB),
                warning = Color(DEFAULT_WARNING_ARGB),
                outgoingBubbleStart = ConnectOutgoingBubbleLight,
                outgoingBubbleEnd = ConnectOutgoingBubbleLight,
                incomingBubble = ConnectIncomingBubbleLight,
                headerTop = ConnectGlassHeaderLight,
                headerBottom = ZeroTraceLightMainBg.copy(alpha = 0.94f),
                navBarBackground = ZeroTraceLightSurface.copy(alpha = 0.96f),
                cardAlpha = 0.94f
            )
        }

        return when (themeId) {
            ZeroTraceThemeId.DYNAMIC_PRO -> ZeroTraceThemeColors(
                isDark = true,
                background = Color(DEFAULT_BACKGROUND_ARGB),
                surface = Color(DEFAULT_SURFACE_ARGB),
                surfaceContainer = Color(DEFAULT_SURFACE_CONTAINER_ARGB),
                elevatedSurface = Color(DEFAULT_ELEVATED_SURFACE_ARGB),
                primaryAccent = Color(DEFAULT_PRIMARY_BLUE_ARGB),
                secondaryAccent = Color(DEFAULT_SECONDARY_CYAN_ARGB),
                tertiaryAccent = Color(DEFAULT_TERTIARY_BLUE_ARGB),
                headerHighlightAccent = Color(DYNAMIC_PRO_PURPLE_HIGHLIGHT_ARGB),
                glowColor = Color(DEFAULT_PRIMARY_BLUE_ARGB),
                primaryText = Color(DEFAULT_PRIMARY_TEXT_ARGB),
                secondaryText = Color(DEFAULT_SECONDARY_TEXT_ARGB),
                outline = Color(DEFAULT_OUTLINE_ARGB),
                error = Color(DEFAULT_ERROR_ARGB),
                success = Color(DEFAULT_SUCCESS_ARGB),
                warning = Color(DEFAULT_WARNING_ARGB),
                outgoingBubbleStart = Color(0xFF0A3973),
                outgoingBubbleEnd = Color(0xFF0E4D99),
                incomingBubble = Color(DEFAULT_SURFACE_CONTAINER_ARGB),
                headerTop = Color(0xFF0B2038).copy(alpha = 0.96f),
                headerBottom = Color(0xFF061426).copy(alpha = 0.90f),
                navBarBackground = Color(0xFF0B2038).copy(alpha = 0.94f),
                cardAlpha = 0.84f
            )
            ZeroTraceThemeId.CLASSIC_BLUE -> ZeroTraceThemeColors(
                isDark = true,
                background = Color(DEFAULT_BACKGROUND_ARGB),
                surface = Color(DEFAULT_SURFACE_ARGB),
                surfaceContainer = Color(DEFAULT_SURFACE_CONTAINER_ARGB),
                elevatedSurface = Color(DEFAULT_ELEVATED_SURFACE_ARGB),
                primaryAccent = Color(DEFAULT_PRIMARY_BLUE_ARGB),
                secondaryAccent = Color(DEFAULT_SECONDARY_CYAN_ARGB),
                tertiaryAccent = Color(DEFAULT_TERTIARY_BLUE_ARGB),
                headerHighlightAccent = Color(DEFAULT_SECONDARY_CYAN_ARGB),
                glowColor = Color(DEFAULT_PRIMARY_BLUE_ARGB),
                primaryText = Color(DEFAULT_PRIMARY_TEXT_ARGB),
                secondaryText = Color(DEFAULT_SECONDARY_TEXT_ARGB),
                outline = Color(DEFAULT_OUTLINE_ARGB),
                error = Color(DEFAULT_ERROR_ARGB),
                success = Color(DEFAULT_SUCCESS_ARGB),
                warning = Color(DEFAULT_WARNING_ARGB),
                outgoingBubbleStart = Color(0xFF0B3A75),
                outgoingBubbleEnd = Color(0xFF0D448A),
                incomingBubble = Color(DEFAULT_SURFACE_CONTAINER_ARGB),
                headerTop = Color(0xFF0B2038).copy(alpha = 0.98f),
                headerBottom = Color(0xFF061426).copy(alpha = 0.94f),
                navBarBackground = Color(0xFF0B2038).copy(alpha = 0.97f),
                cardAlpha = 0.92f
            )
            ZeroTraceThemeId.AMOLED -> ZeroTraceThemeColors(
                isDark = true,
                background = Color(0xFF000000),
                surface = Color(0xFF060A10),
                surfaceContainer = Color(0xFF0C121D),
                elevatedSurface = Color(0xFF131D2D),
                primaryAccent = Color(DEFAULT_PRIMARY_BLUE_ARGB),
                secondaryAccent = Color(DEFAULT_SECONDARY_CYAN_ARGB),
                tertiaryAccent = Color(DEFAULT_TERTIARY_BLUE_ARGB),
                headerHighlightAccent = Color(DEFAULT_PRIMARY_BLUE_ARGB),
                glowColor = Color(DEFAULT_PRIMARY_BLUE_ARGB),
                primaryText = Color(0xFFF5F9FF),
                secondaryText = Color(0xFF8EA4BE),
                outline = Color(0xFF1F2D42),
                error = Color(DEFAULT_ERROR_ARGB),
                success = Color(DEFAULT_SUCCESS_ARGB),
                warning = Color(DEFAULT_WARNING_ARGB),
                outgoingBubbleStart = Color(0xFF072B59),
                outgoingBubbleEnd = Color(0xFF09366E),
                incomingBubble = Color(0xFF0C121D),
                headerTop = Color(0xFF000000).copy(alpha = 0.98f),
                headerBottom = Color(0xFF04070C).copy(alpha = 0.95f),
                navBarBackground = Color(0xFF070B12).copy(alpha = 0.98f),
                cardAlpha = 0.96f
            )
            ZeroTraceThemeId.MIDNIGHT -> ZeroTraceThemeColors(
                isDark = true,
                background = Color(0xFF070A1D),
                surface = Color(0xFF0E1330),
                surfaceContainer = Color(0xFF151B40),
                elevatedSurface = Color(0xFF1E2654),
                primaryAccent = Color(DEFAULT_PRIMARY_BLUE_ARGB),
                secondaryAccent = Color(DEFAULT_SECONDARY_CYAN_ARGB),
                tertiaryAccent = Color(MIDNIGHT_PURPLE_HIGHLIGHT_ARGB),
                headerHighlightAccent = Color(MIDNIGHT_PURPLE_HIGHLIGHT_ARGB),
                glowColor = Color(MIDNIGHT_PURPLE_HIGHLIGHT_ARGB),
                primaryText = Color(0xFFF2F5FF),
                secondaryText = Color(0xFFA7B0D6),
                outline = Color(0xFF333B6B),
                error = Color(DEFAULT_ERROR_ARGB),
                success = Color(DEFAULT_SUCCESS_ARGB),
                warning = Color(DEFAULT_WARNING_ARGB),
                outgoingBubbleStart = Color(0xFF142F6E),
                outgoingBubbleEnd = Color(0xFF263B8A),
                incomingBubble = Color(0xFF151B40),
                headerTop = Color(0xFF0E1330).copy(alpha = 0.97f),
                headerBottom = Color(0xFF070A1D).copy(alpha = 0.92f),
                navBarBackground = Color(0xFF0E1330).copy(alpha = 0.95f),
                cardAlpha = 0.88f
            )
        }
    }

    fun resolveConfig(
        customization: ThemeCustomization,
        systemReducedMotion: Boolean = false
    ): ThemeConfig {
        val colors = ThemeColorUtils.resolveColors(customization)
        val effects = ThemeEffects.resolve(customization)
        val gradients = ThemeGradients.build(colors, effects, customization)
        val dimensions = ThemeDimensions.forDensity(customization.density)
        val shapes = ThemeShapes.forTheme(customization.themeId, customization.density)
        val typography = ThemeTypography.forScale(customization.fontScale)
        val animations = ThemeAnimations.resolve(customization, systemReducedMotion)

        return ThemeConfig(
            themeId = customization.themeId,
            customization = customization,
            colors = colors,
            gradients = gradients,
            dimensions = dimensions,
            shapes = shapes,
            typography = typography,
            effects = effects,
            animations = animations
        )
    }
}
