package com.connect.chat.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig

@Composable
fun SkeletonConversationList(
    count: Int = 5,
    modifier: Modifier = Modifier
) {
    val themeConfig = LocalThemeConfig.current
    val tokens = themeConfig.colors
    val dims = themeConfig.dimensions
    val shapes = themeConfig.shapes
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val shouldAnimate = lifecycleState.isAtLeast(Lifecycle.State.STARTED) &&
        !themeConfig.animations.isReducedOrOff

    val shimmerOffsetState: State<Float>? = if (!shouldAnimate) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "skeletonShimmer")
        transition.animateFloat(
            initialValue = -300f,
            targetValue = 900f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerX"
        )
    }

    val shimmerModifier = Modifier.drawWithCache {
        val brush = Brush.linearGradient(
            colors = listOf(
                tokens.elevatedSurface.copy(alpha = 0.5f),
                tokens.primaryAccent.copy(alpha = 0.16f),
                tokens.elevatedSurface.copy(alpha = 0.5f)
            ),
            start = Offset.Zero,
            end = Offset(300f, 200f)
        )
        onDrawBehind {
            val offset = shimmerOffsetState?.value ?: 0f
            drawRect(color = tokens.elevatedSurface.copy(alpha = 0.5f))
            translate(left = offset, top = 0f) {
                drawRect(brush = brush)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dims.cardVerticalSpacing + 3.dp)
    ) {
        repeat(count) {
            GlassCard(
                shape = shapes.cardShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dims.cardHorizontalMargin)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = dims.cardInnerPaddingHorizontal,
                            vertical = dims.cardInnerPaddingVertical
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(dims.chatAvatarSize)
                            .clip(CircleShape)
                            .then(shimmerModifier)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .then(shimmerModifier)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .then(shimmerModifier)
                        )
                    }
                }
            }
        }
    }
}
