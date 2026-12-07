package com.connect.chat.ui.main

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.connect.chat.AudioCall
import com.connect.chat.BlockedContacts
import com.connect.chat.BusinessAccount
import com.connect.chat.BusinessDiscovery
import com.connect.chat.ChatDetail
import com.connect.chat.ConnectApp
import com.connect.chat.DevicePrivacyInfo
import com.connect.chat.EncryptionInfo
import com.connect.chat.GlobalSearch
import com.connect.chat.InviteFriends
import com.connect.chat.Profile
import com.connect.chat.StorageManagement
import com.connect.chat.SubscriptionPlans
import com.connect.chat.SubscriptionStatus
import com.connect.chat.VideoCall
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.firebase.ContactPresence
import com.connect.chat.data.firebase.LiveTextDraft
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.data.local.models.StorageStats
import android.widget.Toast
import com.connect.chat.ui.calls.CallsTabContent
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.NewChatSheetMode
import com.connect.chat.ui.common.NewConversationBottomSheet
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.common.PinEntryDialog
import com.connect.chat.ui.common.SystemAnnouncementBanner
import com.connect.chat.ui.components.EmptyChatsState
import com.connect.chat.ui.components.ZeroTraceBottomNav
import com.connect.chat.ui.components.ZeroTraceBrandMark
import com.connect.chat.ui.components.ZeroTraceFab
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.settings.SettingsTabContent
import com.connect.chat.ui.status.StatusTabContent
import com.connect.chat.ui.subscription.ProUpgradeSheet
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalReduceMotion
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.vault.VaultTabContent
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ChatListFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    PINNED("Pinned"),
    ARCHIVED("Archived")
}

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
    val contactPresence by relayManager.contactPresence.collectAsStateWithLifecycle()
    val contactAvatarPhotos by relayManager.contactAvatarPhotos.collectAsStateWithLifecycle()
    val authState by authManager.authState.collectAsStateWithLifecycle()
    val hasPinSet by appLockManager.hasPinSet.collectAsStateWithLifecycle()
    val isAppLockEnabled by appLockManager.isAppLockEnabled.collectAsStateWithLifecycle()
    val defaultRealtimeText by chatPreferences.defaultRealtimeText.collectAsStateWithLifecycle()
    val shareOnlineStatus by chatPreferences.shareOnlineStatus.collectAsStateWithLifecycle()
    val storageStats by repository.getStorageStatsFlow().collectAsStateWithLifecycle(
        initialValue = StorageStats(0, 0, 0, 0L, 0L)
    )
    val firebaseStatus by relayManager.connectionStatus.collectAsStateWithLifecycle()
    val userSubscription by relayManager.currentUserSubscription.collectAsStateWithLifecycle()
    val verifiedEntitlements by app.entitlementService.entitlements.collectAsStateWithLifecycle()
    val userModeration by relayManager.currentUserModeration.collectAsStateWithLifecycle()
    val systemConfig by relayManager.systemConfig.collectAsStateWithLifecycle()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var proUpgradeFeature by remember { mutableStateOf<String?>(null) }
    var dismissedAnnouncementKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            selectedTabIndex = requestedTab.coerceIn(0, 4)
            onRequestedTabConsumed()
        }
    }

    LaunchedEffect(contacts, authState) {
        if (authState is AuthState.Authenticated) {
            relayManager.observeContactsPresence(contacts)
            relayManager.observeContactsAvatars(contacts)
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
    var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var permissionMissingMessage by remember { mutableStateOf<String?>(null) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val authedUser = authState as? AuthState.Authenticated

    // Strictly real Firebase RTDB presence only (demo contacts are never added to contactPresence)
    val realOnlineContacts = remember(contacts, contactPresence) {
        contacts.filter { contact ->
            contact.isSaved && !contact.isBlocked && (contactPresence[contact.id]?.isOnline == true)
        }
    }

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
        if (!userModeration.canMakeCalls) {
            Toast.makeText(context, "Calling has been restricted by an administrator.", Toast.LENGTH_LONG).show()
            return
        }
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

    proUpgradeFeature?.let { feature ->
        if (systemConfig.subscriptionsMenuEnabled) {
            ProUpgradeSheet(
                featureName = feature,
                subscription = userSubscription,
                onDismiss = { proUpgradeFeature = null },
                onViewAllPlans = { onNavigate(SubscriptionPlans) }
            )
        } else {
            proUpgradeFeature = null
            Toast.makeText(
                context,
                "$feature requires an active plan assigned by your administrator.",
                Toast.LENGTH_SHORT
            ).show()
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
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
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
        val searchRevision by relayManager.searchRevision.collectAsStateWithLifecycle()
        NewConversationBottomSheet(
            contacts = contacts,
            contactAvatarPhotos = contactAvatarPhotos,
            initialMode = sheetInitialMode,
            searchRevision = searchRevision,
            onSearchRemoteUsers = { query, channel -> relayManager.searchUsersByEmailOrPhone(query, channel) },
            onDiscoverContacts = { identifiers -> relayManager.discoverContactsFromAddressBook(identifiers) },
            onVerifyDiscoverable = { targetUid, channel -> relayManager.verifyTargetDiscoverable(targetUid, channel) },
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
                    Toast.makeText(context, "Saved ${savedContact.name}", Toast.LENGTH_SHORT).show()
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
            },
            onOpenInviteFriends = {
                showNewChatSheet = false
                onNavigate(InviteFriends)
            }
        )
    }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            topBar = {
                ZeroTraceHudHeader(
                    selectedTabIndex = selectedTabIndex,
                    authedUser = authedUser,
                    shareOnlineStatus = shareOnlineStatus,
                    onOpenPrivacyInfo = { onNavigate(DevicePrivacyInfo) },
                    onOpenSearch = { onNavigate(GlobalSearch) },
                    onOpenProfile = { onNavigate(Profile) }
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
                val fabAnimMs = if (reduceMotion) 0 else 200
                AnimatedVisibility(
                    visible = selectedTabIndex in 0..2,
                    enter = scaleIn(initialScale = 0.8f, animationSpec = tween(fabAnimMs)) + fadeIn(tween(fabAnimMs)),
                    exit = scaleOut(targetScale = 0.8f, animationSpec = tween(fabAnimMs)) + fadeOut(tween(fabAnimMs))
                ) {
                    val fabIcon = when (selectedTabIndex) {
                        1 -> Icons.Default.Add
                        2 -> Icons.Default.Call
                        else -> Icons.Default.AddComment
                    }
                    val fabLabel = when (selectedTabIndex) {
                        1 -> "Add Status"
                        2 -> "New Call"
                        else -> "New Conversation"
                    }
                    ZeroTraceFab(
                        icon = fabIcon,
                        contentDescription = fabLabel,
                        onClick = {
                            when (selectedTabIndex) {
                                1 -> openStatusCreatorTrigger++
                                2 -> {
                                    sheetInitialMode = NewChatSheetMode.NEW_CONVERSATION
                                    showNewChatSheet = true
                                }
                                else -> {
                                    sheetInitialMode = NewChatSheetMode.FIND_PEOPLE
                                    showNewChatSheet = true
                                }
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val annKey = "${systemConfig.updatedAt}_${systemConfig.announcementText}"
                if (systemConfig.announcementText.isNotBlank() && dismissedAnnouncementKey != annKey) {
                    SystemAnnouncementBanner(
                        text = systemConfig.announcementText,
                        level = systemConfig.announcementLevel,
                        onDismiss = { dismissedAnnouncementKey = annKey }
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val enterMs = if (reduceMotion) 0 else 240
                val exitMs = if (reduceMotion) 0 else 150
                AnimatedContent(
                    targetState = selectedTabIndex,
                    transitionSpec = {
                        val forward = targetState >= initialState
                        (slideInHorizontally(tween(enterMs, easing = FastOutSlowInEasing)) { width ->
                            if (reduceMotion) 0 else if (forward) width / 14 else -width / 14
                        } + fadeIn(tween(enterMs))) togetherWith
                            (slideOutHorizontally(tween(exitMs)) { width ->
                                if (reduceMotion) 0 else if (forward) -width / 18 else width / 18
                            } + fadeOut(tween(exitMs)))
                    },
                    label = "mainTabContent"
                ) { tabIndex ->
                    when (tabIndex) {
                        0 -> {
                            val convContactIds = remember(conversations) {
                                conversations.map { it.contactId }.toSet()
                            }
                            val savedWithoutConversation = remember(contacts, convContactIds) {
                                val demoIds = setOf("c_sarah", "c_alex", "c_connect_team")
                                contacts.filter {
                                    it.isSaved &&
                                        !it.isBlocked &&
                                        it.id !in convContactIds &&
                                        it.id !in demoIds
                                }
                            }
                            ChatsTabContent(
                                conversations = conversations,
                                onlineContacts = realOnlineContacts,
                                savedContactsWithoutConversation = savedWithoutConversation,
                                contactPresence = contactPresence,
                                contactAvatarPhotos = contactAvatarPhotos,
                                incomingLiveDrafts = incomingLiveDrafts,
                                onSearchClick = { onNavigate(GlobalSearch) },
                                onOnlineContactClick = { contact ->
                                    scope.launch {
                                        val convId = repository.startOrGetConversation(contact.copy(isSaved = true))
                                        onNavigate(ChatDetail(convId, contact.id, contact.name))
                                    }
                                },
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
                                },
                                onInviteFriends = { onNavigate(InviteFriends) }
                            )
                        }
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
                                contactAvatarPhotos = contactAvatarPhotos,
                                savedContactsCount = savedContactsCount,
                                statuses = statuses,
                                canPostStatus = userModeration.canPostStatus,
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
                            contactAvatarPhotos = contactAvatarPhotos,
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
                            },
                            onDeleteCall = { record ->
                                scope.launch {
                                    repository.deleteCallRecord(record.id)
                                    Toast.makeText(context, "Call log deleted", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onDeleteSelectedCalls = { ids ->
                                scope.launch {
                                    repository.deleteCallRecords(ids)
                                    Toast.makeText(context, "Deleted ${ids.size} call log(s)", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onClearAllCalls = {
                                scope.launch {
                                    repository.clearAllCallRecords()
                                    Toast.makeText(context, "Call history cleared", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        3 -> VaultTabContent(
                            storageStats = storageStats,
                            entitlements = verifiedEntitlements,
                            subscriptionsMenuEnabled = systemConfig.subscriptionsMenuEnabled,
                            onUpgradeToPro = { onNavigate(SubscriptionPlans) },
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
                            onOpenInviteFriends = { onNavigate(InviteFriends) },
                            onOpenPlans = { onNavigate(SubscriptionPlans) },
                            onOpenSubscriptionStatus = { onNavigate(SubscriptionStatus) },
                            onOpenBusinessAccount = { onNavigate(BusinessAccount) },
                            onOpenBusinessDiscovery = { onNavigate(BusinessDiscovery) },
                            onSignOut = {
                                relayManager.onUserSignedOut()
                                app.inviteManager.onUserSignedOut()
                                app.entitlementService.onUserSignedOut()
                                app.playBillingManager.onUserSignedOut()
                                app.adManager.onUserSignedOut()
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
}

@Composable
private fun ZeroTraceHudHeader(
    selectedTabIndex: Int,
    authedUser: AuthState.Authenticated?,
    shareOnlineStatus: Boolean,
    onOpenPrivacyInfo: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val subtitle = when (selectedTabIndex) {
        0 -> "LOCAL SQLITE • EPHEMERAL RELAY"
        1 -> "24H SAVED-CONTACTS STORIES"
        2 -> "ENCRYPTED WEBRTC CALL LOGS"
        3 -> "AES-256-GCM HARDWARE VAULT"
        else -> "PRIVACY & SECURITY CONSOLE"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        if (tokens.isDark) tokens.secondaryBg.copy(alpha = 0.96f) else tokens.surface.copy(alpha = 0.96f),
                        if (tokens.isDark) tokens.mainBg.copy(alpha = 0.88f) else tokens.surface.copy(alpha = 0.88f)
                    )
                )
            )
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZeroTraceBrandMark(size = 38.dp)
            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "ZeroTrace",
                        fontSize = 20.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                        color = tokens.primaryText
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onOpenPrivacyInfo)
                            .semantics { contentDescription = "Device-Only Privacy Architecture Details" },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = tokens.primaryAccent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(0.65.dp, tokens.primaryAccent.copy(alpha = 0.42f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = tokens.primaryAccent,
                                    modifier = Modifier.size(10.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Device-Only",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryAccent
                                )
                            }
                        }
                    }
                }
                Text(
                    text = subtitle,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.9.sp,
                    color = tokens.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (selectedTabIndex != 0) {
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = tokens.surface.copy(alpha = 0.92f),
                    border = BorderStroke(0.75.dp, tokens.divider),
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .clickable(role = Role.Button, onClick = onOpenSearch)
                        .semantics { contentDescription = "Global Search" }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = "Global Search",
                            tint = tokens.primaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            if (authedUser != null) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button, onClick = onOpenProfile)
                        .semantics { contentDescription = "Open Profile" },
                    contentAlignment = Alignment.Center
                ) {
                    AvatarView(
                        name = authedUser.displayName,
                        seed = authedUser.avatarSeed,
                        size = 38.dp,
                        isOnline = shareOnlineStatus,
                        accentRing = true,
                        photoPath = authedUser.avatarPhotoPath
                    )
                }
            }
        }
        HorizontalDivider(color = tokens.divider.copy(alpha = 0.30f), thickness = 0.6.dp)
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
    onlineContacts: List<Contact> = emptyList(),
    savedContactsWithoutConversation: List<Contact> = emptyList(),
    contactPresence: Map<String, ContactPresence> = emptyMap(),
    contactAvatarPhotos: Map<String, String> = emptyMap(),
    incomingLiveDrafts: Map<String, LiveTextDraft> = emptyMap(),
    onSearchClick: () -> Unit = {},
    onOnlineContactClick: (Contact) -> Unit = {},
    onConversationClick: (Conversation) -> Unit,
    onConversationLongClick: (Conversation) -> Unit = {},
    onSwipePin: (Conversation) -> Unit = {},
    onSwipeMute: (Conversation) -> Unit = {},
    onStartConversation: () -> Unit = {},
    onFindPeople: () -> Unit = {},
    onInviteFriends: () -> Unit = {}
) {
    val tokens = LocalZeroTraceTokens.current
    var activeFilter by rememberSaveable { mutableStateOf(ChatListFilter.ALL) }

    val archivedCount = remember(conversations) { conversations.count { it.isArchived } }
    val unreadCount = remember(conversations) { conversations.count { !it.isArchived && it.unreadCount > 0 } }
    val pinnedCount = remember(conversations) { conversations.count { !it.isArchived && it.isPinned } }

    val displayedConversations = remember(conversations, activeFilter) {
        when (activeFilter) {
            ChatListFilter.ALL -> conversations.filter { !it.isArchived }
            ChatListFilter.UNREAD -> conversations.filter { !it.isArchived && it.unreadCount > 0 }
            ChatListFilter.PINNED -> conversations.filter { !it.isArchived && it.isPinned }
            ChatListFilter.ARCHIVED -> conversations.filter { it.isArchived }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 112.dp)
    ) {
        // Modern Search Bar
        item(key = "chats_search_bar") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = tokens.surface.copy(alpha = 0.90f),
                border = BorderStroke(0.85.dp, tokens.divider.copy(alpha = 0.9f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(role = Role.Button, onClick = onSearchClick)
                    .semantics { contentDescription = "Search conversations, contacts, and messages" }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Search chats, @usernames, or messages...",
                        fontSize = 13.5.sp,
                        color = tokens.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.primaryAccent.copy(alpha = 0.14f),
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onFindPeople)
                            .semantics { contentDescription = "Find people on ZeroTrace" }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.PersonSearch,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Find",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.primaryAccent
                            )
                        }
                    }
                }
            }
        }

        // Real-time Online Contacts Rail — ONLY rendered when real presence data confirms contacts are online
        if (onlineContacts.isNotEmpty()) {
            item(key = "online_contacts_strip") {
                Column(modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) {
                    ZeroTraceSectionTag(
                        label = "Active Now",
                        trailing = "${onlineContacts.size} online",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(onlineContacts, key = { "online_${it.id}" }) { contact ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(62.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOnlineContactClick(contact) }
                                    .padding(vertical = 4.dp)
                            ) {
                                AvatarView(
                                    name = contact.name,
                                    seed = contact.avatarSeed,
                                    size = 50.dp,
                                    isOnline = true,
                                    photoPath = contactAvatarPhotos[contact.id],
                                    accentRing = true
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = contact.name.substringBefore(" "),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (savedContactsWithoutConversation.isNotEmpty()) {
            item(key = "saved_contacts_strip") {
                Column(modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) {
                    ZeroTraceSectionTag(
                        label = "Saved Contacts",
                        trailing = "${savedContactsWithoutConversation.size}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(savedContactsWithoutConversation, key = { "saved_quick_${it.id}" }) { contact ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(68.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOnlineContactClick(contact) }
                                    .padding(vertical = 4.dp)
                            ) {
                                AvatarView(
                                    name = contact.name,
                                    seed = contact.avatarSeed.ifBlank { contact.id },
                                    size = 50.dp,
                                    isOnline = contactPresence[contact.id]?.isOnline ?: false,
                                    photoPath = contactAvatarPhotos[contact.id]
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = contact.name.substringBefore(" "),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (conversations.isEmpty()) {
            item(key = "empty_chats") {
                EmptyChatsState(
                    onStartConversation = onStartConversation,
                    onFindPeople = onFindPeople,
                    onInviteFriends = onInviteFriends,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        } else {
            // Segmented Filter Rail
            item(key = "chats_filter_rail") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filters = listOf(
                        ChatListFilter.ALL to null,
                        ChatListFilter.UNREAD to unreadCount.takeIf { it > 0 },
                        ChatListFilter.PINNED to pinnedCount.takeIf { it > 0 },
                        ChatListFilter.ARCHIVED to archivedCount.takeIf { it > 0 }
                    )
                    filters.forEach { (filter, badge) ->
                        if (filter != ChatListFilter.ARCHIVED || archivedCount > 0) {
                            val isFilterSelected = activeFilter == filter
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isFilterSelected) tokens.primaryAccent else tokens.surface.copy(alpha = 0.72f),
                                border = BorderStroke(
                                    0.75.dp,
                                    if (isFilterSelected) tokens.primaryAccent else tokens.divider
                                ),
                                modifier = Modifier
                                    .heightIn(min = 34.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Tab) { activeFilter = filter }
                                    .semantics { selected = isFilterSelected }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (badge != null) "${filter.label} ($badge)" else filter.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (isFilterSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isFilterSelected) tokens.onAccent else tokens.secondaryText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (displayedConversations.isEmpty()) {
                item(key = "filtered_empty") {
                    GlassCard(
                        shape = ZeroTraceRadius.cardShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No ${activeFilter.label.lowercase()} conversations",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.primaryText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Switch filters above to view all local chats.",
                                fontSize = 12.sp,
                                color = tokens.secondaryText
                            )
                        }
                    }
                }
            } else {
                items(displayedConversations, key = { it.id }) { conv ->
                    val realOnline = contactPresence[conv.contactId]?.isOnline ?: false
                    SwipeableConversationRow(
                        conv = conv,
                        isOnline = realOnline,
                        avatarPhotoPath = contactAvatarPhotos[conv.contactId],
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableConversationRow(
    conv: Conversation,
    isOnline: Boolean,
    avatarPhotoPath: String?,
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
                SwipeToDismissBoxValue.StartToEnd -> tokens.primaryAccent.copy(alpha = 0.20f)
                SwipeToDismissBoxValue.EndToStart -> tokens.warning.copy(alpha = 0.20f)
                SwipeToDismissBoxValue.Settled -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 5.dp)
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
            isOnline = isOnline,
            avatarPhotoPath = avatarPhotoPath,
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
    isOnline: Boolean = false,
    avatarPhotoPath: String? = null,
    liveDraft: LiveTextDraft? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val tokens = LocalZeroTraceTokens.current
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val formattedTime = timeFormatter.format(Date(conv.lastMessageTimestamp))
    val hasUnread = conv.unreadCount > 0

    GlassCard(
        shape = RoundedCornerShape(ZeroTraceRadius.lg),
        elevated = hasUnread,
        selected = hasUnread,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.5.dp)
            .clip(RoundedCornerShape(ZeroTraceRadius.lg))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (conv.isPinned) 0.dp else 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (conv.isPinned) {
                Box(
                    modifier = Modifier
                        .padding(start = 5.dp, end = 6.dp)
                        .width(3.dp)
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(tokens.primaryAccent)
                )
            }

            AvatarView(
                name = conv.contactName,
                seed = conv.contactId,
                size = 52.dp,
                isOnline = isOnline,
                photoPath = avatarPhotoPath,
                accentRing = hasUnread
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = conv.contactName,
                        fontSize = 15.5.sp,
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold,
                        color = tokens.primaryText,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = formattedTime,
                        style = ZeroTraceNumericStyle,
                        fontSize = 11.5.sp,
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Medium,
                        color = if (hasUnread) tokens.primaryAccent else tokens.secondaryText
                    )
                }

                Spacer(modifier = Modifier.height(5.dp))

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
                                Icon(Icons.Default.DoneAll, contentDescription = "Read", tint = tokens.secondaryAccent, modifier = Modifier.size(14.dp))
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
                        fontSize = 13.5.sp,
                        color = when {
                            !conv.isLocked && liveDraft != null -> tokens.primaryAccent
                            hasUnread -> tokens.primaryText.copy(alpha = 0.92f)
                            else -> tokens.secondaryText
                        },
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
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    if (conv.isPinned) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = "Pinned",
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    if (hasUnread) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 21.dp)
                                .height(21.dp)
                                .clip(RoundedCornerShape(10.5.dp))
                                .background(tokens.primaryAccent)
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (conv.unreadCount > 99) "99+" else conv.unreadCount.toString(),
                                style = ZeroTraceNumericStyle,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.onAccent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onLongClick),
                        contentAlignment = Alignment.Center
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
