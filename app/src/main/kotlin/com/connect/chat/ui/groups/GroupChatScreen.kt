package com.connect.chat.ui.groups

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.StoredMediaInfo
import com.connect.chat.data.local.VoiceNotePlayer
import com.connect.chat.data.local.VoiceNoteRecorder
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.data.local.models.GroupNotificationPref
import com.connect.chat.data.local.models.GroupPermissionLevel
import com.connect.chat.data.local.models.GroupRole
import com.connect.chat.data.local.models.MAX_GROUP_CALL_PARTICIPANTS
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.chat.AttachmentActionItem
import com.connect.chat.ui.chat.ChatTimelineItem
import com.connect.chat.ui.chat.DateSeparatorChip
import com.connect.chat.ui.chat.EmojiPickerSheet
import com.connect.chat.ui.chat.ForwardMessageSheet
import com.connect.chat.ui.chat.MediaViewerDialog
import com.connect.chat.ui.chat.MessageBubbleItem
import com.connect.chat.ui.chat.MessageInteractionOverlay
import com.connect.chat.ui.chat.MessageMoreOptionsSheet
import com.connect.chat.ui.chat.MessageSelectionAnchor
import com.connect.chat.ui.chat.MessageTranslationDialog
import com.connect.chat.ui.chat.PinnedMessageBanner
import com.connect.chat.ui.chat.ReactionDetailsSheet
import com.connect.chat.ui.chat.ReactionSummary
import com.connect.chat.ui.chat.ReplyDraft
import com.connect.chat.ui.chat.aggregateReactions
import com.connect.chat.ui.chat.buildChatTimeline
import com.connect.chat.ui.chat.buildReplyPreview
import com.connect.chat.ui.chat.extractCopyableMessageText
import com.connect.chat.ui.common.AbuseReportDialog
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ChatWallpaperLayer
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.LocalReduceMotion
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.glassBorderBrush
import com.connect.chat.ui.theme.glassHeaderColor
import com.connect.chat.ui.theme.glassSurfaceColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val GROUP_PAGE_SIZE = 40

private data class MentionCandidate(
    val label: String,
    val token: String,
    val isBot: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupChatScreen(
    groupId: String,
    initialGroupName: String,
    onBackClick: () -> Unit,
    onOpenDetails: (groupId: String) -> Unit,
    onStartGroupCall: ((groupId: String, groupName: String, callType: GroupCallType) -> Unit)? = null,
    onJoinGroupCall: ((callId: String, groupId: String, groupName: String, callType: GroupCallType) -> Unit)? = null
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val repository = app.repository
    val backend = app.botAdminBackendClient
    val relayManager = app.firebaseRelay
    val chatPreferences = app.chatPreferences
    val scope = rememberCoroutineScope()

    val conversationId = remember(groupId) {
        if (groupId.startsWith("grp_")) groupId else "grp_$groupId"
    }

    val authState by app.authManager.authState.collectAsStateWithLifecycle()
    val authed = authState as? AuthState.Authenticated
    val myUserId = authed?.uid ?: relayManager.getAuthenticatedUserId().ifBlank { "user_self" }
    val myDisplayName = authed?.displayName ?: "You"
    val isBotAdmin = authed?.isBotAdmin == true || authed?.isSuperAdmin == true

    var pageSizeLimit by remember(groupId) { mutableIntStateOf(GROUP_PAGE_SIZE) }
    val messages by repository.getRecentMessagesFlow(conversationId, pageSizeLimit)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val reactionsByMessageId by repository.getReactionsFlow(conversationId)
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    val groups by repository.getGroupsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val groupMembers by repository.getGroupMembersFlow(groupId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val groupBots by repository.getGroupBotsFlow(groupId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val contacts by repository.getContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val conversations by repository.getConversationsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val contactAvatarPhotos by relayManager.contactAvatarPhotos.collectAsStateWithLifecycle()
    val systemConfig by relayManager.systemConfig.collectAsStateWithLifecycle()
    val userModeration by relayManager.currentUserModeration.collectAsStateWithLifecycle()
    val recentEmojis by chatPreferences.recentEmojis.collectAsStateWithLifecycle()
    val activeGroupCallBanners by relayManager.activeGroupCallBanners.collectAsStateWithLifecycle()
    val currentGroupCallState by app.groupCallManager.uiState.collectAsStateWithLifecycle()
    val liveGroupBanner = activeGroupCallBanners[groupId]
    val isCurrentCallThisGroup = currentGroupCallState.hasActiveCall && currentGroupCallState.callInfo?.groupId == groupId

    val group = remember(groups, groupId) { groups.find { it.groupId == groupId } }
    val groupName = group?.name?.takeIf { it.isNotBlank() } ?: initialGroupName.ifBlank { "ZeroTrace Group" }
    val myRole = group?.myRole ?: groupMembers.find { it.uid == myUserId }?.role ?: GroupRole.MEMBER

    val canSendByGroupPerm = remember(group, myRole) {
        val perm = group?.settings?.whoCanSendMessages ?: GroupPermissionLevel.ALL_MEMBERS
        when (perm) {
            GroupPermissionLevel.ALL_MEMBERS -> true
            GroupPermissionLevel.ADMINS_ONLY -> myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN
            GroupPermissionLevel.OWNER_ONLY -> myRole == GroupRole.OWNER
        }
    }
    val canPinByGroupPerm = remember(group, myRole) {
        val perm = group?.settings?.whoCanPinAnnouncements ?: GroupPermissionLevel.ADMINS_ONLY
        when (perm) {
            GroupPermissionLevel.ALL_MEMBERS -> true
            GroupPermissionLevel.ADMINS_ONLY -> myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN
            GroupPermissionLevel.OWNER_ONLY -> myRole == GroupRole.OWNER
        }
    }

    var totalMessageCount by remember(conversationId) { mutableIntStateOf(0) }
    LaunchedEffect(conversationId, messages.size) {
        totalMessageCount = repository.getMessageCount(conversationId)
    }

    DisposableEffect(conversationId) {
        app.activeForegroundConversationId = conversationId
        onDispose {
            if (app.activeForegroundConversationId == conversationId) {
                app.activeForegroundConversationId = null
            }
        }
    }

    var inputText by remember(groupId) { mutableStateOf("") }
    var draftLoaded by remember(groupId) { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var hasMoreServerHistory by remember(groupId) { mutableStateOf(true) }
    var isAnnouncementDraft by remember(groupId) { mutableStateOf(false) }

    fun syncGroupFromServer() {
        scope.launch {
            isSyncing = true
            backend.getGroupDetails(groupId).onSuccess { payload ->
                repository.upsertLocalGroupDetails(payload)
            }
            backend.listGroupMessages(groupId, limit = GROUP_PAGE_SIZE).onSuccess { remoteMsgs ->
                if (remoteMsgs.isNotEmpty()) {
                    repository.syncGroupMessages(groupId, remoteMsgs)
                }
                hasMoreServerHistory = remoteMsgs.size >= GROUP_PAGE_SIZE
            }
            repository.markGroupRead(groupId)
            isSyncing = false
        }
    }

    LaunchedEffect(groupId) {
        inputText = repository.getGroupDraft(groupId)
        draftLoaded = true
        repository.markGroupRead(groupId)
        syncGroupFromServer()
    }

    LaunchedEffect(inputText, draftLoaded) {
        if (draftLoaded) {
            repository.saveGroupDraft(groupId, inputText)
        }
    }

    LaunchedEffect(messages.size) {
        repository.markGroupRead(groupId)
    }

    val voiceRecorder = remember(context) { VoiceNoteRecorder(context.applicationContext, scope) }
    val voicePlayer = remember(context) { VoiceNotePlayer(context.applicationContext, scope) }
    val isRecording by voiceRecorder.isRecording.collectAsStateWithLifecycle()
    val recordingSeconds by voiceRecorder.elapsedSeconds.collectAsStateWithLifecycle()
    val playingAudioId by voicePlayer.playingMessageId.collectAsStateWithLifecycle()
    val audioProgressState = voicePlayer.progress.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.stopAndDiscard()
            voicePlayer.stop()
        }
    }

    var isOptimizingMedia by remember { mutableStateOf(false) }
    var showAttachmentMenu by remember { mutableStateOf(false) }
    var showQuickCameraMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSearchBar by rememberSaveable(groupId) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(groupId) { mutableStateOf("") }
    var showNotificationPrefDialog by remember { mutableStateOf(false) }
    var showLeaveGroupConfirm by remember { mutableStateOf(false) }
    var showReportGroupDialog by remember { mutableStateOf(false) }
    var reportTargetMessage by remember { mutableStateOf<Message?>(null) }
    var messageInfoTarget by remember { mutableStateOf<Message?>(null) }
    var showBotQuickSendSheet by remember { mutableStateOf(false) }

    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraAction by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingVisualAction by remember { mutableStateOf<String?>(null) }
    var permissionMissingLabel by remember { mutableStateOf<String?>(null) }

    var replyDraft by remember(groupId) { mutableStateOf<ReplyDraft?>(null) }
    var editingMessage by remember { mutableStateOf<Message?>(null) }
    var editDraftText by remember { mutableStateOf("") }
    var activeMessageAnchor by remember { mutableStateOf<MessageSelectionAnchor?>(null) }
    var moreOptionsMessage by remember { mutableStateOf<Message?>(null) }
    var translateTargetMessage by remember { mutableStateOf<Message?>(null) }
    var reactionPickerTarget by remember { mutableStateOf<Message?>(null) }
    var reactionDetailsTarget by remember { mutableStateOf<Pair<Message, List<ReactionSummary>>?>(null) }
    var showComposerEmojiPicker by remember { mutableStateOf(false) }
    var previewMediaMessage by remember { mutableStateOf<Message?>(null) }
    var playingVideoMessageId by remember { mutableStateOf<String?>(null) }
    var selectedMessageIds by remember(groupId) { mutableStateOf<Set<String>>(emptySet()) }
    var messagesPendingForward by remember { mutableStateOf<List<Message>>(emptyList()) }
    var isForwardSubmitting by remember { mutableStateOf(false) }
    var messagesPendingExternalShare by remember { mutableStateOf<List<Message>>(emptyList()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var pendingJumpMessageId by remember { mutableStateOf<String?>(null) }
    var activePinnedIndex by remember(groupId) { mutableIntStateOf(0) }

    fun sendGroupText(raw: String, reply: ReplyDraft?) {
        if (!systemConfig.messagingEnabled) {
            Toast.makeText(context, "Messaging is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!userModeration.canSendMessages || !canSendByGroupPerm) {
            Toast.makeText(context, "You cannot send messages in this group.", Toast.LENGTH_SHORT).show()
            return
        }
        val clean = raw.trim()
        if (clean.isBlank()) return
        val asAnnouncement = isAnnouncementDraft && (myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN)
        val msgType = if (asAnnouncement) MessageType.ANNOUNCEMENT else MessageType.TEXT
        inputText = ""
        isAnnouncementDraft = false

        val localMsg = Message(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            senderId = myUserId,
            receiverId = groupId,
            content = clean,
            type = msgType,
            status = MessageStatus.SENDING,
            timestamp = System.currentTimeMillis(),
            replyToMessageId = reply?.messageId,
            replySenderName = reply?.senderName,
            replyPreview = reply?.preview,
            replyType = reply?.type,
            senderType = "HUMAN",
            senderDisplayName = myDisplayName,
            isAnnouncement = asAnnouncement,
            groupId = groupId
        )

        scope.launch {
            repository.saveGroupDraft(groupId, "")
            repository.saveLocalGroupMessage(groupId, localMsg)
            backend.sendGroupMessage(groupId, localMsg).onSuccess { serverMsg ->
                repository.saveLocalGroupMessage(groupId, serverMsg.copy(status = MessageStatus.SENT))
            }.onFailure { err ->
                Toast.makeText(context, "Queued locally: ${err.message ?: "Offline"}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun sendGroupMedia(info: StoredMediaInfo, isVoiceRecording: Boolean = false, reply: ReplyDraft? = null) {
        if (!systemConfig.messagingEnabled) {
            Toast.makeText(context, "Messaging is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        if (isVoiceRecording && !systemConfig.voiceMessagesEnabled) {
            Toast.makeText(context, "Voice messages are disabled by administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!isVoiceRecording && !systemConfig.mediaSharingEnabled) {
            Toast.makeText(context, "Media sharing is disabled by administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!userModeration.canSendMessages || !canSendByGroupPerm) {
            Toast.makeText(context, "You cannot send media in this group.", Toast.LENGTH_SHORT).show()
            return
        }

        val snippet = when (info.messageType) {
            MessageType.IMAGE -> "Photo: ${info.fileName}"
            MessageType.VIDEO -> "Video: ${info.fileName} (${LocalMediaManager.formatDuration(info.durationSeconds)})"
            MessageType.AUDIO -> if (isVoiceRecording) {
                "Voice note (${LocalMediaManager.formatDuration(info.durationSeconds)})"
            } else {
                "Audio: ${info.fileName}"
            }
            MessageType.FILE -> "File: ${info.fileName} (${LocalMediaManager.formatFileSize(info.sizeBytes)})"
            else -> info.fileName
        }

        val localMsg = Message(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            senderId = myUserId,
            receiverId = groupId,
            content = snippet,
            type = info.messageType,
            status = MessageStatus.SENDING,
            timestamp = System.currentTimeMillis(),
            mediaDurationSeconds = info.durationSeconds,
            mediaLocalPath = info.localPath,
            mediaFileName = info.fileName,
            mediaMimeType = info.mimeType,
            mediaSizeBytes = info.sizeBytes,
            replyToMessageId = reply?.messageId,
            replySenderName = reply?.senderName,
            replyPreview = reply?.preview,
            replyType = reply?.type,
            senderType = "HUMAN",
            senderDisplayName = myDisplayName,
            groupId = groupId
        )

        scope.launch {
            repository.saveLocalGroupMessage(groupId, localMsg)
            val payload = LocalMediaManager.encodeForTransit(info.localPath, info.mimeType)
            if (payload == null) {
                Toast.makeText(context, "File too large to relay (saved locally).", Toast.LENGTH_LONG).show()
                return@launch
            }
            backend.sendGroupMessage(
                groupId = groupId,
                message = localMsg,
                mediaBase64 = payload.base64,
                mediaGzipped = payload.isGzipped
            ).onSuccess { serverMsg ->
                repository.saveLocalGroupMessage(
                    groupId,
                    serverMsg.copy(mediaLocalPath = info.localPath, status = MessageStatus.SENT)
                )
            }.onFailure { err ->
                Toast.makeText(context, "Failed to send media: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun handlePickedUri(uri: Uri) {
        scope.launch {
            isOptimizingMedia = true
            try {
                val stored = LocalMediaManager.copyUriToLocalVault(context, uri)
                if (stored != null) {
                    sendGroupMedia(stored, isVoiceRecording = false, reply = replyDraft.also { replyDraft = null })
                } else {
                    Toast.makeText(context, "Unable to read selected file.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                isOptimizingMedia = false
            }
        }
    }

    fun handleCapturedCameraFile(filePath: String?, isVideo: Boolean) {
        if (filePath.isNullOrBlank()) return
        scope.launch {
            isOptimizingMedia = true
            try {
                val stored = LocalMediaManager.ingestCapturedFileToVault(
                    context = context,
                    tempFile = File(filePath),
                    isVideo = isVideo
                )
                if (stored != null) {
                    sendGroupMedia(stored, isVoiceRecording = false, reply = replyDraft.also { replyDraft = null })
                } else {
                    Toast.makeText(context, "Unable to save captured media.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                isOptimizingMedia = false
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            if (!voiceRecorder.startRecording()) {
                Toast.makeText(context, "Unable to start microphone recording.", Toast.LENGTH_SHORT).show()
            }
        } else {
            permissionMissingLabel = "Microphone permission is required for voice notes."
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) handlePickedUri(uri)
    }
    val pickVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) handlePickedUri(uri)
    }
    val pickDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handlePickedUri(uri)
    }
    val pickAudioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handlePickedUri(uri)
    }
    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val p = pendingCameraFilePath
        pendingCameraFilePath = null
        if (ok && !p.isNullOrBlank()) handleCapturedCameraFile(p, false) else if (!p.isNullOrBlank()) runCatching { File(p).delete() }
    }
    val captureVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok ->
        val p = pendingCameraFilePath
        pendingCameraFilePath = null
        if (ok && !p.isNullOrBlank()) handleCapturedCameraFile(p, true) else if (!p.isNullOrBlank()) runCatching { File(p).delete() }
    }

    fun startCamera(isVideo: Boolean) {
        val (tempFile, uri) = runCatching {
            LocalMediaManager.createCameraCaptureTarget(context, isVideo)
        }.getOrElse {
            Toast.makeText(context, "Unable to prepare camera capture.", Toast.LENGTH_SHORT).show()
            return
        }
        pendingCameraFilePath = tempFile.absolutePath
        runCatching {
            if (isVideo) captureVideoLauncher.launch(uri) else takePictureLauncher.launch(uri)
        }.onFailure {
            pendingCameraFilePath = null
            runCatching { tempFile.delete() }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val action = pendingCameraAction
        pendingCameraAction = null
        if (results.values.all { it }) {
            startCamera(action == "video")
        } else {
            permissionMissingLabel = "Camera permission is required to capture media."
        }
    }

    val legacyMediaPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val action = pendingVisualAction
        pendingVisualAction = null
        if (results.values.all { it }) {
            when (action) {
                "photo" -> pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                "video" -> pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                "doc" -> pickDocLauncher.launch(arrayOf("*/*"))
                "audio" -> pickAudioLauncher.launch(arrayOf("audio/*"))
            }
        } else {
            permissionMissingLabel = "Media permission is required to pick files."
        }
    }

    fun toggleGroupReaction(msg: Message, emoji: String) {
        if (!systemConfig.reactionsEnabled || msg.type == MessageType.SYSTEM) return
        scope.launch {
            val res = repository.toggleOrSetOwnReaction(
                messageId = msg.id,
                conversationId = conversationId,
                emoji = emoji
            )
            if (!res.wasRemoved) {
                chatPreferences.addRecentEmoji(emoji)
            }
            val req = if (res.wasRemoved) {
                backend.removeGroupReaction(groupId, msg.id)
            } else {
                backend.addGroupReaction(groupId, msg.id, emoji)
            }
            if (req.isFailure) {
                repository.rollbackReactionMutation(msg.id, myUserId, res.previous)
                Toast.makeText(context, "Reaction failed: ${req.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun toggleGroupPin(msg: Message) {
        if (!canPinByGroupPerm) {
            Toast.makeText(context, "Only group admins/owner can pin messages.", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val nextPinned = !msg.isPinned
            val res = if (nextPinned) backend.pinGroupMessage(groupId, msg.id) else backend.unpinGroupMessage(groupId, msg.id)
            res.onSuccess {
                repository.setMessagePinned(msg.id, conversationId, nextPinned)
                syncGroupFromServer()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed to update pin", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun loadMoreOlder() {
        pageSizeLimit += GROUP_PAGE_SIZE
        val oldestTs = messages.minOfOrNull { it.timestamp }
        if (hasMoreServerHistory) {
            scope.launch {
                backend.listGroupMessages(groupId, beforeTimestamp = oldestTs, limit = GROUP_PAGE_SIZE).onSuccess { older ->
                    if (older.isNotEmpty()) repository.syncGroupMessages(groupId, older)
                    hasMoreServerHistory = older.size >= GROUP_PAGE_SIZE
                }
            }
        }
    }

    val themeConfig = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val isDark = themeConfig.colors.isDark
    val reduceMotion = LocalReduceMotion.current

    val filteredMessages = remember(messages, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) messages
        else messages.filter {
            it.content.lowercase().contains(q) ||
                (it.senderDisplayName?.lowercase()?.contains(q) == true) ||
                (it.mediaFileName?.lowercase()?.contains(q) == true)
        }
    }

    val timelineItems = remember(filteredMessages, myUserId, reactionsByMessageId) {
        buildChatTimeline(
            messages = filteredMessages,
            contactId = groupId,
            currentUserId = myUserId,
            reactionsByMessageId = reactionsByMessageId,
            isGroupMode = true
        )
    }

    val pinnedMessages = remember(messages) {
        messages.filter { it.isPinned }.sortedByDescending { it.pinnedAt ?: it.timestamp }
    }

    val mentionCandidates = remember(inputText, groupMembers, groupBots, myUserId) {
        val lastAt = inputText.lastIndexOf('@')
        if (lastAt < 0) emptyList()
        else {
            val after = inputText.substring(lastAt + 1)
            if (after.contains(" ") || after.contains("\n")) emptyList()
            else {
                val query = after.lowercase()
                val bots = groupBots.map {
                    MentionCandidate(
                        label = it.displayName,
                        token = it.username.ifBlank { it.displayName.replace(" ", "") },
                        isBot = true
                    )
                }
                val members = groupMembers.filter { it.uid != myUserId }.map {
                    MentionCandidate(
                        label = it.displayName,
                        token = it.username.ifBlank { it.displayName.replace(" ", "") },
                        isBot = false
                    )
                }
                (bots + members).filter {
                    query.isBlank() || it.label.lowercase().contains(query) || it.token.lowercase().contains(query)
                }.take(6)
            }
        }
    }

    val listState = rememberLazyListState()
    val hasLoadMoreHeader = searchQuery.isBlank() && (totalMessageCount > messages.size || hasMoreServerHistory)
    val totalListCount = (if (hasLoadMoreHeader) 1 else 0) + timelineItems.size

    val isNearBottom by remember(totalListCount) {
        derivedStateOf {
            if (totalListCount == 0) true
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= totalListCount - 2
            }
        }
    }

    var previousLastId by remember(groupId) { mutableStateOf<String?>(null) }
    var unreadWhileUp by remember(groupId) { mutableIntStateOf(0) }
    LaunchedEffect(isNearBottom) {
        if (isNearBottom) unreadWhileUp = 0
    }
    LaunchedEffect(filteredMessages.lastOrNull()?.id) {
        val lastId = filteredMessages.lastOrNull()?.id
        val arrived = lastId != null && lastId != previousLastId
        previousLastId = lastId
        if (totalListCount > 0) {
            if (isNearBottom || !arrived) {
                listState.animateScrollToItem(totalListCount - 1)
                unreadWhileUp = 0
            } else {
                unreadWhileUp++
            }
        }
    }

    LaunchedEffect(pendingJumpMessageId, timelineItems.size, totalMessageCount) {
        val targetId = pendingJumpMessageId ?: return@LaunchedEffect
        val idx = timelineItems.indexOfFirst { it is ChatTimelineItem.MessageItem && it.message.id == targetId }
        if (idx >= 0) {
            pendingJumpMessageId = null
            listState.animateScrollToItem(idx + (if (hasLoadMoreHeader) 1 else 0))
            highlightedMessageId = targetId
        } else if (totalMessageCount > messages.size || hasMoreServerHistory) {
            loadMoreOlder()
        } else {
            pendingJumpMessageId = null
            Toast.makeText(context, "Referenced message is no longer cached.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(1600L)
            highlightedMessageId = null
        }
    }

    // Dialogs & Sheets
    if (permissionMissingLabel != null) {
        AlertDialog(
            onDismissRequest = { permissionMissingLabel = null },
            title = { Text("Permission Required") },
            text = { Text(permissionMissingLabel!!) },
            confirmButton = {
                Button(onClick = {
                    permissionMissingLabel = null
                    PermissionUtils.openAppSettings(context)
                }) { Text("Open Settings") }
            },
            dismissButton = { TextButton(onClick = { permissionMissingLabel = null }) { Text("Cancel") } }
        )
    }

    if (previewMediaMessage != null) {
        MediaViewerDialog(message = previewMediaMessage!!, context = context, onDismiss = { previewMediaMessage = null })
    }

    messageInfoTarget?.let { target ->
        val fmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { messageInfoTarget = null },
            title = { Text("Message Info", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Sender: ${target.senderDisplayName ?: target.senderId}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Sender Type: ${target.senderType}", fontSize = 12.5.sp, color = tokens.secondaryText)
                    if (!target.botId.isNullOrBlank()) {
                        Text("Bot ID: ${target.botId}", fontSize = 12.sp, color = tokens.secondaryAccent)
                    }
                    Text("Type: ${target.type.name}${if (target.isAnnouncement) " (Announcement)" else ""}", fontSize = 12.5.sp)
                    Text("Timestamp: ${fmt.format(Date(target.timestamp))}", fontSize = 12.sp, color = tokens.secondaryText)
                    Text("Status: ${target.status.name}", fontSize = 12.sp, color = tokens.primaryAccent)
                    if (target.editedAt != null) {
                        Text("Edited: ${fmt.format(Date(target.editedAt))}", fontSize = 12.sp, color = tokens.secondaryText)
                    }
                    if (target.isAnnouncement || target.type == MessageType.ANNOUNCEMENT) {
                        Text("Acknowledged by: ${target.acknowledgedByCount} member(s)", fontSize = 12.sp, color = tokens.success)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { messageInfoTarget = null }) { Text("Close") } }
        )
    }

    if (showNotificationPrefDialog) {
        val currentPref = group?.notificationPref ?: GroupNotificationPref.ALL
        AlertDialog(
            onDismissRequest = { showNotificationPrefDialog = false },
            title = { Text("Group Notifications", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupNotificationPref.entries.forEach { pref ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    showNotificationPrefDialog = false
                                    scope.launch {
                                        repository.updateGroupNotificationPref(groupId, pref)
                                        backend.updateGroupNotificationPreference(groupId, pref).onFailure {
                                            Toast.makeText(context, "Saved locally; sync pending", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(pref.label, fontSize = 14.sp, fontWeight = if (pref == currentPref) FontWeight.Bold else FontWeight.Normal)
                            if (pref == currentPref) Icon(Icons.Default.Done, contentDescription = null, tint = tokens.primaryAccent)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNotificationPrefDialog = false }) { Text("Close") } }
        )
    }

    if (showLeaveGroupConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveGroupConfirm = false },
            title = { Text("Leave Group?") },
            text = { Text("You will stop receiving messages from $groupName and local group cache will be removed.") },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveGroupConfirm = false
                        scope.launch {
                            backend.leaveGroup(groupId).onSuccess {
                                repository.deleteLocalGroup(groupId)
                                onBackClick()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Unable to leave group", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) { Text("Leave Group") }
            },
            dismissButton = { TextButton(onClick = { showLeaveGroupConfirm = false }) { Text("Cancel") } }
        )
    }

    reportTargetMessage?.let { targetMsg ->
        val previewText = buildReplyPreview(targetMsg)
        AbuseReportDialog(
            reportedName = targetMsg.senderDisplayName ?: groupName,
            messagePreview = previewText,
            onDismiss = { reportTargetMessage = null },
            onSubmit = { reason, details ->
                reportTargetMessage = null
                scope.launch {
                    backend.reportGroupContent(groupId, targetMsg.id, reason, details).onSuccess {
                        Toast.makeText(context, "Group message reported.", Toast.LENGTH_LONG).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Report failed", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (showReportGroupDialog) {
        AbuseReportDialog(
            reportedName = groupName,
            messagePreview = null,
            onDismiss = { showReportGroupDialog = false },
            onSubmit = { reason, details ->
                showReportGroupDialog = false
                scope.launch {
                    backend.reportGroupContent(groupId, "", reason, details).onSuccess {
                        Toast.makeText(context, "Group reported to moderators.", Toast.LENGTH_LONG).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Report failed", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    editingMessage?.let { msgToEdit ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text("Edit Message", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = editDraftText,
                    onValueChange = { editDraftText = it },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp)
                )
            },
            confirmButton = {
                Button(
                    enabled = editDraftText.trim().isNotBlank() && editDraftText.trim() != msgToEdit.content.trim(),
                    onClick = {
                        val updated = editDraftText.trim()
                        editingMessage = null
                        scope.launch {
                            backend.editGroupMessage(groupId, msgToEdit.id, updated).onSuccess {
                                repository.editOwnMessage(msgToEdit.id, updated)
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Failed to edit message", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingMessage = null }) { Text("Cancel") } }
        )
    }

    if (showBotQuickSendSheet) {
        val ownedGroupBots = remember(groupBots, myUserId) {
            groupBots.filter { it.ownerAdminId == myUserId }.ifEmpty { groupBots }
        }
        var selectedBotId by remember(ownedGroupBots) { mutableStateOf(ownedGroupBots.firstOrNull()?.botId.orEmpty()) }
        var botText by remember { mutableStateOf("") }
        var isSendingBot by remember { mutableStateOf(false) }

        ZeroTraceModalBottomSheet(
            onDismissRequest = { if (!isSendingBot) showBotQuickSendSheet = false },
            containerColor = glassSurfaceColor(isDark, elevated = true)
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Send Manual Bot Message", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                Text("Select an attached bot in $groupName and dispatch a bot message.", fontSize = 12.5.sp, color = tokens.secondaryText)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ownedGroupBots.forEach { b ->
                        FilterChip(
                            selected = b.botId == selectedBotId,
                            onClick = { selectedBotId = b.botId },
                            label = { Text(b.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.secondaryAccent.copy(alpha = 0.2f),
                                selectedLabelColor = tokens.secondaryAccent
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = botText,
                    onValueChange = { botText = it },
                    label = { Text("Bot message text") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = !isSendingBot && selectedBotId.isNotBlank() && botText.trim().isNotBlank(),
                    onClick = {
                        isSendingBot = true
                        scope.launch {
                            backend.sendManualBotMessage(selectedBotId, groupId, botText.trim()).onSuccess { sent ->
                                repository.saveLocalGroupMessage(groupId, sent)
                                showBotQuickSendSheet = false
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Bot send failed", Toast.LENGTH_LONG).show()
                            }
                            isSendingBot = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.secondaryAccent, contentColor = tokens.onAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSendingBot) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.onAccent)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Dispatch Bot Message", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    val isSelectionMode = selectedMessageIds.isNotEmpty()
    val selectedMessages = remember(messages, selectedMessageIds) {
        messages.filter { it.id in selectedMessageIds }
    }

    if (messagesPendingForward.isNotEmpty()) {
        val convByContact = remember(conversations) { conversations.associateBy { it.contactId } }
        val savedList = remember(contacts) { contacts.filter { it.isSaved && !it.isBlocked } }
        ForwardMessageSheet(
            messagesToForward = messagesPendingForward,
            savedContacts = savedList,
            conversationsByContactId = convByContact,
            contactAvatarPhotos = contactAvatarPhotos,
            isSubmitting = isForwardSubmitting,
            onConfirmForward = { recipient, includeAttribution ->
                if (!isForwardSubmitting) {
                    isForwardSubmitting = true
                    val batch = messagesPendingForward
                    scope.launch {
                        val targetConvId = repository.startOrGetConversation(recipient.copy(isSaved = true))
                        for (src in batch.sortedBy { it.timestamp }) {
                            val forwardSourceLabel = if (!includeAttribution) {
                                null
                            } else if (src.senderId == myUserId && src.senderType != "BOT") {
                                "You"
                            } else {
                                src.senderDisplayName ?: groupName
                            }
                            val sent = repository.sendMessage(
                                conversationId = targetConvId,
                                recipientId = recipient.id,
                                content = src.content,
                                type = src.type,
                                mediaDurationSeconds = src.mediaDurationSeconds,
                                mediaLocalPath = src.mediaLocalPath,
                                mediaFileName = src.mediaFileName,
                                mediaMimeType = src.mediaMimeType,
                                mediaSizeBytes = src.mediaSizeBytes,
                                isForwarded = true,
                                forwardedFromName = forwardSourceLabel
                            )
                            relayManager.sendTransitMessage(sent, recipient.id)
                        }
                        isForwardSubmitting = false
                        messagesPendingForward = emptyList()
                        selectedMessageIds = emptySet()
                        Toast.makeText(context, "Forwarded to ${recipient.name}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { if (!isForwardSubmitting) messagesPendingForward = emptyList() }
        )
    }

    if (messagesPendingExternalShare.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { messagesPendingExternalShare = emptyList() },
            icon = { Icon(Icons.Default.Share, contentDescription = null, tint = tokens.warning) },
            title = { Text("Share Outside ZeroTrace?") },
            text = { Text("Share ${messagesPendingExternalShare.size} selected group message(s) outside ZeroTrace?") },
            confirmButton = {
                Button(onClick = {
                    val list = messagesPendingExternalShare
                    messagesPendingExternalShare = emptyList()
                    val res = LocalMediaManager.shareMessagesExternally(context, list)
                    if (res.isFailure) {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Unable to share", Toast.LENGTH_LONG).show()
                    } else {
                        selectedMessageIds = emptySet()
                    }
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { messagesPendingExternalShare = emptyList() }) { Text("Cancel") } }
        )
    }

    if (showBulkDeleteConfirm && selectedMessages.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Delete ${selectedMessages.size} Message(s) Locally?") },
            text = { Text("Remove selected messages from this device's cache?") },
            confirmButton = {
                Button(
                    onClick = {
                        val list = selectedMessages
                        showBulkDeleteConfirm = false
                        selectedMessageIds = emptySet()
                        scope.launch { list.forEach { repository.deleteMessageForMe(it.id, conversationId) } }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Cancel") } }
        )
    }

    reactionPickerTarget?.let { msg ->
        val ownReaction = reactionsByMessageId[msg.id]?.find { it.reactorId == myUserId }?.emoji
        EmojiPickerSheet(
            title = "React to Message",
            recentEmojis = recentEmojis,
            selectedEmoji = ownReaction,
            onSelectEmoji = { emoji ->
                reactionPickerTarget = null
                toggleGroupReaction(msg, emoji)
            },
            onDismiss = { reactionPickerTarget = null }
        )
    }

    if (showComposerEmojiPicker) {
        EmojiPickerSheet(
            title = "Insert Emoji",
            recentEmojis = recentEmojis,
            onSelectEmoji = { emoji ->
                chatPreferences.addRecentEmoji(emoji)
                inputText += emoji
            },
            onDismiss = { showComposerEmojiPicker = false }
        )
    }

    reactionDetailsTarget?.let { (msg, summaries) ->
        val liveSummaries = remember(msg.id, reactionsByMessageId, myUserId, summaries) {
            val cur = reactionsByMessageId[msg.id]
            if (cur != null) aggregateReactions(cur, myUserId) else summaries
        }
        ReactionDetailsSheet(
            summaries = liveSummaries,
            currentUserId = myUserId,
            contactAvatarPhotos = contactAvatarPhotos,
            onToggleOwnReaction = { emoji ->
                reactionDetailsTarget = null
                toggleGroupReaction(msg, emoji)
            },
            onDismiss = { reactionDetailsTarget = null },
            messagePreview = buildReplyPreview(msg),
            messageSenderLabel = msg.senderDisplayName ?: groupName,
            messageTimestamp = msg.timestamp,
            onSelectReaction = { emoji ->
                reactionDetailsTarget = null
                toggleGroupReaction(msg, emoji)
            },
            onOpenEmojiPicker = {
                reactionDetailsTarget = null
                reactionPickerTarget = msg
            },
            onReply = {
                reactionDetailsTarget = null
                replyDraft = ReplyDraft(
                    messageId = msg.id,
                    senderName = msg.senderDisplayName ?: groupName,
                    preview = buildReplyPreview(msg),
                    type = msg.type
                )
            },
            onForward = {
                reactionDetailsTarget = null
                messagesPendingForward = listOf(msg)
            },
            onCopy = if (msg.content.isNotBlank()) {
                {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("Message", msg.content))
                    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    reactionDetailsTarget = null
                }
            } else null,
            onShare = {
                reactionDetailsTarget = null
                messagesPendingExternalShare = listOf(msg)
            },
            onOpenMoreOptions = {
                reactionDetailsTarget = null
                moreOptionsMessage = msg
            }
        )
    }

    translateTargetMessage?.let { targetMsg ->
        MessageTranslationDialog(
            message = targetMsg,
            onCopyOriginal = { textToCopy ->
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Message", textToCopy))
                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                translateTargetMessage = null
            },
            onDismiss = { translateTargetMessage = null }
        )
    }

    moreOptionsMessage?.let { targetMsg ->
        val isOwnHumanMsg = targetMsg.senderId == myUserId && targetMsg.senderType != "BOT"
        val canDeleteEveryone = isOwnHumanMsg || myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN
        MessageMoreOptionsSheet(
            targetMsg = targetMsg,
            contactName = targetMsg.senderDisplayName ?: groupName,
            currentUserId = myUserId,
            isOutgoingTarget = isOwnHumanMsg,
            reactionsEnabled = systemConfig.reactionsEnabled,
            messageEditingEnabled = systemConfig.messageEditingEnabled,
            messageForwardingEnabled = systemConfig.messageForwardingEnabled,
            reactionsForMessage = reactionsByMessageId[targetMsg.id].orEmpty(),
            onDismiss = { moreOptionsMessage = null },
            onOpenEmojiPicker = {
                moreOptionsMessage = null
                reactionPickerTarget = targetMsg
            },
            onOpenReactionDetails = { summaries ->
                moreOptionsMessage = null
                reactionDetailsTarget = targetMsg to summaries
            },
            onEditMessage = {
                moreOptionsMessage = null
                editingMessage = targetMsg
                editDraftText = targetMsg.content
            },
            onSelectMultiple = {
                moreOptionsMessage = null
                selectedMessageIds = selectedMessageIds + targetMsg.id
            },
            onCopyText = {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Message", targetMsg.content))
                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                moreOptionsMessage = null
            },
            onTogglePin = {
                moreOptionsMessage = null
                toggleGroupPin(targetMsg)
            },
            onShareExternally = {
                moreOptionsMessage = null
                messagesPendingExternalShare = listOf(targetMsg)
            },
            onSaveMediaToDevice = {
                moreOptionsMessage = null
                scope.launch {
                    val res = LocalMediaManager.saveMediaToPublicDevice(
                        context = context,
                        pathOrUri = targetMsg.mediaLocalPath,
                        fileName = targetMsg.mediaFileName,
                        mimeType = targetMsg.mediaMimeType,
                        messageType = targetMsg.type
                    )
                    Toast.makeText(context, res.getOrElse { it.message ?: "Save failed" }, Toast.LENGTH_SHORT).show()
                }
            },
            onOpenExternally = {
                moreOptionsMessage = null
                val ok = LocalMediaManager.openWithSystemViewer(context, targetMsg.mediaLocalPath, targetMsg.mediaMimeType)
                if (!ok) Toast.makeText(context, "No compatible viewer found.", Toast.LENGTH_SHORT).show()
            },
            onSaveTextToDevice = {
                moreOptionsMessage = null
                scope.launch {
                    val res = LocalMediaManager.saveTextToPublicDevice(
                        context = context,
                        senderName = targetMsg.senderDisplayName ?: groupName,
                        timestamp = targetMsg.timestamp,
                        text = targetMsg.content
                    )
                    Toast.makeText(context, res.getOrElse { it.message ?: "Save failed" }, Toast.LENGTH_SHORT).show()
                }
            },
            onDeleteForMe = {
                moreOptionsMessage = null
                if (playingAudioId == targetMsg.id) voicePlayer.stop()
                scope.launch { repository.deleteMessageForMe(targetMsg.id, conversationId) }
                Toast.makeText(context, "Removed from local cache", Toast.LENGTH_SHORT).show()
            },
            onReportMessage = {
                moreOptionsMessage = null
                reportTargetMessage = targetMsg
            },
            onDeleteForEveryone = {
                moreOptionsMessage = null
                if (playingAudioId == targetMsg.id) voicePlayer.stop()
                scope.launch {
                    backend.deleteGroupMessage(groupId, targetMsg.id).onSuccess {
                        repository.deleteMessageForMe(targetMsg.id, conversationId)
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Unable to delete for everyone", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onShowMessageInfo = {
                moreOptionsMessage = null
                messageInfoTarget = targetMsg
            },
            canDeleteForEveryoneOverride = canDeleteEveryone
        )
    }

    ConnectAmbientBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    Surface(
                        color = Color.Transparent,
                        border = BorderStroke(themeConfig.effects.cardBorderWidth, tokens.divider.copy(alpha = 0.7f)),
                        modifier = Modifier.background(themeConfig.gradients.headerBrush)
                    ) {
                        if (isSelectionMode) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { selectedMessageIds = emptySet() }) {
                                    Icon(Icons.Default.Close, contentDescription = "Exit selection", tint = tokens.primaryText)
                                }
                                Text(
                                    text = "${selectedMessageIds.size} selected",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryText,
                                    modifier = Modifier.weight(1f)
                                )
                                if (systemConfig.messageForwardingEnabled) {
                                    IconButton(onClick = { messagesPendingForward = selectedMessages }) {
                                        Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = "Forward", tint = tokens.secondaryAccent)
                                    }
                                    IconButton(onClick = { messagesPendingExternalShare = selectedMessages }) {
                                        Icon(Icons.Default.Share, contentDescription = "Share", tint = tokens.primaryAccent)
                                    }
                                }
                                IconButton(onClick = { showBulkDeleteConfirm = true }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = tokens.error)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = tokens.surface.copy(alpha = 0.9f),
                                    border = BorderStroke(0.7.dp, tokens.divider),
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(onClick = onBackClick)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText, modifier = Modifier.size(18.dp))
                                    }
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenDetails(groupId) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarView(name = groupName, seed = "group_$groupId", size = 42.dp, isOnline = false, accentRing = true)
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
                                        val mCount = maxOf(group?.memberCount ?: 0, groupMembers.size)
                                        val bCount = maxOf(group?.botCount ?: 0, groupBots.size)
                                        Text(
                                            text = buildString {
                                                append("$mCount members")
                                                if (bCount > 0) append(" • $bCount bots")
                                                if (isSyncing) append(" • syncing")
                                            },
                                            fontSize = 11.5.sp,
                                            color = tokens.secondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (systemConfig.callsEnabled && userModeration.canMakeCalls && onStartGroupCall != null) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isCurrentCallThisGroup) tokens.success.copy(alpha = 0.18f) else tokens.surface.copy(alpha = 0.9f),
                                            border = BorderStroke(0.6.dp, if (isCurrentCallThisGroup) tokens.success else tokens.divider),
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    if (isCurrentCallThisGroup) {
                                                        onJoinGroupCall?.invoke(
                                                            currentGroupCallState.callInfo?.callId.orEmpty(),
                                                            groupId,
                                                            groupName,
                                                            currentGroupCallState.callInfo?.callType ?: GroupCallType.AUDIO
                                                        )
                                                    } else if (liveGroupBanner != null) {
                                                        onJoinGroupCall?.invoke(
                                                            liveGroupBanner.callId,
                                                            groupId,
                                                            groupName,
                                                            liveGroupBanner.callType
                                                        )
                                                    } else {
                                                        onStartGroupCall(groupId, groupName, GroupCallType.AUDIO)
                                                    }
                                                }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Default.Call,
                                                    contentDescription = "Group Voice Call",
                                                    tint = if (isCurrentCallThisGroup || liveGroupBanner != null) tokens.success else tokens.primaryAccent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        if (systemConfig.videoCallsEnabled) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = tokens.surface.copy(alpha = 0.9f),
                                                border = BorderStroke(0.6.dp, tokens.divider),
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        if (isCurrentCallThisGroup) {
                                                            onJoinGroupCall?.invoke(
                                                                currentGroupCallState.callInfo?.callId.orEmpty(),
                                                                groupId,
                                                                groupName,
                                                                GroupCallType.VIDEO
                                                            )
                                                        } else if (liveGroupBanner != null) {
                                                            onJoinGroupCall?.invoke(
                                                                liveGroupBanner.callId,
                                                                groupId,
                                                                groupName,
                                                                liveGroupBanner.callType
                                                            )
                                                        } else {
                                                            onStartGroupCall(groupId, groupName, GroupCallType.VIDEO)
                                                        }
                                                    }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Default.Videocam,
                                                        contentDescription = "Group Video Call",
                                                        tint = tokens.secondaryAccent,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (showSearchBar) tokens.primaryAccent.copy(alpha = 0.16f) else tokens.surface.copy(alpha = 0.9f),
                                        border = BorderStroke(0.6.dp, tokens.divider),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                showSearchBar = !showSearchBar
                                                if (!showSearchBar) searchQuery = ""
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Search, contentDescription = "Search Group", tint = tokens.primaryText, modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = tokens.surface.copy(alpha = 0.9f),
                                        border = BorderStroke(0.6.dp, tokens.divider),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onOpenDetails(groupId) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Group, contentDescription = "Group Details", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    Box {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = tokens.surface.copy(alpha = 0.9f),
                                            border = BorderStroke(0.6.dp, tokens.divider),
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { showOverflowMenu = true }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.MoreVert, contentDescription = "Group Menu", tint = tokens.primaryText, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                            DropdownMenuItem(
                                                text = { Text("Group Info & Permissions") },
                                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                                onClick = { showOverflowMenu = false; onOpenDetails(groupId) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Notifications (${group?.notificationPref?.label ?: "All"})") },
                                                leadingIcon = { Icon(Icons.Default.Notifications, contentDescription = null) },
                                                onClick = { showOverflowMenu = false; showNotificationPrefDialog = true }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Sync Messages") },
                                                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                                onClick = { showOverflowMenu = false; syncGroupFromServer() }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Report Group", color = tokens.warning) },
                                                leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = tokens.warning) },
                                                onClick = { showOverflowMenu = false; showReportGroupDialog = true }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Leave Group", color = tokens.error) },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = tokens.error) },
                                                onClick = { showOverflowMenu = false; showLeaveGroupConfirm = true }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) { paddingValues ->
                Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
                    ChatWallpaperLayer(
                        wallpaperPath = themeConfig.customization.chatWallpaperPath,
                        dimAlpha = themeConfig.customization.chatWallpaperDimAlpha,
                        isDark = isDark,
                        modifier = Modifier.matchParentSize()
                    )

                    Column(modifier = Modifier.fillMaxSize().imePadding()) {
                        AnimatedVisibility(visible = showSearchBar) {
                            Surface(color = tokens.secondaryBg.copy(alpha = 0.9f), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search messages or sender in group...", fontSize = 13.sp) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent) },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(Icons.Default.Close, contentDescription = "Clear")
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        if ((isCurrentCallThisGroup || liveGroupBanner != null) && systemConfig.callsEnabled) {
                            val activeCount = if (isCurrentCallThisGroup) {
                                maxOf(currentGroupCallState.participants.size, currentGroupCallState.callInfo?.activeParticipantCount ?: 1)
                            } else {
                                liveGroupBanner?.activeParticipantCount ?: 1
                            }
                            val callLabel = if ((if (isCurrentCallThisGroup) currentGroupCallState.callInfo?.callType else liveGroupBanner?.callType) == GroupCallType.VIDEO) {
                                "Video Call"
                            } else {
                                "Voice Call"
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = tokens.success.copy(alpha = 0.16f),
                                border = BorderStroke(0.9.dp, tokens.success.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        val cId = if (isCurrentCallThisGroup) currentGroupCallState.callInfo?.callId.orEmpty() else liveGroupBanner?.callId.orEmpty()
                                        val cType = (if (isCurrentCallThisGroup) currentGroupCallState.callInfo?.callType else liveGroupBanner?.callType) ?: GroupCallType.AUDIO
                                        onJoinGroupCall?.invoke(cId, groupId, groupName, cType)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (callLabel == "Video Call") Icons.Default.Videocam else Icons.Default.Call,
                                        contentDescription = null,
                                        tint = tokens.success,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isCurrentCallThisGroup) "You are in $callLabel" else "Live $callLabel in Progress",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.primaryText
                                        )
                                        Text(
                                            text = "$activeCount/$MAX_GROUP_CALL_PARTICIPANTS participants joined • Tap to ${if (isCurrentCallThisGroup) "return" else "join"}",
                                            fontSize = 11.5.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = tokens.success
                                    ) {
                                        Text(
                                            text = if (isCurrentCallThisGroup) "Return" else "Join",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (pinnedMessages.isNotEmpty()) {
                            PinnedMessageBanner(
                                pinnedMessages = pinnedMessages,
                                activeIndex = activePinnedIndex,
                                onJumpToPinned = { pinned ->
                                    val idx = timelineItems.indexOfFirst { it is ChatTimelineItem.MessageItem && it.message.id == pinned.id }
                                    if (idx >= 0) {
                                        scope.launch { listState.animateScrollToItem(idx + (if (hasLoadMoreHeader) 1 else 0)) }
                                        highlightedMessageId = pinned.id
                                    } else {
                                        pendingJumpMessageId = pinned.id
                                    }
                                    if (pinnedMessages.size > 1) activePinnedIndex = (activePinnedIndex + 1) % pinnedMessages.size
                                },
                                onUnpin = { pinned -> toggleGroupPin(pinned) }
                            )
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (timelineItems.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                                        Icon(Icons.Default.Group, contentDescription = null, tint = tokens.primaryAccent.copy(alpha = 0.65f), modifier = Modifier.size(44.dp))
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = if (searchQuery.isNotBlank()) "No matching messages" else "No group messages yet",
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.primaryText
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Messages are relayed to group members & bots and cached locally on your device.",
                                            fontSize = 12.5.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = themeConfig.dimensions.screenHorizontalPadding, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (hasLoadMoreHeader) {
                                        item(key = "group_load_older", contentType = "group_load_older") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = tokens.surface,
                                                    border = BorderStroke(0.8.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable { loadMoreOlder() }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Default.History, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("Load older messages", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    items(
                                        items = timelineItems,
                                        key = { it.key },
                                        contentType = { item ->
                                            when (item) {
                                                is ChatTimelineItem.DateSeparator -> "date_sep"
                                                is ChatTimelineItem.UnreadDivider -> "unread_div"
                                                is ChatTimelineItem.MessageItem -> "msg_${item.message.type.name}_${item.isOutgoing}"
                                            }
                                        }
                                    ) { item ->
                                        when (item) {
                                            is ChatTimelineItem.DateSeparator -> DateSeparatorChip(label = item.label)
                                            is ChatTimelineItem.UnreadDivider -> {}
                                            is ChatTimelineItem.MessageItem -> {
                                                val msg = item.message
                                                val isPlayingAudio = playingAudioId == msg.id
                                                val isPlayingVideo = playingVideoMessageId == msg.id
                                                Box(modifier = if (reduceMotion) Modifier else Modifier.animateItem()) {
                                                    MessageBubbleItem(
                                                        message = msg,
                                                        isOutgoing = item.isOutgoing,
                                                        isFirstInGroup = item.isFirstInGroup,
                                                        isLastInGroup = item.isLastInGroup,
                                                        reactions = item.reactions,
                                                        outgoingBg = themeConfig.colors.outgoingBubbleStart,
                                                        incomingBg = themeConfig.colors.incomingBubble,
                                                        isHighlighted = highlightedMessageId == msg.id,
                                                        isSelectionMode = isSelectionMode,
                                                        isSelected = msg.id in selectedMessageIds,
                                                        swipeToReplyEnabled = msg.type != MessageType.SYSTEM,
                                                        isAudioPlaying = isPlayingAudio,
                                                        audioProgress = if (isPlayingAudio) audioProgressState.value else 0f,
                                                        isVideoPlaying = isPlayingVideo,
                                                        onPlayPauseAudio = {
                                                            playingVideoMessageId = null
                                                            if (msg.mediaLocalPath.isNullOrBlank()) {
                                                                Toast.makeText(context, "Audio not cached locally.", Toast.LENGTH_SHORT).show()
                                                            } else {
                                                                voicePlayer.togglePlay(msg.id, msg.mediaLocalPath)
                                                            }
                                                        },
                                                        onToggleInlineVideo = {
                                                            if (msg.mediaLocalPath.isNullOrBlank()) {
                                                                Toast.makeText(context, "Video not cached locally.", Toast.LENGTH_SHORT).show()
                                                            } else {
                                                                if (playingVideoMessageId == msg.id) playingVideoMessageId = null
                                                                else {
                                                                    if (playingAudioId == msg.id) voicePlayer.stop()
                                                                    playingVideoMessageId = msg.id
                                                                }
                                                            }
                                                        },
                                                        onStopInlineVideo = { if (playingVideoMessageId == msg.id) playingVideoMessageId = null },
                                                        onOpenMediaViewer = {
                                                            playingVideoMessageId = null
                                                            previewMediaMessage = msg
                                                        },
                                                        onOpenFileExternally = {
                                                            if (!LocalMediaManager.openWithSystemViewer(context, msg.mediaLocalPath, msg.mediaMimeType)) {
                                                                Toast.makeText(context, "No compatible viewer found.", Toast.LENGTH_SHORT).show()
                                                            }
                                                        },
                                                        onShowOptions = { activeMessageAnchor = MessageSelectionAnchor(msg) },
                                                        onShowOptionsWithBounds = { bounds -> activeMessageAnchor = MessageSelectionAnchor(msg, bounds) },
                                                        onToggleSelect = {
                                                            selectedMessageIds = if (msg.id in selectedMessageIds) selectedMessageIds - msg.id else selectedMessageIds + msg.id
                                                        },
                                                        onSwipeReply = {
                                                            replyDraft = ReplyDraft(
                                                                messageId = msg.id,
                                                                senderName = if (item.isOutgoing) "You" else (msg.senderDisplayName ?: groupName),
                                                                preview = buildReplyPreview(msg),
                                                                type = msg.type
                                                            )
                                                        },
                                                        onJumpToReply = { targetId ->
                                                            val idx = timelineItems.indexOfFirst { it is ChatTimelineItem.MessageItem && it.message.id == targetId }
                                                            if (idx >= 0) {
                                                                scope.launch { listState.animateScrollToItem(idx + (if (hasLoadMoreHeader) 1 else 0)) }
                                                                highlightedMessageId = targetId
                                                            } else {
                                                                pendingJumpMessageId = targetId
                                                            }
                                                        },
                                                        onToggleReaction = { emoji -> toggleGroupReaction(msg, emoji) },
                                                        onShowReactionDetails = { reactionDetailsTarget = msg to item.reactions },
                                                        showSenderHeader = true,
                                                        onAcknowledgeAnnouncement = {
                                                            scope.launch {
                                                                backend.acknowledgeAnnouncement(groupId, msg.id).onSuccess { cnt ->
                                                                    repository.setAnnouncementAcknowledged(msg.id, cnt, true)
                                                                }.onFailure { err ->
                                                                    Toast.makeText(context, err.message ?: "Acknowledge failed", Toast.LENGTH_SHORT).show()
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (!isNearBottom && totalListCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = tokens.elevatedSurface,
                                    border = BorderStroke(0.9.dp, tokens.secondaryAccent.copy(alpha = 0.65f)),
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 14.dp, bottom = 10.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable {
                                            scope.launch {
                                                listState.animateScrollToItem(totalListCount - 1)
                                                unreadWhileUp = 0
                                            }
                                        }
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (unreadWhileUp > 0) {
                                            Surface(shape = CircleShape, color = tokens.primaryAccent) {
                                                Text(
                                                    text = unreadWhileUp.toString(),
                                                    style = ZeroTraceNumericStyle,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tokens.onAccent,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Scroll to bottom", tint = tokens.primaryText, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = isOptimizingMedia) {
                            Surface(color = glassSurfaceColor(isDark, elevated = true), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.primaryAccent)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Preparing media...", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        // @ Mention Suggestions Strip
                        AnimatedVisibility(visible = mentionCandidates.isNotEmpty() && !isRecording && canSendByGroupPerm) {
                            Surface(
                                color = tokens.secondaryBg.copy(alpha = 0.96f),
                                border = BorderStroke(0.7.dp, tokens.divider),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    mentionCandidates.forEach { c ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (c.isBot) tokens.secondaryAccent.copy(alpha = 0.16f) else tokens.primaryAccent.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    val idx = inputText.lastIndexOf('@')
                                                    if (idx >= 0) {
                                                        inputText = inputText.substring(0, idx) + "@${c.token} "
                                                    }
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (c.isBot) {
                                                    Icon(Icons.Default.SmartToy, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(13.dp))
                                                }
                                                Text(
                                                    text = "@${c.token} (${c.label})",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tokens.primaryText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Attachment Drawer
                        AnimatedVisibility(visible = showAttachmentMenu && systemConfig.mediaSharingEnabled && systemConfig.messagingEnabled && !isRecording) {
                            Surface(
                                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                                color = glassSurfaceColor(isDark, elevated = true),
                                border = BorderStroke(1.dp, glassBorderBrush(isDark)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(vertical = 14.dp, horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        AttachmentActionItem(Icons.Default.PhotoCamera, "Take Photo", tokens.secondaryAccent) {
                                            showAttachmentMenu = false
                                            if (PermissionUtils.hasCameraPermission(context)) startCamera(false) else {
                                                pendingCameraAction = "photo"; cameraPermLauncher.launch(PermissionUtils.cameraPermissions())
                                            }
                                        }
                                        AttachmentActionItem(Icons.Default.Videocam, "Record Video", tokens.tertiaryAccent) {
                                            showAttachmentMenu = false
                                            if (PermissionUtils.hasCameraPermission(context)) startCamera(true) else {
                                                pendingCameraAction = "video"; cameraPermLauncher.launch(PermissionUtils.cameraPermissions())
                                            }
                                        }
                                        AttachmentActionItem(Icons.Default.Image, "Photo", tokens.primaryAccent) {
                                            showAttachmentMenu = false
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
                                                pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            } else {
                                                pendingVisualAction = "photo"; legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
                                            }
                                        }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        AttachmentActionItem(Icons.Default.VideoLibrary, "Video", tokens.tertiaryAccent) {
                                            showAttachmentMenu = false
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
                                                pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                            } else {
                                                pendingVisualAction = "video"; legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
                                            }
                                        }
                                        AttachmentActionItem(Icons.Default.Description, "File / Docs", tokens.primaryAccent) {
                                            showAttachmentMenu = false
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
                                                pickDocLauncher.launch(arrayOf("*/*"))
                                            } else {
                                                pendingVisualAction = "doc"; legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
                                            }
                                        }
                                        AttachmentActionItem(Icons.Default.AudioFile, "Audio", tokens.success) {
                                            showAttachmentMenu = false
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
                                                pickAudioLauncher.launch(arrayOf("audio/*"))
                                            } else {
                                                pendingVisualAction = "audio"; legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Reply Banner
                        AnimatedVisibility(visible = replyDraft != null && canSendByGroupPerm && !isRecording) {
                            replyDraft?.let { draft ->
                                Surface(
                                    color = tokens.secondaryBg,
                                    border = BorderStroke(0.75.dp, tokens.divider),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                                        Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(tokens.secondaryAccent))
                                        Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp)) {
                                            Text("Replying to ${draft.senderName}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = tokens.secondaryAccent)
                                            Text(draft.preview, fontSize = 12.5.sp, color = tokens.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(onClick = { replyDraft = null }) {
                                            Icon(Icons.Default.Close, contentDescription = "Cancel reply", tint = tokens.secondaryText, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }

                        // Admin Announcement toggle bar
                        if ((myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN) && canSendByGroupPerm && !isRecording) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isAnnouncementDraft) tokens.warning.copy(alpha = 0.2f) else tokens.surface.copy(alpha = 0.6f),
                                    border = BorderStroke(0.7.dp, if (isAnnouncementDraft) tokens.warning else tokens.divider),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { isAnnouncementDraft = !isAnnouncementDraft }
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Campaign, contentDescription = null, tint = if (isAnnouncementDraft) tokens.warning else tokens.secondaryText, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = if (isAnnouncementDraft) "Announcement Mode: ON" else "Send as Announcement",
                                            fontSize = 11.sp,
                                            fontWeight = if (isAnnouncementDraft) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isAnnouncementDraft) tokens.warning else tokens.secondaryText
                                        )
                                    }
                                }
                                if (isBotAdmin && group?.settings?.botsEnabled != false && groupBots.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = tokens.secondaryAccent.copy(alpha = 0.16f),
                                        border = BorderStroke(0.7.dp, tokens.secondaryAccent.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { showBotQuickSendSheet = true }
                                    ) {
                                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.SmartToy, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Bot Post", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.secondaryAccent)
                                        }
                                    }
                                }
                            }
                        }

                        // Bottom Composer / Restricted Notice / Recording Bar
                        if (!systemConfig.messagingEnabled || !userModeration.canSendMessages || !canSendByGroupPerm) {
                            Surface(
                                color = tokens.warning.copy(alpha = 0.14f),
                                border = BorderStroke(0.8.dp, tokens.warning.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                            ) {
                                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Block, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = when {
                                            !systemConfig.messagingEnabled -> "Messaging is disabled by the administrator."
                                            !userModeration.canSendMessages -> "Your messaging privileges are restricted."
                                            group?.settings?.whoCanSendMessages == GroupPermissionLevel.OWNER_ONLY -> "Only the group owner can send messages."
                                            else -> "Only group admins can send messages."
                                        },
                                        fontSize = 12.5.sp,
                                        color = tokens.primaryText
                                    )
                                }
                            }
                        } else if (isRecording) {
                            Surface(color = glassHeaderColor(isDark), border = BorderStroke(0.5.dp, glassBorderBrush(isDark))) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.FiberManualRecord, contentDescription = "Recording", tint = tokens.error, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Recording ${LocalMediaManager.formatDuration(recordingSeconds)}", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { voiceRecorder.stopAndDiscard() }) {
                                        Text("Cancel", color = tokens.error)
                                    }
                                    IconButton(
                                        onClick = {
                                            val saved = voiceRecorder.stopAndSave()
                                            if (saved != null) sendGroupMedia(saved, isVoiceRecording = true)
                                            else Toast.makeText(context, "Voice note too short.", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(46.dp).clip(CircleShape).background(tokens.primaryAccent)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Voice Note", tint = tokens.onAccent)
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(26.dp),
                                color = if (isDark) tokens.secondaryBg.copy(alpha = 0.94f) else tokens.surface.copy(alpha = 0.96f),
                                border = BorderStroke(0.9.dp, tokens.divider),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (systemConfig.mediaSharingEnabled) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (showAttachmentMenu) tokens.primaryAccent.copy(alpha = 0.16f) else tokens.surface,
                                            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(14.dp)).clickable { showAttachmentMenu = !showAttachmentMenu }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(if (showAttachmentMenu) Icons.Default.Close else Icons.Default.Add, contentDescription = "Attachments", tint = tokens.secondaryText, modifier = Modifier.size(19.dp))
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(5.dp))
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = tokens.surface,
                                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(14.dp)).clickable { showComposerEmojiPicker = true }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.EmojiEmotions, contentDescription = "Emoji", tint = tokens.secondaryText, modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    if (systemConfig.mediaSharingEnabled && inputText.isBlank()) {
                                        Box(modifier = Modifier.padding(start = 5.dp)) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = tokens.surface,
                                                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(14.dp)).clickable { showQuickCameraMenu = true }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.PhotoCamera, contentDescription = "Camera", tint = tokens.secondaryText, modifier = Modifier.size(17.dp))
                                                }
                                            }
                                            DropdownMenu(expanded = showQuickCameraMenu, onDismissRequest = { showQuickCameraMenu = false }) {
                                                DropdownMenuItem(
                                                    text = { Text("Take Photo") },
                                                    leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                                                    onClick = {
                                                        showQuickCameraMenu = false
                                                        if (PermissionUtils.hasCameraPermission(context)) startCamera(false) else {
                                                            pendingCameraAction = "photo"; cameraPermLauncher.launch(PermissionUtils.cameraPermissions())
                                                        }
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Record Video") },
                                                    leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = null) },
                                                    onClick = {
                                                        showQuickCameraMenu = false
                                                        if (PermissionUtils.hasCameraPermission(context)) startCamera(true) else {
                                                            pendingCameraAction = "video"; cameraPermLauncher.launch(PermissionUtils.cameraPermissions())
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = inputText,
                                        onValueChange = { inputText = it },
                                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                                        placeholder = {
                                            Text(
                                                text = if (isAnnouncementDraft) "Write announcement..." else "Message group (@ to mention)...",
                                                fontSize = 13.5.sp,
                                                color = tokens.secondaryText
                                            )
                                        },
                                        shape = RoundedCornerShape(20.dp),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(onSend = {
                                            if (inputText.isNotBlank()) {
                                                val r = replyDraft
                                                replyDraft = null
                                                sendGroupText(inputText, r)
                                            }
                                        }),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = tokens.primaryAccent.copy(alpha = 0.55f),
                                            unfocusedBorderColor = Color.Transparent,
                                            focusedContainerColor = tokens.surface.copy(alpha = 0.65f),
                                            unfocusedContainerColor = Color.Transparent,
                                            focusedTextColor = tokens.primaryText,
                                            unfocusedTextColor = tokens.primaryText
                                        ),
                                        maxLines = 4
                                    )

                                    val hasText = inputText.isNotBlank()
                                    val canTap = hasText || systemConfig.voiceMessagesEnabled
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .then(if (canTap) Modifier.background(tokens.accentGradient) else Modifier.background(tokens.surface.copy(alpha = 0.7f)))
                                            .clickable(enabled = canTap) {
                                                if (hasText) {
                                                    val r = replyDraft
                                                    replyDraft = null
                                                    sendGroupText(inputText, r)
                                                } else {
                                                    showAttachmentMenu = false
                                                    if (PermissionUtils.hasMicPermission(context)) {
                                                        if (!voiceRecorder.startRecording()) {
                                                            Toast.makeText(context, "Unable to start recording.", Toast.LENGTH_SHORT).show()
                                                        }
                                                    } else {
                                                        micPermLauncher.launch(PermissionUtils.audioCallPermissions())
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (hasText || !systemConfig.voiceMessagesEnabled) Icons.AutoMirrored.Filled.Send else Icons.Default.Mic,
                                            contentDescription = if (hasText) "Send" else "Record Voice",
                                            tint = if (canTap) tokens.onAccent else tokens.secondaryText.copy(alpha = 0.45f),
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            MessageInteractionOverlay(
                anchor = activeMessageAnchor,
                currentUserId = myUserId,
                contactId = groupId,
                isContactSaved = true,
                reactionsEnabled = systemConfig.reactionsEnabled,
                messageForwardingEnabled = systemConfig.messageForwardingEnabled,
                reactionsByMessageId = reactionsByMessageId,
                onDismiss = { activeMessageAnchor = null },
                onSelectReaction = { msg, emoji ->
                    activeMessageAnchor = null
                    toggleGroupReaction(msg, emoji)
                },
                onOpenFullEmojiPicker = { msg ->
                    activeMessageAnchor = null
                    reactionPickerTarget = msg
                },
                onReply = { msg ->
                    val isOut = msg.senderId == myUserId && msg.senderType != "BOT"
                    activeMessageAnchor = null
                    replyDraft = ReplyDraft(
                        messageId = msg.id,
                        senderName = if (isOut) "You" else (msg.senderDisplayName ?: groupName),
                        preview = buildReplyPreview(msg),
                        type = msg.type
                    )
                },
                onForward = { msg ->
                    activeMessageAnchor = null
                    messagesPendingForward = listOf(msg)
                },
                onCopy = { msg ->
                    val copyText = extractCopyableMessageText(msg).ifBlank { msg.content }
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("Message", copyText))
                    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    activeMessageAnchor = null
                },
                onTranslate = { msg ->
                    activeMessageAnchor = null
                    translateTargetMessage = msg
                },
                onTogglePin = { msg ->
                    activeMessageAnchor = null
                    toggleGroupPin(msg)
                },
                onReport = { msg ->
                    activeMessageAnchor = null
                    reportTargetMessage = msg
                },
                onOpenMore = { msg ->
                    activeMessageAnchor = null
                    moreOptionsMessage = msg
                },
                isOutgoingOverride = activeMessageAnchor?.message?.let { it.senderId == myUserId && it.senderType != "BOT" }
            )
        }
    }
}
