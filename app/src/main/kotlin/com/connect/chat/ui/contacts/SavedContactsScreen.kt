package com.connect.chat.ui.contacts

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.ContactPresence
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.chat.formatPresenceSubtitle
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.NewChatSheetMode
import com.connect.chat.ui.common.NewConversationBottomSheet
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.glassSurfaceColor
import kotlinx.coroutines.launch
import java.util.TreeMap

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedContactsScreen(
    onBackClick: () -> Unit,
    onOpenChat: (conversationId: String, contactId: String, contactName: String) -> Unit,
    onStartAudioCall: (contact: Contact) -> Unit,
    onStartVideoCall: (contact: Contact) -> Unit,
    onOpenInviteFriends: () -> Unit
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val repository = app.repository
    val relayManager = app.firebaseRelay
    val callManager = app.callManager
    val userModeration by relayManager.currentUserModeration.collectAsStateWithLifecycle()
    val systemConfig by relayManager.systemConfig.collectAsStateWithLifecycle()
    val contacts by repository.getContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val conversations by repository.getConversationsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val callRecords by repository.getCallRecordsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val contactPresence by relayManager.contactPresence.collectAsStateWithLifecycle()
    val contactAvatarPhotos by relayManager.contactAvatarPhotos.collectAsStateWithLifecycle()
    val searchRevision by relayManager.searchRevision.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var showNewContactSheet by remember { mutableStateOf(false) }
    var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var permissionMissingMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(contacts) {
        relayManager.observeContactsPresence(contacts)
        relayManager.observeContactsAvatars(contacts)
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
        if (!userModeration.canMakeCalls || !systemConfig.callsEnabled ||
            (callType == CallType.VIDEO && !systemConfig.videoCallsEnabled)
        ) {
            Toast.makeText(context, "Calling is currently disabled.", Toast.LENGTH_LONG).show()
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

    if (permissionMissingMessage != null) {
        val tokens = LocalZeroTraceTokens.current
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    )
                ) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = { permissionMissingMessage = null }) { Text("Cancel") }
            }
        )
    }

    if (showNewContactSheet) {
        NewConversationBottomSheet(
            contacts = contacts,
            contactAvatarPhotos = contactAvatarPhotos,
            initialMode = if (systemConfig.peopleSearchEnabled) NewChatSheetMode.FIND_PEOPLE else NewChatSheetMode.NEW_CONVERSATION,
            searchRevision = searchRevision,
            peopleSearchEnabled = systemConfig.peopleSearchEnabled,
            invitesEnabled = systemConfig.invitesEnabled,
            callsEnabled = systemConfig.callsEnabled,
            videoCallsEnabled = systemConfig.callsEnabled && systemConfig.videoCallsEnabled,
            onSearchRemoteUsers = { query, channel -> relayManager.searchUsersByEmailOrPhone(query, channel) },
            onDiscoverContacts = { identifiers -> relayManager.discoverContactsFromAddressBook(identifiers) },
            onVerifyDiscoverable = { targetUid, channel -> relayManager.verifyTargetDiscoverable(targetUid, channel) },
            onDismiss = { showNewContactSheet = false },
            onSaveContact = { contact ->
                scope.launch {
                    val savedContact = contact.copy(isSaved = true)
                    val convId = repository.startOrGetConversation(savedContact)
                    val isDemo = savedContact.id in setOf("c_sarah", "c_alex", "c_connect_team")
                    if (!isDemo) {
                        val me = repository.getCurrentUser()
                        val myHandle = PublicIdentityUtils.resolvePublicHandle(
                            phoneOrHandle = me.phoneOrHandle,
                            email = me.email,
                            phoneNumber = me.phoneNumber,
                            internalUid = me.id
                        )
                        val senderLabel = if (myHandle.isNotBlank()) "${me.name} ($myHandle)" else me.name
                        val inviteMsg = repository.sendMessage(
                            conversationId = convId,
                            recipientId = savedContact.id,
                            content = "👋 $senderLabel added you as a ZeroTrace contact. Save them back to chat & video call!",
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
                showNewContactSheet = false
                scope.launch {
                    val convId = repository.startOrGetConversation(contact.copy(isSaved = true))
                    onOpenChat(convId, contact.id, contact.name)
                }
            },
            onStartAudioCall = { contact ->
                showNewContactSheet = false
                runWithCallPermissions(CallType.AUDIO) {
                    scope.launch {
                        repository.startOrGetConversation(contact.copy(isSaved = true))
                        if (callManager.startCall(
                                contact.id,
                                contact.name,
                                PublicIdentityUtils.opaqueAvatarSeed(contact.id, contact.avatarSeed),
                                CallType.AUDIO
                            )
                        ) {
                            onStartAudioCall(contact)
                        } else {
                            Toast.makeText(context, "End your active group call before starting a 1:1 call.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onStartVideoCall = { contact ->
                showNewContactSheet = false
                runWithCallPermissions(CallType.VIDEO) {
                    scope.launch {
                        repository.startOrGetConversation(contact.copy(isSaved = true))
                        if (callManager.startCall(
                                contact.id,
                                contact.name,
                                PublicIdentityUtils.opaqueAvatarSeed(contact.id, contact.avatarSeed),
                                CallType.VIDEO
                            )
                        ) {
                            onStartVideoCall(contact)
                        } else {
                            Toast.makeText(context, "End your active group call before starting a 1:1 call.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onOpenInviteFriends = {
                showNewContactSheet = false
                onOpenInviteFriends()
            }
        )
    }

    SavedContactsContent(
        contacts = contacts,
        conversations = conversations,
        callRecords = callRecords,
        contactPresence = contactPresence,
        contactAvatarPhotos = contactAvatarPhotos,
        callsEnabled = systemConfig.callsEnabled,
        videoCallsEnabled = systemConfig.callsEnabled && systemConfig.videoCallsEnabled,
        isLoading = false,
        errorMessage = null,
        onBackClick = onBackClick,
        onAddContactClick = { showNewContactSheet = true },
        onOpenChat = { contact ->
            scope.launch {
                val convId = repository.startOrGetConversation(contact.copy(isSaved = true))
                onOpenChat(convId, contact.id, contact.name)
            }
        },
        onStartAudioCall = { contact ->
            runWithCallPermissions(CallType.AUDIO) {
                scope.launch {
                    repository.startOrGetConversation(contact.copy(isSaved = true))
                    if (callManager.startCall(contact.id, contact.name, contact.id, CallType.AUDIO)) {
                        onStartAudioCall(contact)
                    } else {
                        Toast.makeText(context, "End your active group call before starting a 1:1 call.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        },
        onStartVideoCall = { contact ->
            runWithCallPermissions(CallType.VIDEO) {
                scope.launch {
                    repository.startOrGetConversation(contact.copy(isSaved = true))
                    if (callManager.startCall(contact.id, contact.name, contact.id, CallType.VIDEO)) {
                        onStartVideoCall(contact)
                    } else {
                        Toast.makeText(context, "End your active group call before starting a 1:1 call.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        },
        onToggleFavorite = { contact ->
            scope.launch { repository.setContactFavorite(contact.id, !contact.isFavorite) }
        },
        onBlockContact = { contact ->
            scope.launch {
                repository.setContactBlocked(contact.id, true)
                Toast.makeText(context, "${contact.name} blocked", Toast.LENGTH_SHORT).show()
            }
        },
        onDeleteContact = { contact ->
            scope.launch {
                repository.deleteContact(contact.id)
                Toast.makeText(context, "${contact.name} removed", Toast.LENGTH_SHORT).show()
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedContactsContent(
    contacts: List<Contact>,
    conversations: List<Conversation> = emptyList(),
    callRecords: List<CallRecord> = emptyList(),
    contactPresence: Map<String, ContactPresence> = emptyMap(),
    contactAvatarPhotos: Map<String, String> = emptyMap(),
    callsEnabled: Boolean = true,
    videoCallsEnabled: Boolean = true,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    onBackClick: () -> Unit = {},
    onAddContactClick: () -> Unit = {},
    onOpenChat: (Contact) -> Unit = {},
    onStartAudioCall: (Contact) -> Unit = {},
    onStartVideoCall: (Contact) -> Unit = {},
    onToggleFavorite: (Contact) -> Unit = {},
    onBlockContact: (Contact) -> Unit = {},
    onDeleteContact: (Contact) -> Unit = {}
) {
    val themeConfig = LocalThemeConfig.current
    val dims = themeConfig.dimensions
    val shapes = themeConfig.shapes
    val effects = themeConfig.effects
    val tokens = LocalZeroTraceTokens.current
    val isDark = themeConfig.colors.isDark
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var previewContact by remember { mutableStateOf<Contact?>(null) }
    var deleteConfirmContact by remember { mutableStateOf<Contact?>(null) }

    // Deduplicate by ID and strictly keep only saved, non-blocked contacts
    val allSaved = remember(contacts) {
        contacts
            .filter { it.isSaved && !it.isBlocked }
            .distinctBy { it.id }
            .sortedBy { it.name.lowercase() }
    }

    val filteredSaved = remember(allSaved, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) allSaved
        else allSaved.filter {
            it.name.lowercase().contains(q) ||
                it.phoneOrHandle.lowercase().contains(q) ||
                it.email.lowercase().contains(q) ||
                it.phoneNumber.lowercase().contains(q)
        }
    }

    val favorites = remember(filteredSaved) {
        filteredSaved.filter { it.isFavorite }
    }

    val recentlyContacted = remember(filteredSaved, conversations, callRecords, searchQuery) {
        if (searchQuery.isNotBlank()) emptyList()
        else {
            val savedById = filteredSaved.associateBy { it.id }
            val latestByContact = HashMap<String, Long>()
            conversations.filter { !it.isArchived }.forEach { conv ->
                val cur = latestByContact[conv.contactId] ?: 0L
                if (conv.lastMessageTimestamp > cur) latestByContact[conv.contactId] = conv.lastMessageTimestamp
            }
            callRecords.forEach { call ->
                val cur = latestByContact[call.contactId] ?: 0L
                if (call.timestamp > cur) latestByContact[call.contactId] = call.timestamp
            }
            latestByContact.entries
                .sortedByDescending { it.value }
                .mapNotNull { savedById[it.key] }
                .take(5)
        }
    }

    val alphabeticalSections = remember(filteredSaved) {
        val grouped = TreeMap<String, MutableList<Contact>>()
        filteredSaved.forEach { contact ->
            val firstChar = contact.name.trim().firstOrNull()?.uppercaseChar()
            val section = if (firstChar != null && firstChar in 'A'..'Z') firstChar.toString() else "#"
            grouped.getOrPut(section) { mutableListOf() }.add(contact)
        }
        grouped.toMap()
    }

    previewContact?.let { selected ->
        val fresh = allSaved.find { it.id == selected.id } ?: selected
        val presence = contactPresence[fresh.id]
        val isOnline = presence?.isOnline == true
        val safeHandle = PublicIdentityUtils.resolvePublicHandle(
            phoneOrHandle = fresh.phoneOrHandle,
            email = fresh.email,
            phoneNumber = fresh.phoneNumber,
            internalUid = fresh.id
        )
        val subtitle = formatPresenceSubtitle(
            presence = presence,
            isBlocked = fresh.isBlocked,
            isSaved = fresh.isSaved,
            handle = safeHandle
        )
        ZeroTraceModalBottomSheet(
            onDismissRequest = { previewContact = null },
            containerColor = glassSurfaceColor(isDark, elevated = true)
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarView(
                        name = fresh.name,
                        seed = PublicIdentityUtils.opaqueAvatarSeed(fresh.id, fresh.avatarSeed),
                        size = 56.dp,
                        isOnline = isOnline,
                        photoPath = contactAvatarPhotos[fresh.id],
                        accentRing = isOnline
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fresh.name,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText
                        )
                        if (safeHandle.isNotBlank()) {
                            Text(
                                text = safeHandle,
                                fontSize = 12.5.sp,
                                color = tokens.secondaryText
                            )
                        }
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = if (isOnline) tokens.success else tokens.secondaryAccent
                        )
                    }
                    IconButton(onClick = { onToggleFavorite(fresh) }) {
                        Icon(
                            imageVector = if (fresh.isFavorite) Icons.Default.Star else Icons.Default.StarOutline,
                            contentDescription = if (fresh.isFavorite) "Remove favorite" else "Add to favorites",
                            tint = if (fresh.isFavorite) tokens.warning else tokens.secondaryText
                        )
                    }
                }

                if (fresh.statusMessage.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.surface,
                        border = BorderStroke(0.7.dp, tokens.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = fresh.statusMessage,
                            fontSize = 13.sp,
                            color = tokens.primaryText,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            previewContact = null
                            onOpenChat(fresh)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = tokens.onAccent
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Message", fontWeight = FontWeight.Bold)
                    }
                    if (callsEnabled) {
                        OutlinedButton(
                            onClick = {
                                previewContact = null
                                onStartAudioCall(fresh)
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.8.dp, tokens.primaryAccent)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = "Audio Call", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                        }
                        if (videoCallsEnabled) {
                            OutlinedButton(
                                onClick = {
                                    previewContact = null
                                    onStartVideoCall(fresh)
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.8.dp, tokens.secondaryAccent)
                            ) {
                                Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = tokens.secondaryAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                HorizontalDivider(color = tokens.divider)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = {
                        previewContact = null
                        onBlockContact(fresh)
                    }) {
                        Icon(Icons.Default.Block, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Block", color = tokens.warning)
                    }
                    TextButton(onClick = {
                        previewContact = null
                        deleteConfirmContact = fresh
                    }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = tokens.error, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remove Contact", color = tokens.error)
                    }
                }
            }
        }
    }

    deleteConfirmContact?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmContact = null },
            title = { Text("Remove ${target.name}?") },
            text = { Text("Removing this saved contact also removes their local conversation from this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        deleteConfirmContact = null
                        onDeleteContact(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmContact = null }) { Text("Cancel") }
            }
        )
    }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Surface(
                    color = Color.Transparent,
                    border = BorderStroke(effects.cardBorderWidth, tokens.divider.copy(alpha = 0.7f)),
                    modifier = Modifier.background(themeConfig.gradients.headerBrush)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tokens.surface,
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
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Saved Contacts",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryText
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = tokens.primaryAccent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = allSaved.size.toString(),
                                        style = ZeroTraceNumericStyle,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.primaryAccent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Device-stored ZeroTrace contacts",
                                fontSize = 11.5.sp,
                                color = tokens.secondaryText
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tokens.primaryAccent.copy(alpha = 0.16f),
                            border = BorderStroke(0.8.dp, tokens.primaryAccent.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button, onClick = onAddContactClick)
                                .semantics { contentDescription = "New Conversation or Find Contacts" }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Add", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tokens.primaryAccent)
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dims.screenHorizontalPadding, vertical = 10.dp),
                    singleLine = true,
                    placeholder = { Text("Search saved contacts...", color = tokens.secondaryText, fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", tint = tokens.secondaryText)
                            }
                        }
                    },
                    shape = shapes.cardShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.primaryAccent,
                        unfocusedBorderColor = tokens.divider,
                        focusedContainerColor = tokens.surface,
                        unfocusedContainerColor = tokens.surface,
                        focusedTextColor = tokens.primaryText,
                        unfocusedTextColor = tokens.primaryText
                    )
                )

                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = tokens.primaryAccent)
                        }
                    }

                    !errorMessage.isNullOrBlank() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(errorMessage, color = tokens.error, fontSize = 14.sp)
                                OutlinedButton(onClick = onRetry) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }

                    filteredSaved.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Contacts,
                                    contentDescription = null,
                                    tint = tokens.primaryAccent.copy(alpha = 0.65f),
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = if (searchQuery.isBlank()) "No saved contacts yet" else "No matching saved contacts",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryText
                                )
                                Text(
                                    text = if (searchQuery.isBlank()) {
                                        "Find people by ZeroTrace handle or invite friends to save contacts privately on your device."
                                    } else {
                                        "Try another name, handle, or email."
                                    },
                                    fontSize = 13.sp,
                                    color = tokens.secondaryText
                                )
                                Button(
                                    onClick = onAddContactClick,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.primaryAccent,
                                        contentColor = tokens.onAccent
                                    )
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Find or Start Conversation", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = dims.screenHorizontalPadding, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(dims.cardVerticalSpacing + 3.dp)
                        ) {
                            if (favorites.isNotEmpty()) {
                                item(key = "favorites_header", contentType = "section_header") {
                                    ZeroTraceSectionTag(
                                        label = "Favorites",
                                        trailing = favorites.size.toString(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                items(favorites, key = { "fav_${it.id}" }, contentType = { "contact_row" }) { contact ->
                                    SavedContactRowCard(
                                        contact = contact,
                                        presence = contactPresence[contact.id],
                                        avatarPhotoPath = contactAvatarPhotos[contact.id],
                                        onClick = { previewContact = contact },
                                        onQuickChat = { onOpenChat(contact) },
                                        onToggleFavorite = { onToggleFavorite(contact) }
                                    )
                                }
                            }

                            if (recentlyContacted.isNotEmpty()) {
                                item(key = "recent_header", contentType = "section_header") {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    ZeroTraceSectionTag(
                                        label = "Recently Contacted",
                                        trailing = recentlyContacted.size.toString(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                item(key = "recent_rail", contentType = "recent_rail") {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        items(recentlyContacted, key = { "recent_${it.id}" }, contentType = { "recent_contact_tile" }) { contact ->
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = tokens.surface,
                                                border = BorderStroke(0.75.dp, tokens.divider),
                                                modifier = Modifier
                                                    .width(104.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .clickable { onOpenChat(contact) }
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier.padding(10.dp)
                                                ) {
                                                    AvatarView(
                                                        name = contact.name,
                                                        seed = contact.avatarSeed.ifBlank { contact.id },
                                                        size = 44.dp,
                                                        isOnline = contactPresence[contact.id]?.isOnline == true,
                                                        photoPath = contactAvatarPhotos[contact.id]
                                                    )
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = contact.name,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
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

                            alphabeticalSections.forEach { (sectionLetter, sectionContacts) ->
                                item(key = "section_hdr_$sectionLetter", contentType = "alpha_header") {
                                    Text(
                                        text = sectionLetter,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = tokens.secondaryAccent,
                                        modifier = Modifier.padding(top = 8.dp, start = 4.dp, bottom = 2.dp)
                                    )
                                }
                                items(sectionContacts, key = { "alpha_${sectionLetter}_${it.id}" }, contentType = { "contact_row" }) { contact ->
                                    SavedContactRowCard(
                                        contact = contact,
                                        presence = contactPresence[contact.id],
                                        avatarPhotoPath = contactAvatarPhotos[contact.id],
                                        onClick = { previewContact = contact },
                                        onQuickChat = { onOpenChat(contact) },
                                        onToggleFavorite = { onToggleFavorite(contact) }
                                    )
                                }
                            }

                            item(key = "bottom_spacer", contentType = "spacer") {
                                Spacer(modifier = Modifier.height(28.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedContactRowCard(
    contact: Contact,
    presence: ContactPresence?,
    avatarPhotoPath: String?,
    onClick: () -> Unit,
    onQuickChat: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val themeConfig = LocalThemeConfig.current
    val dims = themeConfig.dimensions
    val shapes = themeConfig.shapes
    val effects = themeConfig.effects
    val tokens = LocalZeroTraceTokens.current
    val isOnline = presence?.isOnline == true
    val subtitle = formatPresenceSubtitle(
        presence = presence,
        isBlocked = contact.isBlocked,
        isSaved = contact.isSaved,
        handle = PublicIdentityUtils.resolvePublicHandle(
            phoneOrHandle = contact.phoneOrHandle,
            email = contact.email,
            phoneNumber = contact.phoneNumber,
            internalUid = contact.id
        )
    )
    Surface(
        shape = shapes.cardShape,
        color = tokens.surface.copy(alpha = 0.92f),
        border = BorderStroke(effects.cardBorderWidth, tokens.divider),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.cardShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dims.cardInnerPaddingHorizontal, vertical = dims.cardInnerPaddingVertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarView(
                name = contact.name,
                seed = PublicIdentityUtils.opaqueAvatarSeed(contact.id, contact.avatarSeed),
                size = 44.dp,
                isOnline = isOnline,
                photoPath = avatarPhotoPath,
                accentRing = isOnline
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = if (isOnline) tokens.success else tokens.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (contact.isFavorite) Icons.Default.Star else Icons.Default.StarOutline,
                    contentDescription = if (contact.isFavorite) "Unfavorite ${contact.name}" else "Favorite ${contact.name}",
                    tint = if (contact.isFavorite) tokens.warning else tokens.secondaryText,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.primaryAccent.copy(alpha = 0.14f))
                    .clickable(role = Role.Button, onClick = onQuickChat)
                    .semantics { contentDescription = "Message ${contact.name}" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Message",
                    tint = tokens.primaryAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
