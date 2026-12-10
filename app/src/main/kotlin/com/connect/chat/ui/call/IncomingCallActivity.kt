package com.connect.chat.ui.call

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.connect.chat.ConnectApp
import com.connect.chat.MainActivity
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.service.ConnectNotificationManager
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.ConnectTheme
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import kotlinx.coroutines.launch

class IncomingCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockscreenWindow()
        enableEdgeToEdge()

        val isGroupCall = intent.getBooleanExtra(ConnectNotificationManager.EXTRA_IS_GROUP_CALL, false)
        val initialCallId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_ID).orEmpty()
        val initialGroupId = intent.getStringExtra(ConnectNotificationManager.EXTRA_GROUP_ID).orEmpty()
        val initialGroupName = intent.getStringExtra(ConnectNotificationManager.EXTRA_GROUP_NAME).orEmpty()
            .ifBlank { "ZeroTrace Group" }
        val initialCallerId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_ID).orEmpty()
        val initialCallerName = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_NAME).orEmpty()
            .ifBlank { "ZeroTrace Caller" }
        val initialCallerHandle = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_HANDLE).orEmpty()
        val initialCallType = if (intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_TYPE) == CallType.VIDEO.name) {
            CallType.VIDEO
        } else {
            CallType.AUDIO
        }

        setContent {
            val app = ConnectApp.instance
            val liveIncoming by app.firebaseRelay.incomingCall.collectAsStateWithLifecycle()
            val liveGroupIncoming by app.firebaseRelay.incomingGroupCall.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            var isClosing by remember { mutableStateOf(false) }

            val callId = if (isGroupCall) liveGroupIncoming?.callId ?: initialCallId else liveIncoming?.callId ?: initialCallId
            val groupId = if (isGroupCall) liveGroupIncoming?.groupId ?: initialGroupId else ""
            val groupName = if (isGroupCall) liveGroupIncoming?.groupName ?: initialGroupName else ""
            val callerId = if (isGroupCall) liveGroupIncoming?.inviterUid ?: initialCallerId else liveIncoming?.callerId ?: initialCallerId
            val callerName = if (isGroupCall) liveGroupIncoming?.inviterName ?: initialCallerName else liveIncoming?.callerName ?: initialCallerName
            val callerHandle = if (isGroupCall) "" else liveIncoming?.callerHandle ?: initialCallerHandle
            val callType = if (isGroupCall) {
                if (liveGroupIncoming?.callType == GroupCallType.VIDEO) CallType.VIDEO else initialCallType
            } else {
                liveIncoming?.callType ?: initialCallType
            }

            // If caller cancelled or another surface handled the call, close automatically
            LaunchedEffect(liveIncoming, liveGroupIncoming, isGroupCall) {
                if (isGroupCall) {
                    if (liveGroupIncoming == null && !isClosing && !app.groupCallManager.uiState.value.hasActiveCall) {
                        isClosing = true
                        finish()
                    }
                } else {
                    if (liveIncoming == null && !isClosing && app.callManager.currentCall.value == null) {
                        isClosing = true
                        finish()
                    }
                }
            }

            fun acceptAndLaunchCall() {
                if (isClosing) return
                if (isGroupCall) {
                    if (app.callManager.isCallActive()) {
                        Toast.makeText(
                            this@IncomingCallActivity,
                            "End your current 1:1 call before joining a group call.",
                            Toast.LENGTH_SHORT
                        ).show()
                        return
                    }
                    isClosing = true
                    app.notificationManager.dismissIncomingGroupCallAlert()
                    val mainIntent = Intent(this@IncomingCallActivity, MainActivity::class.java).apply {
                        action = ConnectNotificationManager.ACTION_ANSWER_GROUP_CALL
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(ConnectNotificationManager.EXTRA_CALL_ID, callId)
                        putExtra(ConnectNotificationManager.EXTRA_GROUP_ID, groupId)
                        putExtra(ConnectNotificationManager.EXTRA_GROUP_NAME, groupName)
                        putExtra(ConnectNotificationManager.EXTRA_CALL_TYPE, callType.name)
                    }
                    startActivity(mainIntent)
                    finish()
                    return
                }
                val groupState = app.groupCallManager.uiState.value
                if (groupState.hasActiveCall || groupState.isJoining ||
                    !app.callManager.acceptIncomingCall(callId, callerId, callerName, callType)
                ) {
                    Toast.makeText(
                        this@IncomingCallActivity,
                        "End your active group call before answering a 1:1 call.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return
                }
                isClosing = true
                app.notificationManager.dismissIncomingCallAlert()
                scope.launch {
                    app.repository.ensureIncomingCallerContact(
                        callerId = callerId,
                        callerName = callerName,
                        callerHandle = callerHandle,
                        markSaved = true
                    )
                }
                val mainIntent = Intent(this@IncomingCallActivity, MainActivity::class.java).apply {
                    action = ConnectNotificationManager.ACTION_OPEN_ACTIVE_CALL
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(ConnectNotificationManager.EXTRA_CALLER_ID, callerId)
                    putExtra(ConnectNotificationManager.EXTRA_CALLER_NAME, callerName)
                    putExtra(ConnectNotificationManager.EXTRA_CALL_TYPE, callType.name)
                }
                startActivity(mainIntent)
                finish()
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                if (results.values.all { it }) {
                    acceptAndLaunchCall()
                }
            }

            val liveThemeConfig by app.themeManager.themeConfig.collectAsStateWithLifecycle()
            ConnectTheme(themeConfig = liveThemeConfig) {
                val themeConfig = LocalThemeConfig.current
                val tokens = LocalZeroTraceTokens.current
                val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
                val shouldAnimateRing = lifecycleState.isAtLeast(Lifecycle.State.STARTED) &&
                    !themeConfig.animations.isReducedOrOff &&
                    themeConfig.animations.onlinePulseAnimated

                ConnectAmbientBackground(modifier = Modifier.fillMaxSize()) {
                    val pulseScaleState: State<Float>? = if (shouldAnimateRing) {
                        val infiniteTransition = rememberInfiniteTransition(label = "incomingRing")
                        infiniteTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = 1.25f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1100, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "pulse"
                        )
                    } else {
                        null
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            color = tokens.primaryAccent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = tokens.secondaryAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isGroupCall) {
                                        "ZeroTrace Group ${if (callType == CallType.VIDEO) "Video" else "Audio"} Call"
                                    } else {
                                        "ZeroTrace Encrypted ${if (callType == CallType.VIDEO) "Video" else "Audio"} Call"
                                    },
                                    color = tokens.secondaryAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        GlassCard(
                            shape = RoundedCornerShape(28.dp),
                            elevated = true,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp, horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(118.dp)
                                            .graphicsLayer {
                                                val s = pulseScaleState?.value ?: 1.08f
                                                scaleX = s
                                                scaleY = s
                                            }
                                            .clip(CircleShape)
                                            .background(tokens.primaryAccent.copy(alpha = 0.18f))
                                    )
                                    val avatarPhotos = if (ConnectApp.isInitialized) {
                                        val map by ConnectApp.instance.firebaseRelay.contactAvatarPhotos.collectAsStateWithLifecycle()
                                        map
                                    } else {
                                        emptyMap()
                                    }
                                    val safeCallerName = PublicIdentityUtils.resolvePublicDisplayName(
                                        callerName,
                                        internalUid = callerId
                                    )
                                    AvatarView(
                                        name = safeCallerName,
                                        seed = PublicIdentityUtils.opaqueAvatarSeed(callerId),
                                        size = 96.dp,
                                        isOnline = true,
                                        photoPath = avatarPhotos[callerId]
                                    )
                                }

                                Spacer(modifier = Modifier.height(22.dp))

                                Text(
                                    text = if (isGroupCall) {
                                        groupName.ifBlank { "ZeroTrace Group" }
                                    } else {
                                        PublicIdentityUtils.resolvePublicDisplayName(callerName, internalUid = callerId)
                                    },
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )

                                val displayCallerHandle = if (isGroupCall) {
                                    "Invited by ${PublicIdentityUtils.resolvePublicDisplayName(callerName, internalUid = callerId)}"
                                } else {
                                    PublicIdentityUtils.resolvePublicHandle(
                                        phoneOrHandle = callerHandle,
                                        internalUid = callerId
                                    )
                                }
                                if (displayCallerHandle.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = displayCallerHandle,
                                        fontSize = 14.sp,
                                        color = tokens.secondaryAccent,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (callType == CallType.VIDEO) Icons.Default.Videocam else Icons.Default.Call,
                                        contentDescription = null,
                                        tint = tokens.secondaryAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isGroupCall) {
                                            "Incoming group ${if (callType == CallType.VIDEO) "video" else "voice"} call..."
                                        } else {
                                            "Incoming ${if (callType == CallType.VIDEO) "video" else "voice"} call..."
                                        },
                                        fontSize = 15.sp,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(
                                    onClick = {
                                        isClosing = true
                                        if (isGroupCall) {
                                            app.notificationManager.dismissIncomingGroupCallAlert()
                                            if (callId.isNotBlank()) {
                                                scope.launch {
                                                    app.groupCallManager.declineIncomingCall(callId)
                                                }
                                            }
                                        } else {
                                            app.notificationManager.dismissIncomingCallAlert()
                                            if (callId.isNotBlank()) {
                                                app.callManager.declineIncomingCall(callId)
                                            }
                                        }
                                        finish()
                                    },
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(tokens.error)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CallEnd,
                                        contentDescription = "Decline Call",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Decline", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(
                                    onClick = {
                                        val granted = if (callType == CallType.VIDEO) {
                                            PermissionUtils.hasVideoCallPermissions(this@IncomingCallActivity)
                                        } else {
                                            PermissionUtils.hasMicPermission(this@IncomingCallActivity)
                                        }
                                        if (granted) {
                                            acceptAndLaunchCall()
                                        } else {
                                            val perms = if (callType == CallType.VIDEO) {
                                                PermissionUtils.videoCallPermissions()
                                            } else {
                                                PermissionUtils.audioCallPermissions()
                                            }
                                            permissionLauncher.launch(perms)
                                        }
                                    },
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(tokens.success)
                                ) {
                                    Icon(
                                        imageVector = if (callType == CallType.VIDEO) Icons.Default.Videocam else Icons.Default.Call,
                                        contentDescription = "Accept Call",
                                        tint = if (themeConfig.colors.isDark) themeConfig.colors.background else themeConfig.colors.primaryText,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Accept", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun configureLockscreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
