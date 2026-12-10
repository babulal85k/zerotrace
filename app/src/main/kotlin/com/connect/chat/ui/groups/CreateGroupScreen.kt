package com.connect.chat.ui.groups

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.local.models.BotProfile
import com.connect.chat.data.local.models.BotStatus
import com.connect.chat.data.local.models.GroupPermissionLevel
import com.connect.chat.data.local.models.GroupSettings
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import kotlinx.coroutines.launch

@Composable
fun CreateGroupScreen(
    onBackClick: () -> Unit,
    onGroupCreated: (groupId: String, groupName: String) -> Unit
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
    val canAttachBots = authed?.isBotAdmin == true || authed?.isSuperAdmin == true

    val contacts by repository.getContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val eligibleContacts = remember(contacts) {
        val demoIds = setOf("c_sarah", "c_alex", "c_connect_team")
        contacts.filter { it.isSaved && !it.isBlocked && it.id !in demoIds }
            .sortedBy { it.name.lowercase() }
    }

    var step by rememberSaveable { mutableIntStateOf(1) }
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("GENERAL") }
    var contactQuery by rememberSaveable { mutableStateOf("") }
    var selectedMemberIds by rememberSaveable { mutableStateOf(emptyList<String>()) }

    var whoCanSend by rememberSaveable { mutableStateOf(GroupPermissionLevel.ALL_MEMBERS) }
    var whoCanAdd by rememberSaveable { mutableStateOf(GroupPermissionLevel.ADMINS_ONLY) }
    var whoCanEdit by rememberSaveable { mutableStateOf(GroupPermissionLevel.ADMINS_ONLY) }
    var whoCanInvite by rememberSaveable { mutableStateOf(GroupPermissionLevel.ADMINS_ONLY) }
    var whoCanPin by rememberSaveable { mutableStateOf(GroupPermissionLevel.ADMINS_ONLY) }
    var botsEnabled by rememberSaveable { mutableStateOf(true) }
    var requireJoinApproval by rememberSaveable { mutableStateOf(false) }

    var ownedBots by remember { mutableStateOf<List<BotProfile>>(emptyList()) }
    var selectedBotIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var isCreating by remember { mutableStateOf(false) }

    LaunchedEffect(canAttachBots) {
        if (canAttachBots) {
            backend.getOwnedBots(status = BotStatus.ACTIVE, pageSize = 50).onSuccess { res ->
                ownedBots = res.bots
            }
        }
    }

    val categories = listOf("GENERAL", "COMMUNITY", "WORK", "SECURITY", "BOTS")

    ConnectAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (step > 1) step-- else onBackClick() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (step) {
                            1 -> "Step 1 of 4 • Group Info"
                            2 -> "Step 2 of 4 • Select Members"
                            3 -> "Step 3 of 4 • Permissions & Bots"
                            else -> "Step 4 of 4 • Confirm & Create"
                        },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryText
                    )
                    Text(
                        text = "Device-only group history • Server-enforced permissions",
                        fontSize = 11.5.sp,
                        color = tokens.secondaryText
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { step / 4f },
                color = tokens.primaryAccent,
                trackColor = tokens.divider,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(modifier = Modifier.height(12.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (step) {
                    1 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlassCard(shape = config.shapes.elevatedCardShape, elevated = true) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AvatarView(
                                            name = name.ifBlank { "Group" },
                                            seed = "new_grp_${name.trim()}",
                                            size = 58.dp,
                                            isOnline = false,
                                            accentRing = true
                                        )
                                        Column {
                                            Text(
                                                text = name.ifBlank { "New ZeroTrace Group" },
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = tokens.primaryText
                                            )
                                            Text(
                                                text = category,
                                                fontSize = 11.5.sp,
                                                color = tokens.primaryAccent,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = name,
                                        onValueChange = { if (it.length <= 80) name = it },
                                        label = { Text("Group Name *") },
                                        placeholder = { Text("e.g., Incident Response Team") },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = description,
                                        onValueChange = { if (it.length <= 400) description = it },
                                        label = { Text("Description (Optional)") },
                                        placeholder = { Text("Purpose, rules, or topic of this group...") },
                                        minLines = 3,
                                        maxLines = 5,
                                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    ZeroTraceSectionTag(label = "Category")
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        categories.forEach { cat ->
                                            FilterChip(
                                                selected = category == cat,
                                                onClick = { category = cat },
                                                label = { Text(cat, fontSize = 12.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.18f),
                                                    selectedLabelColor = tokens.primaryAccent
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        val filtered = remember(eligibleContacts, contactQuery) {
                            val q = contactQuery.trim().lowercase()
                            eligibleContacts.filter {
                                q.isBlank() || it.name.lowercase().contains(q) || it.phoneOrHandle.lowercase().contains(q)
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = contactQuery,
                                onValueChange = { contactQuery = it },
                                placeholder = { Text("Filter saved contacts...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent) },
                                singleLine = true,
                                shape = config.shapes.cardShape,
                                modifier = Modifier.fillMaxWidth()
                            )
                            ZeroTraceSectionTag(
                                label = "Saved Contacts",
                                trailing = "${selectedMemberIds.size} selected"
                            )
                            if (filtered.isEmpty()) {
                                GlassCard(shape = config.shapes.cardShape) {
                                    Text(
                                        text = "No saved contacts available yet. You can still create the group now and invite members later via invite links.",
                                        fontSize = 13.sp,
                                        color = tokens.secondaryText,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(filtered, key = { it.id }) { contact ->
                                        val isSelected = contact.id in selectedMemberIds
                                        GlassCard(
                                            shape = config.shapes.cardShape,
                                            selected = isSelected,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(config.shapes.cardShape)
                                                .clickable {
                                                    selectedMemberIds = if (isSelected) {
                                                        selectedMemberIds - contact.id
                                                    } else {
                                                        selectedMemberIds + contact.id
                                                    }
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AvatarView(name = contact.name, seed = contact.avatarSeed, size = 40.dp, isOnline = contact.isOnline)
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(contact.name, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                                                    if (contact.phoneOrHandle.isNotBlank()) {
                                                        Text(contact.phoneOrHandle, fontSize = 12.sp, color = tokens.secondaryText)
                                                    }
                                                }
                                                Icon(
                                                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                    contentDescription = null,
                                                    tint = if (isSelected) tokens.primaryAccent else tokens.secondaryText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlassCard(shape = config.shapes.cardShape) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ZeroTraceSectionTag(label = "Member Permissions")
                                    PermissionLevelPicker("Who can send messages", whoCanSend) { whoCanSend = it }
                                    HorizontalDivider(color = tokens.divider)
                                    PermissionLevelPicker("Who can add members", whoCanAdd) { whoCanAdd = it }
                                    HorizontalDivider(color = tokens.divider)
                                    PermissionLevelPicker("Who can edit group info", whoCanEdit) { whoCanEdit = it }
                                    HorizontalDivider(color = tokens.divider)
                                    PermissionLevelPicker("Who can create invite links", whoCanInvite) { whoCanInvite = it }
                                    HorizontalDivider(color = tokens.divider)
                                    PermissionLevelPicker("Who can pin & announce", whoCanPin) { whoCanPin = it }
                                    HorizontalDivider(color = tokens.divider)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Require Join Approval", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tokens.primaryText)
                                            Text("Admins must approve link-based joins", fontSize = 11.5.sp, color = tokens.secondaryText)
                                        }
                                        Switch(
                                            checked = requireJoinApproval,
                                            onCheckedChange = { requireJoinApproval = it },
                                            colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Allow Admin-Managed Bots", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tokens.primaryText)
                                            Text("Allow approved bots to assist in this group", fontSize = 11.5.sp, color = tokens.secondaryText)
                                        }
                                        Switch(
                                            checked = botsEnabled,
                                            onCheckedChange = { botsEnabled = it },
                                            colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                                        )
                                    }
                                }
                            }

                            if (canAttachBots && botsEnabled && ownedBots.isNotEmpty()) {
                                GlassCard(shape = config.shapes.cardShape) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ZeroTraceSectionTag(
                                            label = "Attach Owned Bots (Optional)",
                                            trailing = "${selectedBotIds.size} selected"
                                        )
                                        ownedBots.forEach { bot ->
                                            val checked = bot.botId in selectedBotIds
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        selectedBotIds = if (checked) selectedBotIds - bot.botId else selectedBotIds + bot.botId
                                                    }
                                                    .padding(vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(
                                                    checked = checked,
                                                    onCheckedChange = {
                                                        selectedBotIds = if (checked) selectedBotIds - bot.botId else selectedBotIds + bot.botId
                                                    }
                                                )
                                                Icon(Icons.Default.SmartToy, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(bot.displayName, fontWeight = FontWeight.SemiBold, color = tokens.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("@${bot.username} • ${bot.botType.label}", fontSize = 11.5.sp, color = tokens.secondaryText)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlassCard(shape = config.shapes.elevatedCardShape, elevated = true) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(name.trim(), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primaryText)
                                    if (description.isNotBlank()) {
                                        Text(description.trim(), fontSize = 13.sp, color = tokens.secondaryText)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ZeroTraceStatusChip(text = category, accent = tokens.primaryAccent)
                                        ZeroTraceStatusChip(text = "${selectedMemberIds.size + 1} members", accent = tokens.secondaryAccent)
                                        if (botsEnabled && selectedBotIds.isNotEmpty()) {
                                            ZeroTraceStatusChip(text = "${selectedBotIds.size} bots", accent = tokens.warning)
                                        }
                                    }
                                    HorizontalDivider(color = tokens.divider)
                                    SummaryLine("Send Messages", whoCanSend.label)
                                    SummaryLine("Add Members", whoCanAdd.label)
                                    SummaryLine("Edit Info", whoCanEdit.label)
                                    SummaryLine("Invite Links", whoCanInvite.label)
                                    SummaryLine("Pin & Announcements", whoCanPin.label)
                                    SummaryLine("Join Approval", if (requireJoinApproval) "Required" else "Open via Invite")
                                    SummaryLine("Bots Enabled", if (botsEnabled) "Yes" else "No")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = !isCreating,
                    onClick = { if (step > 1) step-- else onBackClick() },
                    shape = config.shapes.buttonShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (step > 1) "Previous" else "Cancel")
                }

                Button(
                    enabled = !isCreating && (step != 1 || name.trim().length >= 2),
                    onClick = {
                        if (step < 4) {
                            step++
                        } else {
                            scope.launch {
                                isCreating = true
                                val settings = GroupSettings(
                                    whoCanSendMessages = whoCanSend,
                                    whoCanAddMembers = whoCanAdd,
                                    whoCanEditInfo = whoCanEdit,
                                    whoCanInvite = whoCanInvite,
                                    whoCanPinAnnouncements = whoCanPin,
                                    botsEnabled = botsEnabled,
                                    requireJoinApproval = requireJoinApproval
                                )
                                backend.createGroup(
                                    name = name.trim(),
                                    description = description.trim(),
                                    category = category,
                                    memberUids = selectedMemberIds,
                                    botIds = if (botsEnabled) selectedBotIds else emptyList(),
                                    settings = settings
                                ).onSuccess { created ->
                                    repository.upsertLocalGroup(created)
                                    Toast.makeText(context, "Group \"${created.name}\" created!", Toast.LENGTH_SHORT).show()
                                    onGroupCreated(created.groupId, created.name)
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Failed to create group", Toast.LENGTH_LONG).show()
                                }
                                isCreating = false
                            }
                        }
                    },
                    shape = config.shapes.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                    modifier = Modifier.weight(1.4f)
                ) {
                    if (isCreating) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.onAccent)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = if (step < 4) "Next" else "Create Group",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
internal fun PermissionLevelPicker(
    title: String,
    selected: GroupPermissionLevel,
    onSelect: (GroupPermissionLevel) -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GroupPermissionLevel.entries.forEach { level ->
                val isSelected = level == selected
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) tokens.primaryAccent.copy(alpha = 0.18f) else Color.Transparent,
                    border = BorderStroke(0.8.dp, if (isSelected) tokens.primaryAccent else tokens.divider),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(level) }
                ) {
                    Text(
                        text = level.label,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) tokens.primaryAccent else tokens.secondaryText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.5.sp, color = tokens.secondaryText)
        Text(value, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
    }
}
