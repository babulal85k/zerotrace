package com.connect.chat.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.connect.chat.ui.theme.LocalThemeConfig

@Composable
fun ZeroTraceFab(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = LocalThemeConfig.current
    val colors = config.colors
    val dims = config.dimensions
    val shapes = config.shapes
    val effects = config.effects
    val animations = config.animations
    val reduceMotion = animations.isReducedOrOff
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isVisible = lifecycleState.isAtLeast(Lifecycle.State.STARTED)

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scaleState = animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) animations.buttonPressScale else 1f,
        animationSpec = if (reduceMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "fabScale"
    )

    val elevation by animateDpAsState(
        targetValue = if (isPressed) 4.dp else effects.elevatedCardElevation,
        animationSpec = tween(if (reduceMotion) 0 else 120),
        label = "fabElevation"
    )

    val pulseMultiplierState: State<Float>? = if (isVisible && animations.fabGlowAnimated && effects.fabGlowAlpha > 0f) {
        val transition = rememberInfiniteTransition(label = "fabGlowPulse")
        transition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.18f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "fabGlowFactor"
        )
    } else {
        null
    }

    val baseGlowAlpha = effects.fabGlowAlpha

    Surface(
        shape = shapes.fabShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
        shadowElevation = elevation,
        modifier = modifier
            .size(dims.fabSize)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .drawWithCache {
                if (baseGlowAlpha <= 0.001f) {
                    onDrawBehind {}
                } else {
                    val radius = (size.maxDimension * 1.2f).coerceAtLeast(1f)
                    val centerOffset = Offset(size.width * 0.5f, size.height * 0.5f)
                    val brush = Brush.radialGradient(
                        colors = listOf(colors.glowColor, Color.Transparent),
                        center = centerOffset,
                        radius = radius
                    )
                    onDrawBehind {
                        val mult = pulseMultiplierState?.value ?: 1f
                        val resolvedAlpha = (baseGlowAlpha * mult).coerceIn(0f, 0.45f)
                        if (resolvedAlpha > 0.001f) {
                            drawCircle(
                                brush = brush,
                                radius = radius,
                                center = centerOffset,
                                alpha = resolvedAlpha
                            )
                        }
                    }
                }
            }
            .semantics { this.contentDescription = contentDescription }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shapes.fabShape)
                .background(config.gradients.accentBrush)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = colors.onAccent),
                    role = Role.Button,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            val animMs = if (reduceMotion) 0 else animations.navigationTransitionMs.coerceAtLeast(120)
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (scaleIn(initialScale = 0.78f, animationSpec = tween(animMs)) + fadeIn(tween(animMs))) togetherWith
                        (scaleOut(targetScale = 0.78f, animationSpec = tween(animMs / 2)) + fadeOut(tween(animMs / 2)))
                },
                label = "fabIconTransition"
            ) { targetIcon ->
                Icon(
                    imageVector = targetIcon,
                    contentDescription = contentDescription,
                    tint = colors.onAccent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
