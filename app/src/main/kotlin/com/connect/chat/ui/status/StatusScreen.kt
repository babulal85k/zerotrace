package com.connect.chat.ui.status

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import com.connect.chat.ui.common.FeatureDisabledPlaceholder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.toColorInt
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.connect.chat.R
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.StoredMediaInfo
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusItem
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ThemeDefaults
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.blueGlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private data class StatusGroup(
    val ownerId: String,
    val ownerName: String,
    val ownerAvatarSeed: String,
    val items: List<StatusItem>,
    val hasUnviewed: Boolean,
    val latestTimestamp: Long
)

private val STATUS_BG_PALETTE = listOf(
    "#0B2038",
    "#084B9E",
    "#102B46",
    "#0E6BA8",
    "#183B5B",
    "#063554",
    "#0D47A1"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusTabContent(
    myUserId: String,
    myName: String,
    myAvatarSeed: String,
    myAvatarPhotoPath: String?,
    contactAvatarPhotos: Map<String, String> = emptyMap(),
    savedContactsCount: Int,
    statuses: List<StatusItem>,
    canPostStatus: Boolean = true,
    isFeatureEnabled: Boolean = true,
    openCreatorTrigger: Int = 0,
    onCreateTextStatus: suspend (text: String, bgHex: String) -> Unit,
    onCreateMediaStatus: suspend (info: StoredMediaInfo, caption: String) -> Unit,
    onMarkStatusViewed: (statusId: String) -> Unit,
    onDeleteMyStatus: (statusId: String) -> Unit,
    onReplyToStatus: (ownerId: String, ownerName: String, replyText: String) -> Unit
) {
    if (!isFeatureEnabled) {
        FeatureDisabledPlaceholder(
            title = "Status Stories Disabled",
            message = "24-hour status stories have been temporarily disabled by the administrator.",
            icon = Icons.Default.AutoAwesome
        )
        return
    }
    val context = LocalContext.current
    val themeConfig = LocalThemeConfig.current
    val dims = themeConfig.dimensions
    val shapes = themeConfig.shapes
    val effects = themeConfig.effects
    val tokens = LocalZeroTraceTokens.current
    val scope = rememberCoroutineScope()

    var showCreatorSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showTextComposer by remember { mutableStateOf(false) }
    var pendingMediaDraft by remember { mutableStateOf<StoredMediaInfo?>(null) }
    var activeViewerGroup by remember { mutableStateOf<StatusGroup?>(null) }
    var isOptimizingMedia by remember { mutableStateOf(false) }
    var permissionMissingLabel by remember { mutableStateOf<String?>(null) }
    var pendingVisualAction by remember { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraAction by rememberSaveable { mutableStateOf<String?>(null) }

    fun requireCanPostStatus(): Boolean {
        if (canPostStatus) return true
        Toast.makeText(context, "Posting status updates is restricted by an administrator.", Toast.LENGTH_LONG).show()
        return false
    }

    LaunchedEffect(openCreatorTrigger) {
        if (openCreatorTrigger > 0) {
            if (requireCanPostStatus()) {
                showCreatorSheet = true
            }
        }
    }

    val myStatuses = remember(statuses, myUserId) {
        statuses.filter { it.ownerId == myUserId }.sortedBy { it.timestamp }
    }

    val contactGroups = remember(statuses, myUserId) {
        statuses
            .filter { it.ownerId != myUserId }
            .groupBy { it.ownerId }
            .map { (ownerId, items) ->
                val sorted = items.sortedBy { it.timestamp }
                val latest = sorted.last()
                StatusGroup(
                    ownerId = ownerId,
                    ownerName = latest.ownerName,
                    ownerAvatarSeed = latest.ownerAvatarSeed,
                    items = sorted,
                    hasUnviewed = sorted.any { !it.isViewed },
                    latestTimestamp = latest.timestamp
                )
            }
            .sortedWith(
                compareByDescending<StatusGroup> { it.hasUnviewed }
                    .thenByDescending { it.latestTimestamp }
            )
    }

    val recentGroups = remember(contactGroups) { contactGroups.filter { it.hasUnviewed } }
    val viewedGroups = remember(contactGroups) { contactGroups.filter { !it.hasUnviewed } }

    fun handlePickedMediaUri(uri: Uri) {
        scope.launch {
            isOptimizingMedia = true
            try {
                val stored = LocalMediaManager.copyUriToLocalVault(context, uri)
                if (stored != null && (stored.messageType == MessageType.IMAGE || stored.messageType == MessageType.VIDEO)) {
                    pendingMediaDraft = stored
                } else {
                    Toast.makeText(context, "Please select an image or video.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                isOptimizingMedia = false
            }
        }
    }

    fun handleCapturedMediaFile(filePath: String?, isVideo: Boolean) {
        if (filePath.isNullOrBlank()) return
        val file = File(filePath)
        scope.launch {
            isOptimizingMedia = true
            try {
                val stored = LocalMediaManager.ingestCapturedFileToVault(context, file, isVideo)
                if (stored != null) {
                    pendingMediaDraft = stored
                } else {
                    Toast.makeText(context, "Unable to process captured media.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                isOptimizingMedia = false
            }
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handlePickedMediaUri(uri)
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handlePickedMediaUri(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val path = pendingCameraFilePath
        pendingCameraFilePath = null
        if (success && !path.isNullOrBlank()) {
            handleCapturedMediaFile(path, isVideo = false)
        } else if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val path = pendingCameraFilePath
        pendingCameraFilePath = null
        if (success && !path.isNullOrBlank()) {
            handleCapturedMediaFile(path, isVideo = true)
        } else if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }

    fun startCameraCapture(isVideo: Boolean) {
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
            Toast.makeText(context, "No camera app available.", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingCameraAction
        pendingCameraAction = null
        if (results.values.all { it }) {
            when (action) {
                "photo" -> startCameraCapture(isVideo = false)
                "video" -> startCameraCapture(isVideo = true)
            }
        } else {
            permissionMissingLabel = "Camera permission is required to capture status photos and videos."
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
            permissionMissingLabel = "Media permission is required to pick photos and videos."
        }
    }

    fun launchCamera(isVideo: Boolean) {
        showCreatorSheet = false
        if (PermissionUtils.hasCameraPermission(context)) {
            startCameraCapture(isVideo)
        } else {
            pendingCameraAction = if (isVideo) "video" else "photo"
            cameraPermLauncher.launch(PermissionUtils.cameraPermissions())
        }
    }

    fun launchGallery(isVideo: Boolean) {
        showCreatorSheet = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || PermissionUtils.hasMediaAccess(context)) {
            if (isVideo) {
                pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            } else {
                pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        } else {
            pendingVisualAction = if (isVideo) "video" else "photo"
            legacyMediaPermLauncher.launch(PermissionUtils.mediaAndFilePermissions())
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
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    )
                ) {
                    Text("Open Settings", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { permissionMissingLabel = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPrivacySheet) {
        ZeroTraceModalBottomSheet(
            onDismissRequest = { showPrivacySheet = false },
            containerColor = if (tokens.isDark) tokens.secondaryBg else tokens.surface
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.primaryAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Status Privacy Settings",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryText
                    )
                }
                Text(
                    text = "Control who can receive and view your 24-hour status updates.",
                    fontSize = 12.sp,
                    color = tokens.secondaryText
                )
                HorizontalDivider(color = tokens.divider)

                Surface(
                    shape = ZeroTraceRadius.cardShape,
                    color = tokens.primaryAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = tokens.primaryAccent)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Saved Contacts Only ($savedContactsCount)",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.primaryText
                            )
                            Text(
                                text = "Active: Status payloads are dispatched only to saved contacts and hidden from unsaved senders. Auto-expires after 24 hours.",
                                fontSize = 11.5.sp,
                                color = tokens.secondaryText
                            )
                        }
                    }
                }

                StatusUnavailablePrivacyOption(
                    title = "My Contacts Except...",
                    reason = "Unavailable — custom exclusion lists require server-side ACL distribution"
                )
                StatusUnavailablePrivacyOption(
                    title = "Only Share With...",
                    reason = "Unavailable — selective audience lists require server-side ACL distribution"
                )
            }
        }
    }

    if (showCreatorSheet && canPostStatus) {
        ZeroTraceModalBottomSheet(
            onDismissRequest = { showCreatorSheet = false },
            containerColor = if (tokens.isDark) tokens.secondaryBg else tokens.surface
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "New Status Story",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryText
                )
                Text(
                    text = "Visible to your $savedContactsCount saved contacts only • Expires in 24h",
                    fontSize = 12.sp,
                    color = tokens.primaryAccent
                )
                HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 4.dp))

                StatusCreatorOptionRow(
                    icon = Icons.Default.Edit,
                    title = "Text Story",
                    subtitle = "Write a full-bleed dark-gradient card",
                    accent = tokens.primaryAccent,
                    onClick = {
                        showCreatorSheet = false
                        showTextComposer = true
                    }
                )
                StatusCreatorOptionRow(
                    icon = Icons.Default.PhotoCamera,
                    title = "Take Photo",
                    subtitle = "Capture a photo with your camera",
                    accent = tokens.secondaryAccent,
                    onClick = { launchCamera(isVideo = false) }
                )
                StatusCreatorOptionRow(
                    icon = Icons.Default.Videocam,
                    title = "Record Video",
                    subtitle = "Record a short video (auto-compressed)",
                    accent = tokens.tertiaryAccent,
                    onClick = { launchCamera(isVideo = true) }
                )
                StatusCreatorOptionRow(
                    icon = Icons.Default.Image,
                    title = "Choose Photo",
                    subtitle = "Pick a photo from your device",
                    accent = tokens.primaryAccent,
                    onClick = { launchGallery(isVideo = false) }
                )
                StatusCreatorOptionRow(
                    icon = Icons.Default.VideoLibrary,
                    title = "Choose Video",
                    subtitle = "Pick a video from your device",
                    accent = tokens.success,
                    onClick = { launchGallery(isVideo = true) }
                )
            }
        }
    }

    if (showTextComposer) {
        TextStatusComposerDialog(
            savedContactsCount = savedContactsCount,
            onDismiss = { showTextComposer = false },
            onPost = { text, bgHex ->
                showTextComposer = false
                scope.launch {
                    onCreateTextStatus(text, bgHex)
                    Toast.makeText(
                        context,
                        if (savedContactsCount > 0) "Status shared with $savedContactsCount saved contacts"
                        else "Status saved locally (add saved contacts to share)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    pendingMediaDraft?.let { draft ->
        MediaStatusCaptionDialog(
            media = draft,
            savedContactsCount = savedContactsCount,
            onDismiss = { pendingMediaDraft = null },
            onPost = { caption ->
                pendingMediaDraft = null
                scope.launch {
                    onCreateMediaStatus(draft, caption)
                    Toast.makeText(
                        context,
                        if (savedContactsCount > 0) "Status shared with $savedContactsCount saved contacts"
                        else "Status saved locally (add saved contacts to share)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    activeViewerGroup?.let { group ->
        val latestGroup = remember(statuses, group.ownerId) {
            val freshItems = statuses.filter { it.ownerId == group.ownerId }.sortedBy { it.timestamp }
            if (freshItems.isEmpty()) null else group.copy(items = freshItems)
        }
        if (latestGroup == null) {
            activeViewerGroup = null
        } else {
            StatusViewerDialog(
                group = latestGroup,
                isOwnStatus = latestGroup.ownerId == myUserId,
                avatarPhotoPath = if (latestGroup.ownerId == myUserId) myAvatarPhotoPath else contactAvatarPhotos[latestGroup.ownerId],
                context = context,
                onDismiss = { activeViewerGroup = null },
                onMarkViewed = onMarkStatusViewed,
                onDeleteStatus = onDeleteMyStatus,
                onReply = { replyText ->
                    onReplyToStatus(latestGroup.ownerId, latestGroup.ownerName, replyText)
                    Toast.makeText(context, "Reply sent to ${latestGroup.ownerName}", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = dims.listBottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(dims.sectionGap)
    ) {
        // Top Compact Privacy Bar + Quick Compose Actions
        item(key = "status_privacy_pill") {
            Surface(
                shape = shapes.cardShape,
                color = tokens.surface.copy(alpha = 0.86f),
                border = BorderStroke(effects.cardBorderWidth, tokens.divider),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dims.cardHorizontalMargin)
                    .clip(shapes.cardShape)
                    .clickable { showPrivacySheet = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.primaryAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.People,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Saved Contacts Audience",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.primaryText
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            ZeroTraceStatusChip(text = "$savedContactsCount SAVED")
                        }
                        Text(
                            text = "Auto-expires in 24h • Hidden from unsaved IDs",
                            fontSize = 11.sp,
                            color = tokens.secondaryText
                        )
                    }
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Status Privacy Settings",
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Optimization banner
        item(key = "status_optimizing_banner") {
            AnimatedVisibility(visible = isOptimizingMedia) {
                GlassCard(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = tokens.primaryAccent
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Optimizing & compressing status media...",
                            fontSize = 12.sp,
                            color = tokens.primaryText
                        )
                    }
                }
            }
        }

        // Story-Style Horizontal Carousel
        item(key = "story_carousel_header", contentType = "section_header") {
            ZeroTraceSectionTag(
                label = "Story Reel",
                trailing = if (contactGroups.isEmpty()) "24h Ephemeral" else "${recentGroups.size} unseen • ${contactGroups.size} contacts",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            )
        }

        item(key = "story_carousel", contentType = "story_carousel") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "my_story_tile", contentType = "my_story_tile") {
                    MyStoryTile(
                        myName = myName,
                        myAvatarSeed = myAvatarSeed,
                        myAvatarPhotoPath = myAvatarPhotoPath,
                        myStatuses = myStatuses,
                        context = context,
                        onOpenViewer = {
                            if (myStatuses.isNotEmpty()) {
                                activeViewerGroup = StatusGroup(
                                    ownerId = myUserId,
                                    ownerName = myName,
                                    ownerAvatarSeed = myAvatarSeed,
                                    items = myStatuses,
                                    hasUnviewed = false,
                                    latestTimestamp = myStatuses.last().timestamp
                                )
                            } else if (requireCanPostStatus()) {
                                showCreatorSheet = true
                            }
                        },
                        onAddStatus = {
                            if (requireCanPostStatus()) {
                                showCreatorSheet = true
                            }
                        }
                    )
                }

                items(contactGroups, key = { "story_tile_${it.ownerId}" }, contentType = { "contact_story_tile" }) { group ->
                    ContactStoryTile(
                        group = group,
                        avatarPhotoPath = contactAvatarPhotos[group.ownerId],
                        context = context,
                        onClick = { activeViewerGroup = group }
                    )
                }
            }
        }

        // Quick Story Compose Strip
        item(key = "quick_compose_strip", contentType = "quick_compose_strip") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickStoryActionPill(
                    icon = Icons.Default.Edit,
                    label = "Text",
                    accent = tokens.primaryAccent,
                    onClick = { if (requireCanPostStatus()) showTextComposer = true },
                    modifier = Modifier.weight(1f)
                )
                QuickStoryActionPill(
                    icon = Icons.Default.PhotoCamera,
                    label = "Camera",
                    accent = tokens.secondaryAccent,
                    onClick = { if (requireCanPostStatus()) launchCamera(isVideo = false) },
                    modifier = Modifier.weight(1f)
                )
                QuickStoryActionPill(
                    icon = Icons.Default.Image,
                    label = "Gallery",
                    accent = tokens.tertiaryAccent,
                    onClick = { if (requireCanPostStatus()) launchGallery(isVideo = false) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // My Active Updates Management Section (if user posted any)
        if (myStatuses.isNotEmpty()) {
            item(key = "my_active_hdr", contentType = "section_header") {
                ZeroTraceSectionTag(
                    label = "My Active Updates",
                    trailing = "${myStatuses.size} active",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                )
            }
            items(myStatuses, key = { "my_item_${it.id}" }, contentType = { "my_status_row" }) { item ->
                GlassCard(
                    shape = ZeroTraceRadius.cardShape,
                    elevated = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .clip(ZeroTraceRadius.cardShape)
                        .clickable {
                            activeViewerGroup = StatusGroup(
                                ownerId = myUserId,
                                ownerName = myName,
                                ownerAvatarSeed = myAvatarSeed,
                                items = myStatuses,
                                hasUnviewed = false,
                                latestTimestamp = myStatuses.last().timestamp
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusMiniPreview(item = item, context = context)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (item.mediaType) {
                                    StatusMediaType.TEXT -> item.textContent
                                    StatusMediaType.IMAGE -> item.caption.ifBlank { "Photo story" }
                                    StatusMediaType.VIDEO -> item.caption.ifBlank { "Video story" }
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${formatRelativeTime(item.timestamp)} • ${formatRemainingExpiry(item.expiresAt)}",
                                style = ZeroTraceNumericStyle,
                                fontSize = 11.5.sp,
                                color = tokens.secondaryText
                            )
                        }
                        IconButton(
                            onClick = { onDeleteMyStatus(item.id) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Delete Status",
                                tint = tokens.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        if (recentGroups.isNotEmpty()) {
            item(key = "recent_header", contentType = "section_header") {
                ZeroTraceSectionTag(
                    label = "Recent Updates",
                    trailing = "${recentGroups.size} unseen",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                )
            }
            items(recentGroups, key = { "recent_${it.ownerId}" }, contentType = { "status_group_row" }) { group ->
                StatusGroupRow(
                    group = group,
                    avatarPhotoPath = contactAvatarPhotos[group.ownerId],
                    context = context,
                    onClick = { activeViewerGroup = group }
                )
            }
        }

        if (viewedGroups.isNotEmpty()) {
            item(key = "viewed_header", contentType = "section_header") {
                ZeroTraceSectionTag(
                    label = "Viewed Updates",
                    trailing = "${viewedGroups.size}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                )
            }
            items(viewedGroups, key = { "viewed_${it.ownerId}" }, contentType = { "status_group_row" }) { group ->
                StatusGroupRow(
                    group = group,
                    avatarPhotoPath = contactAvatarPhotos[group.ownerId],
                    context = context,
                    onClick = { activeViewerGroup = group }
                )
            }
        }

        if (recentGroups.isEmpty() && viewedGroups.isEmpty()) {
            item(key = "empty_contact_statuses", contentType = "empty_statuses") {
                GlassCard(
                    shape = ZeroTraceRadius.elevatedCardShape,
                    elevated = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(tokens.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.People,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No status stories from saved contacts",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = tokens.primaryText,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "When saved contacts publish a 24-hour text, photo, or video story, it appears in your Story Reel above.",
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 17.sp,
                            color = tokens.secondaryText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MyStoryTile(
    myName: String,
    myAvatarSeed: String,
    myAvatarPhotoPath: String?,
    myStatuses: List<StatusItem>,
    context: Context,
    onOpenViewer: () -> Unit,
    onAddStatus: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val latest = myStatuses.lastOrNull()
    val hasActive = latest != null

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = tokens.surface,
        border = BorderStroke(
            width = if (hasActive) 1.5.dp else 0.9.dp,
            brush = if (hasActive) tokens.accentGradient else Brush.linearGradient(listOf(tokens.divider, tokens.divider))
        ),
        modifier = Modifier
            .width(104.dp)
            .height(148.dp)
            .then(if (hasActive) Modifier.blueGlow(tokens.primaryAccent, alpha = 0.16f) else Modifier)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenViewer)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (latest != null) {
                StoryCardBackdrop(item = latest, context = context)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(tokens.elevatedSurface.copy(alpha = 0.72f), tokens.surface)
                            )
                        )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                        )
                    )
            )

            // Top-left avatar + Top-right "+" quick add button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                AvatarView(
                    name = myName,
                    seed = myAvatarSeed,
                    size = 34.dp,
                    showOnlineBadge = false,
                    accentRing = hasActive,
                    photoPath = myAvatarPhotoPath
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(tokens.accentGradient)
                        .clickable(onClick = onAddStatus),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Add Status",
                        tint = tokens.onAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = "My Status",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = if (hasActive) "${myStatuses.size} active" else "Tap to post",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = tokens.primaryAccent
                )
            }
        }
    }
}

@Composable
private fun ContactStoryTile(
    group: StatusGroup,
    avatarPhotoPath: String?,
    context: Context,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val latest = group.items.last()
    val borderBrush = if (group.hasUnviewed) {
        tokens.accentGradient
    } else {
        Brush.linearGradient(listOf(tokens.divider, tokens.divider))
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = tokens.surface,
        border = BorderStroke(if (group.hasUnviewed) 1.8.dp else 0.9.dp, borderBrush),
        modifier = Modifier
            .width(104.dp)
            .height(148.dp)
            .then(if (group.hasUnviewed) Modifier.blueGlow(tokens.primaryAccent, alpha = 0.18f) else Modifier)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            StoryCardBackdrop(item = latest, context = context)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.18f), Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                AvatarView(
                    name = group.ownerName,
                    seed = group.ownerAvatarSeed,
                    size = 34.dp,
                    showOnlineBadge = false,
                    photoPath = avatarPhotoPath,
                    accentRing = group.hasUnviewed
                )
                if (group.items.size > 1) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "${group.items.size}",
                            style = ZeroTraceNumericStyle,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (group.hasUnviewed) tokens.primaryAccent else Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = group.ownerName,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatRelativeTime(group.latestTimestamp),
                    style = ZeroTraceNumericStyle,
                    fontSize = 10.sp,
                    color = if (group.hasUnviewed) tokens.primaryAccent else Color.White.copy(alpha = 0.75f)
                )
            }
        }
    }
}

@Composable
private fun StoryCardBackdrop(
    item: StatusItem,
    context: Context
) {
    when (item.mediaType) {
        StatusMediaType.TEXT -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(parseHexColor(item.backgroundColorHex))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.textContent,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        StatusMediaType.IMAGE, StatusMediaType.VIDEO -> {
            val isVideo = item.mediaType == StatusMediaType.VIDEO
            val cachedThumb = remember(item.mediaLocalPath, isVideo) {
                LocalMediaManager.getCachedPreviewBitmap(item.mediaLocalPath, isVideo = isVideo, maxDimension = 320)
            }
            val thumb by produceState<Bitmap?>(initialValue = cachedThumb, key1 = item.mediaLocalPath, key2 = isVideo) {
                value = LocalMediaManager.getCachedPreviewBitmap(item.mediaLocalPath, isVideo = isVideo, maxDimension = 320)
                    ?: LocalMediaManager.loadPreviewBitmap(context, item.mediaLocalPath, isVideo = isVideo, maxDimension = 320)
            }
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LocalZeroTraceTokens.current.elevatedSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Image,
                        contentDescription = null,
                        tint = LocalZeroTraceTokens.current.primaryAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickStoryActionPill(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.surface.copy(alpha = 0.88f),
        border = BorderStroke(0.75.dp, tokens.divider),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryText
            )
        }
    }
}

@Composable
private fun StatusUnavailablePrivacyOption(
    title: String,
    reason: String
) {
    val tokens = LocalZeroTraceTokens.current
    Surface(
        shape = ZeroTraceRadius.chipShape,
        color = tokens.surface.copy(alpha = 0.65f),
        border = BorderStroke(0.6.dp, tokens.divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.secondaryText
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = tokens.warning.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "UNAVAILABLE",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.warning,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = reason, fontSize = 11.sp, color = tokens.secondaryText)
        }
    }
}

@Composable
private fun StatusMiniPreview(
    item: StatusItem,
    context: Context
) {
    val tokens = LocalZeroTraceTokens.current
    when (item.mediaType) {
        StatusMediaType.TEXT -> {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(parseHexColor(item.backgroundColorHex)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.textContent.take(8),
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        StatusMediaType.IMAGE, StatusMediaType.VIDEO -> {
            val isVideo = item.mediaType == StatusMediaType.VIDEO
            val cachedThumb = remember(item.mediaLocalPath, isVideo) {
                LocalMediaManager.getCachedPreviewBitmap(item.mediaLocalPath, isVideo = isVideo, maxDimension = 192)
            }
            val thumb by produceState<Bitmap?>(initialValue = cachedThumb, key1 = item.mediaLocalPath, key2 = isVideo) {
                value = LocalMediaManager.getCachedPreviewBitmap(item.mediaLocalPath, isVideo = isVideo, maxDimension = 192)
                    ?: LocalMediaManager.loadPreviewBitmap(context, item.mediaLocalPath, isVideo = isVideo, maxDimension = 192)
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.elevatedSurface),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = if (isVideo) "Video preview" else "Photo preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Image,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (isVideo) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusGroupRow(
    group: StatusGroup,
    avatarPhotoPath: String?,
    context: Context,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val latest = group.items.last()
    val summary = when (latest.mediaType) {
        StatusMediaType.TEXT -> latest.textContent
        StatusMediaType.IMAGE -> latest.caption.ifBlank { "Photo" }
        StatusMediaType.VIDEO -> latest.caption.ifBlank { "Video" }
    }

    GlassCard(
        shape = ZeroTraceRadius.cardShape,
        selected = group.hasUnviewed,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(ZeroTraceRadius.cardShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarView(
                name = group.ownerName,
                seed = group.ownerAvatarSeed,
                size = 50.dp,
                showOnlineBadge = false,
                photoPath = avatarPhotoPath,
                accentRing = group.hasUnviewed
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = group.ownerName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (group.hasUnviewed) {
                        Spacer(modifier = Modifier.width(8.dp))
                        ZeroTraceStatusChip(text = "NEW")
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${group.items.size} update${if (group.items.size > 1) "s" else ""} • $summary",
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = tokens.secondaryText
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatRelativeTime(group.latestTimestamp),
                    style = ZeroTraceNumericStyle,
                    fontSize = 11.sp,
                    color = if (group.hasUnviewed) tokens.primaryAccent else tokens.secondaryText
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            StatusMiniPreview(item = latest, context = context)
        }
    }
}

@Composable
private fun StatusCreatorOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(0.6.dp, accent.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                Text(text = subtitle, fontSize = 11.sp, color = tokens.secondaryText)
            }
        }
    }
}

@Composable
private fun TextStatusComposerDialog(
    savedContactsCount: Int,
    onDismiss: () -> Unit,
    onPost: (text: String, bgHex: String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var selectedBgHex by remember { mutableStateOf(STATUS_BG_PALETTE.first()) }
    val bgColor = remember(selectedBgHex) { parseHexColor(selectedBgHex) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = bgColor,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "New Text Story",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "Saved contacts only ($savedContactsCount)",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        enabled = text.isNotBlank(),
                        onClick = { onPost(text.trim(), selectedBgHex) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = bgColor
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Post", fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= 500) text = it },
                        placeholder = {
                            Text(
                                text = "Type a status update for saved contacts...",
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 22.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            cursorColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    STATUS_BG_PALETTE.forEach { hex ->
                        val swatch = parseHexColor(hex)
                        val selected = selectedBgHex == hex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 3.dp else 1.5.dp,
                                    color = Color.White,
                                    shape = CircleShape
                                )
                                .clickable { selectedBgHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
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
private fun MediaStatusCaptionDialog(
    media: StoredMediaInfo,
    savedContactsCount: Int,
    onDismiss: () -> Unit,
    onPost: (caption: String) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    var caption by remember { mutableStateOf("") }
    val isVideo = media.messageType == MessageType.VIDEO
    val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = media.localPath) {
        value = LocalMediaManager.loadPreviewBitmap(context, media.localPath, isVideo = isVideo)
    }
    val exceedsRelayLimit = media.sizeBytes > LocalMediaManager.MAX_TRANSIT_RAW_BYTES

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isVideo) "Video Story" else "Photo Story",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${LocalMediaManager.formatFileSize(media.sizeBytes)} • Saved contacts only ($savedContactsCount)",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        onClick = { onPost(caption.trim()) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = tokens.onAccent
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Post", fontWeight = FontWeight.Bold)
                    }
                }

                if (exceedsRelayLimit) {
                    Surface(
                        color = tokens.error.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = "Note: File exceeds 5.2 MB relay limit even after compression; it will stay on your device only.",
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = "Status Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (isVideo) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                    }
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 240) caption = it },
                    placeholder = { Text("Add a caption for saved contacts...", color = Color.White.copy(alpha = 0.6f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.primaryAccent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusViewerDialog(
    group: StatusGroup,
    isOwnStatus: Boolean,
    avatarPhotoPath: String?,
    context: Context,
    onDismiss: () -> Unit,
    onMarkViewed: (String) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onReply: (String) -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    var currentIndex by remember(group.ownerId) { mutableIntStateOf(0) }
    val items = group.items
    val safeIndex = currentIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val currentItem = items.getOrNull(safeIndex)
    var storyProgress by remember(currentItem?.id) { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }

    if (currentItem == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    LaunchedEffect(currentItem.id) {
        if (!isOwnStatus && !currentItem.isViewed) {
            onMarkViewed(currentItem.id)
        }
    }

    fun goNext() {
        if (safeIndex + 1 < items.size) {
            currentIndex = safeIndex + 1
        } else {
            onDismiss()
        }
    }

    fun goPrev() {
        if (safeIndex > 0) {
            currentIndex = safeIndex - 1
        } else {
            storyProgress = 0f
        }
    }

    if (currentItem.mediaType != StatusMediaType.VIDEO) {
        LaunchedEffect(currentItem.id, isPaused, replyText.isNotEmpty()) {
            val totalMs = 6000L
            val stepMs = 50L
            var elapsed = (storyProgress * totalMs).toLong()
            while (elapsed < totalMs) {
                delay(stepMs)
                if (!isPaused && replyText.isEmpty()) {
                    elapsed += stepMs
                    storyProgress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                }
            }
            goNext()
        }
    }

    val containerBg = if (currentItem.mediaType == StatusMediaType.TEXT) {
        parseHexColor(currentItem.backgroundColorHex)
    } else {
        Color.Black
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = containerBg,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (currentItem.mediaType) {
                    StatusMediaType.TEXT -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = currentItem.textContent,
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                lineHeight = 34.sp
                            )
                        }
                    }

                    StatusMediaType.IMAGE -> {
                        val imgBitmap by produceState<Bitmap?>(initialValue = null, key1 = currentItem.mediaLocalPath) {
                            value = LocalMediaManager.loadPreviewBitmap(context, currentItem.mediaLocalPath, isVideo = false)
                        }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (imgBitmap != null) {
                                Image(
                                    bitmap = imgBitmap!!.asImageBitmap(),
                                    contentDescription = "Status Photo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text("Photo unavailable locally", color = Color.White)
                            }
                        }
                    }

                    StatusMediaType.VIDEO -> {
                        val videoUri = remember(currentItem.mediaLocalPath) {
                            currentItem.mediaLocalPath?.let { LocalMediaManager.resolvePlayableUri(context, it) }
                        }
                        if (videoUri != null) {
                            var videoError by remember(videoUri) { mutableStateOf<String?>(null) }
                            val exoPlayer = remember(videoUri) {
                                ExoPlayer.Builder(context).build().apply {
                                    setMediaItem(MediaItem.fromUri(videoUri))
                                    prepare()
                                    playWhenReady = true
                                }
                            }
                            DisposableEffect(exoPlayer) {
                                val listener = object : Player.Listener {
                                    override fun onPlaybackStateChanged(playbackState: Int) {
                                        if (playbackState == Player.STATE_ENDED) {
                                            goNext()
                                        }
                                    }

                                    override fun onPlayerError(error: PlaybackException) {
                                        videoError = error.localizedMessage ?: "Unable to play status video."
                                    }
                                }
                                exoPlayer.addListener(listener)
                                onDispose {
                                    exoPlayer.removeListener(listener)
                                    exoPlayer.release()
                                }
                            }
                            LaunchedEffect(exoPlayer, isPaused) {
                                exoPlayer.playWhenReady = !isPaused
                                while (videoError == null) {
                                    val dur = exoPlayer.duration.takeIf { it > 0L } ?: 0L
                                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    if (dur > 0L) {
                                        storyProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                                    }
                                    delay(100)
                                }
                            }

                            if (videoError != null) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(videoError!!, color = Color.White)
                                }
                            } else {
                                AndroidView(
                                    factory = { ctx ->
                                        (LayoutInflater.from(ctx).inflate(R.layout.view_exo_texture_player, null) as PlayerView).apply {
                                            player = exoPlayer
                                            useController = false
                                            keepScreenOn = true
                                        }
                                    },
                                    update = { pv ->
                                        if (pv.player !== exoPlayer) pv.player = exoPlayer
                                    },
                                    onRelease = { pv -> pv.player = null },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Video unavailable locally", color = Color.White)
                            }
                        }
                    }
                }

                // Tap Left / Right Navigation Overlay
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 80.dp, bottom = 92.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.35f)
                            .fillMaxHeight()
                            .pointerInput(currentItem.id) {
                                detectTapGestures(
                                    onPress = {
                                        isPaused = true
                                        tryAwaitRelease()
                                        isPaused = false
                                    },
                                    onTap = { goPrev() }
                                )
                            }
                    )
                    Box(
                        modifier = Modifier
                            .weight(0.65f)
                            .fillMaxHeight()
                            .pointerInput(currentItem.id) {
                                detectTapGestures(
                                    onPress = {
                                        isPaused = true
                                        tryAwaitRelease()
                                        isPaused = false
                                    },
                                    onTap = { goNext() }
                                )
                            }
                    )
                }

                // Top Header + Progress Bars
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items.forEachIndexed { idx, _ ->
                            val frac = when {
                                idx < safeIndex -> 1f
                                idx == safeIndex -> storyProgress
                                else -> 0f
                            }
                            LinearProgressIndicator(
                                progress = { frac },
                                color = tokens.primaryAccent,
                                trackColor = Color.White.copy(alpha = 0.30f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarView(
                            name = group.ownerName,
                            seed = group.ownerAvatarSeed,
                            size = 36.dp,
                            showOnlineBadge = false,
                            photoPath = avatarPhotoPath,
                            accentRing = true
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isOwnStatus) "My Status" else group.ownerName,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "${formatRelativeTime(currentItem.timestamp)} • Saved contacts only",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 11.sp
                            )
                        }
                        if (isOwnStatus) {
                            IconButton(onClick = { onDeleteStatus(currentItem.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color.White)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                // Bottom Caption + Quick Reply
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    if (currentItem.mediaType != StatusMediaType.TEXT && currentItem.caption.isNotBlank()) {
                        Text(
                            text = currentItem.caption,
                            color = Color.White,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                        )
                    }
                    if (!isOwnStatus) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = replyText,
                                onValueChange = { replyText = it },
                                placeholder = {
                                    Text(
                                        text = "Reply to ${group.ownerName}'s story...",
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontSize = 13.sp
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(22.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = tokens.primaryAccent,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.45f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                enabled = replyText.isNotBlank(),
                                onClick = {
                                    val msg = replyText.trim()
                                    if (msg.isNotEmpty()) {
                                        replyText = ""
                                        onReply(msg)
                                    }
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (replyText.isNotBlank()) tokens.primaryAccent else Color.White.copy(alpha = 0.25f))
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Reply",
                                    tint = if (replyText.isNotBlank()) tokens.onAccent else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseHexColor(hex: String): Color =
    runCatching { Color(hex.toColorInt()) }.getOrElse { Color(ThemeDefaults.DEFAULT_SURFACE_ARGB) }

private fun formatRelativeTime(timestamp: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestamp) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        else -> "${diffSec / 3600L}h ago"
    }
}

private fun formatRemainingExpiry(expiresAt: Long): String {
    val remainingSec = ((expiresAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
    val hours = remainingSec / 3600L
    val mins = (remainingSec % 3600L) / 60L
    return if (hours > 0L) "${hours}h left" else "${mins.coerceAtLeast(1L)}m left"
}
