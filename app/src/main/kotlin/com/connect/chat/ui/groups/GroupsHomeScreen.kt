package com.connect.chat.ui.groups

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.BotAdminBackendClient
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.GroupCallBannerInfo
import com.connect.chat.data.local.models.GroupInfo
import com.connect.chat.data.local.models.GroupNotificationPref
import com.connect.chat.data.local.models.GroupRole
import com.connect.chat.data.local.models.MAX_GROUP_CALL_PARTICIPANTS
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class GroupFilterChip(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    OWNED("Owned"),
    WITH_BOTS("With Bots"),
    MUTED("Muted")
}

@Composable
fun GroupsTabContent(
    onOpenGroupChat: (groupId: String, groupName: String) -> Unit,
    onCreateGroup: () -> Unit,
    onOpenJoinPreview: (String) -> Unit
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val repository = app.repository
    val backend = app.botAdminBackendClient
    val scope = rememberCoroutineScope()
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val dims = config.dimensions

    val groups by repository.getGroupsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val groupConvs by repository.getGroupConversationsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val activeGroupCallBanners by app.firebaseRelay.activeGroupCallBanners.collectAsStateWithLifecycle()
    val convByGroupId = remember(groupConvs) {
        groupConvs.mapNotNull { c -> c.groupId?.let { it to c } }.toMap()
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(GroupFilterChip.ALL) }
    var isSyncing by remember { mutableStateOf(false) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var joinInput by remember { mutableStateOf("") }

    fun syncGroups() {
        scope.launch {
            isSyncing = true
            syncError = null
            backend.listMyGroups().onSuccess { remoteGroups ->
                repository.upsertLocalGroups(remoteGroups)
            }.onFailure { err ->
                syncError = err.message ?: "Unable to sync groups"
            }
            isSyncing = false
        }
    }

    LaunchedEffect(Unit) {
        syncGroups()
    }

    val filteredGroups = remember(groups, convByGroupId, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase()
        groups.filter { g ->
            val conv = convByGroupId[g.groupId]
            val matchesFilter = when (activeFilter) {
                GroupFilterChip.ALL -> true
                GroupFilterChip.UNREAD -> (conv?.unreadCount ?: 0) > 0
                GroupFilterChip.OWNED -> g.myRole == GroupRole.OWNER
                GroupFilterChip.WITH_BOTS -> g.botCount > 0
                GroupFilterChip.MUTED -> g.notificationPref == GroupNotificationPref.MUTED || conv?.isMuted == true
            }
            val matchesQuery = q.isBlank() ||
                g.name.lowercase().contains(q) ||
                g.description.lowercase().contains(q) ||
                g.category.lowercase().contains(q) ||
                g.lastMessageText.lowercase().contains(q)
            matchesFilter && matchesQuery
        }.sortedWith(
            compareByDescending<GroupInfo> { convByGroupId[it.groupId]?.isPinned == true }
                .thenByDescending { maxOf(it.lastMessageAt, convByGroupId[it.groupId]?.lastMessageTimestamp ?: 0L, it.updatedAt) }
        )
    }

    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join Group via Invite", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste a ZeroTrace group invite link or token.",
                        fontSize = 12.5.sp,
                        color = tokens.secondaryText
                    )
                    OutlinedTextField(
                        value = joinInput,
                        onValueChange = { joinInput = it },
                        label = { Text("Invite Link or Token") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = joinInput.trim().isNotBlank(),
                    onClick = {
                        val cleaned = extractInviteToken(joinInput.trim())
                        showJoinDialog = false
                        joinInput = ""
                        if (cleaned.isNotBlank()) {
                            onOpenJoinPreview(cleaned)
                        } else {
                            Toast.makeText(context, "Invalid invite token", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                ) {
                    Text("Preview", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = dims.listBottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(dims.sectionGap)
    ) {
        item(key = "groups_search_and_actions", contentType = "groups_search_and_actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dims.cardHorizontalMargin),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search groups by name, topic, or message...",
                            fontSize = 13.sp,
                            color = tokens.secondaryText
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent)
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = tokens.secondaryText)
                                }
                            }
                            IconButton(onClick = { syncGroups() }) {
                                if (isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = tokens.primaryAccent
                                    )
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = "Sync Groups", tint = tokens.primaryAccent)
                                }
                            }
                        }
                    },
                    singleLine = true,
                    shape = config.shapes.cardShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.primaryAccent,
                        unfocusedBorderColor = tokens.divider,
                        focusedContainerColor = config.colors.surfaceContainer.copy(alpha = config.colors.cardAlpha),
                        unfocusedContainerColor = config.colors.surfaceContainer.copy(alpha = config.colors.cardAlpha)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onCreateGroup,
                        shape = config.shapes.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = tokens.onAccent
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create Group", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { showJoinDialog = true },
                        shape = config.shapes.buttonShape,
                        border = BorderStroke(0.9.dp, tokens.primaryAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.GroupAdd, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Join Invite", color = tokens.primaryAccent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GroupFilterChip.entries.forEach { chip ->
                        FilterChip(
                            selected = activeFilter == chip,
                            onClick = { activeFilter = chip },
                            label = { Text(chip.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.18f),
                                selectedLabelColor = tokens.primaryAccent
                            )
                        )
                    }
                }

                if (!syncError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.warning.copy(alpha = 0.12f),
                        border = BorderStroke(0.7.dp, tokens.warning.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "Offline cache shown • $syncError",
                            fontSize = 11.5.sp,
                            color = tokens.warning,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        if (filteredGroups.isEmpty()) {
            item(key = "groups_empty", contentType = "groups_empty") {
                GlassCard(
                    shape = config.shapes.elevatedCardShape,
                    elevated = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dims.cardHorizontalMargin, vertical = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(tokens.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Group, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(28.dp))
                        }
                        Text(
                            text = if (groups.isEmpty()) "No Groups Yet" else "No Matching Groups",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText
                        )
                        Text(
                            text = if (groups.isEmpty()) {
                                "Create an end-to-device ZeroTrace group with saved contacts, role permissions, announcements, and admin-managed bots."
                            } else {
                                "Try clearing your search or switching group filters."
                            },
                            fontSize = 12.5.sp,
                            color = tokens.secondaryText
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onCreateGroup,
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                            ) {
                                Text("New Group", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = { showJoinDialog = true }) {
                                Text("Join with Link", color = tokens.primaryAccent)
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "groups_section_header", contentType = "groups_section_header") {
                ZeroTraceSectionTag(
                    label = "Your Groups",
                    trailing = "${filteredGroups.size} active",
                    modifier = Modifier.padding(horizontal = dims.cardHorizontalMargin)
                )
            }
            items(filteredGroups, key = { it.groupId }, contentType = { "group_row" }) { group ->
                GroupListRowCard(
                    group = group,
                    conversation = convByGroupId[group.groupId],
                    activeCallBanner = activeGroupCallBanners[group.groupId],
                    onClick = { onOpenGroupChat(group.groupId, group.name) },
                    modifier = Modifier.padding(horizontal = dims.cardHorizontalMargin)
                )
            }
        }
    }
}

private val groupRowTimeFormatLocal = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
}

@Composable
private fun GroupListRowCard(
    group: GroupInfo,
    conversation: Conversation?,
    activeCallBanner: GroupCallBannerInfo? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val unread = conversation?.unreadCount ?: 0
    val isPinned = conversation?.isPinned == true
    val isMuted = group.notificationPref == GroupNotificationPref.MUTED || conversation?.isMuted == true
    val isMentionsOnly = group.notificationPref == GroupNotificationPref.MENTIONS_ONLY
    val ts = maxOf(conversation?.lastMessageTimestamp ?: 0L, group.lastMessageAt, group.updatedAt)
    val snippet = conversation?.lastMessage?.takeIf { it.isNotBlank() }
        ?: group.lastMessageText.takeIf { it.isNotBlank() }
        ?: group.description.takeIf { it.isNotBlank() }
        ?: "Tap to open group chat"

    val timeLabel = remember(ts) {
        if (ts <= 0L) "" else groupRowTimeFormatLocal.get()!!.format(Date(ts))
    }

    GlassCard(
        shape = config.shapes.cardShape,
        elevated = unread > 0,
        selected = unread > 0,
        modifier = modifier
            .fillMaxWidth()
            .clip(config.shapes.cardShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarView(
                name = group.name,
                seed = "group_${group.groupId}",
                size = 50.dp,
                isOnline = false,
                accentRing = unread > 0
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = group.name,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (group.botCount > 0) {
                            Icon(
                                imageVector = Icons.Default.SmartToy,
                                contentDescription = "Bots active",
                                tint = tokens.secondaryAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    if (timeLabel.isNotBlank()) {
                        Text(
                            text = timeLabel,
                            style = ZeroTraceNumericStyle,
                            fontSize = 11.sp,
                            color = if (unread > 0) tokens.primaryAccent else tokens.secondaryText
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = snippet,
                        fontSize = 13.sp,
                        color = if (unread > 0) tokens.primaryText else tokens.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (isPinned) {
                            Icon(Icons.Default.PushPin, contentDescription = "Pinned", tint = tokens.primaryAccent, modifier = Modifier.size(13.dp))
                        }
                        if (isMuted) {
                            Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = "Muted", tint = tokens.secondaryText, modifier = Modifier.size(14.dp))
                        } else if (isMentionsOnly) {
                            Icon(Icons.Default.NotificationsPaused, contentDescription = "Mentions only", tint = tokens.warning, modifier = Modifier.size(14.dp))
                        }
                        if (unread > 0) {
                            Surface(
                                shape = CircleShape,
                                color = tokens.primaryAccent
                            ) {
                                Text(
                                    text = if (unread > 99) "99+" else "$unread",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tokens.onAccent,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ZeroTraceStatusChip(
                        text = "${group.memberCount} members",
                        accent = tokens.primaryAccent
                    )
                    ZeroTraceStatusChip(
                        text = group.category.uppercase(),
                        accent = tokens.secondaryText
                    )
                    if (group.myRole != GroupRole.MEMBER) {
                        ZeroTraceStatusChip(
                            text = group.myRole.name,
                            accent = if (group.myRole == GroupRole.OWNER) tokens.warning else tokens.secondaryAccent
                        )
                    }
                    if (activeCallBanner != null) {
                        ZeroTraceStatusChip(
                            text = "LIVE CALL ${activeCallBanner.activeParticipantCount}/$MAX_GROUP_CALL_PARTICIPANTS",
                            accent = tokens.success
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GroupJoinPreviewScreen(
    tokenOrUrl: String,
    onBackClick: () -> Unit,
    onJoinedGroup: (groupId: String, groupName: String) -> Unit
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val backend = app.botAdminBackendClient
    val scope = rememberCoroutineScope()
    val tokens = LocalZeroTraceTokens.current
    val config = LocalThemeConfig.current

    val token = remember(tokenOrUrl) { extractInviteToken(tokenOrUrl) }
    var preview by remember { mutableStateOf<BotAdminBackendClient.GroupInvitePreview?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isJoining by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var statusNote by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(token) {
        isLoading = true
        errorMsg = null
        backend.previewGroupInvitation(token).onSuccess {
            preview = it
        }.onFailure { err ->
            errorMsg = err.message ?: "Unable to load group invite"
        }
        isLoading = false
    }

    ConnectAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                }
                Text("Group Invitation", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.primaryAccent)
                }
            } else if (!errorMsg.isNullOrBlank()) {
                GlassCard(shape = config.shapes.elevatedCardShape, elevated = true) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Invite Unavailable", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = tokens.error)
                        Text(errorMsg!!, fontSize = 13.sp, color = tokens.secondaryText)
                        Button(onClick = onBackClick) { Text("Go Back") }
                    }
                }
            } else if (preview != null) {
                val p = preview!!
                GlassCard(shape = config.shapes.elevatedCardShape, elevated = true) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AvatarView(name = p.groupName, seed = "group_${p.groupId}", size = 72.dp, isOnline = false, accentRing = true)
                        Text(p.groupName, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primaryText)
                        if (p.description.isNotBlank()) {
                            Text(p.description, fontSize = 13.sp, color = tokens.secondaryText)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ZeroTraceStatusChip(text = "${p.memberCount} members", accent = tokens.primaryAccent)
                            ZeroTraceStatusChip(
                                text = if (p.approvalRequired) "APPROVAL REQUIRED" else "INSTANT JOIN",
                                accent = if (p.approvalRequired) tokens.warning else tokens.success
                            )
                        }
                        HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 4.dp))
                        if (!statusNote.isNullOrBlank()) {
                            Text(statusNote!!, fontSize = 13.sp, color = tokens.success, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            enabled = !isJoining,
                            onClick = {
                                scope.launch {
                                    isJoining = true
                                    backend.joinGroup(token).onSuccess { resultStatus ->
                                        if (resultStatus == "JOIN_REQUESTED") {
                                            statusNote = "Join request submitted! An admin will review it."
                                            Toast.makeText(context, "Join request sent", Toast.LENGTH_SHORT).show()
                                        } else {
                                            backend.listMyGroups().onSuccess { app.repository.upsertLocalGroups(it) }
                                            onJoinedGroup(p.groupId, p.groupName)
                                        }
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Failed to join group", Toast.LENGTH_LONG).show()
                                    }
                                    isJoining = false
                                }
                            },
                            shape = config.shapes.buttonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isJoining) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.onAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = if (p.approvalRequired) "Request to Join Group" else "Join Group",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun extractInviteToken(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.contains("token=")) {
        return trimmed.substringAfter("token=").substringBefore("&").trim()
    }
    if (trimmed.contains("/")) {
        return trimmed.substringAfterLast("/").substringAfter("?").trim()
    }
    return trimmed
}
