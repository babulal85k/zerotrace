package com.connect.chat.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable

@Immutable
data class ThemeAnimations(
    val requestedLevel: AnimationLevel,
    val effectiveLevel: AnimationLevel,
    val reducedMotionActive: Boolean,
    val chatEntranceDurationMs: Int,
    val chatStaggerIntervalMs: Int,
    val maxStaggerItems: Int,
    val buttonPressScale: Float,
    val navigationTransitionMs: Int,
    val navigationExitTransitionMs: Int,
    val filterTransitionMs: Int,
    val badgePulseDurationMs: Int,
    val onlinePulseDurationMs: Int,
    val gradientCycleDurationMs: Int,
    val backgroundGradientAnimated: Boolean,
    val headerWaveAnimated: Boolean,
    val chatEntranceAnimated: Boolean,
    val onlinePulseAnimated: Boolean,
    val unreadBadgeAnimated: Boolean,
    val fabGlowAnimated: Boolean,
    val navigationTransitionAnimated: Boolean
) {
    val isReducedOrOff: Boolean
        get() = reducedMotionActive || effectiveLevel == AnimationLevel.OFF

    fun swipeSpringSpec(): SpringSpec<Float> = when (effectiveLevel) {
        AnimationLevel.OFF -> spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)
        AnimationLevel.SUBTLE -> spring(dampingRatio = 0.92f, stiffness = 500f)
        AnimationLevel.PREMIUM -> spring(dampingRatio = 0.78f, stiffness = 420f)
        AnimationLevel.CINEMATIC -> spring(dampingRatio = 0.70f, stiffness = 360f)
    }

    fun entranceDelayForIndex(index: Int): Int {
        if (!chatEntranceAnimated || chatStaggerIntervalMs <= 0) return 0
        return (index.coerceIn(0, maxStaggerItems) * chatStaggerIntervalMs)
    }

    companion object {
        fun resolve(
            customization: ThemeCustomization,
            systemReducedMotion: Boolean
        ): ThemeAnimations {
            val reduced = systemReducedMotion || customization.systemReduceMotionOverride
            val effective = if (reduced) AnimationLevel.OFF else customization.animationLevel

            return when (effective) {
                AnimationLevel.OFF -> ThemeAnimations(
                    requestedLevel = customization.animationLevel,
                    effectiveLevel = AnimationLevel.OFF,
                    reducedMotionActive = reduced,
                    chatEntranceDurationMs = 0,
                    chatStaggerIntervalMs = 0,
                    maxStaggerItems = 0,
                    buttonPressScale = 1.0f,
                    navigationTransitionMs = 0,
                    navigationExitTransitionMs = 0,
                    filterTransitionMs = 0,
                    badgePulseDurationMs = 0,
                    onlinePulseDurationMs = 0,
                    gradientCycleDurationMs = 0,
                    backgroundGradientAnimated = false,
                    headerWaveAnimated = false,
                    chatEntranceAnimated = false,
                    onlinePulseAnimated = false,
                    unreadBadgeAnimated = false,
                    fabGlowAnimated = false,
                    navigationTransitionAnimated = false
                )
                AnimationLevel.SUBTLE -> ThemeAnimations(
                    requestedLevel = customization.animationLevel,
                    effectiveLevel = AnimationLevel.SUBTLE,
                    reducedMotionActive = false,
                    chatEntranceDurationMs = 140,
                    chatStaggerIntervalMs = 0,
                    maxStaggerItems = 0,
                    buttonPressScale = 0.985f,
                    navigationTransitionMs = 140,
                    navigationExitTransitionMs = 110,
                    filterTransitionMs = 130,
                    badgePulseDurationMs = 0,
                    onlinePulseDurationMs = 0,
                    gradientCycleDurationMs = 0,
                    backgroundGradientAnimated = false,
                    headerWaveAnimated = false,
                    chatEntranceAnimated = false,
                    onlinePulseAnimated = false,
                    unreadBadgeAnimated = false,
                    fabGlowAnimated = false,
                    navigationTransitionAnimated = customization.navigationTransitionEnabled
                )
                AnimationLevel.PREMIUM -> ThemeAnimations(
                    requestedLevel = customization.animationLevel,
                    effectiveLevel = AnimationLevel.PREMIUM,
                    reducedMotionActive = false,
                    chatEntranceDurationMs = 220,
                    chatStaggerIntervalMs = 36,
                    maxStaggerItems = 8,
                    buttonPressScale = 0.98f,
                    navigationTransitionMs = 200,
                    navigationExitTransitionMs = 150,
                    filterTransitionMs = 180,
                    badgePulseDurationMs = 2400,
                    onlinePulseDurationMs = 2800,
                    gradientCycleDurationMs = 9500,
                    backgroundGradientAnimated = customization.backgroundAnimationEnabled &&
                        customization.backgroundEffect != BackgroundEffect.STATIC,
                    headerWaveAnimated = customization.headerWaveEnabled &&
                        customization.backgroundAnimationEnabled &&
                        customization.backgroundEffect == BackgroundEffect.ANIMATED_WAVE,
                    chatEntranceAnimated = customization.chatEntranceAnimationEnabled,
                    onlinePulseAnimated = customization.onlinePulseEnabled,
                    unreadBadgeAnimated = customization.unreadBadgeAnimationEnabled,
                    fabGlowAnimated = customization.fabGlowAnimationEnabled &&
                        customization.customGlowEnabled &&
                        customization.glowIntensity != GlowIntensity.OFF,
                    navigationTransitionAnimated = customization.navigationTransitionEnabled
                )
                AnimationLevel.CINEMATIC -> ThemeAnimations(
                    requestedLevel = customization.animationLevel,
                    effectiveLevel = AnimationLevel.CINEMATIC,
                    reducedMotionActive = false,
                    chatEntranceDurationMs = 260,
                    chatStaggerIntervalMs = 42,
                    maxStaggerItems = 10,
                    buttonPressScale = 0.965f,
                    navigationTransitionMs = 250,
                    navigationExitTransitionMs = 185,
                    filterTransitionMs = 220,
                    badgePulseDurationMs = 1900,
                    onlinePulseDurationMs = 2200,
                    gradientCycleDurationMs = 7000,
                    backgroundGradientAnimated = customization.backgroundAnimationEnabled &&
                        customization.backgroundEffect != BackgroundEffect.STATIC,
                    headerWaveAnimated = customization.headerWaveEnabled &&
                        customization.backgroundAnimationEnabled &&
                        customization.backgroundEffect != BackgroundEffect.STATIC,
                    chatEntranceAnimated = customization.chatEntranceAnimationEnabled,
                    onlinePulseAnimated = customization.onlinePulseEnabled,
                    unreadBadgeAnimated = customization.unreadBadgeAnimationEnabled,
                    fabGlowAnimated = customization.fabGlowAnimationEnabled &&
                        customization.customGlowEnabled &&
                        customization.glowIntensity != GlowIntensity.OFF,
                    navigationTransitionAnimated = customization.navigationTransitionEnabled
                )
            }
        }
    }
}
