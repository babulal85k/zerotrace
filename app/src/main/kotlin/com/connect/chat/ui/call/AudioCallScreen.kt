package com.connect.chat.ui.call

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.connect.chat.ConnectApp
import com.connect.chat.data.webrtc.CallState
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import java.util.Locale

@Composable
fun AudioCallScreen(
    contactId: String,
    contactName: String,
    onCallEnded: () -> Unit,
    onMinimize: () -> Unit = {},
    onEnterPip: (() -> Unit)? = null,
    isInPipMode: Boolean = false
) {
    val context = LocalContext.current
    val themeConfig = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val app = ConnectApp.instance
    val callManager = app.callManager
    val callSession by callManager.currentCall.collectAsStateWithLifecycle()
    val contactAvatarPhotos by app.firebaseRelay.contactAvatarPhotos.collectAsStateWithLifecycle()

    BackHandler(enabled = !isInPipMode) {
        onMinimize()
    }

    var hasMicPermission by remember {
        mutableStateOf(PermissionUtils.hasMicPermission(context))
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMicPermission = results.values.all { it }
        if (hasMicPermission) {
            callManager.retryMediaTracksIfPermitted()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasMicPermission) {
            micLauncher.launch(PermissionUtils.audioCallPermissions())
        } else {
            callManager.retryMediaTracksIfPermitted()
        }
    }

    var hasEnded by remember { mutableStateOf(false) }

    LaunchedEffect(callSession?.callState) {
        if (!hasEnded && (callSession == null || callSession?.callState == CallState.ENDED)) {
            hasEnded = true
            onCallEnded()
        }
    }

    val session = callSession
    if (isInPipMode && session != null && session.callState != CallState.ENDED) {
        CallPipView(
            session = session,
            remoteVideoTrack = null,
            localVideoTrack = null,
            eglContext = callManager.eglBase.eglBaseContext,
            contactAvatarPhoto = contactAvatarPhotos[contactId]
        )
        return
    }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val shouldAnimatePulse = lifecycleState.isAtLeast(Lifecycle.State.STARTED) &&
        !themeConfig.animations.isReducedOrOff &&
        themeConfig.animations.onlinePulseAnimated

    val (waveScale1State, waveScale2State) = if (shouldAnimatePulse) {
        val infiniteTransition = rememberInfiniteTransition(label = "audioPulse")
        val s1 = infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wave1"
        )
        val s2 = infiniteTransition.animateFloat(
            initialValue = 1.1f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wave2"
        )
        s1 to s2
    } else {
        null to null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        themeConfig.colors.surface,
                        themeConfig.colors.background
                    )
                )
            )
    ) {
        // Top Controls & Security badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 48.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onMinimize,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.4f))
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Minimize call",
                    tint = Color.White
                )
            }

            Surface(
                color = Color.Black.copy(alpha = 0.4f),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = tokens.secondaryAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Realtime Audio • WebRTC",
                        fontSize = 12.sp,
                        color = Color.White
                    )
                }
            }

            if (onEnterPip != null) {
                IconButton(
                    onClick = onEnterPip,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.4f))
                ) {
                    Icon(
                        imageVector = Icons.Default.PictureInPictureAlt,
                        contentDescription = "Floating window",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(40.dp))
            }
        }

        // Center Content: Concentric Pulsing Audio Waves & Avatar
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (session?.callState == CallState.CONNECTED) {
                    // Outer wave
                    Box(
                        modifier = Modifier
                            .size(130.dp)
                            .graphicsLayer {
                                val s = waveScale2State?.value ?: 1.24f
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape)
                            .background(tokens.primaryAccent.copy(alpha = 0.12f))
                    )
                    // Inner wave
                    Box(
                        modifier = Modifier
                            .size(130.dp)
                            .graphicsLayer {
                                val s = waveScale1State?.value ?: 1.08f
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape)
                            .background(tokens.secondaryAccent.copy(alpha = 0.22f))
                    )
                }

                AvatarView(
                    name = contactName,
                    seed = contactId,
                    size = 130.dp,
                    isOnline = true,
                    showOnlineBadge = false,
                    photoPath = contactAvatarPhotos[contactId]
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = contactName,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(8.dp))

            val statusText = when (session?.callState) {
                CallState.DIALING -> "Dialing via Firebase transit..."
                CallState.RINGING -> "Ringing..."
                CallState.CONNECTED -> {
                    val duration = session.durationSeconds
                    val mins = duration / 60
                    val secs = duration % 60
                    String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
                }
                CallState.ENDED, null -> "Call Ended"
                CallState.IDLE -> "Connecting..."
            }

            Text(
                text = statusText,
                fontSize = 16.sp,
                color = if (session?.callState == CallState.CONNECTED) tokens.secondaryAccent else Color.LightGray
            )
        }

        // Bottom Controls
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 50.dp, start = 32.dp, end = 32.dp),
            color = tokens.secondaryBg,
            shape = RoundedCornerShape(36.dp),
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Speakerphone Toggle
                val isSpeakerOn = session?.isSpeakerOn ?: true
                IconButton(
                    onClick = { callManager.toggleSpeaker() },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (isSpeakerOn) tokens.elevatedSurface else Color.White)
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "Speaker",
                        tint = if (isSpeakerOn) Color.White else Color.Black
                    )
                }

                // End Call (Hang up)
                IconButton(
                    onClick = { callManager.endCall() },
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(tokens.error)
                ) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "End Call",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                // Mute Mic Toggle
                val isMuted = session?.isMuted ?: false
                IconButton(
                    onClick = { callManager.toggleMute() },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (isMuted) Color.White else themeConfig.colors.elevatedSurface)
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Mute",
                        tint = if (isMuted) Color.Black else Color.White
                    )
                }
            }
        }
    }
}
