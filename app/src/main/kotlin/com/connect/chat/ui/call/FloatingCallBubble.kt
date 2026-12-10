package com.connect.chat.ui.call

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.webrtc.CallSession
import com.connect.chat.data.webrtc.CallState
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import org.webrtc.EglBase
import org.webrtc.VideoTrack
import java.util.Locale
import kotlin.math.roundToInt

fun formatCallDuration(session: CallSession): String {
    return when (session.callState) {
        CallState.DIALING -> "Calling..."
        CallState.RINGING -> "Ringing..."
        CallState.CONNECTED -> {
            val mins = session.durationSeconds / 60
            val secs = session.durationSeconds % 60
            String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
        }
        CallState.IDLE -> "Connecting..."
        CallState.ENDED -> "Ended"
    }
}

@Composable
fun FloatingCallBubble(
    session: CallSession,
    remoteVideoTrack: VideoTrack?,
    localVideoTrack: VideoTrack?,
    eglContext: EglBase.Context,
    contactAvatarPhoto: String?,
    onExpandCall: () -> Unit,
    onToggleMute: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeConfig = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val density = LocalDensity.current
    val isVideo = session.callType == CallType.VIDEO

    val bubbleWidthDp = if (isVideo) 136.dp else 244.dp
    val bubbleHeightDp = if (isVideo) 194.dp else 70.dp

    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val bubbleWidthPx = with(density) { bubbleWidthDp.toPx() }
        val bubbleHeightPx = with(density) { bubbleHeightDp.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }

        val minX = marginPx
        val maxX = (maxWidthPx - bubbleWidthPx - marginPx).coerceAtLeast(minX)
        val minY = statusBarTopPx + marginPx
        val maxY = (maxHeightPx - bubbleHeightPx - navBarBottomPx - marginPx).coerceAtLeast(minY)

        var hasInitializedPosition by remember { mutableStateOf(false) }
        var offsetX by remember { mutableFloatStateOf(maxX) }
        var offsetY by remember { mutableFloatStateOf(minY + with(density) { 56.dp.toPx() }) }

        LaunchedEffect(maxX, maxY, minX, minY, isVideo) {
            if (!hasInitializedPosition) {
                offsetX = maxX
                offsetY = (minY + with(density) { 56.dp.toPx() }).coerceIn(minY, maxY)
                hasInitializedPosition = true
            } else {
                offsetX = offsetX.coerceIn(minX, maxX)
                offsetY = offsetY.coerceIn(minY, maxY)
            }
        }

        val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val shouldAnimateDot = lifecycleState.isAtLeast(Lifecycle.State.STARTED) &&
            !themeConfig.animations.isReducedOrOff &&
            themeConfig.animations.onlinePulseAnimated

        val dotAlpha = if (shouldAnimateDot) {
            val infiniteTransition = rememberInfiniteTransition(label = "bubblePulse")
            val value by infiniteTransition.animateFloat(
                initialValue = 0.45f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dotAlpha"
            )
            value
        } else {
            1f
        }

        val dragModifier = Modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .size(width = bubbleWidthDp, height = bubbleHeightDp)
            .pointerInput(minX, maxX, minY, maxY) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX = (offsetX + dragAmount.x).coerceIn(minX, maxX)
                    offsetY = (offsetY + dragAmount.y).coerceIn(minY, maxY)
                }
            }

        if (isVideo) {
            Surface(
                modifier = dragModifier
                    .border(
                        width = 1.5.dp,
                        color = tokens.secondaryAccent.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onExpandCall),
                shape = RoundedCornerShape(20.dp),
                color = themeConfig.colors.surface,
                shadowElevation = 14.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        remoteVideoTrack != null -> {
                            WebRtcVideoRenderer(
                                videoTrack = remoteVideoTrack,
                                eglContext = eglContext,
                                isMirror = false,
                                isOverlay = true,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        session.isVideoEnabled && localVideoTrack != null -> {
                            WebRtcVideoRenderer(
                                videoTrack = localVideoTrack,
                                eglContext = eglContext,
                                isMirror = session.isFrontCamera,
                                isOverlay = true,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(themeConfig.colors.surfaceContainer, themeConfig.colors.background)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                AvatarView(
                                    name = session.contactName,
                                    seed = session.contactId,
                                    size = 56.dp,
                                    isOnline = true,
                                    showOnlineBadge = false,
                                    photoPath = contactAvatarPhoto
                                )
                            }
                        }
                    }

                    // Top live timer pill
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp, start = 6.dp, end = 6.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (session.callState == CallState.CONNECTED) {
                                            tokens.success.copy(alpha = dotAlpha)
                                        } else {
                                            tokens.primaryAccent.copy(alpha = dotAlpha)
                                        }
                                    )
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = formatCallDuration(session),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    // Bottom controls
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(6.dp),
                        color = themeConfig.colors.surface.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (session.isMuted) Color.White else themeConfig.colors.elevatedSurface)
                            ) {
                                Icon(
                                    imageVector = if (session.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                    contentDescription = if (session.isMuted) "Unmute" else "Mute",
                                    tint = if (session.isMuted) Color.Black else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            IconButton(
                                onClick = onEndCall,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(tokens.error)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CallEnd,
                                    contentDescription = "End Call",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Surface(
                modifier = dragModifier
                    .border(
                        width = 1.5.dp,
                        color = tokens.primaryAccent.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(35.dp)
                    )
                    .clip(RoundedCornerShape(35.dp))
                    .clickable(onClick = onExpandCall),
                shape = RoundedCornerShape(35.dp),
                color = themeConfig.colors.surface.copy(alpha = 0.96f),
                shadowElevation = 14.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarView(
                        name = session.contactName,
                        seed = session.contactId,
                        size = 44.dp,
                        isOnline = true,
                        showOnlineBadge = false,
                        photoPath = contactAvatarPhoto
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = session.contactName,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (session.callState == CallState.CONNECTED) {
                                            tokens.success.copy(alpha = dotAlpha)
                                        } else {
                                            tokens.primaryAccent.copy(alpha = dotAlpha)
                                        }
                                    )
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = formatCallDuration(session),
                                color = if (session.callState == CallState.CONNECTED) {
                                    tokens.secondaryAccent
                                } else {
                                    Color.LightGray
                                },
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (session.isMuted) Color.White else themeConfig.colors.elevatedSurface)
                    ) {
                        Icon(
                            imageVector = if (session.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (session.isMuted) "Unmute" else "Mute",
                            tint = if (session.isMuted) Color.Black else Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    IconButton(
                        onClick = onEndCall,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(tokens.error)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = "End Call",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CallPipView(
    session: CallSession,
    remoteVideoTrack: VideoTrack?,
    localVideoTrack: VideoTrack?,
    eglContext: EglBase.Context,
    contactAvatarPhoto: String?,
    modifier: Modifier = Modifier
) {
    val themeConfig = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(themeConfig.colors.background)
    ) {
        if (session.callType == CallType.VIDEO && remoteVideoTrack != null) {
            WebRtcVideoRenderer(
                videoTrack = remoteVideoTrack,
                eglContext = eglContext,
                isMirror = false,
                isOverlay = false,
                modifier = Modifier.fillMaxSize()
            )
        } else if (session.callType == CallType.VIDEO && session.isVideoEnabled && localVideoTrack != null) {
            WebRtcVideoRenderer(
                videoTrack = localVideoTrack,
                eglContext = eglContext,
                isMirror = session.isFrontCamera,
                isOverlay = false,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(themeConfig.colors.surfaceContainer, themeConfig.colors.background)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(12.dp)
                ) {
                    AvatarView(
                        name = session.contactName,
                        seed = session.contactId,
                        size = 56.dp,
                        isOnline = true,
                        showOnlineBadge = false,
                        photoPath = contactAvatarPhoto
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = session.contactName,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Compact timer overlay
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                text = formatCallDuration(session),
                color = if (session.callState == CallState.CONNECTED) tokens.secondaryAccent else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        if (session.isMuted) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                color = tokens.error.copy(alpha = 0.9f),
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Default.MicOff,
                    contentDescription = "Muted",
                    tint = Color.White,
                    modifier = Modifier
                        .padding(5.dp)
                        .size(14.dp)
                )
            }
        }
    }
}
