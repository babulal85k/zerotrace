package com.connect.chat.ui.chat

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.connect.chat.data.ai.SmartReplySettings
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.ai.SmartReplyStyle
import com.connect.chat.data.firebase.ContactPresence
import com.connect.chat.data.firebase.LiveTextDraft
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.StoredMediaInfo
import com.connect.chat.data.local.VoiceNotePlayer
import com.connect.chat.data.local.VoiceNoteRecorder
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.monetization.model.MonetizationFeature
import com.connect.chat.ui.common.AbuseReportDialog
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.common.PinEntryDialog
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.subscription.ProUpgradeSheet
import com.connect.chat.ui.theme.ChatWallpaperLayer
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.ConnectCheckmarkGray
import com.connect.chat.ui.theme.LocalReduceMotion
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.glassBorderBrush
import com.connect.chat.ui.theme.glassHeaderColor
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private enum class ChatContentFilter(val label: String) {
    ALL("All"),
    MEDIA("Media"),
    VOICE("Voice"),
    FILES("Files")
}

private const val INITIAL_PAGE_SIZE = 40
private const val PAGE_INCREMENT = 40

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    conversationId: String,
    contactId: String,
    contactName: String,
    onBackClick: () -> Unit,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val repository = app.repository
    val relayManager = app.firebaseRelay
    val callManager = app.callManager
    val appLockManager = app.appLockManager
    val chatPreferences = app.chatPreferences
    val smartReplyRepository = app.smartReplyRepository
    val scope = rememberCoroutineScope()

    var pageSizeLimit by remember(conversationId) { mutableIntStateOf(INITIAL_PAGE_SIZE) }
    val messages by repository.getRecentMessagesFlow(conversationId, pageSizeLimit)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val reactionsByMessageId by repository.getReactionsFlow(conversationId)
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    var totalMessageCount by remember(conversationId) { mutableIntStateOf(0) }
    LaunchedEffect(conversationId, messages.size) {
        totalMessageCount = repository.getMessageCount(conversationId)
    }

    val contacts by repository.getContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val conversations by repository.getConversationsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val hasPinSet by appLockManager.hasPinSet.collectAsStateWithLifecycle()
    val incomingDrafts by relayManager.incomingLiveDrafts.collectAsStateWithLifecycle()
    val contactPresence by relayManager.contactPresence.collectAsStateWithLifecycle()
    val contactAvatarPhotos by relayManager.contactAvatarPhotos.collectAsStateWithLifecycle()
    val userSubscription by relayManager.currentUserSubscription.collectAsStateWithLifecycle()
    val systemConfig by relayManager.systemConfig.collectAsStateWithLifecycle()
    val verifiedEntitlements by app.entitlementService.entitlements.collectAsStateWithLifecycle()
    val userModeration by relayManager.currentUserModeration.collectAsStateWithLifecycle()
    val recentEmojis by chatPreferences.recentEmojis.collectAsStateWithLifecycle()
    val smartReplySettings by chatPreferences.smartReplySettings.collectAsStateWithLifecycle()

    val hasLiveText = verifiedEntitlements.hasFeature(MonetizationFeature.LIVE_TEXT)
    val hasDisappearingTimers = verifiedEntitlements.hasFeature(MonetizationFeature.DISAPPEARING_TIMERS)
    val incomingLiveDraft = incomingDrafts[contactId]
    val livePresence = contactPresence[contactId]
    val myUserId = relayManager.getAuthenticatedUserId().ifBlank { "user_self" }

    val contact = contacts.find { it.id == contactId }
    val conversation = conversations.find { it.id == conversationId }
    val isContactSaved = contact?.isSaved ?: true
    val isBlocked = contact?.isBlocked ?: false
    val isArchived = conversation?.isArchived ?: false
    val isLocked = conversation?.isLocked ?: false
    val isPinned = conversation?.isPinned ?: false
    val contactHandle = PublicIdentityUtils.resolvePublicHandle(
        phoneOrHandle = contact?.phoneOrHandle,
        email = contact?.email,
        phoneNumber = contact?.phoneNumber,
        internalUid = contactId
    )

    val voiceRecorder = remember(context) { VoiceNoteRecorder(context.applicationContext, scope) }
    val voicePlayer = remember(context) { VoiceNotePlayer(context.applicationContext, scope) }
    val isRecording by voiceRecorder.isRecording.collectAsStateWithLifecycle()
    val recordingSeconds by voiceRecorder.elapsedSeconds.collectAsStateWithLifecycle()
    val playingMessageId by voicePlayer.playingMessageId.collectAsStateWithLifecycle()
    val playbackProgressState = voicePlayer.progress.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var isRealtimeMode by remember(conversationId) {
        mutableStateOf(chatPreferences.isRealtimeTextEnabled(conversationId))
    }
    var disappearingTimerMillis by remember(conversationId) {
        mutableStateOf(chatPreferences.getDisappearingTimer(conversationId))
    }
    var permissionMissingLabel by remember { mutableStateOf<String?>(null) }
    var pendingVisualAction by remember { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraAction by rememberSaveable { mutableStateOf<String?>(null) }
    var isOptimizingMedia by remember { mutableStateOf(false) }
    var showLockPinDialog by remember { mutableStateOf(false) }
    var showDisappearingTimerDialog by remember { mutableStateOf(false) }
    var showDeleteChatConfirm by remember { mutableStateOf(false) }
    var showDeleteContactConfirm by remember { mutableStateOf(false) }
    var proUpgradeFeature by remember { mutableStateOf<String?>(null) }
    var reportTargetMessage by remember { mutableStateOf<Message?>(null) }
    var showReportContactDialog by remember { mutableStateOf(false) }

    // Smart reply sheet state
    var showSmartReplyConsentDialog by remember { mutableStateOf(false) }
    var showSmartReplySheet by remember { mutableStateOf(false) }
    var smartReplyLoading by remember { mutableStateOf(false) }
    var smartReplySuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var smartReplyError by remember { mutableStateOf<String?>(null) }

    fun triggerSmartReplyFetch(style: SmartReplyStyle = smartReplySettings.preferredStyle) {
        showSmartReplySheet = true
        smartReplyLoading = true
        smartReplyError = null
        scope.launch {
            val result = smartReplyRepository.requestSuggestions(
                conversationId = conversationId,
                peerId = contactId,
                currentUserId = myUserId,
                recentConversationMessages = messages,
                styleOverride = style
            )
            smartReplyLoading = false
            result.onSuccess { resp ->
                smartReplySuggestions = resp.suggestions
                smartReplyError = null
            }.onFailure { err ->
                smartReplySuggestions = emptyList()
                smartReplyError = err.message ?: "Unable to generate smart replies."
            }
        }
    }

    fun commitTextMessage(rawText: String, replyDraft: ReplyDraft?) {
        if (!systemConfig.messagingEnabled) {
            Toast.makeText(context, "Messaging is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!userModeration.canSendMessages) {
            Toast.makeText(context, "Messaging is restricted by an administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        val textToSend = rawText.trim()
        if (textToSend.isEmpty()) return
        inputText = ""
        relayManager.clearLiveText(contactId)
        scope.launch {
            val sentMsg = repository.sendMessage(
                conversationId = conversationId,
                recipientId = contactId,
                content = textToSend,
                type = MessageType.TEXT,
                replyToMessageId = replyDraft?.messageId,
                replySenderName = replyDraft?.senderName,
                replyPreview = replyDraft?.preview,
                replyType = replyDraft?.type
            )
            relayManager.sendTransitMessage(sentMsg, contactId)
        }
    }

    fun sendStoredMedia(info: StoredMediaInfo, isVoiceRecording: Boolean = false, replyDraft: ReplyDraft? = null) {
        if (!systemConfig.messagingEnabled) {
            Toast.makeText(context, "Messaging is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        if (isVoiceRecording && !systemConfig.voiceMessagesEnabled) {
            Toast.makeText(context, "Voice messages are currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!isVoiceRecording && !systemConfig.mediaSharingEnabled) {
            Toast.makeText(context, "Media and file sharing is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!userModeration.canSendMessages) {
            Toast.makeText(context, "Messaging is restricted by an administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        val snippet = when (info.messageType) {
            MessageType.IMAGE -> "🖼️ Photo: ${info.fileName} (${LocalMediaManager.formatFileSize(info.sizeBytes)})"
            MessageType.VIDEO -> "🎬 Video: ${info.fileName} (${LocalMediaManager.formatDuration(info.durationSeconds)})"
            MessageType.AUDIO -> if (isVoiceRecording) {
                "🎤 Voice note (${LocalMediaManager.formatDuration(info.durationSeconds)})"
            } else {
                "🎵 Audio: ${info.fileName} (${LocalMediaManager.formatDuration(info.durationSeconds)})"
            }
            MessageType.FILE -> "📎 File: ${info.fileName} (${LocalMediaManager.formatFileSize(info.sizeBytes)})"
            else -> info.fileName
        }
        scope.launch {
            val sentMsg = repository.sendMessage(
                conversationId = conversationId,
                recipientId = contactId,
                content = snippet,
                type = info.messageType,
                mediaDurationSeconds = info.durationSeconds,
                mediaLocalPath = info.localPath,
                mediaFileName = info.fileName,
                mediaMimeType = info.mimeType,
                mediaSizeBytes = info.sizeBytes,
                replyToMessageId = replyDraft?.messageId,
                replySenderName = replyDraft?.senderName,
                replyPreview = replyDraft?.preview,
                replyType = replyDraft?.type
            )
            relayManager.sendTransitMessage(sentMsg, contactId)
        }
    }

    fun handlePickedUri(uri: Uri) {
        scope.launch {
            isOptimizingMedia = true
            try {
                val stored = LocalMediaManager.copyUriToLocalVault(context, uri)
                if (stored != null) {
                    if (stored.sizeBytes > LocalMediaManager.MAX_TRANSIT_RAW_BYTES) {
                        Toast.makeText(
                            context,
                            "File (${LocalMediaManager.formatFileSize(stored.sizeBytes)}) exceeds 5.2 MB relay limit even after compression; saved locally only.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else if (stored.originalSizeBytes > stored.sizeBytes + 50_000L) {
                        Toast.makeText(
                            context,
                            "Optimized ${LocalMediaManager.formatFileSize(stored.originalSizeBytes)} → ${LocalMediaManager.formatFileSize(stored.sizeBytes)}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    sendStoredMedia(stored, isVoiceRecording = false)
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
        val capturedFile = File(filePath)
        scope.launch {
            isOptimizingMedia = true
            try {
                val stored = LocalMediaManager.ingestCapturedFileToVault(
                    context = context,
                    tempFile = capturedFile,
                    isVideo = isVideo
                )
                if (stored != null) {
                    if (stored.sizeBytes > LocalMediaManager.MAX_TRANSIT_RAW_BYTES) {
                        Toast.makeText(
                            context,
                            "Captured ${if (isVideo) "video" else "photo"} (${LocalMediaManager.formatFileSize(stored.sizeBytes)}) exceeds 5.2 MB relay limit; saved locally only.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else if (stored.originalSizeBytes > stored.sizeBytes + 50_000L) {
                        Toast.makeText(
                            context,
                            "Optimized ${LocalMediaManager.formatFileSize(stored.originalSizeBytes)} → ${LocalMediaManager.formatFileSize(stored.sizeBytes)}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    sendStoredMedia(stored, isVoiceRecording = false)
                } else {
                    Toast.makeText(
                        context,
                        "Unable to save captured ${if (isVideo) "video" else "photo"}.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                isOptimizingMedia = false
            }
        }
    }

    fun toggleRealtimeMode(enable: Boolean) {
        if (enable && !systemConfig.liveTypingEnabled) {
            Toast.makeText(context, "Live typing is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            return
        }
        if (enable && !hasLiveText) {
            proUpgradeFeature = "Real-Time Live Text"
            return
        }
        if (!enable && inputText.isNotBlank() && isContactSaved && systemConfig.messagingEnabled) {
            commitTextMessage(inputText, null)
        } else if (!enable) {
            relayManager.clearLiveText(contactId)
        }
        isRealtimeMode = enable
        chatPreferences.setRealtimeTextForChat(conversationId, enable)
    }

    val videoCallPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            if (callManager.startCall(contactId, contactName, contactId, CallType.VIDEO)) {
                onStartVideoCall()
            } else {
                Toast.makeText(context, "End your active group call before starting a 1:1 call.", Toast.LENGTH_SHORT).show()
            }
        } else {
            permissionMissingLabel = "Camera and Microphone permissions are required for Video Calls."
        }
    }

    val audioCallPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            if (callManager.startCall(contactId, contactName, contactId, CallType.AUDIO)) {
                onStartAudioCall()
            } else {
                Toast.makeText(context, "End your active group call before starting a 1:1 call.", Toast.LENGTH_SHORT).show()
            }
        } else {
            permissionMissingLabel = "Microphone permission is required for Audio Calls."
        }
    }

    val micNotePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            if (!voiceRecorder.startRecording()) {
                Toast.makeText(context, "Unable to start microphone recording.", Toast.LENGTH_SHORT).show()
            }
        } else {
            permissionMissingLabel = "Microphone permission is required to record Voice Notes."
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val pickDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val pickAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) handlePickedUri(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val filePath = pendingCameraFilePath
        pendingCameraFilePath = null
        if (success && !filePath.isNullOrBlank()) {
            handleCapturedCameraFile(filePath, isVideo = false)
        } else if (!filePath.isNullOrBlank()) {
            runCatching { File(filePath).delete() }
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val filePath = pendingCameraFilePath
        pendingCameraFilePath = null
        if (success && !filePath.isNullOrBlank()) {
            handleCapturedCameraFile(filePath, isVideo = true)
        } else if (!filePath.isNullOrBlank()) {
            runCatching { File(filePath).delete() }
        }
    }

    fun startCameraCaptureNow(isVideo: Boolean) {
        val (tempFile, uri) = runCatching {
            LocalMediaManager.createCameraCaptureTarget(context, isVideo)
        }.getOrElse {
            Toast.makeText(context, "Unable to prepare camera capture file.", Toast.LENGTH_SHORT).show()
            return
        }
        pendingCameraFilePath = tempFile.absolutePath
        runCatching {
            if (isVideo) {
                captureVideoLauncher.launch(uri)
            } else {
                takePictureLauncher.launch(uri)
            }
        }.onFailure {
            pendingCameraFilePath = null
            runCatching { tempFile.delete() }
            Toast.makeText(context, "No camera app available on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingCameraAction
        pendingCameraAction = null
        if (results.values.all { it }) {
            when (action) {
                "photo" -> startCameraCaptureNow(isVideo = false)
                "video" -> startCameraCaptureNow(isVideo = true)
            }
        } else {
            permissionMissingLabel = "Camera permission is required to capture photos and videos."
        }
    }

    val legacyMediaPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingVisualAction
        pendingVisualAction = null
        if (results.values.any { it } || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when (action) {
                "photo" -> pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                "video" -> pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            }
        } else {
            permissionMissingLabel = "Storage permission is needed to attach photos and videos."
        }
    }

    val hasUnreadIncoming = remember(messages, contactId) {
        messages.any { it.senderId == contactId && it.status != MessageStatus.READ }
    }

    LaunchedEffect(conversationId, messages.size, hasUnreadIncoming) {
        repository.markConversationRead(conversationId)
        if (hasUnreadIncoming) {
            relayManager.sendReadReceiptsForConversation(conversationId, contactId)
        }
    }

    LaunchedEffect(conversationId, disappearingTimerMillis) {
        if (disappearingTimerMillis <= 0L) return@LaunchedEffect
        while (true) {
            repository.pruneExpiredMessages(conversationId, disappearingTimerMillis)
            delay(5_000L)
        }
    }

    LaunchedEffect(systemConfig.liveTypingEnabled) {
        if (!systemConfig.liveTypingEnabled && isRealtimeMode) {
            isRealtimeMode = false
            chatPreferences.setRealtimeTextForChat(conversationId, false)
            relayManager.clearLiveText(contactId)
        }
    }

    LaunchedEffect(systemConfig.voiceMessagesEnabled, isRecording) {
        if (!systemConfig.voiceMessagesEnabled && isRecording) {
            voiceRecorder.stopAndDiscard()
            Toast.makeText(context, "Voice messages have been disabled by the administrator.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(inputText, isRealtimeMode, isContactSaved, systemConfig.liveTypingEnabled, systemConfig.messagingEnabled) {
        if (!systemConfig.liveTypingEnabled || !systemConfig.messagingEnabled || !isRealtimeMode || !isContactSaved) {
            relayManager.clearLiveText(contactId)
            return@LaunchedEffect
        }
        if (inputText.isBlank()) {
            relayManager.clearLiveText(contactId)
            return@LaunchedEffect
        }
        if (inputText.endsWith("\n")) {
            commitTextMessage(inputText, null)
            return@LaunchedEffect
        }
        delay(60)
        relayManager.publishLiveText(contactId, conversationId, inputText)
        delay(1600)
        commitTextMessage(inputText, null)
    }

    val latestInputText by rememberUpdatedState(inputText)
    val latestRealtimeMode by rememberUpdatedState(isRealtimeMode)
    val latestContactSaved by rememberUpdatedState(isContactSaved)

    DisposableEffect(conversationId, contactId) {
        app.activeForegroundConversationId = conversationId
        app.notificationManager.cancelConversationNotification(conversationId)
        onDispose {
            if (app.activeForegroundConversationId == conversationId) {
                app.activeForegroundConversationId = null
            }
            voiceRecorder.stopAndDiscard()
            voicePlayer.stop()
            val pending = latestInputText.trim()
            if (latestRealtimeMode && latestContactSaved && pending.isNotEmpty()) {
                CoroutineScope(Dispatchers.IO).launch {
                    val sentMsg = repository.sendMessage(
                        conversationId = conversationId,
                        recipientId = contactId,
                        content = pending,
                        type = MessageType.TEXT
                    )
                    relayManager.sendTransitMessage(sentMsg, contactId)
                    relayManager.clearLiveText(contactId)
                }
            } else {
                relayManager.clearLiveText(contactId)
            }
        }
    }

    if (permissionMissingLabel != null) {
        AlertDialog(
            onDismissRequest = { permissionMissingLabel = null },
            title = { Text("Permission Required") },
            text = { Text(permissionMissingLabel!!) },
            confirmButton = {
                Button(
                    onClick = {
                        permissionMissingLabel = null
                        PermissionUtils.openAppSettings(context)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LocalZeroTraceTokens.current.primaryAccent,
                        contentColor = LocalZeroTraceTokens.current.onAccent
                    )
                ) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = { permissionMissingLabel = null }) { Text("Cancel") }
            }
        )
    }

    if (showLockPinDialog) {
        PinEntryDialog(
            title = if (!hasPinSet) "Set Chat Lock PIN" else if (isLocked) "Unlock Chat" else "Lock Chat",
            subtitle = if (!hasPinSet) {
                "Create a 4-6 digit PIN to lock chats on this device."
            } else if (isLocked) {
                "Enter your PIN to remove the lock from $contactName."
            } else {
                "Enter your PIN to lock $contactName's chat."
            },
            isSettingNewPin = !hasPinSet,
            appLockManager = appLockManager,
            onDismiss = { showLockPinDialog = false },
            onSuccess = {
                showLockPinDialog = false
                scope.launch {
                    repository.setConversationLocked(conversationId, !isLocked)
                }
            }
        )
    }

    if (showDeleteChatConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteChatConfirm = false },
            title = { Text("Delete Chat?") },
            text = { Text("Delete all messages with $contactName from this device? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteChatConfirm = false
                        scope.launch {
                            repository.deleteConversation(conversationId)
                            onBackClick()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteChatConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteContactConfirm) {
        val targetLabel = if (contactHandle.isNotBlank()) "$contactName ($contactHandle)" else contactName
        AlertDialog(
            onDismissRequest = { showDeleteContactConfirm = false },
            title = { Text("Delete Contact & Chat?") },
            text = { Text("Remove $targetLabel from saved contacts and delete all messages from this device?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteContactConfirm = false
                        scope.launch {
                            repository.deleteContact(contactId)
                            onBackClick()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete Contact & Chat") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteContactConfirm = false }) { Text("Cancel") }
            }
        )
    }

    proUpgradeFeature?.let { feature ->
        if (systemConfig.subscriptionsMenuEnabled) {
            ProUpgradeSheet(
                featureName = feature,
                subscription = userSubscription,
                onDismiss = { proUpgradeFeature = null }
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

    reportTargetMessage?.let { targetMsg ->
        val previewText = when (targetMsg.type) {
            MessageType.TEXT -> targetMsg.content
            else -> "[${targetMsg.type.name}] ${targetMsg.mediaFileName ?: targetMsg.content}"
        }
        AbuseReportDialog(
            reportedName = contactName,
            messagePreview = previewText,
            onDismiss = { reportTargetMessage = null },
            onSubmit = { reason, details ->
                reportTargetMessage = null
                scope.launch {
                    val res = relayManager.submitAbuseReport(
                        reportedUid = contactId,
                        reportedName = contactName,
                        reason = reason,
                        details = details,
                        messageId = targetMsg.id,
                        messagePreview = previewText
                    )
                    Toast.makeText(
                        context,
                        if (res.isSuccess) "Report submitted to moderators." else "Failed to submit report: ${res.exceptionOrNull()?.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }

    if (showReportContactDialog) {
        AbuseReportDialog(
            reportedName = contactName,
            messagePreview = null,
            onDismiss = { showReportContactDialog = false },
            onSubmit = { reason, details ->
                showReportContactDialog = false
                scope.launch {
                    val res = relayManager.submitAbuseReport(
                        reportedUid = contactId,
                        reportedName = contactName,
                        reason = reason,
                        details = details
                    )
                    Toast.makeText(
                        context,
                        if (res.isSuccess) "Account report submitted to moderators." else "Failed to submit report: ${res.exceptionOrNull()?.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }

    if (showDisappearingTimerDialog) {
        val tokens = LocalZeroTraceTokens.current
        AlertDialog(
            onDismissRequest = { showDisappearingTimerDialog = false },
            title = { Text("Disappearing Messages") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Messages in this chat will automatically vanish after the selected duration.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val options = listOf(
                        "Off" to 0L,
                        "10 Seconds" to 10_000L,
                        "1 Minute" to 60_000L,
                        "1 Hour" to 3_600_000L,
                        "24 Hours" to 86_400_000L
                    )
                    options.forEach { (label, duration) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    disappearingTimerMillis = duration
                                    chatPreferences.setDisappearingTimerForChat(conversationId, duration)
                                    showDisappearingTimerDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                label,
                                fontSize = 14.sp,
                                fontWeight = if (disappearingTimerMillis == duration) FontWeight.Bold else FontWeight.Normal
                            )
                            if (disappearingTimerMillis == duration) {
                                Icon(Icons.Default.Done, contentDescription = null, tint = tokens.primaryAccent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDisappearingTimerDialog = false }) { Text("Close") }
            }
        )
    }

    if (showSmartReplyConsentDialog) {
        SmartReplyConsentDialog(
            onGrantConsentAndContinue = {
                showSmartReplyConsentDialog = false
                chatPreferences.grantSmartReplyConsent()
                chatPreferences.setSmartReplyEnabled(true)
                triggerSmartReplyFetch(chatPreferences.smartReplySettings.value.preferredStyle)
            },
            onDecline = { showSmartReplyConsentDialog = false }
        )
    }

    if (showSmartReplySheet) {
        SmartReplySheet(
            selectedStyle = smartReplySettings.preferredStyle,
            suggestions = smartReplySuggestions,
            isLoading = smartReplyLoading,
            errorMessage = smartReplyError,
            onSelectStyle = { style ->
                chatPreferences.setSmartReplyStyle(style)
                triggerSmartReplyFetch(style)
            },
            onRetry = { triggerSmartReplyFetch(smartReplySettings.preferredStyle) },
            onInsertSuggestion = { suggestion ->
                inputText = suggestion
                showSmartReplySheet = false
            },
            onDismiss = { showSmartReplySheet = false }
        )
    }

    ChatDetailContent(
        conversationId = conversationId,
        contactId = contactId,
        contactName = contactName,
        contactHandle = contactHandle,
        currentUserId = myUserId,
        contact = contact,
        contacts = contacts,
        conversations = conversations,
        messages = messages,
        totalMessageCount = totalMessageCount,
        reactionsByMessageId = reactionsByMessageId,
        livePresence = livePresence,
        contactAvatarPhotos = contactAvatarPhotos,
        incomingLiveDraft = incomingLiveDraft,
        inputText = inputText,
        onInputTextChange = { inputText = it },
        isContactSaved = isContactSaved,
        isBlocked = isBlocked,
        isArchived = isArchived,
        isLocked = isLocked,
        isPinned = isPinned,
        isRealtimeMode = isRealtimeMode,
        disappearingTimerMillis = disappearingTimerMillis,
        canSendMessages = userModeration.canSendMessages,
        moderationReason = userModeration.reason,
        isOptimizingMedia = isOptimizingMedia,
        isRecording = isRecording,
        recordingSeconds = recordingSeconds,
        playingAudioMessageId = playingMessageId,
        audioProgress = 0f,
        audioProgressState = playbackProgressState,
        recentEmojis = recentEmojis,
        smartReplySettings = smartReplySettings,
        messagingEnabled = systemConfig.messagingEnabled,
        callsEnabled = systemConfig.callsEnabled,
        videoCallsEnabled = systemConfig.callsEnabled && systemConfig.videoCallsEnabled,
        mediaSharingEnabled = systemConfig.mediaSharingEnabled,
        voiceMessagesEnabled = systemConfig.voiceMessagesEnabled,
        reactionsEnabled = systemConfig.reactionsEnabled,
        messageEditingEnabled = systemConfig.messageEditingEnabled,
        messageForwardingEnabled = systemConfig.messageForwardingEnabled,
        liveTypingEnabled = systemConfig.liveTypingEnabled,
        disappearingMessagesEnabled = systemConfig.disappearingMessagesEnabled,
        smartRepliesEnabled = systemConfig.smartRepliesEnabled,
        onBackClick = onBackClick,
        onStartVideoCall = {
            if (!userModeration.canMakeCalls || !systemConfig.callsEnabled || !systemConfig.videoCallsEnabled) {
                Toast.makeText(context, "Video calling is currently disabled.", Toast.LENGTH_LONG).show()
            } else if (PermissionUtils.hasVideoCallPermissions(context)) {
                if (callManager.startCall(contactId, contactName, contactId, CallType.VIDEO)) {
                    onStartVideoCall()
                } else {
                    Toast.makeText(context, "End your active group call before starting a 1:1 call.", Toast.LENGTH_SHORT).show()
                }
            } else {
                videoCallPermLauncher.launch(PermissionUtils.videoCallPermissions())
            }
        },
        onStartAudioCall = {
            if (!userModeration.canMakeCalls || !systemConfig.callsEnabled) {
                Toast.makeText(context, "Calling is currently disabled.", Toast.LENGTH_LONG).show()
            } else if (PermissionUtils.hasMicPermission(context)) {
                if (callManager.startCall(contactId, contactName, contactId, CallType.AUDIO)) {
                    onStartAudioCall()
                } else {
                    Toast.makeText(context, "End your active group call before starting a 1:1 call.", Toast.LENGTH_SHORT).show()
                }
            } else {
                audioCallPermLauncher.launch(PermissionUtils.audioCallPermissions())
            }
        },
        onSendMessage = { text, reply -> commitTextMessage(text, reply) },
        onSaveContactId = {
            scope.launch { repository.markContactSaved(contactId) }
        },
        onStartVoiceRecord = {
            if (!systemConfig.messagingEnabled || !systemConfig.voiceMessagesEnabled) {
                Toast.makeText(context, "Voice messages are currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else if (PermissionUtils.hasMicPermission(context)) {
                if (!voiceRecorder.startRecording()) {
                    Toast.makeText(context, "Unable to start microphone recording.", Toast.LENGTH_SHORT).show()
                }
            } else {
                micNotePermLauncher.launch(PermissionUtils.audioCallPermissions())
            }
        },
        onCancelVoiceRecord = { voiceRecorder.stopAndDiscard() },
        onSendVoiceRecord = {
            if (!systemConfig.messagingEnabled || !systemConfig.voiceMessagesEnabled) {
                voiceRecorder.stopAndDiscard()
                Toast.makeText(context, "Voice messages are currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else {
                val saved = voiceRecorder.stopAndSave()
                if (saved != null) {
                    sendStoredMedia(saved, isVoiceRecording = true)
                } else {
                    Toast.makeText(context, "Voice note was too short.", Toast.LENGTH_SHORT).show()
                }
            }
        },
        onTogglePlayAudio = { msg ->
            if (msg.mediaLocalPath.isNullOrBlank()) {
                Toast.makeText(context, "Audio file is not stored on this device.", Toast.LENGTH_SHORT).show()
            } else {
                voicePlayer.togglePlay(msg.id, msg.mediaLocalPath)
            }
        },
        onStopAudioIfPlaying = { msgId ->
            if (playingMessageId == msgId) voicePlayer.stop()
        },
        onLaunchCamera = { isVideo ->
            if (!systemConfig.messagingEnabled || !systemConfig.mediaSharingEnabled) {
                Toast.makeText(context, "Media sharing is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else if (PermissionUtils.hasCameraPermission(context)) {
                startCameraCaptureNow(isVideo = isVideo)
            } else {
                pendingCameraAction = if (isVideo) "video" else "photo"
                cameraPermLauncher.launch(PermissionUtils.cameraPermissions())
            }
        },
        onLaunchPhotoPicker = {
            if (!systemConfig.messagingEnabled || !systemConfig.mediaSharingEnabled) {
                Toast.makeText(context, "Media sharing is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
                pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } else {
                pendingVisualAction = "photo"
                legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
            }
        },
        onLaunchVideoPicker = {
            if (!systemConfig.messagingEnabled || !systemConfig.mediaSharingEnabled) {
                Toast.makeText(context, "Media sharing is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
                pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            } else {
                pendingVisualAction = "video"
                legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
            }
        },
        onLaunchDocumentPicker = {
            if (!systemConfig.messagingEnabled || !systemConfig.mediaSharingEnabled) {
                Toast.makeText(context, "Media sharing is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else {
                pickDocumentLauncher.launch(arrayOf("*/*"))
            }
        },
        onLaunchAudioPicker = {
            if (!systemConfig.messagingEnabled || !systemConfig.mediaSharingEnabled) {
                Toast.makeText(context, "Media sharing is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else {
                pickAudioLauncher.launch(arrayOf("audio/*"))
            }
        },
        onToggleRealtime = { toggleRealtimeMode(!isRealtimeMode) },
        onOpenDisappearingTimer = {
            if (!systemConfig.disappearingMessagesEnabled) {
                Toast.makeText(context, "Disappearing messages are currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else if (hasDisappearingTimers) {
                showDisappearingTimerDialog = true
            } else {
                proUpgradeFeature = "Disappearing Messages Timer"
            }
        },
        onTogglePin = { scope.launch { repository.setConversationPinned(conversationId, !isPinned) } },
        onToggleArchive = {
            scope.launch {
                repository.setConversationArchived(conversationId, !isArchived)
                if (!isArchived) onBackClick()
            }
        },
        onToggleLock = { showLockPinDialog = true },
        onReportContact = { showReportContactDialog = true },
        onToggleBlock = {
            scope.launch {
                val next = !isBlocked
                repository.setContactBlocked(contactId, next)
                Toast.makeText(
                    context,
                    if (next) "$contactName blocked" else "$contactName unblocked",
                    Toast.LENGTH_SHORT
                ).show()
            }
        },
        onRequestDeleteChat = { showDeleteChatConfirm = true },
        onRequestDeleteContact = { showDeleteContactConfirm = true },
        onLoadMoreMessages = { pageSizeLimit += PAGE_INCREMENT },
        onEditMessage = { msg, newText ->
            if (!systemConfig.messageEditingEnabled) {
                Toast.makeText(context, "Message editing is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
                return@ChatDetailContent
            }
            scope.launch {
                val edited = repository.editOwnMessage(msg.id, newText)
                if (edited != null) {
                    val res = relayManager.sendMessageEdit(
                        messageId = msg.id,
                        conversationId = conversationId,
                        recipientId = contactId,
                        newContent = edited.content,
                        editedAt = edited.editedAt ?: System.currentTimeMillis()
                    )
                    if (res.isFailure) {
                        Toast.makeText(
                            context,
                            "Edited locally; sync pending: ${res.exceptionOrNull()?.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        },
        onDeleteMessageForMe = { msg ->
            if (playingMessageId == msg.id) voicePlayer.stop()
            scope.launch {
                repository.deleteMessageForMe(msg.id, conversationId)
            }
        },
        onDeleteMessagesForMe = { msgs ->
            msgs.forEach { if (playingMessageId == it.id) voicePlayer.stop() }
            scope.launch {
                msgs.forEach { repository.deleteMessageForMe(it.id, conversationId) }
                Toast.makeText(context, "Deleted ${msgs.size} message(s)", Toast.LENGTH_SHORT).show()
            }
        },
        onDeleteMessageForEveryone = { msg ->
            if (playingMessageId == msg.id) voicePlayer.stop()
            scope.launch {
                repository.deleteMessageForMe(msg.id, conversationId)
                relayManager.sendRevokeMessage(msg.id, conversationId, contactId)
                Toast.makeText(context, "Deleted for everyone", Toast.LENGTH_SHORT).show()
            }
        },
        onReportMessage = { msg -> reportTargetMessage = msg },
        onToggleReaction = { msg, emoji ->
            if (!systemConfig.reactionsEnabled) {
                Toast.makeText(context, "Message reactions are currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
                return@ChatDetailContent
            }
            scope.launch {
                val mutation = repository.toggleOrSetOwnReaction(msg.id, conversationId, emoji)
                if (!mutation.wasRemoved) {
                    chatPreferences.addRecentEmoji(emoji)
                }
                val relayRes = relayManager.sendReactionUpdate(
                    messageId = msg.id,
                    conversationId = conversationId,
                    recipientId = contactId,
                    emoji = mutation.applied?.emoji,
                    timestamp = mutation.applied?.timestamp ?: System.currentTimeMillis()
                )
                if (relayRes.isFailure) {
                    repository.rollbackReactionMutation(msg.id, myUserId, mutation.previous)
                    Toast.makeText(
                        context,
                        "Could not send reaction: ${relayRes.exceptionOrNull()?.message ?: "Offline"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        },
        onRecordRecentEmoji = { emoji -> chatPreferences.addRecentEmoji(emoji) },
        onForwardMessages = { msgsToForward, recipient, includeAttribution, onDone ->
            if (!systemConfig.messageForwardingEnabled) {
                Toast.makeText(context, "Message forwarding is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
                onDone()
                return@ChatDetailContent
            }
            scope.launch {
                var forwardedCount = 0
                var skippedMissing = 0
                for (src in msgsToForward.sortedBy { it.timestamp }) {
                    val fresh = repository.getMessageById(src.id)
                    if (fresh == null) {
                        skippedMissing++
                        continue
                    }
                    val targetConvId = repository.startOrGetConversation(recipient.copy(isSaved = true))
                    val forwardSourceLabel = if (!includeAttribution) {
                        null
                    } else if (fresh.senderId == myUserId) {
                        "You"
                    } else {
                        contactName
                    }
                    val sent = repository.sendMessage(
                        conversationId = targetConvId,
                        recipientId = recipient.id,
                        content = fresh.content,
                        type = fresh.type,
                        mediaDurationSeconds = fresh.mediaDurationSeconds,
                        mediaLocalPath = fresh.mediaLocalPath,
                        mediaFileName = fresh.mediaFileName,
                        mediaMimeType = fresh.mediaMimeType,
                        mediaSizeBytes = fresh.mediaSizeBytes,
                        isForwarded = true,
                        forwardedFromName = forwardSourceLabel
                    )
                    relayManager.sendTransitMessage(sent, recipient.id)
                    forwardedCount++
                }
                val notice = when {
                    forwardedCount > 0 && skippedMissing > 0 ->
                        "Forwarded $forwardedCount message(s) to ${recipient.name}; $skippedMissing deleted message skipped."
                    forwardedCount > 0 ->
                        "Forwarded $forwardedCount message(s) to ${recipient.name}"
                    else -> "Selected message was deleted and could not be forwarded."
                }
                Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
                onDone()
            }
        },
        onToggleMessagePin = { msg ->
            scope.launch {
                val nextPinned = !msg.isPinned
                val updated = repository.setMessagePinned(msg.id, conversationId, nextPinned)
                if (updated) {
                    Toast.makeText(
                        context,
                        if (nextPinned) "Message pinned" else "Message unpinned",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        },
        onRequestSmartReplies = {
            if (!systemConfig.smartRepliesEnabled) {
                Toast.makeText(context, "Cloud AI Smart Replies are currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else if (!smartReplySettings.enabled || !smartReplySettings.consentGranted) {
                showSmartReplyConsentDialog = true
            } else {
                triggerSmartReplyFetch(smartReplySettings.preferredStyle)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailContent(
    conversationId: String,
    contactId: String,
    contactName: String,
    contactHandle: String,
    currentUserId: String,
    contact: Contact? = null,
    contacts: List<Contact> = emptyList(),
    conversations: List<Conversation> = emptyList(),
    messages: List<Message>,
    totalMessageCount: Int = messages.size,
    reactionsByMessageId: Map<String, List<MessageReaction>> = emptyMap(),
    livePresence: ContactPresence? = null,
    contactAvatarPhotos: Map<String, String> = emptyMap(),
    incomingLiveDraft: LiveTextDraft? = null,
    inputText: String,
    onInputTextChange: (String) -> Unit,
    isContactSaved: Boolean = true,
    isBlocked: Boolean = false,
    isArchived: Boolean = false,
    isLocked: Boolean = false,
    isPinned: Boolean = false,
    isRealtimeMode: Boolean = false,
    disappearingTimerMillis: Long = 0L,
    canSendMessages: Boolean = true,
    moderationReason: String = "",
    isOptimizingMedia: Boolean = false,
    isRecording: Boolean = false,
    recordingSeconds: Int = 0,
    playingAudioMessageId: String? = null,
    audioProgress: Float = 0f,
    audioProgressState: State<Float>? = null,
    recentEmojis: List<String> = emptyList(),
    smartReplySettings: SmartReplySettings = SmartReplySettings(),
    messagingEnabled: Boolean = true,
    callsEnabled: Boolean = true,
    videoCallsEnabled: Boolean = true,
    mediaSharingEnabled: Boolean = true,
    voiceMessagesEnabled: Boolean = true,
    reactionsEnabled: Boolean = true,
    messageEditingEnabled: Boolean = true,
    messageForwardingEnabled: Boolean = true,
    liveTypingEnabled: Boolean = true,
    disappearingMessagesEnabled: Boolean = true,
    smartRepliesEnabled: Boolean = true,
    onBackClick: () -> Unit = {},
    onStartVideoCall: () -> Unit = {},
    onStartAudioCall: () -> Unit = {},
    onSendMessage: (String, ReplyDraft?) -> Unit = { _, _ -> },
    onSaveContactId: () -> Unit = {},
    onStartVoiceRecord: () -> Unit = {},
    onCancelVoiceRecord: () -> Unit = {},
    onSendVoiceRecord: () -> Unit = {},
    onTogglePlayAudio: (Message) -> Unit = {},
    onStopAudioIfPlaying: (String) -> Unit = {},
    onLaunchCamera: (isVideo: Boolean) -> Unit = {},
    onLaunchPhotoPicker: () -> Unit = {},
    onLaunchVideoPicker: () -> Unit = {},
    onLaunchDocumentPicker: () -> Unit = {},
    onLaunchAudioPicker: () -> Unit = {},
    onToggleRealtime: () -> Unit = {},
    onOpenDisappearingTimer: () -> Unit = {},
    onTogglePin: () -> Unit = {},
    onToggleArchive: () -> Unit = {},
    onToggleLock: () -> Unit = {},
    onReportContact: () -> Unit = {},
    onToggleBlock: () -> Unit = {},
    onRequestDeleteChat: () -> Unit = {},
    onRequestDeleteContact: () -> Unit = {},
    onLoadMoreMessages: () -> Unit = {},
    onEditMessage: (Message, String) -> Unit = { _, _ -> },
    onDeleteMessageForMe: (Message) -> Unit = {},
    onDeleteMessagesForMe: (List<Message>) -> Unit = {},
    onDeleteMessageForEveryone: (Message) -> Unit = {},
    onReportMessage: (Message) -> Unit = {},
    onToggleReaction: (Message, String) -> Unit = { _, _ -> },
    onToggleMessagePin: (Message) -> Unit = {},
    onRecordRecentEmoji: (String) -> Unit = {},
    onForwardMessages: (messages: List<Message>, recipient: Contact, includeAttribution: Boolean, onDone: () -> Unit) -> Unit = { _, _, _, onDone -> onDone() },
    onRequestSmartReplies: () -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var activeFilter by remember { mutableStateOf(ChatContentFilter.ALL) }
    var showAttachmentMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showQuickCameraMenu by remember { mutableStateOf(false) }
    var previewMediaMessage by remember { mutableStateOf<Message?>(null) }
    var activeMessageAnchor by remember { mutableStateOf<MessageSelectionAnchor?>(null) }
    var moreOptionsMessage by remember { mutableStateOf<Message?>(null) }
    var translateTargetMessage by remember { mutableStateOf<Message?>(null) }
    var playingVideoMessageId by remember { mutableStateOf<String?>(null) }
    var showContactInfoDialog by remember { mutableStateOf(false) }
    var activePinnedIndex by remember(conversationId) { mutableIntStateOf(0) }
    val pinnedMessages = remember(messages) {
        messages.filter { it.isPinned }.sortedByDescending { it.pinnedAt ?: it.timestamp }
    }

    // Reply, Edit, Reactions, Emoji, Multi-Select, Forward, Share states
    var replyDraft by remember(conversationId) { mutableStateOf<ReplyDraft?>(null) }
    var editingMessage by remember { mutableStateOf<Message?>(null) }
    var editDraftText by remember { mutableStateOf("") }
    var reactionPickerTarget by remember { mutableStateOf<Message?>(null) }
    var reactionDetailsTarget by remember { mutableStateOf<Pair<Message, List<ReactionSummary>>?>(null) }
    var showComposerEmojiPicker by remember { mutableStateOf(false) }
    var selectedMessageIds by remember(conversationId) { mutableStateOf<Set<String>>(emptySet()) }
    var messagesPendingForward by remember { mutableStateOf<List<Message>>(emptyList()) }
    var isForwardSubmitting by remember { mutableStateOf(false) }
    var messagesPendingExternalShare by remember { mutableStateOf<List<Message>>(emptyList()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var pendingJumpMessageId by remember { mutableStateOf<String?>(null) }

    // Unread anchor captured once per conversation session
    var unreadAnchorCaptured by remember(conversationId) { mutableStateOf(false) }
    var unreadAnchorMessageId by remember(conversationId) { mutableStateOf<String?>(null) }
    var unreadCountAtEntry by remember(conversationId) { mutableIntStateOf(0) }
    LaunchedEffect(conversationId, messages) {
        if (!unreadAnchorCaptured && messages.isNotEmpty()) {
            unreadAnchorCaptured = true
            val unreadMsgs = messages.filter { it.senderId == contactId && it.status != MessageStatus.READ }
            if (unreadMsgs.isNotEmpty()) {
                unreadAnchorMessageId = unreadMsgs.first().id
                unreadCountAtEntry = unreadMsgs.size
            }
        }
    }

    val mediaCount = remember(messages) { messages.count { it.type == MessageType.IMAGE || it.type == MessageType.VIDEO } }
    val voiceCount = remember(messages) { messages.count { it.type == MessageType.AUDIO } }
    val fileCount = remember(messages) { messages.count { it.type == MessageType.FILE } }

    val filteredMessages = remember(messages, activeFilter) {
        when (activeFilter) {
            ChatContentFilter.ALL -> messages
            ChatContentFilter.MEDIA -> messages.filter { it.type == MessageType.IMAGE || it.type == MessageType.VIDEO }
            ChatContentFilter.VOICE -> messages.filter { it.type == MessageType.AUDIO }
            ChatContentFilter.FILES -> messages.filter { it.type == MessageType.FILE }
        }
    }

    val timelineItems = remember(
        filteredMessages,
        contactId,
        currentUserId,
        reactionsByMessageId,
        unreadAnchorMessageId,
        unreadCountAtEntry,
        activeFilter
    ) {
        buildChatTimeline(
            messages = filteredMessages,
            contactId = contactId,
            currentUserId = currentUserId,
            reactionsByMessageId = reactionsByMessageId,
            unreadAnchorMessageId = if (activeFilter == ChatContentFilter.ALL) unreadAnchorMessageId else null,
            unreadCountAtEntry = if (activeFilter == ChatContentFilter.ALL) unreadCountAtEntry else 0
        )
    }

    val hasOutgoingLive = activeFilter == ChatContentFilter.ALL && isRealtimeMode && isContactSaved && inputText.isNotBlank()
    val hasIncomingLive = activeFilter == ChatContentFilter.ALL && incomingLiveDraft != null
    val hasLoadMoreHeader = activeFilter == ChatContentFilter.ALL && totalMessageCount > messages.size
    val totalListCount = (if (hasLoadMoreHeader) 1 else 0) +
        timelineItems.size +
        (if (hasIncomingLive) 1 else 0) +
        (if (hasOutgoingLive) 1 else 0)

    val isNearBottom by remember(totalListCount) {
        derivedStateOf {
            if (totalListCount == 0) true
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= totalListCount - 2
            }
        }
    }

    var previousLastMsgId by remember(conversationId) { mutableStateOf<String?>(null) }
    var newMessagesWhileScrolledUp by remember(conversationId) { mutableIntStateOf(0) }
    LaunchedEffect(isNearBottom) {
        if (isNearBottom) newMessagesWhileScrolledUp = 0
    }

    LaunchedEffect(filteredMessages.lastOrNull()?.id, hasIncomingLive, hasOutgoingLive) {
        val lastId = filteredMessages.lastOrNull()?.id
        val newTailArrived = lastId != null && lastId != previousLastMsgId
        previousLastMsgId = lastId
        if (totalListCount > 0) {
            if (isNearBottom || !newTailArrived) {
                listState.animateScrollToItem(totalListCount - 1)
                newMessagesWhileScrolledUp = 0
            } else {
                newMessagesWhileScrolledUp++
            }
        }
    }

    // Handle deferred jump-to-replied-message after loading older pages
    LaunchedEffect(pendingJumpMessageId, timelineItems.size, totalMessageCount) {
        val jumpId = pendingJumpMessageId ?: return@LaunchedEffect
        val itemIdx = timelineItems.indexOfFirst { it is ChatTimelineItem.MessageItem && it.message.id == jumpId }
        if (itemIdx >= 0) {
            pendingJumpMessageId = null
            val listIndex = itemIdx + (if (hasLoadMoreHeader) 1 else 0)
            listState.animateScrollToItem(listIndex)
            highlightedMessageId = jumpId
        } else if (totalMessageCount > messages.size) {
            onLoadMoreMessages()
        } else {
            pendingJumpMessageId = null
            Toast.makeText(context, "Original message is no longer on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(1600L)
            highlightedMessageId = null
        }
    }

    val isSelectionMode = selectedMessageIds.isNotEmpty()
    val selectedMessages = remember(messages, selectedMessageIds) {
        messages.filter { it.id in selectedMessageIds }
    }

    if (previewMediaMessage != null) {
        MediaViewerDialog(
            message = previewMediaMessage!!,
            context = context,
            onDismiss = { previewMediaMessage = null }
        )
    }

    if (showContactInfoDialog) {
        val presenceText = formatPresenceSubtitle(
            presence = livePresence,
            isBlocked = isBlocked,
            isSaved = isContactSaved,
            handle = contactHandle
        )
        AlertDialog(
            onDismissRequest = { showContactInfoDialog = false },
            title = { Text(contactName, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarView(
                            name = contactName,
                            seed = contact?.avatarSeed?.ifBlank { contactId } ?: contactId,
                            size = 50.dp,
                            isOnline = (livePresence?.isOnline == true) && !isBlocked,
                            photoPath = if (!isBlocked) contactAvatarPhotos[contactId] else null
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(contactHandle, fontSize = 13.sp, color = tokens.secondaryText)
                            Text(presenceText, fontSize = 12.sp, color = tokens.secondaryAccent)
                        }
                    }
                    contact?.statusMessage?.takeIf { it.isNotBlank() }?.let { status ->
                        Text(status, fontSize = 13.sp, color = tokens.primaryText)
                    }
                    HorizontalDivider(color = tokens.divider)
                    Text(
                        text = "Messages stored locally in SQLCipher database ($totalMessageCount message${if (totalMessageCount == 1) "" else "s"}).",
                        fontSize = 12.sp,
                        color = tokens.secondaryText
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showContactInfoDialog = false }) { Text("Close") }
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
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("Enter updated message...") }
                )
            },
            confirmButton = {
                Button(
                    enabled = editDraftText.trim().isNotBlank() && editDraftText.trim() != msgToEdit.content.trim(),
                    onClick = {
                        val updated = editDraftText.trim()
                        editingMessage = null
                        onEditMessage(msgToEdit, updated)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    )
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) { Text("Cancel") }
            }
        )
    }

    if (messagesPendingExternalShare.isNotEmpty()) {
        val shareCount = messagesPendingExternalShare.size
        AlertDialog(
            onDismissRequest = { messagesPendingExternalShare = emptyList() },
            icon = { Icon(Icons.Default.Share, contentDescription = null, tint = tokens.warning) },
            title = { Text("Share Outside ZeroTrace?") },
            text = {
                Text(
                    "You are about to share $shareCount selected message${if (shareCount == 1) "" else "s"} with an external Android app. External apps are outside ZeroTrace's local encryption boundary. Vault files remain blocked.",
                    fontSize = 13.sp,
                    color = tokens.secondaryText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val list = messagesPendingExternalShare
                        messagesPendingExternalShare = emptyList()
                        val res = LocalMediaManager.shareMessagesExternally(context, list)
                        if (res.isFailure) {
                            Toast.makeText(
                                context,
                                res.exceptionOrNull()?.message ?: "Unable to share selected item(s).",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            selectedMessageIds = emptySet()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    )
                ) { Text("Continue to Share") }
            },
            dismissButton = {
                TextButton(onClick = { messagesPendingExternalShare = emptyList() }) { Text("Cancel") }
            }
        )
    }

    if (showBulkDeleteConfirm && selectedMessages.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Delete ${selectedMessages.size} Message(s)?") },
            text = { Text("Delete selected messages from this device?") },
            confirmButton = {
                Button(
                    onClick = {
                        val toDelete = selectedMessages
                        showBulkDeleteConfirm = false
                        selectedMessageIds = emptySet()
                        onDeleteMessagesForMe(toDelete)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Cancel") }
            }
        )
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
                    onForwardMessages(batch, recipient, includeAttribution) {
                        isForwardSubmitting = false
                        messagesPendingForward = emptyList()
                        selectedMessageIds = emptySet()
                    }
                }
            },
            onDismiss = {
                if (!isForwardSubmitting) {
                    messagesPendingForward = emptyList()
                }
            }
        )
    }

    reactionPickerTarget?.let { msg ->
        val ownReaction = reactionsByMessageId[msg.id]?.find { it.reactorId == currentUserId }?.emoji
        EmojiPickerSheet(
            title = "React to Message",
            recentEmojis = recentEmojis,
            selectedEmoji = ownReaction,
            onSelectEmoji = { emoji ->
                reactionPickerTarget = null
                onToggleReaction(msg, emoji)
            },
            onDismiss = { reactionPickerTarget = null }
        )
    }

    if (showComposerEmojiPicker) {
        EmojiPickerSheet(
            title = "Insert Emoji",
            recentEmojis = recentEmojis,
            onSelectEmoji = { emoji ->
                onRecordRecentEmoji(emoji)
                onInputTextChange(inputText + emoji)
            },
            onDismiss = { showComposerEmojiPicker = false }
        )
    }

    reactionDetailsTarget?.let { (msg, summaries) ->
        val isOutgoingMsg = msg.senderId != contactId
        val liveSummaries = remember(msg.id, reactionsByMessageId, currentUserId, summaries) {
            val current = reactionsByMessageId[msg.id]
            if (current != null) aggregateReactions(current, currentUserId) else summaries
        }
        ReactionDetailsSheet(
            summaries = liveSummaries,
            currentUserId = currentUserId,
            contactAvatarPhotos = contactAvatarPhotos,
            onToggleOwnReaction = { emoji ->
                reactionDetailsTarget = null
                onToggleReaction(msg, emoji)
            },
            onDismiss = { reactionDetailsTarget = null },
            messagePreview = buildReplyPreview(msg),
            messageSenderLabel = if (isOutgoingMsg) "You" else contactName,
            messageTimestamp = msg.timestamp,
            onSelectReaction = if (reactionsEnabled && msg.type != MessageType.SYSTEM) {
                { emoji ->
                    reactionDetailsTarget = null
                    onToggleReaction(msg, emoji)
                }
            } else {
                null
            },
            onOpenEmojiPicker = if (reactionsEnabled && msg.type != MessageType.SYSTEM) {
                {
                    reactionDetailsTarget = null
                    reactionPickerTarget = msg
                }
            } else {
                null
            },
            onReply = if (msg.type != MessageType.SYSTEM && isContactSaved) {
                {
                    reactionDetailsTarget = null
                    replyDraft = ReplyDraft(
                        messageId = msg.id,
                        senderName = if (isOutgoingMsg) "You" else contactName,
                        preview = buildReplyPreview(msg),
                        type = msg.type
                    )
                }
            } else {
                null
            },
            onForward = if (messageForwardingEnabled && msg.type != MessageType.SYSTEM && isContactSaved) {
                {
                    reactionDetailsTarget = null
                    messagesPendingForward = listOf(msg)
                }
            } else {
                null
            },
            onCopy = if (msg.content.isNotBlank()) {
                {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("Message", msg.content))
                    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    reactionDetailsTarget = null
                }
            } else {
                null
            },
            onShare = if (messageForwardingEnabled && msg.type != MessageType.SYSTEM) {
                {
                    reactionDetailsTarget = null
                    messagesPendingExternalShare = listOf(msg)
                }
            } else {
                null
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
        val isOutgoingTarget = targetMsg.senderId != contactId
        MessageMoreOptionsSheet(
            targetMsg = targetMsg,
            contactName = contactName,
            currentUserId = currentUserId,
            isOutgoingTarget = isOutgoingTarget,
            reactionsEnabled = reactionsEnabled,
            messageEditingEnabled = messageEditingEnabled,
            messageForwardingEnabled = messageForwardingEnabled,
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
                onToggleMessagePin(targetMsg)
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
                    Toast.makeText(
                        context,
                        res.getOrElse { it.message ?: "Failed to save file" },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onOpenExternally = {
                moreOptionsMessage = null
                val opened = LocalMediaManager.openWithSystemViewer(
                    context = context,
                    pathOrUri = targetMsg.mediaLocalPath,
                    mimeType = targetMsg.mediaMimeType
                )
                if (!opened) {
                    Toast.makeText(context, "No compatible viewer found.", Toast.LENGTH_SHORT).show()
                }
            },
            onSaveTextToDevice = {
                moreOptionsMessage = null
                scope.launch {
                    val senderLabel = if (isOutgoingTarget) "You" else contactName
                    val res = LocalMediaManager.saveTextToPublicDevice(
                        context = context,
                        senderName = senderLabel,
                        timestamp = targetMsg.timestamp,
                        text = targetMsg.content
                    )
                    Toast.makeText(
                        context,
                        res.getOrElse { it.message ?: "Failed to save text" },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDeleteForMe = {
                moreOptionsMessage = null
                onStopAudioIfPlaying(targetMsg.id)
                onDeleteMessageForMe(targetMsg)
                Toast.makeText(context, "Deleted for you", Toast.LENGTH_SHORT).show()
            },
            onReportMessage = {
                moreOptionsMessage = null
                onReportMessage(targetMsg)
            },
            onDeleteForEveryone = {
                moreOptionsMessage = null
                onStopAudioIfPlaying(targetMsg.id)
                onDeleteMessageForEveryone(targetMsg)
            }
        )
    }

    val themeConfig = LocalThemeConfig.current
    val isDark = themeConfig.colors.isDark
    val bubbleOutgoingColor = themeConfig.colors.outgoingBubbleStart
    val bubbleIncomingColor = themeConfig.colors.incomingBubble
    val isContactOnline = (livePresence?.isOnline == true) && !isBlocked
    val presenceSubtitle = formatPresenceSubtitle(
        presence = livePresence,
        isBlocked = isBlocked,
        isSaved = isContactSaved,
        handle = contactHandle
    )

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
                            if (messageForwardingEnabled && isContactSaved) {
                                IconButton(
                                    onClick = { messagesPendingForward = selectedMessages },
                                    modifier = Modifier.semantics { contentDescription = "Forward selected messages" }
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Forward,
                                        contentDescription = "Forward",
                                        tint = tokens.secondaryAccent
                                    )
                                }
                            }
                            if (messageForwardingEnabled) {
                                IconButton(
                                    onClick = { messagesPendingExternalShare = selectedMessages },
                                    modifier = Modifier.semantics { contentDescription = "Share selected messages externally" }
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = "Share Externally",
                                        tint = tokens.primaryAccent
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showBulkDeleteConfirm = true },
                                modifier = Modifier.semantics { contentDescription = "Delete selected messages" }
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete",
                                    tint = tokens.error
                                )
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
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = tokens.primaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showContactInfoDialog = true }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarView(
                                    name = contactName,
                                    seed = contactId,
                                    size = 42.dp,
                                    isOnline = isContactOnline,
                                    photoPath = if (!isBlocked) contactAvatarPhotos[contactId] else null,
                                    accentRing = isContactOnline
                                )

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contactName,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = presenceSubtitle,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = when {
                                            isBlocked -> tokens.error
                                            isContactOnline -> tokens.success
                                            else -> tokens.secondaryText
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (callsEnabled && videoCallsEnabled) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isContactSaved) tokens.secondaryAccent.copy(alpha = 0.14f) else tokens.surface.copy(alpha = 0.5f),
                                        border = BorderStroke(0.6.dp, if (isContactSaved) tokens.secondaryAccent.copy(alpha = 0.34f) else tokens.divider),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = isContactSaved, onClick = onStartVideoCall)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.Videocam,
                                                contentDescription = "Video Call",
                                                tint = if (isContactSaved) tokens.secondaryAccent else tokens.secondaryText.copy(alpha = 0.4f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                if (callsEnabled) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isContactSaved) tokens.primaryAccent.copy(alpha = 0.14f) else tokens.surface.copy(alpha = 0.5f),
                                        border = BorderStroke(0.6.dp, if (isContactSaved) tokens.primaryAccent.copy(alpha = 0.35f) else tokens.divider),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = isContactSaved, onClick = onStartAudioCall)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.Call,
                                                contentDescription = "Audio Call",
                                                tint = if (isContactSaved) tokens.primaryAccent else tokens.secondaryText.copy(alpha = 0.4f),
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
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
                                            .clickable { showMoreMenu = true }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.MoreVert,
                                                contentDescription = "Chat Options",
                                                tint = tokens.primaryText,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showMoreMenu,
                                        onDismissRequest = { showMoreMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Contact Info") },
                                            leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                            onClick = {
                                                showMoreMenu = false
                                                showContactInfoDialog = true
                                            }
                                        )
                                        if (liveTypingEnabled) {
                                            DropdownMenuItem(
                                                text = { Text(if (isRealtimeMode) "Live Send: ON" else "Live Send: OFF") },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Default.Bolt,
                                                        contentDescription = null,
                                                        tint = if (isRealtimeMode) tokens.primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                onClick = {
                                                    showMoreMenu = false
                                                    onToggleRealtime()
                                                }
                                            )
                                        }
                                        if (disappearingMessagesEnabled) {
                                            DropdownMenuItem(
                                                text = { Text(if (disappearingTimerMillis > 0) "Disappearing: ON" else "Disappearing: OFF") },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Default.Schedule,
                                                        contentDescription = null,
                                                        tint = if (disappearingTimerMillis > 0) tokens.primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                onClick = {
                                                    showMoreMenu = false
                                                    onOpenDisappearingTimer()
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(if (isPinned) "Unpin Chat" else "Pin Chat") },
                                            leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                                            onClick = {
                                                showMoreMenu = false
                                                onTogglePin()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isArchived) "Unarchive Chat" else "Archive Chat") },
                                            leadingIcon = {
                                                Icon(if (isArchived) Icons.Default.Unarchive else Icons.Default.Archive, contentDescription = null)
                                            },
                                            onClick = {
                                                showMoreMenu = false
                                                onToggleArchive()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isLocked) "Unlock Chat" else "Lock Chat") },
                                            leadingIcon = {
                                                Icon(if (isLocked) Icons.Default.LockOpen else Icons.Default.Lock, contentDescription = null)
                                            },
                                            onClick = {
                                                showMoreMenu = false
                                                onToggleLock()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Report Contact", color = tokens.warning) },
                                            leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = tokens.warning) },
                                            onClick = {
                                                showMoreMenu = false
                                                onReportContact()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isBlocked) "Unblock Contact" else "Block Contact", color = if (isBlocked) tokens.primaryAccent else tokens.warning) },
                                            leadingIcon = {
                                                Icon(Icons.Default.Block, contentDescription = null, tint = if (isBlocked) tokens.primaryAccent else tokens.warning)
                                            },
                                            onClick = {
                                                showMoreMenu = false
                                                onToggleBlock()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete Chat", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                            },
                                            onClick = {
                                                showMoreMenu = false
                                                onRequestDeleteChat()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete Contact ID", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = {
                                                Icon(Icons.Default.PersonRemove, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                            },
                                            onClick = {
                                                showMoreMenu = false
                                                onRequestDeleteContact()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                ChatWallpaperLayer(
                    wallpaperPath = themeConfig.customization.chatWallpaperPath,
                    dimAlpha = themeConfig.customization.chatWallpaperDimAlpha,
                    isDark = isDark,
                    modifier = Modifier.matchParentSize()
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                ) {
                // Top Status & Filter Bar
                Surface(
                    color = tokens.secondaryBg.copy(alpha = 0.85f),
                    border = BorderStroke(0.5.dp, tokens.divider.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 7.dp, bottom = 7.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = tokens.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.6.dp, tokens.divider)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Device-only", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = tokens.secondaryText)
                                }
                            }

                            if (liveTypingEnabled) {
                                Surface(
                                    color = if (isRealtimeMode) tokens.primaryAccent.copy(alpha = 0.16f) else tokens.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        if (isRealtimeMode) 1.dp else 0.6.dp,
                                        if (isRealtimeMode) tokens.primaryAccent.copy(alpha = 0.65f) else tokens.divider
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(onClick = onToggleRealtime)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Bolt,
                                            contentDescription = "Toggle Real-time Live Send",
                                            tint = if (isRealtimeMode) tokens.primaryAccent else tokens.secondaryText,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isRealtimeMode) "Live Send: ON" else "Live Send: OFF",
                                            fontSize = 11.sp,
                                            fontWeight = if (isRealtimeMode) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isRealtimeMode) tokens.primaryAccent else tokens.secondaryText
                                        )
                                    }
                                }
                            }

                            if (disappearingMessagesEnabled && disappearingTimerMillis > 0L) {
                                val timerLabel = when (disappearingTimerMillis) {
                                    10_000L -> "10s"
                                    60_000L -> "1m"
                                    3_600_000L -> "1h"
                                    86_400_000L -> "24h"
                                    else -> "${disappearingTimerMillis / 1000L}s"
                                }
                                Surface(
                                    color = tokens.primaryAccent.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(onClick = onOpenDisappearingTimer)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Schedule, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Disappears: $timerLabel", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.primaryAccent)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(7.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChatContentFilter.entries.forEach { filter ->
                                val count = when (filter) {
                                    ChatContentFilter.ALL -> totalMessageCount
                                    ChatContentFilter.MEDIA -> mediaCount
                                    ChatContentFilter.VOICE -> voiceCount
                                    ChatContentFilter.FILES -> fileCount
                                }
                                val label = if (filter == ChatContentFilter.ALL || count == 0) {
                                    filter.label
                                } else {
                                    "${filter.label} ($count)"
                                }
                                val selected = activeFilter == filter
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (selected) tokens.primaryAccent.copy(alpha = 0.18f) else tokens.surface.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        0.7.dp,
                                        if (selected) tokens.primaryAccent.copy(alpha = 0.65f) else tokens.divider.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(11.dp))
                                        .clickable { activeFilter = filter }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) tokens.primaryAccent else tokens.secondaryText,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Pinned Message Banner
                if (pinnedMessages.isNotEmpty()) {
                    PinnedMessageBanner(
                        pinnedMessages = pinnedMessages,
                        activeIndex = activePinnedIndex,
                        onJumpToPinned = { pinned ->
                            val idx = timelineItems.indexOfFirst {
                                it is ChatTimelineItem.MessageItem && it.message.id == pinned.id
                            }
                            if (idx >= 0) {
                                val listIndex = idx + (if (hasLoadMoreHeader) 1 else 0)
                                scope.launch { listState.animateScrollToItem(listIndex) }
                                highlightedMessageId = pinned.id
                            } else {
                                pendingJumpMessageId = pinned.id
                            }
                            if (pinnedMessages.size > 1) {
                                activePinnedIndex = (activePinnedIndex + 1) % pinnedMessages.size
                            }
                        },
                        onUnpin = { pinned ->
                            onToggleMessagePin(pinned)
                        }
                    )
                }

                // Message Timeline Box + Scroll-to-latest overlay
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (timelineItems.isEmpty() && !hasIncomingLive && !hasOutgoingLive) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Icon(
                                    imageVector = when (activeFilter) {
                                        ChatContentFilter.MEDIA -> Icons.Default.Image
                                        ChatContentFilter.VOICE -> Icons.Default.Mic
                                        ChatContentFilter.FILES -> Icons.Default.Description
                                        ChatContentFilter.ALL -> Icons.Default.Lock
                                    },
                                    contentDescription = null,
                                    tint = tokens.primaryAccent.copy(alpha = 0.65f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = when (activeFilter) {
                                        ChatContentFilter.MEDIA -> "No photos or videos yet"
                                        ChatContentFilter.VOICE -> "No voice notes or audio yet"
                                        ChatContentFilter.FILES -> "No documents or files yet"
                                        ChatContentFilter.ALL -> "No messages yet"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Tap + to share photos, videos, documents, or audio files directly from your device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                item(key = "load_older_header", contentType = "load_older_header") {
                                    val remaining = (totalMessageCount - messages.size).coerceAtLeast(0)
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
                                                .clickable(onClick = onLoadMoreMessages)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.History,
                                                    contentDescription = null,
                                                    tint = tokens.secondaryAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Load older messages ($remaining more)",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tokens.primaryText
                                                )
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
                                    is ChatTimelineItem.DateSeparator -> {
                                        DateSeparatorChip(label = item.label)
                                    }
                                    is ChatTimelineItem.UnreadDivider -> {
                                        UnreadDividerBanner(unreadCount = item.unreadCount)
                                    }
                                    is ChatTimelineItem.MessageItem -> {
                                        val msg = item.message
                                        val isPlayingThisAudio = playingAudioMessageId == msg.id
                                        val isPlayingThisVideo = playingVideoMessageId == msg.id
                                        Box(modifier = if (reduceMotion) Modifier else Modifier.animateItem()) {
                                            MessageBubbleItem(
                                                message = msg,
                                                isOutgoing = item.isOutgoing,
                                                isFirstInGroup = item.isFirstInGroup,
                                                isLastInGroup = item.isLastInGroup,
                                                reactions = item.reactions,
                                                outgoingBg = bubbleOutgoingColor,
                                                incomingBg = bubbleIncomingColor,
                                                isHighlighted = highlightedMessageId == msg.id,
                                                isSelectionMode = isSelectionMode,
                                                isSelected = msg.id in selectedMessageIds,
                                                swipeToReplyEnabled = isContactSaved && msg.type != MessageType.SYSTEM,
                                                isAudioPlaying = isPlayingThisAudio,
                                                audioProgress = if (isPlayingThisAudio) (audioProgressState?.value ?: audioProgress) else 0f,
                                                isVideoPlaying = isPlayingThisVideo,
                                                onPlayPauseAudio = {
                                                    playingVideoMessageId = null
                                                    onTogglePlayAudio(msg)
                                                },
                                                onToggleInlineVideo = {
                                                    if (msg.mediaLocalPath.isNullOrBlank()) {
                                                        Toast.makeText(context, "Video file is not available on this device.", Toast.LENGTH_SHORT).show()
                                                    } else if (playingVideoMessageId == msg.id) {
                                                        playingVideoMessageId = null
                                                    } else {
                                                        onStopAudioIfPlaying(msg.id)
                                                        playingVideoMessageId = msg.id
                                                    }
                                                },
                                                onStopInlineVideo = {
                                                    if (playingVideoMessageId == msg.id) playingVideoMessageId = null
                                                },
                                                onOpenMediaViewer = {
                                                    playingVideoMessageId = null
                                                    previewMediaMessage = msg
                                                },
                                                onOpenFileExternally = {
                                                    val opened = LocalMediaManager.openWithSystemViewer(
                                                        context = context,
                                                        pathOrUri = msg.mediaLocalPath,
                                                        mimeType = msg.mediaMimeType
                                                    )
                                                    if (!opened) {
                                                        Toast.makeText(
                                                            context,
                                                            "File not available locally or no compatible viewer installed.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                },
                                                onShowOptions = { activeMessageAnchor = MessageSelectionAnchor(msg) },
                                                onShowOptionsWithBounds = { bounds ->
                                                    activeMessageAnchor = MessageSelectionAnchor(msg, bounds)
                                                },
                                                onToggleSelect = {
                                                    selectedMessageIds = if (msg.id in selectedMessageIds) {
                                                        selectedMessageIds - msg.id
                                                    } else {
                                                        selectedMessageIds + msg.id
                                                    }
                                                },
                                                onSwipeReply = {
                                                    replyDraft = ReplyDraft(
                                                        messageId = msg.id,
                                                        senderName = if (item.isOutgoing) "You" else contactName,
                                                        preview = buildReplyPreview(msg),
                                                        type = msg.type
                                                    )
                                                },
                                                onJumpToReply = { targetId ->
                                                    val idx = timelineItems.indexOfFirst {
                                                        it is ChatTimelineItem.MessageItem && it.message.id == targetId
                                                    }
                                                    if (idx >= 0) {
                                                        val listIndex = idx + (if (hasLoadMoreHeader) 1 else 0)
                                                        scope.launch { listState.animateScrollToItem(listIndex) }
                                                        highlightedMessageId = targetId
                                                    } else {
                                                        pendingJumpMessageId = targetId
                                                    }
                                                },
                                                onToggleReaction = { emoji -> if (reactionsEnabled) onToggleReaction(msg, emoji) },
                                                onShowReactionDetails = {
                                                    reactionDetailsTarget = msg to item.reactions
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            val draft = incomingLiveDraft
                            if (activeFilter == ChatContentFilter.ALL && draft != null) {
                                item(key = "live_incoming_${draft.senderId}") {
                                    LiveStreamingBubbleItem(
                                        text = draft.text,
                                        isOutgoing = false,
                                        label = "$contactName • LIVE",
                                        outgoingBg = bubbleOutgoingColor,
                                        incomingBg = bubbleIncomingColor
                                    )
                                }
                            }

                            if (hasOutgoingLive) {
                                item(key = "live_outgoing") {
                                    LiveStreamingBubbleItem(
                                        text = inputText,
                                        isOutgoing = true,
                                        label = "Sending live...",
                                        outgoingBg = bubbleOutgoingColor,
                                        incomingBg = bubbleIncomingColor
                                    )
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
                                        if (totalListCount > 0) {
                                            listState.animateScrollToItem(totalListCount - 1)
                                            newMessagesWhileScrolledUp = 0
                                        }
                                    }
                                }
                                .semantics { contentDescription = "Scroll to latest messages" }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (newMessagesWhileScrolledUp > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = tokens.primaryAccent
                                    ) {
                                        Text(
                                            text = newMessagesWhileScrolledUp.toString(),
                                            style = ZeroTraceNumericStyle,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.onAccent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Scroll to latest",
                                    tint = tokens.primaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Media optimization banner
                AnimatedVisibility(visible = isOptimizingMedia) {
                    Surface(
                        color = glassSurfaceColor(isDark, elevated = true),
                        border = BorderStroke(0.5.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.primaryAccent)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Optimizing & compressing media before sending...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Attachment Drawer
                AnimatedVisibility(visible = showAttachmentMenu && mediaSharingEnabled && messagingEnabled && !isRecording) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                        color = glassSurfaceColor(isDark, elevated = true),
                        border = BorderStroke(1.dp, glassBorderBrush(isDark)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 14.dp, horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                AttachmentActionItem(
                                    icon = Icons.Default.PhotoCamera,
                                    label = "Take Photo",
                                    color = tokens.secondaryAccent,
                                    onClick = {
                                        showAttachmentMenu = false
                                        onLaunchCamera(false)
                                    }
                                )
                                AttachmentActionItem(
                                    icon = Icons.Default.Videocam,
                                    label = "Record Video",
                                    color = tokens.tertiaryAccent,
                                    onClick = {
                                        showAttachmentMenu = false
                                        onLaunchCamera(true)
                                    }
                                )
                                AttachmentActionItem(
                                    icon = Icons.Default.Image,
                                    label = "Photo",
                                    color = tokens.primaryAccent,
                                    onClick = {
                                        showAttachmentMenu = false
                                        onLaunchPhotoPicker()
                                    }
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                AttachmentActionItem(
                                    icon = Icons.Default.VideoLibrary,
                                    label = "Video",
                                    color = tokens.tertiaryAccent,
                                    onClick = {
                                        showAttachmentMenu = false
                                        onLaunchVideoPicker()
                                    }
                                )
                                AttachmentActionItem(
                                    icon = Icons.Default.Description,
                                    label = "File / Docs",
                                    color = tokens.primaryAccent,
                                    onClick = {
                                        showAttachmentMenu = false
                                        onLaunchDocumentPicker()
                                    }
                                )
                                AttachmentActionItem(
                                    icon = Icons.Default.AudioFile,
                                    label = "Audio",
                                    color = tokens.success,
                                    onClick = {
                                        showAttachmentMenu = false
                                        onLaunchAudioPicker()
                                    }
                                )
                            }
                        }
                    }
                }

                // Reply Quote Banner
                AnimatedVisibility(visible = replyDraft != null && isContactSaved && canSendMessages && messagingEnabled && !isRecording) {
                    replyDraft?.let { draft ->
                        Surface(
                            color = tokens.secondaryBg,
                            border = BorderStroke(0.75.dp, tokens.divider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .fillMaxHeight()
                                        .background(tokens.secondaryAccent, RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Replying to ${draft.senderName}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.secondaryAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = draft.preview,
                                        fontSize = 12.5.sp,
                                        color = tokens.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { replyDraft = null },
                                    modifier = Modifier.semantics { contentDescription = "Cancel reply" }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Cancel reply", tint = tokens.secondaryText, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Bottom Input / Recording / Save ID / Moderation Bar
                if (!messagingEnabled) {
                    Surface(
                        color = tokens.warning.copy(alpha = 0.14f),
                        border = BorderStroke(0.8.dp, tokens.warning.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Messaging is currently disabled by the administrator.",
                                fontSize = 12.5.sp,
                                color = tokens.primaryText
                            )
                        }
                    }
                } else if (!canSendMessages) {
                    Surface(
                        color = tokens.error.copy(alpha = 0.14f),
                        border = BorderStroke(0.8.dp, tokens.error.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, tint = tokens.error, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Messaging restricted by administrator${moderationReason.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "."}",
                                fontSize = 12.5.sp,
                                color = tokens.primaryText
                            )
                        }
                    }
                } else if (!isContactSaved) {
                    Surface(
                        color = glassHeaderColor(isDark),
                        border = BorderStroke(0.5.dp, glassBorderBrush(isDark)),
                        shadowElevation = 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Save $contactName as Contact", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                val sub = if (contactHandle.isNotBlank()) {
                                    "$contactHandle • Save to reply & start video/audio calls"
                                } else {
                                    "Save contact to reply & start video/audio calls"
                                }
                                Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Button(
                                onClick = onSaveContactId,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                            ) {
                                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Contact", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (isRecording) {
                    Surface(
                        color = glassHeaderColor(isDark),
                        border = BorderStroke(0.5.dp, glassBorderBrush(isDark)),
                        shadowElevation = 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.FiberManualRecord, contentDescription = "Recording", tint = tokens.error, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Recording ${LocalMediaManager.formatDuration(recordingSeconds)}",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onCancelVoiceRecord) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Cancel", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cancel", color = MaterialTheme.colorScheme.error)
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = onSendVoiceRecord,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(tokens.primaryAccent)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Voice Note", tint = tokens.onAccent, modifier = Modifier.size(20.dp))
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (mediaSharingEnabled) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (showAttachmentMenu) tokens.primaryAccent.copy(alpha = 0.16f) else tokens.surface,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { showAttachmentMenu = !showAttachmentMenu }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            if (showAttachmentMenu) Icons.Default.Close else Icons.Default.Add,
                                            contentDescription = "Attachments",
                                            tint = if (showAttachmentMenu) tokens.primaryAccent else tokens.secondaryText,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(5.dp))
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = tokens.surface,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Button) { showComposerEmojiPicker = true }
                                    .semantics { contentDescription = "Open emoji picker" }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.EmojiEmotions,
                                        contentDescription = "Emoji",
                                        tint = tokens.secondaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            if (smartRepliesEnabled) {
                                Spacer(modifier = Modifier.width(5.dp))

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (smartReplySettings.enabled && smartReplySettings.consentGranted) {
                                        tokens.secondaryAccent.copy(alpha = 0.15f)
                                    } else {
                                        tokens.surface
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(role = Role.Button, onClick = onRequestSmartReplies)
                                        .semantics { contentDescription = "Smart Reply Suggestions" }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.AutoAwesome,
                                            contentDescription = "Smart Replies",
                                            tint = if (smartReplySettings.enabled && smartReplySettings.consentGranted) {
                                                tokens.secondaryAccent
                                            } else {
                                                tokens.secondaryText
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (mediaSharingEnabled && inputText.isBlank()) {
                                Box(modifier = Modifier.padding(start = 5.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = tokens.surface,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { showQuickCameraMenu = true }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.PhotoCamera, contentDescription = "Camera Capture", tint = tokens.secondaryText, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showQuickCameraMenu,
                                        onDismissRequest = { showQuickCameraMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Take Photo") },
                                            leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = tokens.primaryAccent) },
                                            onClick = {
                                                showQuickCameraMenu = false
                                                onLaunchCamera(false)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Record Video") },
                                            leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = null, tint = tokens.secondaryAccent) },
                                            onClick = {
                                                showQuickCameraMenu = false
                                                onLaunchCamera(true)
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = inputText,
                                onValueChange = onInputTextChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp),
                                placeholder = {
                                    Text(
                                        text = if (isRealtimeMode && liveTypingEnabled) "Type to send live..." else "Message...",
                                        fontSize = 14.sp,
                                        color = tokens.secondaryText
                                    )
                                },
                                shape = RoundedCornerShape(20.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (inputText.isNotBlank()) {
                                            val currentReply = replyDraft
                                            replyDraft = null
                                            onSendMessage(inputText, currentReply)
                                        }
                                    }
                                ),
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
                            val canTapAction = hasText || voiceMessagesEnabled
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .then(
                                        if (canTapAction) {
                                            Modifier.background(tokens.accentGradient)
                                        } else {
                                            Modifier.background(tokens.surface.copy(alpha = 0.7f))
                                        }
                                    )
                                    .clickable(enabled = canTapAction) {
                                        if (hasText) {
                                            val currentReply = replyDraft
                                            replyDraft = null
                                            onSendMessage(inputText, currentReply)
                                        } else {
                                            showAttachmentMenu = false
                                            onStartVoiceRecord()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        hasText && isRealtimeMode && liveTypingEnabled -> Icons.Default.Bolt
                                        hasText || !voiceMessagesEnabled -> Icons.AutoMirrored.Filled.Send
                                        else -> Icons.Default.Mic
                                    },
                                    contentDescription = when {
                                        hasText && isRealtimeMode && liveTypingEnabled -> "Live Send"
                                        hasText || !voiceMessagesEnabled -> "Send"
                                        else -> "Record Voice Note"
                                    },
                                    tint = if (canTapAction) tokens.onAccent else tokens.secondaryText.copy(alpha = 0.45f),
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
            currentUserId = currentUserId,
            contactId = contactId,
            isContactSaved = isContactSaved,
            reactionsEnabled = reactionsEnabled,
            messageForwardingEnabled = messageForwardingEnabled,
            reactionsByMessageId = reactionsByMessageId,
            onDismiss = { activeMessageAnchor = null },
            onSelectReaction = { msg, emoji ->
                activeMessageAnchor = null
                onToggleReaction(msg, emoji)
            },
            onOpenFullEmojiPicker = { msg ->
                activeMessageAnchor = null
                reactionPickerTarget = msg
            },
            onReply = { msg ->
                val isOut = msg.senderId != contactId
                activeMessageAnchor = null
                replyDraft = ReplyDraft(
                    messageId = msg.id,
                    senderName = if (isOut) "You" else contactName,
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
                onToggleMessagePin(msg)
            },
            onReport = { msg ->
                activeMessageAnchor = null
                onReportMessage(msg)
            },
            onOpenMore = { msg ->
                activeMessageAnchor = null
                moreOptionsMessage = msg
            }
        )
        }
    }
}
