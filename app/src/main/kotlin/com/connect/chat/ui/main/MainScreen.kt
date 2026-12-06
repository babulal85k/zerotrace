package com.connect.chat.ui.main

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.connect.chat.AudioCall
import com.connect.chat.BlockedContacts
import com.connect.chat.ChatDetail
import com.connect.chat.ConnectApp
import com.connect.chat.DevicePrivacyInfo
import com.connect.chat.EncryptionInfo
import com.connect.chat.GlobalSearch
import com.connect.chat.Profile
import com.connect.chat.StorageManagement
import com.connect.chat.VideoCall
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.firebase.LiveTextDraft
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.ui.calls.CallsTabContent
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.NewChatSheetMode
import com.connect.chat.ui.common.NewConversationBottomSheet
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.common.PinEntryDialog
import com.connect.chat.ui.components.EmptyChatsState
import com.connect.chat.ui.components.ZeroTraceBottomNav
import com.connect.chat.ui.components.ZeroTraceFab
import com.connect.chat.ui.settings.SettingsTabContent
import com.connect.chat.ui.status.StatusTabContent
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.ConnectCheckmarkBlue
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalReduceMotion
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.glassHeaderColor
import com.connect.chat.ui.vault.VaultTabContent
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onNavigate: (NavKey) -> Unit,
    requestedTab: Int? = null,
    onRequestedTabConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val reduceMotion = LocalReduceMotion.current
    val app = ConnectApp.instance
    val repository = app.repository
    val relayManager = app.firebaseRelay
    val authManager = app.authManager
    val callManager = app.callManager
    val appLockManager = app.appLockManager
    val chatPreferences = app.chatPreferences

    val conversations by repository.getConversationsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val callRecords by repository.getCallRecordsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val contacts by repository.getContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val statuses by repository.getStatusesFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val incomingLiveDrafts by relayManager.incomingLiveDrafts.collectAsStateWithLifecycle()
    val authState by authManager.authState.collectAsStateWithLifecycle()
    val hasPinSet by appLockManager.hasPinSet.collectAsStateWithLifecycle()
    val isAppLockEnabled by appLockManager.isAppLockEnabled.collectAsStateWithLifecycle()
    val defaultRealtimeText by chatPreferences.defaultRealtimeText.collectAsStateWithLifecycle()
    val shareOnlineStatus by chatPreferences.shareOnlineStatus.collectAsStateWithLifecycle()
    val storageStats by repository.getStorageStatsFlow().collectAsStateWithLifecycle(
        initialValue = StorageStats(0, 0, 0, 0L, 0L)
    )
    val firebaseStatus by relayManager.connectionStatus.collectAsStateWithLifecycle()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            selectedTabIndex = requestedTab.coerceIn(0, 4)
            onRequestedTabConsumed()
        }
    }
    var openStatusCreatorTrigger by remember { mutableIntStateOf(0) }
    var showNewChatSheet by remember { mutableStateOf(false) }
    var sheetInitialMode by remember { mutableStateOf(NewChatSheetMode.FIND_PEOPLE) }
    var selectedChatForMenu by remember { mutableStateOf<Conversation?>(null) }
    var chatPendingDelete by remember { mutableStateOf<Conversation?>(null) }
    var contactPendingDelete by remember { mutableStateOf<Conversation?>(null) }
    var chatPendingUnlockOpen by remember { mutableStateOf<Conversation?>(null) }
    var chatPendingToggleLock by remember { mutableStateOf<Conversation?>(null) }
    var showArchivedChats by remember { mutableStateOf(false) }
    var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var permissionMissingMessage by remember { mutableStateOf<String?>(null) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val authedUser = authState as? AuthState.Authenticated

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingCallAction
        pendingCallAction = null
        if (results.values.all { it }) {
            action?.invoke()
        } else {
            permissionMissingMessage = "Microphone and Camera permissions are required for audio/video calls."
        }
    }

    fun runWithCallPermissions(callType: CallType, action: () -> Unit) {
        val granted = if (callType == CallType.VIDEO) {
            PermissionUtils.hasVideoCallPermissions(context)
        } else {
            PermissionUtils.hasMicPermission(context)
        }
        if (granted) {
            action()
        } else {
            pendingCallAction = action
            val perms = if (callType == CallType.VIDEO) {
                PermissionUtils.videoCallPermissions()
            } else {
                PermissionUtils.audioCallPermissions()
            }
            callPermissionLauncher.launch(perms)
        }
    }

    if (permissionMissingMessage != null) {
        AlertDialog(
            onDismissRequest = { permissionMissingMessage = null },
            title = { Text("Permission Required") },
            text = { Text(permissionMissingMessage!!) },
            confirmButton = {
                Button(
                    onClick = {
                        permissionMissingMessage = null
                        PermissionUtils.openAppSettings(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = Color(0xFF02281F))
                ) {
                    Text("Open Settings", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { permissionMissingMessage = null }) { Text("Cancel") }
            }
        )
    }

    if (deleteAccountError != null) {
        AlertDialog(
            onDismissRequest = { deleteAccountError = null },
            title = { Text("Account Deletion") },
            text = { Text(deleteAccountError!!) },
            confirmButton = {
                TextButton(onClick = { deleteAccountError = null }) { Text("OK") }
            }
        )
    }

    chatPendingUnlockOpen?.let { lockedConv ->
        PinEntryDialog(
            title = "Unlock ${lockedConv.contactName}",
            subtitle = "This chat is locked. Enter your PIN or use biometrics to open.",
            isSettingNewPin = false,
            appLockManager = appLockManager,
            onDismiss = { chatPendingUnlockOpen = null },
            onSuccess = {
                val target = lockedConv
                chatPendingUnlockOpen = null
                onNavigate(ChatDetail(target.id, target.contactId, target.contactName))
            }
        )
    }

    chatPendingToggleLock?.let { targetConv ->
        PinEntryDialog(
            title = if (!hasPinSet) "Set Chat Lock PIN" else if (targetConv.isLocked) "Unlock Chat" else "Lock Chat",
            subtitle = if (!hasPinSet) {
                "Create a 4-6 digit PIN to lock chats on this device."
            } else if (targetConv.isLocked) {
                "Enter your PIN to unlock ${targetConv.contactName}'s chat."
            } else {
                "Enter your PIN to lock ${targetConv.contactName}'s chat."
            },
            isSettingNewPin = !hasPinSet,
            appLockManager = appLockManager,
            onDismiss = { chatPendingToggleLock = null },
            onSuccess = {
                val conv = targetConv
                chatPendingToggleLock = null
                scope.launch { repository.setConversationLocked(conv.id, !conv.isLocked) }
            }
        )
    }

    // Long-press contextual menu bottom sheet
    selectedChatForMenu?.let { conv ->
        ModalBottomSheet(
            onDismissRequest = { selectedChatForMenu = null },
            containerColor = if (tokens.isDark) tokens.secondaryBg else tokens.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = conv.contactName,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryText
                )
                Text(
                    text = conv.contactPhoneOrHandle,
                    fontSize = 12.sp,
                    color = tokens.secondaryText
                )
                HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))

                ChatActionSheetItem(
                    icon = Icons.Default.PushPin,
                    label = if (conv.isPinned) "Unpin conversation" else "Pin conversation",
                    tint = tokens.primaryAccent,
                    onClick = {
                        selectedChatForMenu = null
                        scope.launch { repository.setConversationPinned(conv.id, !conv.isPinned) }
                    }
                )
                ChatActionSheetItem(
                    icon = if (conv.isMuted) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    label = if (conv.isMuted) "Unmute notifications" else "Mute notifications",
                    tint = tokens.primaryAccent,
                    onClick = {
                        selectedChatForMenu = null
                        scope.launch { repository.setConversationMuted(conv.id, !conv.isMuted) }
                    }
                )
                ChatActionSheetItem(
                    icon = if (conv.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                    label = if (conv.isArchived) "Unarchive conversation" else "Archive conversation",
                    tint = tokens.primaryAccent,
                    onClick = {
                        selectedChatForMenu = null
                        scope.launch { repository.setConversationArchived(conv.id, !conv.isArchived) }
                    }
                )
                ChatActionSheetItem(
                    icon = if (conv.isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                    label = if (conv.isLocked) "Unlock chat" else "Lock chat",
                    tint = tokens.warning,
                    onClick = {
                        selectedChatForMenu = null
                        chatPendingToggleLock = conv
                    }
                )
                HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 4.dp))
                ChatActionSheetItem(
                    icon = Icons.Default.DeleteOutline,
                    label = "Delete conversation",
                    tint = tokens.error,
                    onClick = {
                        selectedChatForMenu = null
                        chatPendingDelete = conv
                    }
                )
                ChatActionSheetItem(
                    icon = Icons.Default.PersonRemove,
                    label = "Delete Contact ID & Chat",
                    tint = tokens.error,
                    onClick = {
                        selectedChatForMenu = null
                        contactPendingDelete = conv
                    }
                )
            }
        }
    }

    chatPendingDelete?.let { conv ->
        AlertDialog(
            onDismissRequest = { chatPendingDelete = null },
            title = { Text("Delete Conversation?") },
            text = { Text("Delete all messages with ${conv.contactName} from this device?") },
            confirmButton = {
                Button(
                    onClick = {
                        chatPendingDelete = null
                        scope.launch { repository.deleteConversation(conv.id) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { chatPendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    contactPendingDelete?.let { conv ->
        AlertDialog(
            onDismissRequest = { contactPendingDelete = null },
            title = { Text("Delete Saved Contact ID?") },
            text = {
                Text("Remove ${conv.contactName} (${conv.contactPhoneOrHandle}) and delete all local messages from this device?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        contactPendingDelete = null
                        scope.launch { repository.deleteContact(conv.contactId) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) { Text("Delete ID") }
            },
            dismissButton = {
                TextButton(onClick = { contactPendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showNewChatSheet) {
        NewConversationBottomSheet(
            contacts = contacts,
            initialMode = sheetInitialMode,
            onSearchRemoteUsers = { query -> relayManager.searchUsersByEmailOrPhone(query) },
            onDismiss = { showNewChatSheet = false },
            onSaveContact = { contact ->
                scope.launch {
                    val savedContact = contact.copy(isSaved = true)
                    val convId = repository.startOrGetConversation(savedContact)
                    val isDemo = savedContact.id in setOf("c_sarah", "c_alex", "c_connect_team")
                    if (!isDemo) {
                        val me = repository.getCurrentUser()
                        val myId = me.email ?: me.phoneNumber ?: me.phoneOrHandle
                        val inviteMsg = repository.sendMessage(
                            conversationId = convId,
                            recipientId = savedContact.id,
                            content = "👋 ${me.name} ($myId) saved your ZeroTrace ID. Save theirs to chat & video call!",
                            type = MessageType.SYSTEM
                        )
                        relayManager.sendTransitMessage(inviteMsg, savedContact.id)
                    }
                }
            },
            onDeleteContact = { contact ->
                scope.launch { repository.deleteContact(contact.id) }
            },
            onSelectContact = { contact ->
                showNewChatSheet = false
                scope.launch {
                    val convId = repository.startOrGetConversation(contact.copy(isSaved = true))
                    onNavigate(ChatDetail(convId, contact.id, contact.name))
                }
            },
            onStartAudioCall = { contact ->
                showNewChatSheet = false
                runWithCallPermissions(CallType.AUDIO) {
                    scope.launch {
                        repository.startOrGetConversation(contact.copy(isSaved = true))
                        callManager.startCall(contact.id, contact.name, contact.id, CallType.AUDIO)
                        onNavigate(AudioCall(contact.id, contact.name))
                    }
                }
            },
            onStartVideoCall = { contact ->
                showNewChatSheet = false
                runWithCallPermissions(CallType.VIDEO) {
                    scope.launch {
                        repository.startOrGetConversation(contact.copy(isSaved = true))
                        callManager.startCall(contact.id, contact.name, contact.id, CallType.VIDEO)
                        onNavigate(VideoCall(contact.id, contact.name))
                    }
                }
            }
        )
    }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        Brush.linearGradient(listOf(tokens.primaryAccent, tokens.secondaryAccent))
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = Color(0xFF02281F),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "ZeroTrace",
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.primaryText
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = tokens.primaryAccent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.6.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onNavigate(DevicePrivacyInfo) }
                                    .semantics { contentDescription = "Device-Only Privacy Architecture Details" }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Device-Only",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.primaryAccent
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { onNavigate(GlobalSearch) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = "Global Search",
                                tint = tokens.primaryText
                            )
                        }
                        if (authedUser != null) {
                            Box(
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { onNavigate(Profile) }
                                    .semantics { contentDescription = "Open Profile" },
                                contentAlignment = Alignment.Center
                            ) {
                                AvatarView(
                                    name = authedUser.displayName,
                                    seed = authedUser.avatarSeed,
                                    size = 34.dp,
                                    isOnline = shareOnlineStatus,
                                    photoPath = authedUser.avatarPhotoPath
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = glassHeaderColor(tokens.isDark)
                    )
                )
            },
            bottomBar = {
                val totalUnread = conversations.filter { !it.isMuted }.sumOf { it.unreadCount }
                val myId = authedUser?.uid ?: ""
                val unviewedStatuses = statuses.count { it.ownerId != myId && !it.isViewed }
                val missedCalls = callRecords.count { it.direction == CallDirection.MISSED }

                ZeroTraceBottomNav(
                    selectedIndex = selectedTabIndex,
                    unreadChatsCount = totalUnread,
                    unviewedStatusCount = unviewedStatuses,
                    missedCallsCount = missedCalls,
                    onSelectTab = { selectedTabIndex = it }
                )
            },
            floatingActionButton = {
                when (selectedTabIndex) {
                    0 -> ZeroTraceFab(
                        icon = Icons.Default.AddComment,
                        contentDescription = "New Conversation",
                        onClick = {
                            sheetInitialMode = NewChatSheetMode.FIND_PEOPLE
                            showNewChatSheet = true
                        }
                    )
                    1 -> ZeroTraceFab(
                        icon = Icons.Default.Add,
                        contentDescription = "Add Status",
                        onClick = { openStatusCreatorTrigger++ }
                    )
                    2 -> ZeroTraceFab(
                        icon = Icons.Default.Call,
                        contentDescription = "New Call",
                        onClick = {
                            sheetInitialMode = NewChatSheetMode.NEW_CONVERSATION
                            showNewChatSheet = true
                        }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val animMs = if (reduceMotion) 0 else 180
                AnimatedContent(
                    targetState = selectedTabIndex,
                    transitionSpec = {
                        fadeIn(tween(animMs)) togetherWith fadeOut(tween(animMs))
                    },
                    label = "mainTabContent"
                ) { tabIndex ->
                    when (tabIndex) {
                        0 -> ChatsTabContent(
                            conversations = conversations,
                            incomingLiveDrafts = incomingLiveDrafts,
                            showArchived = showArchivedChats,
                            onToggleArchived = { showArchivedChats = !showArchivedChats },
                            onConversationClick = { conv ->
                                if (conv.isLocked) {
                                    chatPendingUnlockOpen = conv
                                } else {
                                    onNavigate(ChatDetail(conv.id, conv.contactId, conv.contactName))
                                }
                            },
                            onConversationLongClick = { conv -> selectedChatForMenu = conv },
                            onSwipePin = { conv ->
                                scope.launch { repository.setConversationPinned(conv.id, !conv.isPinned) }
                            },
                            onSwipeMute = { conv ->
                                scope.launch { repository.setConversationMuted(conv.id, !conv.isMuted) }
                            },
                            onStartConversation = {
                                sheetInitialMode = NewChatSheetMode.NEW_CONVERSATION
                                showNewChatSheet = true
                            },
                            onFindPeople = {
                                sheetInitialMode = NewChatSheetMode.FIND_PEOPLE
                                showNewChatSheet = true
                            }
                        )
                        1 -> {
                            val myId = authedUser?.uid ?: ""
                            val savedContactsCount = remember(contacts, myId) {
                                contacts.count {
                                    it.isSaved && it.id != myId &&
                                        it.id !in setOf("c_sarah", "c_connect_team", "c_alex")
                                }
                            }
                            StatusTabContent(
                                myUserId = myId,
                                myName = authedUser?.displayName ?: "You",
                                myAvatarSeed = authedUser?.avatarSeed ?: myId,
                                myAvatarPhotoPath = authedUser?.avatarPhotoPath,
                                savedContactsCount = savedContactsCount,
                                statuses = statuses,
                                openCreatorTrigger = openStatusCreatorTrigger,
                                onCreateTextStatus = { text, bgHex ->
                                    val item = repository.createMyStatus(
                                        mediaType = StatusMediaType.TEXT,
                                        textContent = text,
                                        backgroundColorHex = bgHex
                                    )
                                    relayManager.publishStatusToSavedContacts(item)
                                },
                                onCreateMediaStatus = { info, caption ->
                                    val mediaType = if (info.messageType == MessageType.VIDEO) {
                                        StatusMediaType.VIDEO
                                    } else {
                                        StatusMediaType.IMAGE
                                    }
                                    val item = repository.createMyStatus(
                                        mediaType = mediaType,
                                        caption = caption,
                                        mediaLocalPath = info.localPath,
                                        mediaMimeType = info.mimeType,
                                        mediaSizeBytes = info.sizeBytes,
                                        mediaDurationSeconds = info.durationSeconds
                                    )
                                    relayManager.publishStatusToSavedContacts(item)
                                },
                                onMarkStatusViewed = { statusId ->
                                    scope.launch { repository.markStatusViewed(statusId) }
                                },
                                onDeleteMyStatus = { statusId ->
                                    scope.launch {
                                        repository.deleteMyStatus(statusId)
                                        relayManager.revokeStatusFromSavedContacts(statusId)
                                    }
                                },
                                onReplyToStatus = { ownerId, ownerName, replyText ->
                                    scope.launch {
                                        val contact = repository.getContact(ownerId)
                                        val convId = if (contact != null) {
                                            repository.startOrGetConversation(contact)
                                        } else {
                                            "conv_$ownerId"
                                        }
                                        val msg = repository.sendMessage(
                                            conversationId = convId,
                                            recipientId = ownerId,
                                            content = "Replied to $ownerName's status: $replyText",
                                            type = MessageType.TEXT
                                        )
                                        relayManager.sendTransitMessage(msg, ownerId)
                                    }
                                }
                            )
                        }
                        2 -> CallsTabContent(
                            calls = callRecords,
                            onCallBack = { record, callType ->
                                runWithCallPermissions(callType) {
                                    callManager.startCall(record.contactId, record.contactName, record.contactAvatarSeed, callType)
                                    if (callType == CallType.VIDEO) {
                                        onNavigate(VideoCall(record.contactId, record.contactName))
                                    } else {
                                        onNavigate(AudioCall(record.contactId, record.contactName))
                                    }
                                }
                            },
                            onNewCall = {
                                sheetInitialMode = NewChatSheetMode.NEW_CONVERSATION
                                showNewChatSheet = true
                            }
                        )
                        3 -> VaultTabContent(
                            storageStats = storageStats,
                            onClearCache = { scope.launch { repository.clearDeviceData() } },
                            onReseedSampleData = { scope.launch { repository.seedSampleData() } }
                        )
                        4 -> SettingsTabContent(
                            firebaseStatus = firebaseStatus,
                            authState = authState,
                            appLockManager = appLockManager,
                            chatPreferences = chatPreferences,
                            isAppLockEnabled = isAppLockEnabled,
                            hasPinSet = hasPinSet,
                            defaultRealtimeText = defaultRealtimeText,
                            onOpenProfile = { onNavigate(Profile) },
                            onOpenBlockedContacts = { onNavigate(BlockedContacts) },
                            onOpenStorageManagement = { onNavigate(StorageManagement) },
                            onOpenEncryptionInfo = { onNavigate(EncryptionInfo) },
                            onOpenPrivacyInfo = { onNavigate(DevicePrivacyInfo) },
                            onUpdateProfile = { name, status, email, phone, seed ->
                                authManager.updateProfile(name, status, email, phone, seed)
                            },
                            onUpdateProfilePhoto = { uri -> authManager.updateProfilePhoto(uri) },
                            onUpdateContactIds = { newEmail, newPhone ->
                                authManager.updateSecondaryContactInfo(newEmail, newPhone)
                            },
                            onSignOut = {
                                relayManager.onUserSignedOut()
                                authManager.signOut()
                            },
                            onDeleteAccount = {
                                authManager.deleteAccount(
                                    onDeleteFirebaseData = { uid ->
                                        relayManager.deleteCurrentUserFromFirebase(uid)
                                    },
                                    onClearLocalLock = {
                                        appLockManager.clearLockData()
                                        chatPreferences.clearAll()
                                    },
                                    onResult = { success, errorMsg ->
                                        if (!success && !errorMsg.isNullOrBlank()) {
                                            deleteAccountError = errorMsg
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatActionSheetItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = if (tint == tokens.error) tint else tokens.primaryText
        )
    }
}

@Composable
fun ChatsTabContent(
    conversations: List<Conversation>,
    incomingLiveDrafts: Map<String, LiveTextDraft> = emptyMap(),
    showArchived: Boolean = false,
    onToggleArchived: () -> Unit = {},
    onConversationClick: (Conversation) -> Unit,
    onConversationLongClick: (Conversation) -> Unit = {},
    onSwipePin: (Conversation) -> Unit = {},
    onSwipeMute: (Conversation) -> Unit = {},
    onStartConversation: () -> Unit = {},
    onFindPeople: () -> Unit = {}
) {
    val tokens = LocalZeroTraceTokens.current
    val archivedConvs = remember(conversations) { conversations.filter { it.isArchived } }
    val activeConvs = remember(conversations) { conversations.filter { !it.isArchived } }

    if (conversations.isEmpty()) {
        EmptyChatsState(
            onStartConversation = onStartConversation,
            onFindPeople = onFindPeople
        )
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 104.dp)
        ) {
            if (archivedConvs.isNotEmpty()) {
                item(key = "archived_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleArchived)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(tokens.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Archive,
                                contentDescription = "Archived",
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "Archived (${archivedConvs.size})",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.primaryText,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showArchived) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = tokens.secondaryText
                        )
                    }
                    HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                }

                if (showArchived) {
                    items(archivedConvs, key = { "arch_${it.id}" }) { conv ->
                        SwipeableConversationRow(
                            conv = conv,
                            liveDraft = incomingLiveDrafts[conv.contactId],
                            onClick = { onConversationClick(conv) },
                            onLongClick = { onConversationLongClick(conv) },
                            onSwipePin = { onSwipePin(conv) },
                            onSwipeMute = { onSwipeMute(conv) }
                        )
                    }
                    item(key = "archived_footer") {
                        HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
            }

            items(activeConvs, key = { it.id }) { conv ->
                SwipeableConversationRow(
                    conv = conv,
                    liveDraft = incomingLiveDrafts[conv.contactId],
                    onClick = { onConversationClick(conv) },
                    onLongClick = { onConversationLongClick(conv) },
                    onSwipePin = { onSwipePin(conv) },
                    onSwipeMute = { onSwipeMute(conv) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableConversationRow(
    conv: Conversation,
    liveDraft: LiveTextDraft?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipePin: () -> Unit,
    onSwipeMute: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val dismissState = rememberSwipeToDismissBoxState()

    LaunchedEffect(dismissState.currentValue) {
        when (dismissState.currentValue) {
            SwipeToDismissBoxValue.StartToEnd -> {
                onSwipePin()
                dismissState.reset()
            }
            SwipeToDismissBoxValue.EndToStart -> {
                onSwipeMute()
                dismissState.reset()
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> tokens.primaryAccent.copy(alpha = 0.22f)
                SwipeToDismissBoxValue.EndToStart -> tokens.warning.copy(alpha = 0.22f)
                SwipeToDismissBoxValue.Settled -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(ZeroTraceRadius.lg))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                    else -> Alignment.CenterEnd
                }
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PushPin, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (conv.isPinned) "Unpin" else "Pin", color = tokens.primaryAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (conv.isMuted) "Unmute" else "Mute", color = tokens.warning, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            if (conv.isMuted) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            tint = tokens.warning,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    ) {
        ConversationRowItem(
            conv = conv,
            liveDraft = liveDraft,
            onClick = onClick,
            onLongClick = onLongClick
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationRowItem(
    conv: Conversation,
    liveDraft: LiveTextDraft? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val tokens = LocalZeroTraceTokens.current
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val formattedTime = timeFormatter.format(Date(conv.lastMessageTimestamp))

    GlassCard(
        shape = RoundedCornerShape(ZeroTraceRadius.lg),
        selected = conv.unreadCount > 0 || conv.isPinned,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(ZeroTraceRadius.lg))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarView(
                name = conv.contactName,
                seed = conv.contactId,
                size = 52.dp,
                isOnline = conv.isOnline
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = conv.contactName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.primaryText,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedTime,
                        fontSize = 12.sp,
                        color = if (conv.unreadCount > 0) tokens.primaryAccent else tokens.secondaryText
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!conv.isLocked && liveDraft != null) {
                        Icon(Icons.Default.Bolt, contentDescription = "Live", tint = tokens.primaryAccent, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                    } else if (!conv.isLocked) {
                        when (conv.lastMessageStatus) {
                            MessageStatus.SENDING -> {
                                Icon(Icons.Default.Schedule, contentDescription = "Sending", tint = tokens.secondaryText, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            MessageStatus.SENT -> {
                                Icon(Icons.Default.Done, contentDescription = "Sent", tint = tokens.secondaryText, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            MessageStatus.DELIVERED -> {
                                Icon(Icons.Default.DoneAll, contentDescription = "Delivered", tint = tokens.secondaryText, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            MessageStatus.READ -> {
                                Icon(Icons.Default.DoneAll, contentDescription = "Read", tint = ConnectCheckmarkBlue, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                        }
                    } else {
                        Icon(Icons.Default.Lock, contentDescription = "Locked", tint = tokens.warning, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                    }

                    Text(
                        text = when {
                            conv.isLocked -> "Locked chat • Tap to unlock"
                            liveDraft != null -> "Live: ${liveDraft.text}"
                            else -> conv.lastMessage
                        },
                        fontSize = 14.sp,
                        color = if (!conv.isLocked && liveDraft != null) tokens.primaryAccent else tokens.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (conv.isMuted) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Muted",
                            tint = tokens.secondaryText,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    if (conv.isPinned) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = "Pinned",
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    if (conv.unreadCount > 0) {
                        Spacer(modifier = Modifier.width(7.dp))
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(tokens.primaryAccent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (conv.unreadCount > 99) "99" else conv.unreadCount.toString(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF02281F)
                            )
                        }
                    }

                    IconButton(
                        onClick = onLongClick,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Chat Options",
                            tint = tokens.secondaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
