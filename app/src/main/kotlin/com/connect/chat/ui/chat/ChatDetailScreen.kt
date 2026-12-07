package com.connect.chat.ui.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.LayoutInflater
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.connect.chat.ConnectApp
import com.connect.chat.R
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.StoredMediaInfo
import com.connect.chat.data.local.VoiceNotePlayer
import com.connect.chat.data.local.VoiceNoteRecorder
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.monetization.model.MonetizationFeature
import com.connect.chat.ui.common.AbuseReportDialog
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.common.PinEntryDialog
import com.connect.chat.ui.subscription.ProUpgradeSheet
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.ConnectCheckmarkGray
import com.connect.chat.ui.theme.ConnectIncomingBubbleDark
import com.connect.chat.ui.theme.ConnectIncomingBubbleLight
import com.connect.chat.ui.theme.ConnectOutgoingBubbleDark
import com.connect.chat.ui.theme.ConnectOutgoingBubbleLight
import com.connect.chat.ui.theme.LocalReduceMotion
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ChatContentFilter(val label: String) {
    ALL("All"),
    MEDIA("Media"),
    VOICE("Voice"),
    FILES("Files")
}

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
    val tokens = LocalZeroTraceTokens.current
    val reduceMotion = LocalReduceMotion.current
    val app = ConnectApp.instance
    val repository = app.repository
    val relayManager = app.firebaseRelay
    val callManager = app.callManager
    val appLockManager = app.appLockManager
    val chatPreferences = app.chatPreferences

    val messages by repository.getMessagesFlow(conversationId).collectAsStateWithLifecycle(initialValue = emptyList())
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
    val hasLiveText = verifiedEntitlements.hasFeature(MonetizationFeature.LIVE_TEXT)
    val hasDisappearingTimers = verifiedEntitlements.hasFeature(MonetizationFeature.DISAPPEARING_TIMERS)
    val incomingLiveDraft = incomingDrafts[contactId]
    val livePresence = contactPresence[contactId]
    val isContactOnline = livePresence?.isOnline ?: false

    val contact = contacts.find { it.id == contactId }
    val conversation = conversations.find { it.id == conversationId }
    val isContactSaved = contact?.isSaved ?: true
    val isBlocked = contact?.isBlocked ?: false
    val isArchived = conversation?.isArchived ?: false
    val isLocked = conversation?.isLocked ?: false
    val isPinned = conversation?.isPinned ?: false
    val contactHandle = contact?.phoneOrHandle?.takeIf { it.isNotBlank() && it != contactId } ?: "ZeroTrace User"

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val voiceRecorder = remember(context) { VoiceNoteRecorder(context.applicationContext, scope) }
    val voicePlayer = remember(context) { VoiceNotePlayer(context.applicationContext, scope) }
    val isRecording by voiceRecorder.isRecording.collectAsStateWithLifecycle()
    val recordingSeconds by voiceRecorder.elapsedSeconds.collectAsStateWithLifecycle()
    val playingMessageId by voicePlayer.playingMessageId.collectAsStateWithLifecycle()
    val playbackProgress by voicePlayer.progress.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(ChatContentFilter.ALL) }
    var isRealtimeMode by remember(conversationId) {
        mutableStateOf(chatPreferences.isRealtimeTextEnabled(conversationId))
    }
    var showAttachmentMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteChatConfirm by remember { mutableStateOf(false) }
    var showDeleteContactConfirm by remember { mutableStateOf(false) }
    var showLockPinDialog by remember { mutableStateOf(false) }
    var showDisappearingTimerDialog by remember { mutableStateOf(false) }
    var disappearingTimerMillis by remember(conversationId) {
        mutableStateOf(chatPreferences.getDisappearingTimer(conversationId))
    }
    var permissionMissingLabel by remember { mutableStateOf<String?>(null) }
    var pendingVisualAction by remember { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraAction by rememberSaveable { mutableStateOf<String?>(null) }
    var showQuickCameraMenu by remember { mutableStateOf(false) }
    var previewMediaMessage by remember { mutableStateOf<Message?>(null) }
    var selectedMessageForOptions by remember { mutableStateOf<Message?>(null) }
    var isOptimizingMedia by remember { mutableStateOf(false) }
    var playingVideoMessageId by remember { mutableStateOf<String?>(null) }
    var proUpgradeFeature by remember { mutableStateOf<String?>(null) }
    var reportTargetMessage by remember { mutableStateOf<Message?>(null) }
    var showReportContactDialog by remember { mutableStateOf(false) }

    fun commitTextMessage(rawText: String) {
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
                type = MessageType.TEXT
            )
            relayManager.sendTransitMessage(sentMsg, contactId)
        }
    }

    fun sendStoredMedia(info: StoredMediaInfo, isVoiceRecording: Boolean = false) {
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
                mediaSizeBytes = info.sizeBytes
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
        if (enable && !hasLiveText) {
            proUpgradeFeature = "Real-Time Live Text"
            return
        }
        if (!enable && inputText.isNotBlank() && isContactSaved) {
            commitTextMessage(inputText)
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
            callManager.startCall(contactId, contactName, contactId, CallType.VIDEO)
            onStartVideoCall()
        } else {
            permissionMissingLabel = "Camera and Microphone permissions are required for Video Calls."
        }
    }

    val audioCallPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            callManager.startCall(contactId, contactName, contactId, CallType.AUDIO)
            onStartAudioCall()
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

    fun launchCameraCapture(isVideo: Boolean) {
        showAttachmentMenu = false
        showQuickCameraMenu = false
        if (PermissionUtils.hasCameraPermission(context)) {
            startCameraCaptureNow(isVideo = isVideo)
        } else {
            pendingCameraAction = if (isVideo) "video" else "photo"
            cameraPermLauncher.launch(PermissionUtils.cameraPermissions())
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

    fun launchPhotoPicker() {
        showAttachmentMenu = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
            pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else {
            pendingVisualAction = "photo"
            legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
        }
    }

    fun launchVideoPicker() {
        showAttachmentMenu = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
            pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
        } else {
            pendingVisualAction = "video"
            legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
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

    LaunchedEffect(inputText, isRealtimeMode, isContactSaved) {
        if (!isRealtimeMode || !isContactSaved) {
            relayManager.clearLiveText(contactId)
            return@LaunchedEffect
        }
        if (inputText.isBlank()) {
            relayManager.clearLiveText(contactId)
            return@LaunchedEffect
        }
        if (inputText.endsWith("\n")) {
            commitTextMessage(inputText)
            return@LaunchedEffect
        }
        delay(60)
        relayManager.publishLiveText(contactId, conversationId, inputText)
        delay(1600)
        commitTextMessage(inputText)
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
            playingVideoMessageId = null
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

    val mediaCount = remember(messages) {
        messages.count { it.type == MessageType.IMAGE || it.type == MessageType.VIDEO }
    }
    val voiceCount = remember(messages) {
        messages.count { it.type == MessageType.AUDIO }
    }
    val fileCount = remember(messages) {
        messages.count { it.type == MessageType.FILE }
    }

    val filteredMessages = remember(messages, activeFilter) {
        when (activeFilter) {
            ChatContentFilter.ALL -> messages
            ChatContentFilter.MEDIA -> messages.filter { it.type == MessageType.IMAGE || it.type == MessageType.VIDEO }
            ChatContentFilter.VOICE -> messages.filter { it.type == MessageType.AUDIO }
            ChatContentFilter.FILES -> messages.filter { it.type == MessageType.FILE }
        }
    }

    val hasOutgoingLive = activeFilter == ChatContentFilter.ALL && isRealtimeMode && isContactSaved && inputText.isNotBlank()
    val hasIncomingLive = activeFilter == ChatContentFilter.ALL && incomingLiveDraft != null
    val extraLiveCount = (if (hasIncomingLive) 1 else 0) + (if (hasOutgoingLive) 1 else 0)

    LaunchedEffect(filteredMessages.size, extraLiveCount, incomingLiveDraft?.text, inputText, activeFilter) {
        val totalItems = filteredMessages.size + extraLiveCount
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    if (previewMediaMessage != null) {
        MediaViewerDialog(
            message = previewMediaMessage!!,
            context = context,
            onDismiss = { previewMediaMessage = null }
        )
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
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    )
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { permissionMissingLabel = null }) {
                    Text("Cancel")
                }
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
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteChatConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteContactConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteContactConfirm = false },
            title = { Text("Delete Contact ID & Chat?") },
            text = { Text("Remove $contactName's saved ZeroTrace ID ($contactHandle) and delete all messages from this device?") },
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
                ) {
                    Text("Delete ID & Chat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteContactConfirm = false }) {
                    Text("Cancel")
                }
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
        AlertDialog(
            onDismissRequest = { showDisappearingTimerDialog = false },
            title = { Text("Disappearing Messages") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Messages in this chat will automatically vanish after the selected duration.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            Text(label, fontSize = 14.sp, fontWeight = if (disappearingTimerMillis == duration) FontWeight.Bold else FontWeight.Normal)
                            if (disappearingTimerMillis == duration) {
                                Icon(Icons.Default.Done, contentDescription = null, tint = tokens.primaryAccent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDisappearingTimerDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (selectedMessageForOptions != null) {
        val targetMsg = selectedMessageForOptions!!
        val isOutgoingTarget = targetMsg.senderId != contactId
        val isDarkSheet = isConnectDarkTheme()
        ModalBottomSheet(
            onDismissRequest = { selectedMessageForOptions = null },
            containerColor = glassSurfaceColor(isDarkSheet, elevated = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = when (targetMsg.type) {
                        MessageType.IMAGE -> targetMsg.mediaFileName ?: "Photo"
                        MessageType.VIDEO -> targetMsg.mediaFileName ?: "Video"
                        MessageType.AUDIO -> targetMsg.mediaFileName ?: "Voice Note"
                        MessageType.FILE -> targetMsg.mediaFileName ?: "File"
                        else -> targetMsg.content.take(80)
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isOutgoingTarget && targetMsg.type != MessageType.SYSTEM) {
                    val (statusIcon, statusTint, statusLabel) = when (targetMsg.status) {
                        MessageStatus.SENDING -> Triple(Icons.Default.Schedule, ConnectCheckmarkGray, "Sending...")
                        MessageStatus.SENT -> Triple(Icons.Default.Done, ConnectCheckmarkGray, "Sent")
                        MessageStatus.DELIVERED -> Triple(Icons.Default.DoneAll, ConnectCheckmarkGray, "Delivered")
                        MessageStatus.READ -> Triple(Icons.Default.DoneAll, tokens.secondaryAccent, "Read")
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = statusLabel,
                            tint = statusTint,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Status: $statusLabel",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (targetMsg.status == MessageStatus.READ) tokens.secondaryAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                // Copy text
                if (targetMsg.content.isNotBlank()) {
                    MessageOptionRow(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy Text",
                        subtitle = "Copy message content to clipboard",
                        tint = tokens.primaryAccent,
                        onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("Message", targetMsg.content))
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            selectedMessageForOptions = null
                        }
                    )
                }

                // Save to device (media, voice, files, or text export)
                if (!targetMsg.mediaLocalPath.isNullOrBlank()) {
                    MessageOptionRow(
                        icon = Icons.Default.Download,
                        label = "Save to Device",
                        subtitle = when (targetMsg.type) {
                            MessageType.IMAGE -> "Export photo to Pictures/ZeroTrace"
                            MessageType.VIDEO -> "Export video to Movies/ZeroTrace"
                            MessageType.AUDIO -> "Export audio to Music/ZeroTrace"
                            else -> "Save file to Downloads/ZeroTrace"
                        },
                        tint = tokens.primaryAccent,
                        onClick = {
                            selectedMessageForOptions = null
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
                        }
                    )

                    MessageOptionRow(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        label = "Open Externally",
                        subtitle = "Open with another app on your device",
                        tint = MaterialTheme.colorScheme.onSurface,
                        onClick = {
                            selectedMessageForOptions = null
                            val opened = LocalMediaManager.openWithSystemViewer(
                                context = context,
                                pathOrUri = targetMsg.mediaLocalPath,
                                mimeType = targetMsg.mediaMimeType
                            )
                            if (!opened) {
                                Toast.makeText(context, "No compatible viewer found.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                } else if (targetMsg.type == MessageType.TEXT && targetMsg.content.isNotBlank()) {
                    MessageOptionRow(
                        icon = Icons.Default.Download,
                        label = "Save Text (.txt)",
                        subtitle = "Save message note to Downloads/ZeroTrace",
                        tint = tokens.primaryAccent,
                        onClick = {
                            selectedMessageForOptions = null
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
                        }
                    )
                }

                // Delete for me
                MessageOptionRow(
                    icon = Icons.Default.DeleteOutline,
                    label = "Delete for me",
                    subtitle = "Remove this message from your device only",
                    tint = tokens.error,
                    onClick = {
                        selectedMessageForOptions = null
                        if (playingMessageId == targetMsg.id) {
                            voicePlayer.stop()
                        }
                        scope.launch {
                            repository.deleteMessageForMe(targetMsg.id, conversationId)
                            Toast.makeText(context, "Deleted for you", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                // Report message to moderators (explicit user submission)
                if (targetMsg.type != MessageType.SYSTEM) {
                    MessageOptionRow(
                        icon = Icons.Default.Flag,
                        label = "Report Message",
                        subtitle = "Send only this selected message to moderators",
                        tint = tokens.warning,
                        onClick = {
                            selectedMessageForOptions = null
                            reportTargetMessage = targetMsg
                        }
                    )
                }

                // Delete for everyone (all)
                if (isOutgoingTarget && targetMsg.type != MessageType.SYSTEM) {
                    MessageOptionRow(
                        icon = Icons.Default.DeleteForever,
                        label = "Delete for everyone",
                        subtitle = "Delete from your device and remove from $contactName's device",
                        tint = tokens.error,
                        onClick = {
                            selectedMessageForOptions = null
                            if (playingMessageId == targetMsg.id) {
                                voicePlayer.stop()
                            }
                            scope.launch {
                                repository.deleteMessageForMe(targetMsg.id, conversationId)
                                relayManager.sendRevokeMessage(targetMsg.id, conversationId, contactId)
                                Toast.makeText(context, "Deleted for everyone", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }

    val isDark = isConnectDarkTheme()
    val bubbleOutgoingColor = if (isDark) ConnectOutgoingBubbleDark else ConnectOutgoingBubbleLight
    val bubbleIncomingColor = if (isDark) ConnectIncomingBubbleDark else ConnectIncomingBubbleLight

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Surface(
                    color = if (isDark) tokens.secondaryBg.copy(alpha = 0.96f) else tokens.surface.copy(alpha = 0.96f),
                    border = BorderStroke(0.6.dp, tokens.divider.copy(alpha = 0.7f))
                ) {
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

                        AvatarView(
                            name = contactName,
                            seed = contactId,
                            size = 42.dp,
                            isOnline = isContactOnline && !isBlocked,
                            photoPath = if (!isBlocked) contactAvatarPhotos[contactId] else null,
                            accentRing = isContactOnline && !isBlocked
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
                                text = when {
                                    isBlocked -> "$contactHandle • Blocked"
                                    !isContactSaved -> "$contactHandle • Save ID to reply & call"
                                    isContactOnline -> "$contactHandle • Online"
                                    livePresence != null && livePresence.lastSeen > 0L -> "$contactHandle • Last seen recently"
                                    else -> contactHandle
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = when {
                                    isBlocked -> tokens.error
                                    isContactOnline -> tokens.primaryAccent
                                    else -> tokens.secondaryText
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isContactSaved) tokens.secondaryAccent.copy(alpha = 0.14f) else tokens.surface.copy(alpha = 0.5f),
                                border = BorderStroke(0.6.dp, if (isContactSaved) tokens.secondaryAccent.copy(alpha = 0.34f) else tokens.divider),
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = isContactSaved) {
                                        if (!userModeration.canMakeCalls) {
                                            Toast.makeText(context, "Calling is restricted by an administrator.", Toast.LENGTH_LONG).show()
                                            return@clickable
                                        }
                                        if (PermissionUtils.hasVideoCallPermissions(context)) {
                                            callManager.startCall(contactId, contactName, contactId, CallType.VIDEO)
                                            onStartVideoCall()
                                        } else {
                                            videoCallPermLauncher.launch(PermissionUtils.videoCallPermissions())
                                        }
                                    }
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
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isContactSaved) tokens.primaryAccent.copy(alpha = 0.14f) else tokens.surface.copy(alpha = 0.5f),
                                border = BorderStroke(0.6.dp, if (isContactSaved) tokens.primaryAccent.copy(alpha = 0.35f) else tokens.divider),
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = isContactSaved) {
                                        if (!userModeration.canMakeCalls) {
                                            Toast.makeText(context, "Calling is restricted by an administrator.", Toast.LENGTH_LONG).show()
                                            return@clickable
                                        }
                                        if (PermissionUtils.hasMicPermission(context)) {
                                            callManager.startCall(contactId, contactName, contactId, CallType.AUDIO)
                                            onStartAudioCall()
                                        } else {
                                            audioCallPermLauncher.launch(PermissionUtils.audioCallPermissions())
                                        }
                                    }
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
                                            toggleRealtimeMode(!isRealtimeMode)
                                        }
                                    )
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
                                            if (hasDisappearingTimers) {
                                                showDisappearingTimerDialog = true
                                            } else {
                                                proUpgradeFeature = "Disappearing Messages Timer"
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isPinned) "Unpin Chat" else "Pin Chat") },
                                        leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                                        onClick = {
                                            showMoreMenu = false
                                            scope.launch { repository.setConversationPinned(conversationId, !isPinned) }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isArchived) "Unarchive Chat" else "Archive Chat") },
                                        leadingIcon = {
                                            Icon(
                                                if (isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            scope.launch {
                                                repository.setConversationArchived(conversationId, !isArchived)
                                                if (!isArchived) onBackClick()
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isLocked) "Unlock Chat" else "Lock Chat") },
                                        leadingIcon = {
                                            Icon(
                                                if (isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            showLockPinDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Report Contact", color = tokens.warning) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Flag, contentDescription = null, tint = tokens.warning)
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            showReportContactDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isBlocked) "Unblock Contact" else "Block Contact", color = if (isBlocked) tokens.primaryAccent else tokens.warning) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Block, contentDescription = null, tint = if (isBlocked) tokens.primaryAccent else tokens.warning)
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            scope.launch {
                                                val next = !isBlocked
                                                repository.setContactBlocked(contactId, next)
                                                Toast.makeText(
                                                    context,
                                                    if (next) "$contactName blocked" else "$contactName unblocked",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete Chat", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            showDeleteChatConfirm = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete Contact ID", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(Icons.Default.PersonRemove, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            showDeleteContactConfirm = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .imePadding()
            ) {
                // Top Status Strip: Device-Only + Live Send + Disappearing Timer + Custom Filter Tabs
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
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = tokens.warning,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Device-only",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = tokens.secondaryText
                                    )
                                }
                            }

                            Surface(
                                color = if (isRealtimeMode) tokens.primaryAccent.copy(alpha = 0.16f) else tokens.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    if (isRealtimeMode) 1.dp else 0.6.dp,
                                    if (isRealtimeMode) tokens.primaryAccent.copy(alpha = 0.65f) else tokens.divider
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { toggleRealtimeMode(!isRealtimeMode) }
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

                            if (disappearingTimerMillis > 0L) {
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
                                        .clickable { showDisappearingTimerDialog = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Schedule,
                                            contentDescription = "Disappearing messages timer",
                                            tint = tokens.primaryAccent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Disappears: $timerLabel",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.primaryAccent
                                        )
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
                                    ChatContentFilter.ALL -> messages.size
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

            // Message List
            if (filteredMessages.isEmpty() && !hasIncomingLive && !hasOutgoingLive) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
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
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredMessages, key = { it.id }) { msg ->
                        val isOutgoing = msg.senderId != contactId
                        val isPlayingThisAudio = playingMessageId == msg.id
                        val isPlayingThisVideo = playingVideoMessageId == msg.id
                        Box(modifier = if (reduceMotion) Modifier else Modifier.animateItem()) {
                            MessageBubbleItem(
                                message = msg,
                                isOutgoing = isOutgoing,
                                outgoingBg = bubbleOutgoingColor,
                                incomingBg = bubbleIncomingColor,
                                isAudioPlaying = isPlayingThisAudio,
                                audioProgress = if (isPlayingThisAudio) playbackProgress else 0f,
                                isVideoPlaying = isPlayingThisVideo,
                                onPlayPauseAudio = {
                                    if (msg.mediaLocalPath.isNullOrBlank()) {
                                        Toast.makeText(context, "Audio file is not stored on this device.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        playingVideoMessageId = null
                                        voicePlayer.togglePlay(msg.id, msg.mediaLocalPath)
                                    }
                                },
                                onToggleInlineVideo = {
                                    if (msg.mediaLocalPath.isNullOrBlank()) {
                                        Toast.makeText(context, "Video file is not available on this device.", Toast.LENGTH_SHORT).show()
                                    } else if (playingVideoMessageId == msg.id) {
                                        playingVideoMessageId = null
                                    } else {
                                        voicePlayer.stop()
                                        playingVideoMessageId = msg.id
                                    }
                                },
                                onStopInlineVideo = {
                                    if (playingVideoMessageId == msg.id) {
                                        playingVideoMessageId = null
                                    }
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
                                onShowOptions = {
                                    selectedMessageForOptions = msg
                                }
                            )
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

            // Media optimization progress banner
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
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = tokens.primaryAccent
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Optimizing & compressing media before sending...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Attachment Drawer: Camera Photo, Camera Video, Photo, Video, File/Docs, Audio
            AnimatedVisibility(visible = showAttachmentMenu && !isRecording) {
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AttachmentActionItem(
                                icon = Icons.Default.PhotoCamera,
                                label = "Take Photo",
                                color = tokens.secondaryAccent,
                                onClick = { launchCameraCapture(isVideo = false) }
                            )
                            AttachmentActionItem(
                                icon = Icons.Default.Videocam,
                                label = "Record Video",
                                color = tokens.tertiaryAccent,
                                onClick = { launchCameraCapture(isVideo = true) }
                            )
                            AttachmentActionItem(
                                icon = Icons.Default.Image,
                                label = "Photo",
                                color = tokens.primaryAccent,
                                onClick = { launchPhotoPicker() }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AttachmentActionItem(
                                icon = Icons.Default.VideoLibrary,
                                label = "Video",
                                color = tokens.tertiaryAccent,
                                onClick = { launchVideoPicker() }
                            )
                            AttachmentActionItem(
                                icon = Icons.Default.Description,
                                label = "File / Docs",
                                color = tokens.primaryAccent,
                                onClick = {
                                    showAttachmentMenu = false
                                    pickDocumentLauncher.launch(arrayOf("*/*"))
                                }
                            )
                            AttachmentActionItem(
                                icon = Icons.Default.AudioFile,
                                label = "Audio",
                                color = tokens.success,
                                onClick = {
                                    showAttachmentMenu = false
                                    pickAudioLauncher.launch(arrayOf("audio/*"))
                                }
                            )
                        }
                    }
                }
            }

            // Bottom Input Bar / Recording Bar / Save ID Banner / Moderation Lock
            if (!userModeration.canSendMessages) {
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
                            text = "Messaging restricted by administrator${userModeration.reason.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "."}",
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
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Save $contactName's ZeroTrace ID",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "ID: $contactHandle • Save to reply & start video/audio calls",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    repository.markContactSaved(contactId)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryAccent,
                                contentColor = tokens.onAccent
                            )
                        ) {
                            Icon(
                                Icons.Default.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save ID", fontWeight = FontWeight.Bold)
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
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.FiberManualRecord,
                            contentDescription = "Recording",
                            tint = tokens.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Recording ${LocalMediaManager.formatDuration(recordingSeconds)}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { voiceRecorder.stopAndDiscard() }
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Cancel",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel", color = MaterialTheme.colorScheme.error)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                val saved = voiceRecorder.stopAndSave()
                                if (saved != null) {
                                    sendStoredMedia(saved, isVoiceRecording = true)
                                } else {
                                    Toast.makeText(context, "Voice note was too short.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(tokens.primaryAccent)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Voice Note",
                                tint = tokens.onAccent,
                                modifier = Modifier.size(20.dp)
                            )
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
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (showAttachmentMenu) tokens.primaryAccent.copy(alpha = 0.16f) else tokens.surface,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showAttachmentMenu = !showAttachmentMenu }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (showAttachmentMenu) Icons.Default.Close else Icons.Default.Add,
                                    contentDescription = "Attachments",
                                    tint = if (showAttachmentMenu) tokens.primaryAccent else tokens.secondaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (inputText.isBlank()) {
                            Box(modifier = Modifier.padding(start = 6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = tokens.surface,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { showQuickCameraMenu = true }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.PhotoCamera,
                                            contentDescription = "Camera Capture",
                                            tint = tokens.secondaryText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showQuickCameraMenu,
                                    onDismissRequest = { showQuickCameraMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Take Photo") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.PhotoCamera,
                                                contentDescription = null,
                                                tint = tokens.primaryAccent
                                            )
                                        },
                                        onClick = { launchCameraCapture(isVideo = false) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Record Video") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Videocam,
                                                contentDescription = null,
                                                tint = tokens.secondaryAccent
                                            )
                                        },
                                        onClick = { launchCameraCapture(isVideo = true) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp),
                            placeholder = {
                                Text(
                                    text = if (isRealtimeMode) "Type to send live in real time..." else "Message, media, or file...",
                                    fontSize = 14.5.sp,
                                    color = tokens.secondaryText
                                )
                            },
                            shape = RoundedCornerShape(20.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (inputText.isNotBlank()) {
                                        commitTextMessage(inputText)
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
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(tokens.accentGradient)
                                .clickable {
                                    if (hasText) {
                                        commitTextMessage(inputText)
                                    } else {
                                        showAttachmentMenu = false
                                        if (PermissionUtils.hasMicPermission(context)) {
                                            if (!voiceRecorder.startRecording()) {
                                                Toast.makeText(context, "Unable to start microphone recording.", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            micNotePermLauncher.launch(PermissionUtils.audioCallPermissions())
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    hasText && isRealtimeMode -> Icons.Default.Bolt
                                    hasText -> Icons.AutoMirrored.Filled.Send
                                    else -> Icons.Default.Mic
                                },
                                contentDescription = when {
                                    hasText && isRealtimeMode -> "Live Send"
                                    hasText -> "Send"
                                    else -> "Record Voice Note"
                                },
                                tint = tokens.onAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun MessageOptionRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.08f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tint
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubbleItem(
    message: Message,
    isOutgoing: Boolean,
    outgoingBg: Color,
    incomingBg: Color,
    isAudioPlaying: Boolean = false,
    audioProgress: Float = 0f,
    isVideoPlaying: Boolean = false,
    onPlayPauseAudio: () -> Unit = {},
    onToggleInlineVideo: () -> Unit = {},
    onStopInlineVideo: () -> Unit = {},
    onOpenMediaViewer: () -> Unit = {},
    onOpenFileExternally: () -> Unit = {},
    onShowOptions: () -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val isDark = isConnectDarkTheme()
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val formattedTime = timeFormatter.format(Date(message.timestamp))

    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
    } else {
        RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
    }
    val bubbleBrush = if (isOutgoing && isDark) {
        Brush.linearGradient(listOf(Color(0xFF0A3973), Color(0xFF0E4D99)))
    } else if (isOutgoing) {
        Brush.linearGradient(listOf(outgoingBg, outgoingBg))
    } else {
        Brush.linearGradient(listOf(incomingBg, incomingBg))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = Color.Transparent,
            shape = bubbleShape,
            border = BorderStroke(
                width = 0.85.dp,
                color = if (isOutgoing) {
                    tokens.primaryAccent.copy(alpha = if (isDark) 0.34f else 0.38f)
                } else {
                    if (isDark) tokens.divider else Color.White.copy(alpha = 0.7f)
                }
            ),
            shadowElevation = if (isDark) 2.dp else 1.dp,
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .clip(bubbleShape)
                .background(bubbleBrush)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onShowOptions
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                when (message.type) {
                    MessageType.IMAGE -> {
                        val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = message.mediaLocalPath) {
                            value = LocalMediaManager.loadPreviewBitmap(context, message.mediaLocalPath, isVideo = false)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 230.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .combinedClickable(
                                    onClick = { onOpenMediaViewer() },
                                    onLongClick = onShowOptions
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (previewBitmap != null) {
                                Image(
                                    bitmap = previewBitmap!!.asImageBitmap(),
                                    contentDescription = message.mediaFileName ?: "Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Default.Image,
                                        contentDescription = null,
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Tap to view photo",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = message.mediaFileName ?: message.content,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (message.mediaSizeBytes != null) {
                            Text(
                                text = "Photo • ${LocalMediaManager.formatFileSize(message.mediaSizeBytes)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    MessageType.VIDEO -> {
                        val videoPath = message.mediaLocalPath
                        if (videoPath.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.mainBg)
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = onShowOptions
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Videocam,
                                        contentDescription = null,
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Video unavailable on this device",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        } else if (isVideoPlaying) {
                            InlineExoVideoPlayer(
                                path = videoPath,
                                mimeType = message.mediaMimeType,
                                context = context,
                                onPlaybackFinished = onStopInlineVideo,
                                onOpenFullscreen = {
                                    onStopInlineVideo()
                                    onOpenMediaViewer()
                                }
                            )
                        } else {
                            val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = videoPath) {
                                value = LocalMediaManager.loadPreviewBitmap(context, videoPath, isVideo = true)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.mainBg)
                                    .combinedClickable(
                                        onClick = onToggleInlineVideo,
                                        onLongClick = onShowOptions
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumbBitmap != null) {
                                    Image(
                                        bitmap = thumbBitmap!!.asImageBitmap(),
                                        contentDescription = message.mediaFileName ?: "Video",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "Play Video",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenMediaViewer,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                ) {
                                    Icon(
                                        Icons.Default.Fullscreen,
                                        contentDescription = "Fullscreen",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (message.mediaDurationSeconds != null) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp)
                                    ) {
                                        Text(
                                            text = "🎬 ${LocalMediaManager.formatDuration(message.mediaDurationSeconds)}",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = message.mediaFileName ?: message.content,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (message.mediaSizeBytes != null) {
                            Text(
                                text = "Video • ${LocalMediaManager.formatFileSize(message.mediaSizeBytes)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    MessageType.AUDIO -> {
                        val heights = remember {
                            listOf(8, 14, 18, 12, 6, 16, 10, 18, 14, 8, 12, 16, 10, 14, 6, 15, 11, 9)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = onPlayPauseAudio,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(tokens.primaryAccent)
                            ) {
                                Icon(
                                    imageVector = if (isAudioPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isAudioPlaying) "Pause" else "Play",
                                    tint = tokens.onAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    heights.forEachIndexed { idx, h ->
                                        val barFraction = idx.toFloat() / heights.size.toFloat()
                                        val isActiveBar = isAudioPlaying && audioProgress >= barFraction
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .height(h.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(
                                                    if (isActiveBar) tokens.primaryAccent
                                                    else tokens.primaryAccent.copy(alpha = 0.38f)
                                                )
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                val durationLabel = message.mediaDurationSeconds?.let {
                                    LocalMediaManager.formatDuration(it)
                                } ?: "Audio"
                                val sizeLabel = message.mediaSizeBytes?.let {
                                    " • ${LocalMediaManager.formatFileSize(it)}"
                                }.orEmpty()
                                val titleLabel = message.mediaFileName?.takeIf { !it.startsWith("voice_") } ?: "Voice note"
                                Text(
                                    text = "$durationLabel • $titleLabel$sizeLabel",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!message.mediaLocalPath.isNullOrBlank()) {
                                IconButton(
                                    onClick = onOpenFileExternally,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Open externally",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    MessageType.FILE -> {
                        val fileName = message.mediaFileName ?: message.content.removePrefix("📎 File: ").substringBefore(" (")
                        val ext = fileName.substringAfterLast('.', "FILE").uppercase().take(5)
                        val badgeColor = fileBadgeColor(ext)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = { onOpenFileExternally() },
                                    onLongClick = onShowOptions
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = badgeColor,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = ext,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fileName,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    val sizeLabel = LocalMediaManager.formatFileSize(message.mediaSizeBytes)
                                    val mimeShort = message.mediaMimeType?.substringAfter('/')?.uppercase() ?: ext
                                    Text(
                                        text = "$sizeLabel • $mimeShort • Tap to open",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open File",
                                    tint = tokens.primaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = message.content,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = if (!message.mediaLocalPath.isNullOrBlank()) {
                                Modifier.combinedClickable(
                                    onClick = { onOpenFileExternally() },
                                    onLongClick = onShowOptions
                                )
                            } else {
                                Modifier
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreHoriz,
                        contentDescription = "Message Options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onShowOptions)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = formattedTime,
                        style = ZeroTraceNumericStyle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isOutgoing) {
                        Spacer(modifier = Modifier.width(4.dp))
                        when (message.status) {
                            MessageStatus.SENDING -> {
                                Icon(
                                    Icons.Default.Schedule,
                                    contentDescription = "Sending",
                                    tint = ConnectCheckmarkGray.copy(alpha = 0.75f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            MessageStatus.SENT -> {
                                Icon(
                                    Icons.Default.Done,
                                    contentDescription = "Sent",
                                    tint = ConnectCheckmarkGray,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            MessageStatus.DELIVERED -> {
                                Icon(
                                    Icons.Default.DoneAll,
                                    contentDescription = "Delivered",
                                    tint = ConnectCheckmarkGray,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            MessageStatus.READ -> {
                                Icon(
                                    Icons.Default.DoneAll,
                                    contentDescription = "Read",
                                    tint = tokens.secondaryAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineExoVideoPlayer(
    path: String,
    mimeType: String?,
    context: Context,
    onPlaybackFinished: () -> Unit,
    onOpenFullscreen: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val videoUri = remember(path) {
        LocalMediaManager.resolvePlayableUri(context, path)
    }

    if (videoUri == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.mainBg),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Video file not found locally.", color = Color.White, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(onClick = onPlaybackFinished) {
                    Text("Close", color = tokens.primaryAccent)
                }
            }
        }
        return
    }

    var isPlaying by remember(videoUri) { mutableStateOf(true) }
    var isMuted by remember(videoUri) { mutableStateOf(false) }
    var progress by remember(videoUri) { mutableFloatStateOf(0f) }
    var positionMs by remember(videoUri) { mutableLongStateOf(0L) }
    var durationMs by remember(videoUri) { mutableLongStateOf(0L) }
    var errorMessage by remember(videoUri) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onPlaybackFinished()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMessage = error.localizedMessage ?: "Unable to play video."
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.setVideoTextureView(null)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, errorMessage) {
        while (errorMessage == null) {
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = dur
            positionMs = pos
            progress = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            delay(250)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .clickable {
                if (errorMessage == null) {
                    val nextPlay = !exoPlayer.playWhenReady
                    exoPlayer.playWhenReady = nextPlay
                    isPlaying = nextPlay
                }
            }
    ) {
        if (errorMessage != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = errorMessage ?: "Unable to play video.",
                    color = Color.White,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            LocalMediaManager.openWithSystemViewer(
                                context = context,
                                pathOrUri = path,
                                mimeType = mimeType
                            )
                        }
                    ) {
                        Text("Open", color = tokens.secondaryAccent)
                    }
                    TextButton(onClick = onPlaybackFinished) {
                        Text("Close", color = Color.White.copy(alpha = 0.8f))
                    }
                }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).also { tv ->
                        exoPlayer.setVideoTextureView(tv)
                    }
                },
                update = { tv ->
                    exoPlayer.setVideoTextureView(tv)
                },
                onRelease = {
                    exoPlayer.setVideoTextureView(null)
                },
                modifier = Modifier.fillMaxSize()
            )

            // Top-right fullscreen & close controls
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        isMuted = !isMuted
                        exoPlayer.volume = if (isMuted) 0f else 1f
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Unmute" else "Mute",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onOpenFullscreen,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        Icons.Default.Fullscreen,
                        contentDescription = "Fullscreen",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onPlaybackFinished,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Stop Video",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (!isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Resume Video",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = LocalMediaManager.formatDuration((positionMs / 1000L).toInt()),
                        color = Color.White,
                        fontSize = 10.sp
                    )
                    Text(
                        text = LocalMediaManager.formatDuration((durationMs / 1000L).toInt()),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 10.sp
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = tokens.primaryAccent,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

@Composable
private fun MediaViewerDialog(
    message: Message,
    context: Context,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = message.mediaFileName ?: "Media",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = LocalMediaManager.formatFileSize(message.mediaSizeBytes),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }
                    TextButton(
                        onClick = {
                            val opened = LocalMediaManager.openWithSystemViewer(
                                context = context,
                                pathOrUri = message.mediaLocalPath,
                                mimeType = message.mediaMimeType
                            )
                            if (!opened) {
                                Toast.makeText(context, "Unable to open externally.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = tokens.secondaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open", color = tokens.secondaryAccent)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val path = message.mediaLocalPath
                    if (path.isNullOrBlank()) {
                        Text("Media file is not available locally.", color = Color.White)
                    } else if (message.type == MessageType.VIDEO) {
                        val videoUri = remember(path) {
                            LocalMediaManager.resolvePlayableUri(context, path)
                        }
                        if (videoUri != null) {
                            var playbackError by remember(videoUri) { mutableStateOf<String?>(null) }
                            val exoPlayer = remember(videoUri) {
                                ExoPlayer.Builder(context).build().apply {
                                    setMediaItem(MediaItem.fromUri(videoUri))
                                    prepare()
                                    playWhenReady = true
                                }
                            }
                            DisposableEffect(exoPlayer) {
                                val listener = object : Player.Listener {
                                    override fun onPlayerError(error: PlaybackException) {
                                        playbackError = error.localizedMessage ?: "Unable to play video."
                                    }
                                }
                                exoPlayer.addListener(listener)
                                onDispose {
                                    exoPlayer.removeListener(listener)
                                    exoPlayer.release()
                                }
                            }
                            if (playbackError != null) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Text(playbackError!!, color = Color.White)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(
                                        onClick = {
                                            LocalMediaManager.openWithSystemViewer(
                                                context = context,
                                                pathOrUri = path,
                                                mimeType = message.mediaMimeType
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.primaryAccent,
                                            contentColor = tokens.onAccent
                                        )
                                    ) {
                                        Text("Open in External Player")
                                    }
                                }
                            } else {
                                AndroidView(
                                    factory = { ctx ->
                                        (LayoutInflater.from(ctx).inflate(R.layout.view_exo_texture_player, null) as PlayerView).apply {
                                            player = exoPlayer
                                            keepScreenOn = true
                                        }
                                    },
                                    update = { playerView ->
                                        if (playerView.player !== exoPlayer) {
                                            playerView.player = exoPlayer
                                        }
                                    },
                                    onRelease = { playerView ->
                                        playerView.player = null
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Text("Unable to play video.", color = Color.White)
                        }
                    } else {
                        val fullBitmap by produceState<Bitmap?>(initialValue = null, key1 = path) {
                            value = LocalMediaManager.loadPreviewBitmap(context, path, isVideo = false)
                        }
                        if (fullBitmap != null) {
                            Image(
                                bitmap = fullBitmap!!.asImageBitmap(),
                                contentDescription = message.mediaFileName ?: "Photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text("Unable to render image.", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AttachmentActionItem(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(color)
        ) {
            Icon(icon, contentDescription = label, tint = Color.White)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun LiveStreamingBubbleItem(
    text: String,
    isOutgoing: Boolean,
    label: String,
    outgoingBg: Color,
    incomingBg: Color
) {
    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    }

    val tokens = LocalZeroTraceTokens.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = (if (isOutgoing) outgoingBg else incomingBg).copy(alpha = 0.85f),
            shape = bubbleShape,
            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.7f)),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(0.84f)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Bolt,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryAccent
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = text,
                    fontSize = 15.sp,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private fun fileBadgeColor(ext: String): Color = when (ext.uppercase()) {
    "PDF" -> Color(0xFFFF647C)
    "DOC", "DOCX", "TXT", "RTF" -> Color(0xFF0878F9)
    "XLS", "XLSX", "CSV" -> Color(0xFF35D6A0)
    "PPT", "PPTX" -> Color(0xFF56A9FF)
    "ZIP", "RAR", "7Z", "TAR" -> Color(0xFF19C8FF)
    "APK" -> Color(0xFF183B5B)
    else -> Color(0xFF294966)
}
