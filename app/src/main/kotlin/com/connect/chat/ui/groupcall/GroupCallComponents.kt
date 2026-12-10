package com.connect.chat.ui.groupcall

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.StopScreenShare
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PresentToAll
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.groupcall.GroupCallUiState
import com.connect.chat.data.local.models.GroupCallAudioRoute
import com.connect.chat.data.local.models.GroupCallControlSettings
import com.connect.chat.data.local.models.GroupCallParticipantState
import com.connect.chat.data.local.models.GroupCallRole
import com.connect.chat.data.local.models.GroupCallVideoQuality
import com.connect.chat.data.local.models.GroupMember
import com.connect.chat.data.local.models.MAX_GROUP_CALL_PARTICIPANTS
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.glassSurfaceColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GroupCallParticipantTile(
    participant: GroupCallParticipantState,
    roomHandle: Any?,
    mirrorLocalCamera: Boolean,
    isModeratorOrHost: Boolean,
    onMuteParticipant: () -> Unit = {},
    onDisableCamera: () -> Unit = {},
    onRemoveParticipant: () -> Unit = {},
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val reduceMotion = config.animations.isReducedOrOff
    val pulseScale = if (participant.isSpeaking && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "speakerPulse")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(650, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "tileScale"
        )
        value
    } else {
        1f
    }

    var menuExpanded by remember { mutableStateOf(false) }

    val borderColor = when {
        participant.isSpeaking -> tokens.primaryAccent
        participant.isScreenSharing -> tokens.secondaryAccent
        else -> tokens.divider.copy(alpha = 0.7f)
    }

    Surface(
        shape = config.shapes.cardShape,
        color = tokens.surface.copy(alpha = if (config.colors.isDark) 0.72f else 0.90f),
        border = BorderStroke(
            width = if (participant.isSpeaking) 2.dp else 0.9.dp,
            color = borderColor
        ),
        modifier = modifier
            .clip(config.shapes.cardShape)
            .testTag("group_call_tile_${participant.uid}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (participant.isCameraEnabled && participant.cameraTrackHandle != null && roomHandle != null) {
                GroupCallVideoRenderer(
                    videoTrackHandle = participant.cameraTrackHandle,
                    roomHandle = roomHandle,
                    mirror = participant.isLocal && mirrorLocalCamera,
                    fitInside = false,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tokens.secondaryBg.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                        }
                    ) {
                        AvatarView(
                            name = participant.displayName,
                            seed = participant.avatarSeed.ifBlank { participant.uid },
                            size = if (compact) 46.dp else 68.dp,
                            isOnline = !participant.isMuted,
                            showOnlineBadge = false,
                            accentRing = participant.isSpeaking
                        )
                    }
                }
            }

            // Top indicators (role / raised hand / network quality / mod menu)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (participant.callRole != GroupCallRole.PARTICIPANT) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = tokens.primaryAccent.copy(alpha = 0.85f)
                        ) {
                            Text(
                                text = if (participant.callRole == GroupCallRole.HOST) "HOST" else "MOD",
                                color = tokens.onAccent,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (participant.isHandRaised) {
                        Surface(
                            shape = CircleShape,
                            color = tokens.warning.copy(alpha = 0.92f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PanTool,
                                contentDescription = "Hand raised",
                                tint = Color.Black,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(12.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val netTint = when (participant.networkQualityScore) {
                        1 -> tokens.error
                        2 -> tokens.warning
                        else -> tokens.success
                    }
                    Icon(
                        imageVector = Icons.Default.SignalCellularAlt,
                        contentDescription = "Signal",
                        tint = netTint,
                        modifier = Modifier.size(14.dp)
                    )
                    if (isModeratorOrHost && !participant.isLocal && !compact) {
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Moderate ${participant.displayName}",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (participant.canPublishAudio) "Mute Microphone" else "Allow Microphone") },
                                    onClick = {
                                        menuExpanded = false
                                        onMuteParticipant()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (participant.canPublishVideo) "Disable Camera" else "Allow Camera") },
                                    onClick = {
                                        menuExpanded = false
                                        onDisableCamera()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove from Call", color = tokens.error) },
                                    onClick = {
                                        menuExpanded = false
                                        onRemoveParticipant()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom name & mic/cam pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (participant.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (participant.isMuted) "Muted" else "Speaking",
                        tint = if (participant.isMuted) tokens.error else tokens.success,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (participant.isLocal) "You" else participant.displayName,
                        color = Color.White,
                        fontSize = if (compact) 11.sp else 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!participant.isCameraEnabled && !compact) {
                        Icon(
                            imageVector = Icons.Default.VideocamOff,
                            contentDescription = "Camera off",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GroupCallScreenShareStage(
    sharer: GroupCallParticipantState,
    roomHandle: Any?,
    isLocalSharing: Boolean,
    screenAudioActive: Boolean,
    onStopSharing: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    var zoomScale by remember(sharer.uid) { mutableFloatStateOf(1f) }
    var panOffset by remember(sharer.uid) { mutableStateOf(Offset.Zero) }

    Surface(
        shape = config.shapes.elevatedCardShape,
        color = Color.Black,
        border = BorderStroke(1.2.dp, tokens.secondaryAccent.copy(alpha = 0.85f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(config.shapes.elevatedCardShape)
            .testTag("group_call_screen_share_stage")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(sharer.uid) {
                    if (!isLocalSharing) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (zoomScale * zoom).coerceIn(1f, 3.5f)
                            zoomScale = nextScale
                            panOffset = if (nextScale > 1.02f) {
                                Offset(
                                    x = (panOffset.x + pan.x).coerceIn(-600f, 600f),
                                    y = (panOffset.y + pan.y).coerceIn(-600f, 600f)
                                )
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                }
        ) {
            if (!isLocalSharing && sharer.screenTrackHandle != null && roomHandle != null) {
                GroupCallVideoRenderer(
                    videoTrackHandle = sharer.screenTrackHandle,
                    roomHandle = roomHandle,
                    mirror = false,
                    fitInside = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffset.x
                            translationY = panOffset.y
                        }
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PresentToAll,
                        contentDescription = null,
                        tint = tokens.secondaryAccent,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (isLocalSharing) {
                            "You are sharing your screen"
                        } else {
                            "${sharer.displayName} is sharing their screen"
                        },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when {
                            isLocalSharing && screenAudioActive -> "Screen video + device audio active"
                            isLocalSharing -> "Video-only screen sharing active"
                            else -> "Pinch to zoom • Drag to pan"
                        },
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp
                    )
                    if (isLocalSharing) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onStopSharing,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.StopScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop Sharing", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PresentToAll,
                        contentDescription = null,
                        tint = tokens.secondaryAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (isLocalSharing) "Presenting (You)" else "${sharer.displayName}'s screen",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (zoomScale > 1.05f) {
                TextButton(
                    onClick = {
                        zoomScale = 1f
                        panOffset = Offset.Zero
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text("Reset Zoom", color = tokens.secondaryAccent, fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupCallAudioRouteSheet(
    activeRoute: GroupCallAudioRoute,
    availableRoutes: Set<GroupCallAudioRoute>,
    onSelectRoute: (GroupCallAudioRoute) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val config = LocalThemeConfig.current

    ZeroTraceModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glassSurfaceColor(config.colors.isDark, elevated = true)
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Audio Output",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.primaryText
            )
            GroupCallAudioRoute.entries.forEach { route ->
                val enabled = route in availableRoutes
                val selected = route == activeRoute
                val icon = when (route) {
                    GroupCallAudioRoute.SPEAKER -> Icons.AutoMirrored.Filled.VolumeUp
                    GroupCallAudioRoute.EARPIECE -> Icons.Default.PhoneInTalk
                    GroupCallAudioRoute.BLUETOOTH -> Icons.Default.BluetoothAudio
                    GroupCallAudioRoute.WIRED_HEADSET -> Icons.Default.Headset
                }
                Surface(
                    shape = config.shapes.cardShape,
                    color = if (selected) tokens.primaryAccent.copy(alpha = 0.16f) else tokens.surface.copy(alpha = 0.7f),
                    border = BorderStroke(
                        0.9.dp,
                        if (selected) tokens.primaryAccent else tokens.divider
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(config.shapes.cardShape)
                        .clickable(enabled = enabled) {
                            onSelectRoute(route)
                            onDismiss()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (enabled) tokens.primaryAccent else tokens.secondaryText.copy(alpha = 0.45f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = route.label,
                                fontWeight = FontWeight.SemiBold,
                                color = if (enabled) tokens.primaryText else tokens.secondaryText.copy(alpha = 0.5f)
                            )
                            if (!enabled) {
                                Text(
                                    text = "Not currently connected",
                                    fontSize = 11.sp,
                                    color = tokens.secondaryText.copy(alpha = 0.6f)
                                )
                            }
                        }
                        if (selected) {
                            Icon(Icons.Default.Check, contentDescription = "Selected", tint = tokens.primaryAccent)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupCallModerationSheet(
    state: GroupCallUiState,
    groupMembers: List<GroupMember>,
    onInviteMember: (String) -> Unit,
    onMuteAll: () -> Unit,
    onToggleHostSpeakingOnly: (Boolean) -> Unit,
    onToggleLockScreenShare: (Boolean) -> Unit,
    onToggleAudioPermission: (uid: String, allow: Boolean) -> Unit,
    onToggleVideoPermission: (uid: String, allow: Boolean) -> Unit,
    onToggleScreenPermission: (uid: String, allow: Boolean) -> Unit,
    onToggleModerator: (uid: String, makeMod: Boolean) -> Unit,
    onRemoveParticipant: (uid: String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val config = LocalThemeConfig.current
    val callInfo = state.callInfo
    val isMod = state.isModeratorOrHost
    val isHost = state.myRole == GroupCallRole.HOST
    val atCapacity = state.participants.size >= MAX_GROUP_CALL_PARTICIPANTS
    val activeUids = remember(state.participants) { state.participants.map { it.uid }.toSet() }
    val invitableMembers = remember(groupMembers, activeUids) {
        groupMembers.filter { it.uid !in activeUids }
    }

    ZeroTraceModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glassSurfaceColor(config.colors.isDark, elevated = true),
        maxHeightFraction = 0.88f
    ) { _ ->
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .testTag("group_call_moderation_list"),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "mod_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Participants (${state.participants.size}/$MAX_GROUP_CALL_PARTICIPANTS)",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText
                        )
                        Text(
                            text = if (atCapacity) {
                                "Maximum 10-participant room limit reached"
                            } else {
                                "${MAX_GROUP_CALL_PARTICIPANTS - state.participants.size} slot(s) remaining"
                            },
                            fontSize = 12.sp,
                            color = if (atCapacity) tokens.warning else tokens.secondaryText
                        )
                    }
                    if (isMod) {
                        Button(
                            onClick = onMuteAll,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.error.copy(alpha = 0.16f),
                                contentColor = tokens.error
                            )
                        ) {
                            Icon(Icons.Default.MicOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mute All", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            if (isMod && callInfo != null) {
                item(key = "mod_room_controls") {
                    GlassCard(shape = config.shapes.cardShape) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ZeroTraceSectionTag(label = "Moderator Controls")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Host & Moderators Only Speak", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                                    Text("Restrict microphone publishing to host and moderators", fontSize = 11.5.sp, color = tokens.secondaryText)
                                }
                                Switch(
                                    modifier = Modifier.testTag("switch_host_speaking_only"),
                                    checked = callInfo.hostSpeakingOnly,
                                    onCheckedChange = onToggleHostSpeakingOnly,
                                    colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                                )
                            }
                            HorizontalDivider(color = tokens.divider)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Lock Screen Share to Moderators", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                                    Text("Prevent regular members from starting screen share", fontSize = 11.5.sp, color = tokens.secondaryText)
                                }
                                Switch(
                                    modifier = Modifier.testTag("switch_lock_screen_share"),
                                    checked = callInfo.lockScreenShareToModerators,
                                    onCheckedChange = onToggleLockScreenShare,
                                    colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                                )
                            }
                        }
                    }
                }
            }

            items(state.participants, key = { it.uid }) { participant ->
                GlassCard(shape = config.shapes.cardShape) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AvatarView(
                                name = participant.displayName,
                                seed = participant.avatarSeed.ifBlank { participant.uid },
                                size = 40.dp,
                                showOnlineBadge = false,
                                accentRing = participant.isSpeaking
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (participant.isLocal) "${participant.displayName} (You)" else participant.displayName,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (participant.callRole != GroupCallRole.PARTICIPANT) {
                                        ZeroTraceStatusChip(
                                            text = participant.callRole.name,
                                            accent = tokens.primaryAccent
                                        )
                                    }
                                }
                                Text(
                                    text = buildString {
                                        append(if (participant.isMuted) "Muted" else "Mic live")
                                        if (participant.isCameraEnabled) append(" • Cam on")
                                        if (participant.isScreenSharing) append(" • Sharing screen")
                                        if (participant.isHandRaised) append(" • Hand raised")
                                    },
                                    fontSize = 11.5.sp,
                                    color = tokens.secondaryText
                                )
                            }
                        }

                        if (isMod && !participant.isLocal && participant.callRole != GroupCallRole.HOST) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = participant.canPublishAudio,
                                    onClick = { onToggleAudioPermission(participant.uid, !participant.canPublishAudio) },
                                    label = { Text(if (participant.canPublishAudio) "Allow Mic" else "Mic Blocked", fontSize = 11.sp) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (participant.canPublishAudio) Icons.Default.Mic else Icons.Default.MicOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                                FilterChip(
                                    selected = participant.canPublishVideo,
                                    onClick = { onToggleVideoPermission(participant.uid, !participant.canPublishVideo) },
                                    label = { Text(if (participant.canPublishVideo) "Allow Cam" else "Cam Blocked", fontSize = 11.sp) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (participant.canPublishVideo) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                )
                                FilterChip(
                                    selected = participant.canPublishScreen,
                                    onClick = { onToggleScreenPermission(participant.uid, !participant.canPublishScreen) },
                                    label = { Text(if (participant.canPublishScreen) "Allow Share" else "Share Off", fontSize = 11.sp) }
                                )
                                if (isHost) {
                                    val isCoMod = participant.callRole == GroupCallRole.MODERATOR
                                    FilterChip(
                                        selected = isCoMod,
                                        onClick = { onToggleModerator(participant.uid, !isCoMod) },
                                        label = { Text(if (isCoMod) "Demote Mod" else "Make Mod", fontSize = 11.sp) },
                                        leadingIcon = {
                                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                    )
                                }
                                FilterChip(
                                    selected = false,
                                    onClick = { onRemoveParticipant(participant.uid) },
                                    label = { Text("Remove", fontSize = 11.sp, color = tokens.error) },
                                    leadingIcon = {
                                        Icon(Icons.Default.PersonRemove, contentDescription = null, tint = tokens.error, modifier = Modifier.size(14.dp))
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (invitableMembers.isNotEmpty()) {
                item(key = "invite_header") {
                    Spacer(modifier = Modifier.height(4.dp))
                    ZeroTraceSectionTag(
                        label = "Invite Group Members",
                        trailing = if (atCapacity) "Room Full (10/10)" else "${invitableMembers.size} available"
                    )
                }
                items(invitableMembers, key = { "invite_${it.uid}" }) { member ->
                    GlassCard(shape = config.shapes.cardShape) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarView(
                                name = member.displayName,
                                seed = member.avatarSeed.ifBlank { member.uid },
                                size = 36.dp,
                                showOnlineBadge = false
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member.displayName, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                                Text(member.role.name, fontSize = 11.sp, color = tokens.secondaryText)
                            }
                            OutlinedButton(
                                enabled = !atCapacity,
                                onClick = { onInviteMember(member.uid) }
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (atCapacity) "Full" else "Invite", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupCallDiscussionSheet(
    groupName: String,
    myUid: String,
    messages: List<Message>,
    reactionsByMessageId: Map<String, List<MessageReaction>>,
    canSendMessages: Boolean,
    canSendAnnouncements: Boolean,
    onSendMessage: (text: String, replyTo: Message?, isAnnouncement: Boolean) -> Unit,
    onToggleReaction: (messageId: String, emoji: String) -> Unit,
    onOpenFullGroupChat: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val config = LocalThemeConfig.current
    var draftText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<Message?>(null) }
    var asAnnouncement by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    ZeroTraceModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glassSurfaceColor(config.colors.isDark, elevated = true),
        maxHeightFraction = 0.88f
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Discussion",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryText
                    )
                    Text(
                        text = "$groupName • Stored in device SQLCipher group history",
                        fontSize = 11.5.sp,
                        color = tokens.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(onClick = onOpenFullGroupChat) {
                    Text("Open Chat", fontWeight = FontWeight.SemiBold, color = tokens.primaryAccent)
                }
            }

            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (messages.isEmpty()) {
                    item(key = "empty_discussion") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No discussion messages yet. Say hello to everyone in the call.",
                                fontSize = 13.sp,
                                color = tokens.secondaryText
                            )
                        }
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        val isMe = msg.senderId == myUid && msg.senderType == "HUMAN"
                        val msgReactions = reactionsByMessageId[msg.id].orEmpty()
                        GlassCard(
                            shape = RoundedCornerShape(14.dp),
                            selected = msg.isAnnouncement
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = when {
                                            isMe -> "You"
                                            msg.senderType == "BOT" -> "${msg.senderDisplayName ?: "Bot"} [BOT]"
                                            else -> msg.senderDisplayName ?: "Member"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (msg.isAnnouncement) tokens.warning else tokens.primaryAccent
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = timeFmt.format(Date(msg.timestamp)),
                                            fontSize = 10.5.sp,
                                            color = tokens.secondaryText
                                        )
                                        IconButton(
                                            onClick = { replyTarget = msg },
                                            modifier = Modifier.size(22.dp)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.Reply,
                                                contentDescription = "Reply",
                                                tint = tokens.secondaryText,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }

                                if (!msg.replyPreview.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = tokens.primaryAccent.copy(alpha = 0.10f)
                                    ) {
                                        Text(
                                            text = "${msg.replySenderName ?: "Reply"}: ${msg.replyPreview}",
                                            fontSize = 11.sp,
                                            color = tokens.secondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = if (msg.type == MessageType.ANNOUNCEMENT || msg.isAnnouncement) {
                                        "📢 ${msg.content}"
                                    } else {
                                        msg.content
                                    },
                                    fontSize = 13.5.sp,
                                    color = tokens.primaryText
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val counts = msgReactions.groupBy { it.emoji }
                                    counts.forEach { (emoji, list) ->
                                        val mine = list.any { it.reactorId == myUid }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (mine) tokens.primaryAccent.copy(alpha = 0.2f) else tokens.surface.copy(alpha = 0.8f),
                                            modifier = Modifier.clickable { onToggleReaction(msg.id, emoji) }
                                        ) {
                                            Text(
                                                text = "$emoji ${list.size}",
                                                fontSize = 11.sp,
                                                color = tokens.primaryText,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    listOf("👍", "❤️", "😂").forEach { quickEmoji ->
                                        if (quickEmoji !in counts.keys) {
                                            Text(
                                                text = quickEmoji,
                                                fontSize = 12.sp,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onToggleReaction(msg.id, quickEmoji) }
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            replyTarget?.let { reply ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.primaryAccent.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Replying to ${reply.senderDisplayName ?: "Member"}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.primaryAccent
                            )
                            Text(
                                text = reply.content,
                                fontSize = 11.5.sp,
                                color = tokens.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel reply", modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            if (canSendMessages) {
                if (canSendAnnouncements) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        FilterChip(
                            selected = asAnnouncement,
                            onClick = { asAnnouncement = !asAnnouncement },
                            label = { Text("Announcement", fontSize = 11.5.sp) },
                            leadingIcon = {
                                Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.warning.copy(alpha = 0.2f),
                                selectedLabelColor = tokens.warning
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        placeholder = { Text("Message group during call...", fontSize = 13.sp) },
                        maxLines = 3,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = tokens.primaryAccent,
                            unfocusedBorderColor = tokens.divider
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = draftText.trim().isNotBlank(),
                        onClick = {
                            val toSend = draftText.trim()
                            val reply = replyTarget
                            val ann = asAnnouncement
                            draftText = ""
                            replyTarget = null
                            asAnnouncement = false
                            onSendMessage(toSend, reply, ann)
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (draftText.trim().isNotBlank()) tokens.primaryAccent else tokens.divider
                            )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send discussion message",
                            tint = tokens.onAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                Text(
                    text = "Only group admins can send messages in this group.",
                    fontSize = 12.sp,
                    color = tokens.secondaryText,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupCallSettingsSheet(
    settings: GroupCallControlSettings,
    encryptionNotice: String,
    onUpdateSettings: (GroupCallControlSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val config = LocalThemeConfig.current

    ZeroTraceModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glassSurfaceColor(config.colors.isDark, elevated = true),
        maxHeightFraction = 0.85f
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Group Call Settings",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.primaryText
            )

            Surface(
                shape = config.shapes.cardShape,
                color = tokens.primaryAccent.copy(alpha = 0.12f),
                border = BorderStroke(0.8.dp, tokens.primaryAccent.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.primaryAccent)
                    Column {
                        Text("Transport Security", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = tokens.primaryText)
                        Text(
                            text = encryptionNotice.ifBlank {
                                "Media protected in transit with DTLS-SRTP and WSS via SFU. Group discussion messages are persisted in local SQLCipher."
                            },
                            fontSize = 11.5.sp,
                            color = tokens.secondaryText
                        )
                    }
                }
            }

            ZeroTraceSectionTag(label = "Video Quality")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GroupCallVideoQuality.entries.forEach { quality ->
                    FilterChip(
                        selected = settings.videoQuality == quality,
                        onClick = { onUpdateSettings(settings.copy(videoQuality = quality)) },
                        label = { Text(quality.label, fontSize = 11.5.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            SettingToggleRow(
                title = "Noise Suppression",
                subtitle = "Reduce background room noise on microphone",
                checked = settings.noiseSuppression,
                onCheckedChange = { onUpdateSettings(settings.copy(noiseSuppression = it)) }
            )
            SettingToggleRow(
                title = "Echo Cancellation",
                subtitle = "Prevent speaker playback from feeding back",
                checked = settings.echoCancellation,
                onCheckedChange = { onUpdateSettings(settings.copy(echoCancellation = it)) }
            )
            SettingToggleRow(
                title = "Mirror Front Camera",
                subtitle = "Display self-preview mirrored horizontally",
                checked = settings.mirrorFrontCamera,
                onCheckedChange = { onUpdateSettings(settings.copy(mirrorFrontCamera = it)) }
            )
            SettingToggleRow(
                title = "Low Data Mode",
                subtitle = "Disable simulcast upper layers to reduce bandwidth",
                checked = settings.lowDataMode,
                onCheckedChange = { onUpdateSettings(settings.copy(lowDataMode = it)) }
            )
            SettingToggleRow(
                title = "Auto-Pause Video on Weak Network",
                subtitle = "Protect voice clarity when connection drops",
                checked = settings.autoVideoOffOnPoorNetwork,
                onCheckedChange = { onUpdateSettings(settings.copy(autoVideoOffOnPoorNetwork = it)) }
            )
            SettingToggleRow(
                title = "Screen Share Device Audio (Android 10+)",
                subtitle = "Include app playback audio when supported & permitted",
                checked = settings.shareScreenAudio,
                onCheckedChange = { onUpdateSettings(settings.copy(shareScreenAudio = it)) }
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
            Text(subtitle, fontSize = 11.5.sp, color = tokens.secondaryText)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
        )
    }
}

@Composable
fun FloatingGroupCallPill(
    state: GroupCallUiState,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    val config = LocalThemeConfig.current
    val callInfo = state.callInfo ?: return
    val count = maxOf(state.participants.size, callInfo.activeParticipantCount, 1)

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = glassSurfaceColor(config.colors.isDark, elevated = true).copy(alpha = 0.95f),
            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.65f)),
            shadowElevation = 10.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .clickable(onClick = onExpand)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(tokens.primaryAccent.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PhoneInTalk,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = callInfo.groupName.ifBlank { "Group Call" },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatGroupCallDuration(state.durationSeconds)} • $count/$MAX_GROUP_CALL_PARTICIPANTS in call" +
                            if (state.unreadDiscussionCount > 0) " • ${state.unreadDiscussionCount} new chat" else "",
                        style = ZeroTraceNumericStyle,
                        fontSize = 11.sp,
                        color = tokens.secondaryAccent
                    )
                }
                IconButton(onClick = onToggleMute, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (state.isLocalMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (state.isLocalMuted) "Unmute" else "Mute",
                        tint = if (state.isLocalMuted) tokens.error else tokens.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onLeave, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "Leave group call",
                        tint = tokens.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
