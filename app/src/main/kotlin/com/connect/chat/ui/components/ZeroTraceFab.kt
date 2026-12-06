package com.connect.chat.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.connect.chat.ui.theme.LocalReduceMotion
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.blueGlow

@Composable
fun ZeroTraceFab(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.92f else 1f,
        animationSpec = if (reduceMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "fabScale"
    )

    val elevation by animateDpAsState(
        targetValue = if (isPressed) 4.dp else 10.dp,
        animationSpec = tween(if (reduceMotion) 0 else 120),
        label = "fabElevation"
    )

    val shape = RoundedCornerShape(19.dp)

    Surface(
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
        shadowElevation = elevation,
        modifier = modifier
            .size(56.dp)
            .scale(scale)
            .blueGlow(tokens.primaryAccent, alpha = 0.28f, radiusScale = 1.2f)
            .semantics { this.contentDescription = contentDescription }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(tokens.accentGradient)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = tokens.onAccent),
                    role = Role.Button,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            val animMs = if (reduceMotion) 0 else 180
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
                    tint = tokens.onAccent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
