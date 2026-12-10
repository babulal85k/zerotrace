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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
fun VideoCallScreen(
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
    val localVideoTrack by callManager.localVideoTrackFlow.collectAsStateWithLifecycle()
    val remoteVideoTrack by callManager.remoteVideoTrackFlow.collectAsStateWithLifecycle()

    BackHandler(enabled = !isInPipMode) {
        onMinimize()
    }

    var hasPermissions by remember {
        mutableStateOf(PermissionUtils.hasVideoCallPermissions(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasPermissions = results.values.all { it }
        if (hasPermissions) {
            callManager.retryMediaTracksIfPermitted()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermissions) {
            permissionLauncher.launch(PermissionUtils.videoCallPermissions())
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
            remoteVideoTrack = remoteVideoTrack,
            localVideoTrack = localVideoTrack,
            eglContext = callManager.eglBase.eglBaseContext,
            contactAvatarPhoto = contactAvatarPhotos[contactId]
        )
        return
    }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val shouldAnimatePulse = lifecycleState.isAtLeast(Lifecycle.State.STARTED) &&
        !themeConfig.animations.isReducedOrOff &&
        themeConfig.animations.onlinePulseAnimated

    val pulseScaleState: State<Float>? = if (shouldAnimatePulse) {
        val infiniteTransition = rememberInfiniteTransition(label = "pulse")
        infiniteTransition.animateFloat(
            initialValue = 0.95f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseScale"
        )
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(themeConfig.colors.background)
    ) {
        // Remote Video Stream or Fallback Backdrop
        if (remoteVideoTrack != null) {
            WebRtcVideoRenderer(
                videoTrack = remoteVideoTrack!!,
                eglContext = callManager.eglBase.eglBaseContext,
                isMirror = false,
                isOverlay = false,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    themeConfig.colors.surfaceContainer,
                                    themeConfig.colors.background
                                )
                            )
                        )
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(140.dp)
                                .graphicsLayer {
                                    val s = pulseScaleState?.value ?: 1f
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(CircleShape)
                                .background(tokens.primaryAccent.copy(alpha = 0.16f))
                        )
                        AvatarView(
                            name = contactName,
                            seed = contactId,
                            size = 110.dp,
                            isOnline = true,
                            showOnlineBadge = false,
                            photoPath = contactAvatarPhotos[contactId]
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = contactName,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    val statusText = when (session?.callState) {
                        CallState.DIALING -> "Connecting via WebRTC & Firebase..."
                        CallState.RINGING -> "Ringing..."
                        CallState.CONNECTED -> {
                            val duration = session.durationSeconds
                            val mins = duration / 60
                            val secs = duration % 60
                            String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
                        }
                        CallState.ENDED, null -> "Call Ended"
                        CallState.IDLE -> "Initializing..."
                    }

                    Text(
                        text = statusText,
                        fontSize = 16.sp,
                        color = if (session?.callState == CallState.CONNECTED) tokens.secondaryAccent else Color.LightGray
                    )
                }
            }
        }

        // Local Camera PiP (Picture-in-Picture) Preview
        Card(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 20.dp)
                .size(width = 110.dp, height = 150.dp)
                .border(2.dp, tokens.secondaryAccent.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = tokens.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (session?.isVideoEnabled == true && localVideoTrack != null) {
                    WebRtcVideoRenderer(
                        videoTrack = localVideoTrack!!,
                        eglContext = callManager.eglBase.eglBaseContext,
                        isMirror = session.isFrontCamera,
                        isOverlay = true,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (session?.isVideoEnabled == true) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        AvatarView(name = "You", seed = "me", size = 48.dp, showOnlineBadge = false)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (hasPermissions) "Your Camera" else "No Camera Perm",
                            fontSize = 10.sp,
                            color = Color.White
                        )
                    }
                } else {
                    Icon(
                        Icons.Default.VideocamOff,
                        contentDescription = "Camera off",
                        tint = Color.Gray,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }

        // Top Status Header & Minimize/PiP Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 48.dp, start = 16.dp, end = 140.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onMinimize,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Minimize call",
                        tint = Color.White
                    )
                }

                if (onEnterPip != null) {
                    IconButton(
                        onClick = onEnterPip,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureInPictureAlt,
                            contentDescription = "Pop out PiP",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                color = Color.Black.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
                        text = if (session?.callState == CallState.CONNECTED) {
                            val d = session.durationSeconds
                            String.format(Locale.getDefault(), "WebRTC • %02d:%02d", d / 60, d % 60)
                        } else {
                            "WebRTC P2P • Direct Media"
                        },
                        fontSize = 11.sp,
                        color = Color.White
                    )
                }
            }

            if (!hasPermissions) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = tokens.error.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.clickable {
                        permissionLauncher.launch(PermissionUtils.videoCallPermissions())
                    }
                ) {
                    Text(
                        text = "Camera/Mic permission needed • Tap to allow",
                        fontSize = 11.sp,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Bottom Controls Pill Bar
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 40.dp, start = 24.dp, end = 24.dp),
            color = themeConfig.colors.surface.copy(alpha = 0.95f),
            shape = RoundedCornerShape(32.dp),
            shadowElevation = 12.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Toggle Mic
                val isMuted = session?.isMuted ?: false
                IconButton(
                    onClick = { callManager.toggleMute() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isMuted) Color.White else themeConfig.colors.elevatedSurface)
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "Mute",
                        tint = if (isMuted) Color.Black else Color.White
                    )
                }

                // Toggle Video
                val isVideoEnabled = session?.isVideoEnabled ?: true
                IconButton(
                    onClick = { callManager.toggleVideo() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isVideoEnabled) themeConfig.colors.elevatedSurface else Color.White)
                ) {
                    Icon(
                        imageVector = if (isVideoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        contentDescription = "Video",
                        tint = if (isVideoEnabled) Color.White else Color.Black
                    )
                }

                // Switch Camera
                IconButton(
                    onClick = { callManager.switchCamera() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(themeConfig.colors.elevatedSurface)
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Switch Camera",
                        tint = Color.White
                    )
                }

                // Speaker
                val isSpeakerOn = session?.isSpeakerOn ?: true
                IconButton(
                    onClick = { callManager.toggleSpeaker() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isSpeakerOn) themeConfig.colors.elevatedSurface else Color.White)
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "Speaker",
                        tint = if (isSpeakerOn) Color.White else Color.Black
                    )
                }

                // End Call
                IconButton(
                    onClick = { callManager.endCall() },
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(tokens.error)
                ) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "End Call",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}
