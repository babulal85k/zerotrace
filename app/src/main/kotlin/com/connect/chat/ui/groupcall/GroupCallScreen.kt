package com.connect.chat.ui.groupcall

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.StopScreenShare
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PresentToAll
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.connect.chat.ConnectApp
import com.connect.chat.data.groupcall.GroupCallUiState
import com.connect.chat.data.local.models.GroupCallAudioRoute
import com.connect.chat.data.local.models.GroupCallControlSettings
import com.connect.chat.data.local.models.GroupCallLayoutMode
import com.connect.chat.data.local.models.GroupCallRole
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.data.local.models.GroupMember
import com.connect.chat.data.local.models.GroupPermissionLevel
import com.connect.chat.data.local.models.GroupRole
import com.connect.chat.data.local.models.MAX_GROUP_CALL_PARTICIPANTS
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.SystemFeature
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.glassSurfaceColor
import kotlinx.coroutines.launch

@Composable
fun GroupCallScreenRoute(
    callId: String,
    groupId: String,
    groupName: String,
    callType: GroupCallType,
    onExitCallScreen: () -> Unit,
    onOpenGroupChat: (groupId: String, groupName: String) -> Unit,
    viewModel: GroupCallViewModel = viewModel()
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val scope = rememberCoroutineScope()
    val manager = viewModel.manager
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val discussionMessages by viewModel.discussionMessages.collectAsStateWithLifecycle()
    val discussionReactions by viewModel.discussionReactions.collectAsStateWithLifecycle()
    val groupMembers by viewModel.groupMembersFlow(groupId).collectAsStateWithLifecycle(initialValue = emptyList())
    val groups by viewModel.groupsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val systemConfig by app.firebaseRelay.systemConfig.collectAsStateWithLifecycle()

    val currentGroup = remember(groups, groupId) { groups.firstOrNull { it.groupId == groupId } }
    val resolvedGroupName = currentGroup?.name?.takeIf { it.isNotBlank() }
        ?: uiState.callInfo?.groupName?.takeIf { it.isNotBlank() }
        ?: groupName.ifBlank { "ZeroTrace Group" }

    val canSendMessages = remember(currentGroup, uiState.myRole) {
        val perm = currentGroup?.settings?.whoCanSendMessages ?: GroupPermissionLevel.ALL_MEMBERS
        val role = currentGroup?.myRole ?: GroupRole.MEMBER
        when (perm) {
            GroupPermissionLevel.ALL_MEMBERS -> true
            GroupPermissionLevel.ADMINS_ONLY -> role == GroupRole.OWNER || role == GroupRole.ADMIN
            GroupPermissionLevel.OWNER_ONLY -> role == GroupRole.OWNER
        }
    }
    val canSendAnnouncements = remember(currentGroup) {
        val role = currentGroup?.myRole ?: GroupRole.MEMBER
        role == GroupRole.OWNER || role == GroupRole.ADMIN
    }

    var hasAttemptedSessionStart by remember(callId, groupId) { mutableStateOf(false) }
    var permissionDeniedText by remember { mutableStateOf<String?>(null) }
    var pendingShareAudioFlag by remember { mutableStateOf(false) }

    fun initiateOrJoin() {
        if (hasAttemptedSessionStart) return
        val existing = manager.uiState.value
        if (existing.hasActiveCall &&
            (existing.callInfo?.groupId == groupId || (callId.isNotBlank() && existing.callInfo?.callId == callId))
        ) {
            hasAttemptedSessionStart = true
            return
        }
        hasAttemptedSessionStart = true
        scope.launch {
            if (callId.isNotBlank()) {
                manager.joinGroupCall(
                    callId = callId,
                    groupId = groupId,
                    groupName = resolvedGroupName,
                    callType = callType,
                    enableMicOnJoin = true,
                    enableCameraOnJoin = (callType == GroupCallType.VIDEO &&
                        app.firebaseRelay.isFeatureEnabled(SystemFeature.VIDEO_CALLS))
                )
            } else {
                manager.startGroupCall(
                    groupId = groupId,
                    groupName = resolvedGroupName,
                    callType = callType,
                    enableMicOnJoin = true,
                    enableCameraOnJoin = (callType == GroupCallType.VIDEO &&
                        app.firebaseRelay.isFeatureEnabled(SystemFeature.VIDEO_CALLS))
                )
            }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[android.Manifest.permission.RECORD_AUDIO]
            ?: PermissionUtils.hasMicPermission(context)
        if (micGranted) {
            initiateOrJoin()
        } else {
            permissionDeniedText = "Microphone permission is required to participate in ZeroTrace group calls."
        }
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            scope.launch {
                manager.startScreenShare(
                    mediaProjectionData = data,
                    captureDeviceAudio = pendingShareAudioFlag
                )
            }
        } else {
            Toast.makeText(context, "Screen share cancelled.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(callId, groupId) {
        val required = PermissionUtils.groupCallPermissions(isVideo = callType == GroupCallType.VIDEO)
        val hasMic = PermissionUtils.hasMicPermission(context)
        val hasCamIfVideo = callType != GroupCallType.VIDEO || PermissionUtils.hasCameraPermission(context)
        val hasBt = PermissionUtils.hasBluetoothConnectPermission(context)
        if (hasMic && hasCamIfVideo && hasBt) {
            initiateOrJoin()
        } else {
            permLauncher.launch(required)
        }
    }

    LaunchedEffect(uiState.lastEndedReason) {
        val reason = uiState.lastEndedReason
        if (!reason.isNullOrBlank() && !uiState.hasActiveCall && !uiState.isJoining) {
            Toast.makeText(context, reason, Toast.LENGTH_SHORT).show()
            manager.dismissLastEndedNotice()
            onExitCallScreen()
        }
    }

    if (permissionDeniedText != null) {
        AlertDialog(
            onDismissRequest = {
                permissionDeniedText = null
                onExitCallScreen()
            },
            title = { Text("Permission Required") },
            text = { Text(permissionDeniedText!!) },
            confirmButton = {
                Button(onClick = {
                    permissionDeniedText = null
                    PermissionUtils.openAppSettings(context)
                }) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    permissionDeniedText = null
                    onExitCallScreen()
                }) {
                    Text("Close")
                }
            }
        )
    }

    GroupCallScreenContent(
        state = uiState,
        fallbackGroupName = resolvedGroupName,
        roomHandle = manager.engine.currentMediaRoom(),
        groupMembers = groupMembers,
        discussionMessages = discussionMessages,
        discussionReactions = discussionReactions,
        isVideoCallsEnabled = systemConfig.callsEnabled && systemConfig.videoCallsEnabled,
        canSendDiscussionMessages = canSendMessages,
        canSendDiscussionAnnouncements = canSendAnnouncements,
        onMinimize = onExitCallScreen,
        onToggleMute = { scope.launch { manager.toggleMute() } },
        onToggleCamera = {
            if (PermissionUtils.hasCameraPermission(context)) {
                scope.launch { manager.toggleCamera() }
            } else {
                permLauncher.launch(arrayOf(android.Manifest.permission.CAMERA))
            }
        },
        onSwitchCamera = { scope.launch { manager.switchCamera() } },
        onRequestScreenShare = { captureAudio ->
            if (uiState.isLocalScreenSharing) {
                scope.launch { manager.stopScreenShare() }
            } else {
                val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                if (mpm != null) {
                    pendingShareAudioFlag = captureAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
                } else {
                    Toast.makeText(context, "Screen sharing unavailable on this device.", Toast.LENGTH_SHORT).show()
                }
            }
        },
        onStopScreenShare = { scope.launch { manager.stopScreenShare() } },
        onToggleRaiseHand = { scope.launch { manager.toggleRaiseHand() } },
        onSelectAudioRoute = { route -> scope.launch { manager.selectAudioRoute(route) } },
        onSetLayoutMode = { mode -> manager.setLayoutMode(mode) },
        onUpdateSettings = { updated -> scope.launch { manager.updateSettings(updated) } },
        onSetDiscussionOpen = { open -> manager.setDiscussionSheetOpen(open) },
        onSendDiscussionMessage = { text, replyTo, isAnnouncement ->
            scope.launch {
                manager.sendDiscussionMessage(text, replyTo, isAnnouncement).onFailure { err ->
                    Toast.makeText(context, err.message ?: "Failed to send message", Toast.LENGTH_SHORT).show()
                }
            }
        },
        onToggleDiscussionReaction = { messageId, emoji ->
            scope.launch { manager.toggleDiscussionReaction(messageId, emoji) }
        },
        onOpenFullGroupChat = {
            manager.setDiscussionSheetOpen(false)
            onOpenGroupChat(groupId, resolvedGroupName)
        },
        onInviteMember = { targetUid ->
            scope.launch {
                manager.inviteParticipant(targetUid).onSuccess {
                    Toast.makeText(context, "Invite sent to group member", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Invite failed", Toast.LENGTH_SHORT).show()
                }
            }
        },
        onMuteAll = { scope.launch { manager.muteAllParticipants() } },
        onToggleHostSpeakingOnly = { enabled -> scope.launch { manager.setHostSpeakingOnly(enabled) } },
        onToggleLockScreenShare = { locked -> scope.launch { manager.setLockScreenShareToModerators(locked) } },
        onToggleAudioPermission = { uid, allow -> scope.launch { manager.toggleParticipantAudioPermission(uid, allow) } },
        onToggleVideoPermission = { uid, allow -> scope.launch { manager.toggleParticipantVideoPermission(uid, allow) } },
        onToggleScreenPermission = { uid, allow -> scope.launch { manager.toggleParticipantScreenPermission(uid, allow) } },
        onToggleModerator = { uid, makeMod -> scope.launch { manager.promoteOrDemoteModerator(uid, makeMod) } },
        onRemoveParticipant = { uid -> scope.launch { manager.removeParticipant(uid) } },
        onLeaveCall = {
            scope.launch {
                manager.leaveCall()
                onExitCallScreen()
            }
        },
        onEndCallForAll = {
            scope.launch {
                manager.endCall()
                onExitCallScreen()
            }
        },
        onDismissError = { manager.dismissError() }
    )
}

@Composable
fun GroupCallScreenContent(
    state: GroupCallUiState,
    fallbackGroupName: String,
    roomHandle: Any?,
    groupMembers: List<GroupMember>,
    discussionMessages: List<Message>,
    discussionReactions: Map<String, List<MessageReaction>>,
    isVideoCallsEnabled: Boolean,
    canSendDiscussionMessages: Boolean,
    canSendDiscussionAnnouncements: Boolean,
    onMinimize: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onRequestScreenShare: (captureAudio: Boolean) -> Unit,
    onStopScreenShare: () -> Unit,
    onToggleRaiseHand: () -> Unit,
    onSelectAudioRoute: (GroupCallAudioRoute) -> Unit,
    onSetLayoutMode: (GroupCallLayoutMode) -> Unit,
    onUpdateSettings: (GroupCallControlSettings) -> Unit,
    onSetDiscussionOpen: (Boolean) -> Unit,
    onSendDiscussionMessage: (text: String, replyTo: Message?, isAnnouncement: Boolean) -> Unit,
    onToggleDiscussionReaction: (messageId: String, emoji: String) -> Unit,
    onOpenFullGroupChat: () -> Unit,
    onInviteMember: (String) -> Unit,
    onMuteAll: () -> Unit,
    onToggleHostSpeakingOnly: (Boolean) -> Unit,
    onToggleLockScreenShare: (Boolean) -> Unit,
    onToggleAudioPermission: (uid: String, allow: Boolean) -> Unit,
    onToggleVideoPermission: (uid: String, allow: Boolean) -> Unit,
    onToggleScreenPermission: (uid: String, allow: Boolean) -> Unit,
    onToggleModerator: (uid: String, makeMod: Boolean) -> Unit,
    onRemoveParticipant: (uid: String) -> Unit,
    onLeaveCall: () -> Unit,
    onEndCallForAll: () -> Unit,
    onDismissError: () -> Unit
) {
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var showParticipantsSheet by remember { mutableStateOf(false) }
    var showAudioRouteSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showEndOptionsDialog by remember { mutableStateOf(false) }
    var showScreenShareConsentDialog by remember { mutableStateOf(false) }
    var shareAudioChecked by remember(state.settings.shareScreenAudio) {
        mutableStateOf(state.settings.shareScreenAudio)
    }

    val groupName = state.callInfo?.groupName?.takeIf { it.isNotBlank() } ?: fallbackGroupName
    val participantCount = maxOf(state.participants.size, state.callInfo?.activeParticipantCount ?: 0)
    val screenSharer = state.activeScreenSharer

    if (showScreenShareConsentDialog) {
        AlertDialog(
            onDismissRequest = { showScreenShareConsentDialog = false },
            title = { Text("Share Your Screen?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Android will display everything visible on your screen to participants in this group call.",
                        fontSize = 13.sp,
                        color = tokens.secondaryText
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { shareAudioChecked = !shareAudioChecked }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Share Device Audio", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                Text(
                                    text = "Captures app playback audio where supported; falls back to video-only otherwise.",
                                    fontSize = 11.5.sp,
                                    color = tokens.secondaryText
                                )
                            }
                            Switch(
                                checked = shareAudioChecked,
                                onCheckedChange = { shareAudioChecked = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                            )
                        }
                    } else {
                        Text(
                            text = "Device audio capture requires Android 10+. Sharing will run in video-only mode.",
                            fontSize = 11.5.sp,
                            color = tokens.secondaryText
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showScreenShareConsentDialog = false
                        onRequestScreenShare(shareAudioChecked)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showScreenShareConsentDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showEndOptionsDialog) {
        val isHost = state.myRole == GroupCallRole.HOST
        AlertDialog(
            onDismissRequest = { showEndOptionsDialog = false },
            title = { Text(if (isHost) "Leave or End Group Call?" else "Leave Group Call?") },
            text = {
                Text(
                    if (isHost) {
                        "You can leave the call while other members continue, or end the call for all participants."
                    } else {
                        "You can rejoin anytime from the group chat while the call remains active."
                    }
                )
            },
            confirmButton = {
                if (isHost) {
                    Button(
                        onClick = {
                            showEndOptionsDialog = false
                            onEndCallForAll()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                    ) {
                        Text("End for All", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            showEndOptionsDialog = false
                            onLeaveCall()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                    ) {
                        Text("Leave", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isHost) {
                        TextButton(onClick = {
                            showEndOptionsDialog = false
                            onLeaveCall()
                        }) {
                            Text("Leave Only")
                        }
                    }
                    TextButton(onClick = { showEndOptionsDialog = false }) { Text("Stay") }
                }
            }
        )
    }

    if (showParticipantsSheet) {
        GroupCallModerationSheet(
            state = state,
            groupMembers = groupMembers,
            onInviteMember = onInviteMember,
            onMuteAll = onMuteAll,
            onToggleHostSpeakingOnly = onToggleHostSpeakingOnly,
            onToggleLockScreenShare = onToggleLockScreenShare,
            onToggleAudioPermission = onToggleAudioPermission,
            onToggleVideoPermission = onToggleVideoPermission,
            onToggleScreenPermission = onToggleScreenPermission,
            onToggleModerator = onToggleModerator,
            onRemoveParticipant = onRemoveParticipant,
            onDismiss = { showParticipantsSheet = false }
        )
    }

    if (showAudioRouteSheet) {
        GroupCallAudioRouteSheet(
            activeRoute = state.audioRoute,
            availableRoutes = state.availableAudioRoutes,
            onSelectRoute = onSelectAudioRoute,
            onDismiss = { showAudioRouteSheet = false }
        )
    }

    if (showSettingsSheet) {
        GroupCallSettingsSheet(
            settings = state.settings,
            encryptionNotice = state.activeTokenBundle?.encryptionNotice.orEmpty(),
            onUpdateSettings = onUpdateSettings,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (state.isDiscussionSheetOpen) {
        GroupCallDiscussionSheet(
            groupName = groupName,
            myUid = state.myUid,
            messages = discussionMessages,
            reactionsByMessageId = discussionReactions,
            canSendMessages = canSendDiscussionMessages,
            canSendAnnouncements = canSendDiscussionAnnouncements,
            onSendMessage = onSendDiscussionMessage,
            onToggleReaction = onToggleDiscussionReaction,
            onOpenFullGroupChat = onOpenFullGroupChat,
            onDismiss = { onSetDiscussionOpen(false) }
        )
    }

    ConnectAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("group_call_screen")
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.surface.copy(alpha = 0.85f),
                    border = BorderStroke(0.8.dp, tokens.divider),
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onMinimize)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Minimize Call",
                            tint = tokens.primaryText
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = groupName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = tokens.secondaryAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = when {
                                state.isJoining -> "Connecting..."
                                state.isReconnecting -> "Reconnecting..."
                                else -> "${formatGroupCallDuration(state.durationSeconds)} • $participantCount/$MAX_GROUP_CALL_PARTICIPANTS"
                            },
                            style = ZeroTraceNumericStyle,
                            fontSize = 12.sp,
                            color = if (state.isReconnecting) tokens.warning else tokens.secondaryAccent
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeaderIconPill(
                        icon = if (state.layoutMode == GroupCallLayoutMode.ACTIVE_SPEAKER) {
                            Icons.Default.GridView
                        } else {
                            Icons.Default.RecordVoiceOver
                        },
                        contentDescription = "Switch Layout",
                        onClick = {
                            val next = when (state.layoutMode) {
                                GroupCallLayoutMode.GRID -> GroupCallLayoutMode.ACTIVE_SPEAKER
                                GroupCallLayoutMode.ACTIVE_SPEAKER -> if (screenSharer != null) {
                                    GroupCallLayoutMode.SCREEN_SHARE
                                } else {
                                    GroupCallLayoutMode.GRID
                                }
                                GroupCallLayoutMode.SCREEN_SHARE -> GroupCallLayoutMode.GRID
                            }
                            onSetLayoutMode(next)
                        }
                    )
                    HeaderIconPill(
                        icon = when (state.audioRoute) {
                            GroupCallAudioRoute.BLUETOOTH -> Icons.Default.BluetoothAudio
                            GroupCallAudioRoute.WIRED_HEADSET -> Icons.Default.Headset
                            GroupCallAudioRoute.EARPIECE -> Icons.Default.PhoneInTalk
                            GroupCallAudioRoute.SPEAKER -> Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = "Audio Output",
                        onClick = { showAudioRouteSheet = true }
                    )
                    HeaderIconPill(
                        icon = Icons.Default.Settings,
                        contentDescription = "Call Settings",
                        onClick = { showSettingsSheet = true }
                    )
                }
            }

            if (!state.statusBanner.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.primaryAccent.copy(alpha = 0.14f),
                    border = BorderStroke(0.7.dp, tokens.primaryAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.statusBanner,
                        fontSize = 11.5.sp,
                        color = tokens.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.error.copy(alpha = 0.16f),
                    border = BorderStroke(0.8.dp, tokens.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onDismissError)
                ) {
                    Text(
                        text = "${state.errorMessage} (Tap to dismiss)",
                        fontSize = 12.sp,
                        color = tokens.error,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main adaptive call stage
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val maxWidthDp = maxWidth.value
                val participants = state.participants

                if (participants.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = tokens.primaryAccent)
                            Text(
                                text = if (state.isJoining) "Joining $groupName..." else "Waiting for participants...",
                                color = tokens.secondaryText,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else if (screenSharer != null && state.layoutMode == GroupCallLayoutMode.SCREEN_SHARE) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GroupCallScreenShareStage(
                            sharer = screenSharer,
                            roomHandle = roomHandle,
                            isLocalSharing = screenSharer.isLocal,
                            screenAudioActive = state.screenAudioActive,
                            onStopSharing = onStopScreenShare,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isLandscape) 94.dp else 112.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(participants, key = { it.uid }) { participant ->
                                GroupCallParticipantTile(
                                    participant = participant,
                                    roomHandle = roomHandle,
                                    mirrorLocalCamera = state.settings.mirrorFrontCamera,
                                    isModeratorOrHost = state.isModeratorOrHost,
                                    compact = true,
                                    onMuteParticipant = { onToggleAudioPermission(participant.uid, !participant.canPublishAudio) },
                                    onDisableCamera = { onToggleVideoPermission(participant.uid, !participant.canPublishVideo) },
                                    onRemoveParticipant = { onRemoveParticipant(participant.uid) },
                                    modifier = Modifier
                                        .width(104.dp)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                } else if (state.layoutMode == GroupCallLayoutMode.ACTIVE_SPEAKER && participants.size > 1) {
                    val dominant = participants.firstOrNull { it.uid == state.activeSpeakerUid }
                        ?: participants.firstOrNull { !it.isLocal }
                        ?: participants.first()
                    val strip = participants.filter { it.uid != dominant.uid }
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GroupCallParticipantTile(
                            participant = dominant,
                            roomHandle = roomHandle,
                            mirrorLocalCamera = state.settings.mirrorFrontCamera,
                            isModeratorOrHost = state.isModeratorOrHost,
                            onMuteParticipant = { onToggleAudioPermission(dominant.uid, !dominant.canPublishAudio) },
                            onDisableCamera = { onToggleVideoPermission(dominant.uid, !dominant.canPublishVideo) },
                            onRemoveParticipant = { onRemoveParticipant(dominant.uid) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(114.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(strip, key = { it.uid }) { participant ->
                                GroupCallParticipantTile(
                                    participant = participant,
                                    roomHandle = roomHandle,
                                    mirrorLocalCamera = state.settings.mirrorFrontCamera,
                                    isModeratorOrHost = state.isModeratorOrHost,
                                    compact = true,
                                    onMuteParticipant = { onToggleAudioPermission(participant.uid, !participant.canPublishAudio) },
                                    onDisableCamera = { onToggleVideoPermission(participant.uid, !participant.canPublishVideo) },
                                    onRemoveParticipant = { onRemoveParticipant(participant.uid) },
                                    modifier = Modifier
                                        .width(108.dp)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                } else {
                    val spec = computeGroupCallGridSpec(participants.size, maxWidthDp, isLandscape)
                    val rowHeight = ((maxHeight - (8.dp * (spec.rows - 1))) / spec.rows)
                        .coerceAtLeast(116.dp)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(spec.columns),
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(participants, key = { it.uid }) { participant ->
                            GroupCallParticipantTile(
                                participant = participant,
                                roomHandle = roomHandle,
                                mirrorLocalCamera = state.settings.mirrorFrontCamera,
                                isModeratorOrHost = state.isModeratorOrHost,
                                compact = participants.size >= 7,
                                onMuteParticipant = { onToggleAudioPermission(participant.uid, !participant.canPublishAudio) },
                                onDisableCamera = { onToggleVideoPermission(participant.uid, !participant.canPublishVideo) },
                                onRemoveParticipant = { onRemoveParticipant(participant.uid) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Bottom floating control deck
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = glassSurfaceColor(config.colors.isDark, elevated = true).copy(alpha = 0.92f),
                border = BorderStroke(0.9.dp, tokens.divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallDeckButton(
                        icon = if (state.isLocalMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        label = if (state.isLocalMuted) "Muted" else "Mic",
                        active = !state.isLocalMuted,
                        enabled = state.canPublishAudio,
                        activeColor = tokens.primaryAccent,
                        inactiveColor = tokens.error,
                        onClick = onToggleMute,
                        tag = "btn_group_call_mute"
                    )

                    if (isVideoCallsEnabled) {
                        CallDeckButton(
                            icon = if (state.isLocalCameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            label = if (state.isLocalCameraEnabled) "Cam On" else "Cam Off",
                            active = state.isLocalCameraEnabled,
                            enabled = state.canPublishVideo,
                            activeColor = tokens.primaryAccent,
                            onClick = onToggleCamera,
                            tag = "btn_group_call_camera"
                        )
                        if (state.isLocalCameraEnabled) {
                            CallDeckButton(
                                icon = Icons.Default.Cameraswitch,
                                label = "Flip",
                                active = false,
                                enabled = true,
                                activeColor = tokens.secondaryAccent,
                                onClick = onSwitchCamera,
                                tag = "btn_group_call_flip"
                            )
                        }
                    }

                    CallDeckButton(
                        icon = if (state.isLocalScreenSharing) Icons.AutoMirrored.Filled.StopScreenShare else Icons.Default.PresentToAll,
                        label = if (state.isLocalScreenSharing) "Stop" else "Share",
                        active = state.isLocalScreenSharing,
                        enabled = state.canPublishScreen && (screenSharer == null || screenSharer.isLocal),
                        activeColor = tokens.secondaryAccent,
                        onClick = {
                            if (state.isLocalScreenSharing) {
                                onStopScreenShare()
                            } else {
                                showScreenShareConsentDialog = true
                            }
                        },
                        tag = "btn_group_call_share"
                    )

                    CallDeckButton(
                        icon = Icons.Default.PanTool,
                        label = if (state.isLocalHandRaised) "Lower" else "Hand",
                        active = state.isLocalHandRaised,
                        enabled = true,
                        activeColor = tokens.warning,
                        onClick = onToggleRaiseHand,
                        tag = "btn_group_call_hand"
                    )

                    BadgedBox(
                        badge = {
                            if (state.unreadDiscussionCount > 0) {
                                Badge(containerColor = tokens.error) {
                                    Text(
                                        text = state.unreadDiscussionCount.coerceAtMost(99).toString(),
                                        color = Color.White,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    ) {
                        CallDeckButton(
                            icon = Icons.AutoMirrored.Filled.Chat,
                            label = "Discuss",
                            active = state.isDiscussionSheetOpen,
                            enabled = true,
                            activeColor = tokens.primaryAccent,
                            onClick = { onSetDiscussionOpen(true) },
                            tag = "btn_group_call_discuss"
                        )
                    }

                    CallDeckButton(
                        icon = Icons.Default.Group,
                        label = "$participantCount/$MAX_GROUP_CALL_PARTICIPANTS",
                        active = showParticipantsSheet,
                        enabled = true,
                        activeColor = tokens.secondaryAccent,
                        onClick = { showParticipantsSheet = true },
                        tag = "btn_group_call_participants"
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = tokens.error,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showEndOptionsDialog = true }
                            .testTag("btn_group_call_end")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.CallEnd, contentDescription = "Leave or End Call", tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.height(2.dp))
                            Text("Leave", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderIconPill(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.surface.copy(alpha = 0.85f),
        border = BorderStroke(0.8.dp, tokens.divider),
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = tokens.primaryText, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun CallDeckButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    activeColor: Color,
    inactiveColor: Color? = null,
    onClick: () -> Unit,
    tag: String
) {
    val tokens = LocalZeroTraceTokens.current
    val bg = when {
        !enabled -> tokens.surface.copy(alpha = 0.35f)
        active -> activeColor.copy(alpha = 0.22f)
        inactiveColor != null -> inactiveColor.copy(alpha = 0.16f)
        else -> tokens.surface.copy(alpha = 0.72f)
    }
    val tint = when {
        !enabled -> tokens.secondaryText.copy(alpha = 0.45f)
        active -> activeColor
        inactiveColor != null -> inactiveColor
        else -> tokens.primaryText
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(0.75.dp, if (active) activeColor.copy(alpha = 0.65f) else tokens.divider),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1
            )
        }
    }
}
