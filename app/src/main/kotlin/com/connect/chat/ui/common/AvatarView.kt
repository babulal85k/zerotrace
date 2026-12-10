package com.connect.chat.ui.common

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.ui.theme.LocalThemeAnimations
import com.connect.chat.ui.theme.LocalZeroTraceTokens

val avatarColors = listOf(
    Color(0xFF0878F9),
    Color(0xFF0284C7),
    Color(0xFF0E6BA8),
    Color(0xFF1493C9),
    Color(0xFF1D4ED8),
    Color(0xFF0B5394),
    Color(0xFF2563EB)
)

fun getAvatarColor(seed: String): Color {
    val hash = kotlin.math.abs(seed.hashCode())
    return avatarColors[hash % avatarColors.size]
}

@Composable
fun AvatarView(
    name: String,
    seed: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    showOnlineBadge: Boolean = true,
    photoPath: String? = null,
    accentRing: Boolean = false
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val animations = LocalThemeAnimations.current
    val initial = name.trim().take(1).uppercase().ifEmpty { "?" }
    val bgColor = getAvatarColor(seed.ifEmpty { name })
    val cachedBitmap = remember(photoPath) {
        LocalMediaManager.getCachedPreviewBitmap(photoPath, isVideo = false, maxDimension = 192)
    }
    val bitmap by produceState<Bitmap?>(initialValue = cachedBitmap, key1 = photoPath) {
        value = if (!photoPath.isNullOrBlank()) {
            LocalMediaManager.getCachedPreviewBitmap(photoPath, isVideo = false, maxDimension = 192)
                ?: LocalMediaManager.loadPreviewBitmap(context, photoPath, isVideo = false, maxDimension = 192)
        } else {
            null
        }
    }

    val avatarShape = remember(size) {
        RoundedCornerShape((size.value * 0.34f).coerceAtLeast(10f).dp)
    }
    val shouldPulseOnline = showOnlineBadge && isOnline && animations.onlinePulseAnimated && animations.onlinePulseDurationMs > 0
    val pulseScaleState: State<Float>? = if (shouldPulseOnline) {
        val transition = rememberInfiniteTransition(label = "onlinePulse")
        transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.38f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = animations.onlinePulseDurationMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "onlineDotScale"
        )
    } else {
        null
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        val showRing = accentRing || (showOnlineBadge && isOnline)
        val ringModifier = remember(showRing, tokens.primaryAccent, tokens.secondaryAccent, avatarShape) {
            if (showRing) {
                Modifier.border(
                    width = 1.6.dp,
                    brush = Brush.linearGradient(
                        listOf(tokens.primaryAccent, tokens.secondaryAccent.copy(alpha = 0.72f))
                    ),
                    shape = avatarShape
                )
            } else {
                Modifier.border(1.dp, Color.White.copy(alpha = 0.16f), avatarShape)
            }
        }
        val bgBrush = remember(bgColor) {
            Brush.linearGradient(
                colors = listOf(bgColor, bgColor.copy(alpha = 0.72f))
            )
        }

        Box(
            modifier = Modifier
                .size(size)
                .clip(avatarShape)
                .then(ringModifier)
                .padding(if (showRing) 2.dp else 0.dp)
                .clip(avatarShape)
                .background(bgBrush),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initial,
                    color = Color.White,
                    fontSize = (size.value * 0.40f).sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (showOnlineBadge && isOnline) {
            val badgeSize = (size.value * 0.26f).coerceIn(10f, 16f).dp
            if (pulseScaleState != null) {
                Box(
                    modifier = Modifier
                        .size(badgeSize)
                        .align(Alignment.BottomEnd)
                        .offset(x = 1.dp, y = 1.dp)
                        .graphicsLayer {
                            val s = pulseScaleState.value
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(tokens.success.copy(alpha = 0.34f))
                )
            }
            Box(
                modifier = Modifier
                    .size(badgeSize)
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .clip(CircleShape)
                    .background(tokens.success)
                    .border(2.dp, if (tokens.isDark) tokens.mainBg else tokens.surface, CircleShape)
            )
        }
    }
}
