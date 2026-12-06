package com.connect.chat.ui.common

import android.graphics.Bitmap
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceMainBg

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
    val initial = name.trim().take(1).uppercase().ifEmpty { "?" }
    val bgColor = getAvatarColor(seed.ifEmpty { name })
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = photoPath) {
        value = if (!photoPath.isNullOrBlank()) {
            LocalMediaManager.loadPreviewBitmap(context, photoPath, isVideo = false)
        } else {
            null
        }
    }

    val avatarShape = RoundedCornerShape((size.value * 0.34f).coerceAtLeast(10f).dp)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        val ringModifier = if (accentRing || (showOnlineBadge && isOnline)) {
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

        Box(
            modifier = Modifier
                .size(size)
                .clip(avatarShape)
                .then(ringModifier)
                .padding(if (accentRing || (showOnlineBadge && isOnline)) 2.dp else 0.dp)
                .clip(avatarShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(bgColor, bgColor.copy(alpha = 0.72f))
                    )
                ),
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
            Box(
                modifier = Modifier
                    .size(badgeSize)
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .clip(CircleShape)
                    .background(tokens.success)
                    .border(2.dp, if (tokens.isDark) ZeroTraceMainBg else tokens.surface, CircleShape)
            )
        }
    }
}
