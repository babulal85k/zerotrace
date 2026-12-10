package com.connect.chat.ui.groups

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.local.models.BotProfile
import com.connect.chat.data.local.models.GroupBotMember
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.data.local.models.GroupInfo
import com.connect.chat.data.local.models.GroupInvitation
import com.connect.chat.data.local.models.GroupJoinRequest
import com.connect.chat.data.local.models.GroupMember
import com.connect.chat.data.local.models.GroupNotificationPref
import com.connect.chat.data.local.models.GroupPermissionLevel
import com.connect.chat.data.local.models.GroupRole
import com.connect.chat.ui.common.AbuseReportDialog
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailsScreen(
    groupId: String,
    onBackClick: () -> Unit,
    onGroupRemoved: () -> Unit,
    onOpenBotConfig: ((botId: String) -> Unit)? = null,
    onStartGroupCall: ((groupId: String, groupName: String, callType: GroupCallType) -> Unit)? = null,
    onJoinGroupCall: ((callId: String, groupId: String, groupName: String, callType: GroupCallType) -> Unit)? = null
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val repository = app.repository
    val backend = app.botAdminBackendClient
    val scope = rememberCoroutineScope()
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current

    val authState by app.authManager.authState.collectAsStateWithLifecycle()
    val authed = authState as? AuthState.Authenticated
    val myUserId = authed?.uid.orEmpty()
    val isBotAdmin = authed?.isBotAdmin == true || authed?.isSuperAdmin == true

    val groups by repository.getGroupsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val members by repository.getGroupMembersFlow(groupId).collectAsStateWithLifecycle(initialValue = emptyList())
    val bots by repository.getGroupBotsFlow(groupId).collectAsStateWithLifecycle(initialValue = emptyList())
    val pinnedMessages by repository.getGroupPinnedMessagesFlow(groupId).collectAsStateWithLifecycle(initialValue = emptyList())
    val savedContacts by repository.getContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())

    val group = remember(groups, groupId) { groups.find { it.groupId == groupId } } ?: GroupInfo(groupId = groupId, name = "ZeroTrace Group")
    val myRole = group.myRole

    fun canDo(level: GroupPermissionLevel): Boolean = when (level) {
        GroupPermissionLevel.ALL_MEMBERS -> true
        GroupPermissionLevel.ADMINS_ONLY -> myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN
        GroupPermissionLevel.OWNER_ONLY -> myRole == GroupRole.OWNER
    }

    val canEditInfo = canDo(group.settings.whoCanEditInfo)
    val canAddMembers = canDo(group.settings.whoCanAddMembers)
    val canInvite = canDo(group.settings.whoCanInvite)
    val isAdminOrOwner = myRole == GroupRole.OWNER || myRole == GroupRole.ADMIN

    var isSyncing by remember { mutableStateOf(false) }
    var joinRequests by remember { mutableStateOf<List<GroupJoinRequest>>(emptyList()) }
    var activeInvitation by remember { mutableStateOf<GroupInvitation?>(null) }
    var ownedBots by remember { mutableStateOf<List<BotProfile>>(emptyList()) }

    var showEditInfoDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showAddMembersSheet by remember { mutableStateOf(false) }
    var showAddBotSheet by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var transferTargetMember by remember { mutableStateOf<GroupMember?>(null) }

    fun refreshDetails() {
        scope.launch {
            isSyncing = true
            backend.getGroupDetails(groupId).onSuccess { payload ->
                repository.upsertLocalGroupDetails(payload)
            }
            if (isAdminOrOwner) {
                backend.listGroupJoinRequests(groupId).onSuccess { reqs -> joinRequests = reqs }
            }
            if (isBotAdmin) {
                backend.getOwnedBots(pageSize = 100).onSuccess { ownedBots = it.bots }
            }
            isSyncing = false
        }
    }

    LaunchedEffect(groupId) {
        refreshDetails()
    }

    if (showEditInfoDialog) {
        var nameDraft by remember(group.name) { mutableStateOf(group.name) }
        var descDraft by remember(group.description) { mutableStateOf(group.description) }
        var catDraft by remember(group.category) { mutableStateOf(group.category) }
        var saving by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!saving) showEditInfoDialog = false },
            title = { Text("Edit Group Info", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { if (it.length <= 64) nameDraft = it },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = descDraft,
                        onValueChange = { if (it.length <= 300) descDraft = it },
                        label = { Text("Description") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = catDraft,
                        onValueChange = { if (it.length <= 24) catDraft = it },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving && nameDraft.trim().length >= 2,
                    onClick = {
                        saving = true
                        scope.launch {
                            backend.updateGroup(
                                groupId = groupId,
                                name = nameDraft.trim(),
                                description = descDraft.trim(),
                                category = catDraft.trim().ifBlank { "GENERAL" }
                            ).onSuccess { updated ->
                                repository.upsertLocalGroup(updated)
                                showEditInfoDialog = false
                                Toast.makeText(context, "Group info updated", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Update failed", Toast.LENGTH_LONG).show()
                            }
                            saving = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(enabled = !saving, onClick = { showEditInfoDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPermissionsDialog) {
        var draft by remember(group.settings) { mutableStateOf(group.settings) }
        var saving by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!saving) showPermissionsDialog = false },
            title = { Text("Group Permissions", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PermissionLevelPicker("Who can send messages", draft.whoCanSendMessages) {
                        draft = draft.copy(whoCanSendMessages = it)
                    }
                    PermissionLevelPicker("Who can add members", draft.whoCanAddMembers) {
                        draft = draft.copy(whoCanAddMembers = it)
                    }
                    PermissionLevelPicker("Who can edit group info", draft.whoCanEditInfo) {
                        draft = draft.copy(whoCanEditInfo = it)
                    }
                    PermissionLevelPicker("Who can create invite links", draft.whoCanInvite) {
                        draft = draft.copy(whoCanInvite = it)
                    }
                    PermissionLevelPicker("Who can pin & announce", draft.whoCanPinAnnouncements) {
                        draft = draft.copy(whoCanPinAnnouncements = it)
                    }
                    HorizontalDivider(color = tokens.divider)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Bots Enabled in Group", fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = draft.botsEnabled,
                            onCheckedChange = { draft = draft.copy(botsEnabled = it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Require Approval for Invites", fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = draft.requireJoinApproval,
                            onCheckedChange = { draft = draft.copy(requireJoinApproval = it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            backend.updateGroupPermissions(groupId, draft).onSuccess { updated ->
                                repository.upsertLocalGroup(updated)
                                showPermissionsDialog = false
                                Toast.makeText(context, "Permissions saved", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Failed to update permissions", Toast.LENGTH_LONG).show()
                            }
                            saving = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(enabled = !saving, onClick = { showPermissionsDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddMembersSheet) {
        val existingIds = remember(members) { members.map { it.uid }.toSet() }
        val eligible = remember(savedContacts, existingIds, myUserId) {
            savedContacts.filter {
                it.isSaved && !it.isBlocked && it.id != myUserId && it.id !in existingIds &&
                    it.id !in setOf("c_sarah", "c_alex", "c_connect_team")
            }
        }
        var chosenIds by remember { mutableStateOf<Set<String>>(emptySet()) }
        var isAdding by remember { mutableStateOf(false) }

        ZeroTraceModalBottomSheet(onDismissRequest = { if (!isAdding) showAddMembersSheet = false }) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Add Members from Contacts", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                if (eligible.isEmpty()) {
                    Text("All saved contacts are already in this group.", fontSize = 13.sp, color = tokens.secondaryText)
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(eligible, key = { it.id }) { contact ->
                            val selected = contact.id in chosenIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        chosenIds = if (selected) chosenIds - contact.id else chosenIds + contact.id
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarView(name = contact.name, seed = contact.avatarSeed, size = 38.dp, isOnline = false)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(contact.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                                Checkbox(checked = selected, onCheckedChange = {
                                    chosenIds = if (selected) chosenIds - contact.id else chosenIds + contact.id
                                })
                            }
                        }
                    }
                    Button(
                        enabled = !isAdding && chosenIds.isNotEmpty(),
                        onClick = {
                            isAdding = true
                            scope.launch {
                                backend.addGroupMembers(groupId, chosenIds.toList()).onSuccess {
                                    showAddMembersSheet = false
                                    refreshDetails()
                                    Toast.makeText(context, "Members added", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Failed to add members", Toast.LENGTH_LONG).show()
                                }
                                isAdding = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Add ${chosenIds.size} Member(s)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showAddBotSheet) {
        val attachedIds = remember(bots) { bots.map { it.botId }.toSet() }
        val availableBots = remember(ownedBots, attachedIds) {
            ownedBots.filter { it.botId !in attachedIds && it.status.name != "SUSPENDED" && it.status.name != "DELETION_PENDING" }
        }
        var isAttaching by remember { mutableStateOf(false) }

        ZeroTraceModalBottomSheet(onDismissRequest = { if (!isAttaching) showAddBotSheet = false }) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Attach Admin Bot", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                if (availableBots.isEmpty()) {
                    Text("No eligible unattached bots owned by you.", fontSize = 13.sp, color = tokens.secondaryText)
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableBots, key = { it.botId }) { bot ->
                            GlassCard(shape = config.shapes.cardShape) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.SmartToy, contentDescription = null, tint = tokens.secondaryAccent)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bot.displayName, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                                        Text("@${bot.username} • ${bot.botType.name}", fontSize = 11.5.sp, color = tokens.secondaryText)
                                    }
                                    Button(
                                        enabled = !isAttaching,
                                        onClick = {
                                            isAttaching = true
                                            scope.launch {
                                                backend.addBotToGroup(groupId, bot.botId).onSuccess {
                                                    showAddBotSheet = false
                                                    refreshDetails()
                                                    Toast.makeText(context, "Bot attached to group", Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "Attach failed", Toast.LENGTH_LONG).show()
                                                }
                                                isAttaching = false
                                            }
                                        }
                                    ) { Text("Attach") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    transferTargetMember?.let { target ->
        AlertDialog(
            onDismissRequest = { transferTargetMember = null },
            title = { Text("Transfer Ownership?") },
            text = { Text("Make ${target.displayName} the Owner of ${group.name}? Your role will become Admin.") },
            confirmButton = {
                Button(onClick = {
                    transferTargetMember = null
                    scope.launch {
                        backend.transferGroupOwnership(groupId, target.uid).onSuccess {
                            refreshDetails()
                            Toast.makeText(context, "Ownership transferred", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Transfer failed", Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("Transfer") }
            },
            dismissButton = { TextButton(onClick = { transferTargetMember = null }) { Text("Cancel") } }
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Leave Group?") },
            text = { Text("Leave ${group.name} and delete local group messages?") },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveConfirm = false
                        scope.launch {
                            backend.leaveGroup(groupId).onSuccess {
                                repository.deleteLocalGroup(groupId)
                                onGroupRemoved()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Unable to leave", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) { Text("Leave") }
            },
            dismissButton = { TextButton(onClick = { showLeaveConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Group?") },
            text = { Text("Permanently delete ${group.name} for all members and detach any bots?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            backend.deleteGroup(groupId).onSuccess {
                                repository.deleteLocalGroup(groupId)
                                onGroupRemoved()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Unable to delete group", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) { Text("Delete Group") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showReportDialog) {
        AbuseReportDialog(
            reportedName = group.name,
            messagePreview = null,
            onDismiss = { showReportDialog = false },
            onSubmit = { reason, details ->
                showReportDialog = false
                scope.launch {
                    backend.reportGroupContent(groupId, "", reason, details).onSuccess {
                        Toast.makeText(context, "Group report submitted.", Toast.LENGTH_LONG).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Report failed", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    ConnectAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                }
                Text("Group Details", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText, modifier = Modifier.weight(1f))
                IconButton(onClick = { refreshDetails() }) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.primaryAccent)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = tokens.primaryAccent)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Summary Card
                item(key = "group_header_card") {
                    GlassCard(shape = config.shapes.elevatedCardShape, elevated = true) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AvatarView(name = group.name, seed = "group_$groupId", size = 72.dp, isOnline = false, accentRing = true)
                            Text(group.name, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primaryText)
                            if (group.description.isNotBlank()) {
                                Text(group.description, fontSize = 13.sp, color = tokens.secondaryText)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ZeroTraceStatusChip(text = "${maxOf(group.memberCount, members.size)} members", accent = tokens.primaryAccent)
                                ZeroTraceStatusChip(text = "${maxOf(group.botCount, bots.size)} bots", accent = tokens.secondaryAccent)
                                ZeroTraceStatusChip(text = myRole.name, accent = tokens.warning)
                            }
                            val activeCallBanners by app.firebaseRelay.activeGroupCallBanners.collectAsStateWithLifecycle()
                            val systemConfig by app.firebaseRelay.systemConfig.collectAsStateWithLifecycle()
                            val liveCall = activeCallBanners[groupId]
                            if (systemConfig.callsEnabled && onStartGroupCall != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    if (liveCall != null && onJoinGroupCall != null) {
                                        Button(
                                            onClick = { onJoinGroupCall(liveCall.callId, groupId, group.name, liveCall.callType) },
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.success)
                                        ) {
                                            Icon(
                                                imageVector = if (liveCall.callType == GroupCallType.VIDEO) Icons.Default.Videocam else Icons.Default.Call,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Join Live Call (${liveCall.activeParticipantCount}/${liveCall.maxParticipants})")
                                        }
                                    } else {
                                        Button(
                                            onClick = { onStartGroupCall(groupId, group.name, GroupCallType.AUDIO) },
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                                        ) {
                                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Voice Call")
                                        }
                                        if (systemConfig.videoCallsEnabled) {
                                            OutlinedButton(onClick = { onStartGroupCall(groupId, group.name, GroupCallType.VIDEO) }) {
                                                Icon(Icons.Default.Videocam, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text("Video Call", color = tokens.secondaryAccent)
                                            }
                                        }
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                if (canEditInfo) {
                                    OutlinedButton(onClick = { showEditInfoDialog = true }) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Edit Info")
                                    }
                                }
                                if (isAdminOrOwner) {
                                    OutlinedButton(onClick = { showPermissionsDialog = true }) {
                                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Permissions")
                                    }
                                }
                            }
                        }
                    }
                }

                // Notifications Card
                item(key = "group_notifications_card") {
                    ZeroTraceSectionTag(label = "Notifications")
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassCard(shape = config.shapes.cardShape) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GroupNotificationPref.entries.forEach { pref ->
                                val selected = group.notificationPref == pref
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) tokens.primaryAccent.copy(alpha = 0.18f) else tokens.surface,
                                    border = BorderStroke(0.8.dp, if (selected) tokens.primaryAccent else tokens.divider),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            scope.launch {
                                                repository.updateGroupNotificationPref(groupId, pref)
                                                backend.updateGroupNotificationPreference(groupId, pref)
                                            }
                                        }
                                ) {
                                    Text(
                                        text = pref.label,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) tokens.primaryAccent else tokens.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Invites & Join Requests
                if (canInvite || joinRequests.isNotEmpty()) {
                    item(key = "group_invites_section") {
                        ZeroTraceSectionTag(label = "Invitations & Join Requests")
                        Spacer(modifier = Modifier.height(6.dp))
                        GlassCard(shape = config.shapes.cardShape) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (canInvite) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    backend.createGroupInvitation(groupId).onSuccess { inv ->
                                                        activeInvitation = inv
                                                        Toast.makeText(context, "Invite link created", Toast.LENGTH_SHORT).show()
                                                    }.onFailure { err ->
                                                        Toast.makeText(context, err.message ?: "Failed", Toast.LENGTH_LONG).show()
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Generate Invite Link", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    activeInvitation?.let { inv ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = tokens.surface,
                                            border = BorderStroke(0.8.dp, tokens.primaryAccent.copy(alpha = 0.45f))
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(inv.inviteUrl.ifBlank { inv.rawToken }, fontSize = 12.sp, color = tokens.primaryText)
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    TextButton(onClick = {
                                                        context.getSystemService(ClipboardManager::class.java)
                                                            ?.setPrimaryClip(ClipData.newPlainText("Group Invite", inv.inviteUrl.ifBlank { inv.rawToken }))
                                                        Toast.makeText(context, "Invite copied", Toast.LENGTH_SHORT).show()
                                                    }) {
                                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Copy")
                                                    }
                                                    TextButton(onClick = {
                                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(Intent.EXTRA_TEXT, "Join ${group.name} on ZeroTrace: ${inv.inviteUrl.ifBlank { inv.rawToken }}")
                                                        }
                                                        context.startActivity(Intent.createChooser(sendIntent, "Share Group Invite"))
                                                    }) {
                                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Share")
                                                    }
                                                    TextButton(onClick = {
                                                        scope.launch {
                                                            backend.revokeGroupInvitation(groupId, inv.inviteId).onSuccess {
                                                                activeInvitation = null
                                                                Toast.makeText(context, "Invite revoked", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    }) { Text("Revoke", color = tokens.error) }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (joinRequests.isNotEmpty()) {
                                    HorizontalDivider(color = tokens.divider)
                                    Text("Pending Join Requests (${joinRequests.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = tokens.warning)
                                    joinRequests.forEach { req ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(req.displayName, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = tokens.primaryText)
                                                if (req.note.isNotBlank()) Text(req.note, fontSize = 11.5.sp, color = tokens.secondaryText)
                                            }
                                            IconButton(onClick = {
                                                scope.launch {
                                                    backend.approveGroupJoin(groupId, req.uid).onSuccess { refreshDetails() }
                                                }
                                            }) {
                                                Icon(Icons.Default.Check, contentDescription = "Approve", tint = tokens.success)
                                            }
                                            IconButton(onClick = {
                                                scope.launch {
                                                    backend.rejectGroupJoin(groupId, req.uid).onSuccess { refreshDetails() }
                                                }
                                            }) {
                                                Icon(Icons.Default.Close, contentDescription = "Reject", tint = tokens.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Pinned Messages summary
                if (pinnedMessages.isNotEmpty()) {
                    item(key = "group_pinned_summary") {
                        ZeroTraceSectionTag(label = "Pinned Messages (${pinnedMessages.size})")
                        Spacer(modifier = Modifier.height(6.dp))
                        GlassCard(shape = config.shapes.cardShape) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                pinnedMessages.take(3).forEach { pm ->
                                    Text("• ${pm.senderName}: ${pm.previewText}", fontSize = 12.5.sp, color = tokens.primaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // Members Section
                item(key = "group_members_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ZeroTraceSectionTag(label = "Members (${members.size})")
                        if (canAddMembers) {
                            TextButton(onClick = { showAddMembersSheet = true }) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Members", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                items(members, key = { "m_${it.uid}" }) { member ->
                    GroupMemberRow(
                        member = member,
                        myUserId = myUserId,
                        myRole = myRole,
                        onPromote = {
                            scope.launch {
                                backend.promoteGroupAdmin(groupId, member.uid).onSuccess { refreshDetails() }
                                    .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_SHORT).show() }
                            }
                        },
                        onDemote = {
                            scope.launch {
                                backend.demoteGroupAdmin(groupId, member.uid).onSuccess { refreshDetails() }
                                    .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_SHORT).show() }
                            }
                        },
                        onRemove = {
                            scope.launch {
                                backend.removeGroupMember(groupId, member.uid).onSuccess { refreshDetails() }
                                    .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_SHORT).show() }
                            }
                        },
                        onTransferOwnership = { transferTargetMember = member }
                    )
                }

                // Attached Bots Section
                item(key = "group_bots_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ZeroTraceSectionTag(label = "Group Bots (${bots.size})")
                        if (isBotAdmin && isAdminOrOwner && group.settings.botsEnabled) {
                            TextButton(onClick = { showAddBotSheet = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Attach Bot", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (bots.isEmpty()) {
                    item(key = "group_bots_empty") {
                        GlassCard(shape = config.shapes.cardShape) {
                            Text(
                                text = if (group.settings.botsEnabled) "No bots attached to this group yet." else "Bots are currently disabled for this group.",
                                fontSize = 12.5.sp,
                                color = tokens.secondaryText,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(bots, key = { "b_${it.botId}" }) { bot ->
                        GroupBotRow(
                            bot = bot,
                            canManage = isAdminOrOwner || bot.ownerAdminId == myUserId,
                            canConfigure = isBotAdmin && bot.ownerAdminId == myUserId && onOpenBotConfig != null,
                            onConfigure = { onOpenBotConfig?.invoke(bot.botId) },
                            onRemove = {
                                scope.launch {
                                    backend.removeBotFromGroup(groupId, bot.botId).onSuccess { refreshDetails() }
                                        .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_SHORT).show() }
                                }
                            }
                        )
                    }
                }

                // Danger Zone
                item(key = "group_actions_footer") {
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassCard(shape = config.shapes.cardShape) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showReportDialog = true },
                                border = BorderStroke(0.9.dp, tokens.warning.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Flag, contentDescription = null, tint = tokens.warning)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Report Group", color = tokens.warning, fontWeight = FontWeight.SemiBold)
                            }
                            if (myRole != GroupRole.OWNER) {
                                OutlinedButton(
                                    onClick = { showLeaveConfirm = true },
                                    border = BorderStroke(0.9.dp, tokens.error.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = tokens.error)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Leave Group", color = tokens.error, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = { showDeleteConfirm = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.DeleteForever, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Delete Group Permanently", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupMemberRow(
    member: GroupMember,
    myUserId: String,
    myRole: GroupRole,
    onPromote: () -> Unit,
    onDemote: () -> Unit,
    onRemove: () -> Unit,
    onTransferOwnership: () -> Unit
) {
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    var showMenu by remember { mutableStateOf(false) }

    val canActOnMember = member.uid != myUserId && (
        myRole == GroupRole.OWNER ||
            (myRole == GroupRole.ADMIN && member.role == GroupRole.MEMBER)
        )

    GlassCard(shape = config.shapes.cardShape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarView(name = member.displayName, seed = member.avatarSeed, size = 40.dp, isOnline = false)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (member.uid == myUserId) "${member.displayName} (You)" else member.displayName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryText
                )
                if (member.username.isNotBlank()) {
                    Text("@${member.username}", fontSize = 11.5.sp, color = tokens.secondaryText)
                }
            }
            ZeroTraceStatusChip(
                text = member.role.name,
                accent = when (member.role) {
                    GroupRole.OWNER -> tokens.warning
                    GroupRole.ADMIN -> tokens.secondaryAccent
                    GroupRole.MEMBER -> tokens.secondaryText
                }
            )
            if (canActOnMember) {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Member actions", tint = tokens.secondaryText)
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        if (myRole == GroupRole.OWNER && member.role == GroupRole.MEMBER) {
                            DropdownMenuItem(
                                text = { Text("Promote to Admin") },
                                leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null) },
                                onClick = { showMenu = false; onPromote() }
                            )
                        }
                        if (myRole == GroupRole.OWNER && member.role == GroupRole.ADMIN) {
                            DropdownMenuItem(
                                text = { Text("Demote to Member") },
                                onClick = { showMenu = false; onDemote() }
                            )
                        }
                        if (myRole == GroupRole.OWNER) {
                            DropdownMenuItem(
                                text = { Text("Transfer Ownership") },
                                onClick = { showMenu = false; onTransferOwnership() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Remove from Group", color = tokens.error) },
                            onClick = { showMenu = false; onRemove() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupBotRow(
    bot: GroupBotMember,
    canManage: Boolean,
    canConfigure: Boolean,
    onConfigure: () -> Unit,
    onRemove: () -> Unit
) {
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    GlassCard(shape = config.shapes.cardShape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.secondaryAccent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.SmartToy, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(bot.displayName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = tokens.primaryText)
                Text("@${bot.username.ifBlank { bot.botId }} • ${bot.botType.name}", fontSize = 11.5.sp, color = tokens.secondaryText)
            }
            if (canConfigure) {
                TextButton(onClick = onConfigure) { Text("Config") }
            }
            if (canManage) {
                TextButton(onClick = onRemove) { Text("Remove", color = tokens.error) }
            }
        }
    }
}
