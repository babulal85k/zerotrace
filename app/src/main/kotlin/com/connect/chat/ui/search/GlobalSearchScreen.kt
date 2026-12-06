package com.connect.chat.ui.search

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.FirebaseConnectionStatus
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.components.SkeletonConversationList
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.glassHeaderColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SearchScopeFilter(val label: String) {
    ALL("All"),
    CONVERSATIONS("Chats"),
    CONTACTS("Contacts"),
    MESSAGES("Messages"),
    DIRECTORY("Usernames & IDs")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchScreen(
    onBackClick: () -> Unit,
    onOpenChat: (conversationId: String, contactId: String, contactName: String) -> Unit,
    onStartCall: (contact: Contact, callType: CallType) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val app = ConnectApp.instance
    val repository = app.repository
    val relayManager = app.firebaseRelay
    val chatPreferences = app.chatPreferences
    val scope = rememberCoroutineScope()

    val contacts by repository.getContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val conversations by repository.getConversationsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val recentSearches by chatPreferences.recentSearches.collectAsStateWithLifecycle()
    val firebaseStatus by relayManager.connectionStatus.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var selectedScope by remember { mutableStateOf(SearchScopeFilter.ALL) }
    var messageMatches by remember { mutableStateOf<List<Pair<Message, Conversation>>>(emptyList()) }
    var directoryMatches by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var isLoadingRemote by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    val focusRequester = remember { FocusRequester() }
    val timeFormatter = remember { SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault()) }

    val savedContacts = remember(contacts) { contacts.filter { it.isSaved && !it.isBlocked } }
    val savedIds = remember(savedContacts) { savedContacts.map { it.id }.toSet() }

    fun isEligibleRemoteQuery(raw: String): Boolean {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        val looksLikePhone = digits.length >= 7 &&
            trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
        return when {
            trimmed.contains("@") -> {
                val local = trimmed.substringBefore("@")
                val domain = trimmed.substringAfter("@")
                local.isNotBlank() && domain.contains(".")
            }
            looksLikePhone -> true
            else -> trimmed.length >= 3
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        searchError = null
        if (trimmed.length < 2) {
            messageMatches = emptyList()
            directoryMatches = emptyList()
            isLoadingRemote = false
            return@LaunchedEffect
        }

        delay(320L)
        messageMatches = repository.searchMessages(trimmed)

        if (isEligibleRemoteQuery(trimmed)) {
            isLoadingRemote = true
            runCatching {
                relayManager.searchUsersByEmailOrPhone(trimmed)
            }.onSuccess { found ->
                directoryMatches = found.filter { it.id !in savedIds }
                isLoadingRemote = false
            }.onFailure { err ->
                directoryMatches = emptyList()
                isLoadingRemote = false
                searchError = err.localizedMessage ?: "Directory lookup unavailable right now."
            }
        } else {
            directoryMatches = emptyList()
            isLoadingRemote = false
        }
    }

    val matchingContacts = remember(query, savedContacts) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) emptyList()
        else savedContacts.filter { c ->
            c.name.contains(trimmed, ignoreCase = true) ||
                c.email.contains(trimmed, ignoreCase = true) ||
                c.phoneNumber.contains(trimmed, ignoreCase = true) ||
                c.phoneOrHandle.contains(trimmed, ignoreCase = true)
        }
    }

    val matchingConversations = remember(query, conversations) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) emptyList()
        else conversations.filter { conv ->
            conv.contactName.contains(trimmed, ignoreCase = true) ||
                conv.contactPhoneOrHandle.contains(trimmed, ignoreCase = true) ||
                (!conv.isLocked && conv.lastMessage.contains(trimmed, ignoreCase = true))
        }
    }

    val showChats = selectedScope == SearchScopeFilter.ALL || selectedScope == SearchScopeFilter.CONVERSATIONS
    val showContacts = selectedScope == SearchScopeFilter.ALL || selectedScope == SearchScopeFilter.CONTACTS
    val showMessages = selectedScope == SearchScopeFilter.ALL || selectedScope == SearchScopeFilter.MESSAGES
    val showDirectory = selectedScope == SearchScopeFilter.ALL || selectedScope == SearchScopeFilter.DIRECTORY

    val visibleConvs = if (showChats) matchingConversations else emptyList()
    val visibleContacts = if (showContacts) matchingContacts else emptyList()
    val visibleMessages = if (showMessages) messageMatches else emptyList()
    val visibleDirectory = if (showDirectory) directoryMatches else emptyList()

    val hasAnyResults = visibleConvs.isNotEmpty() || visibleContacts.isNotEmpty() ||
        visibleMessages.isNotEmpty() || visibleDirectory.isNotEmpty()

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = tokens.primaryText
                            )
                        }
                    },
                    title = {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = {
                                Text(
                                    "Search chats, usernames, messages, email...",
                                    fontSize = 14.sp,
                                    color = tokens.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent)
                            },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search", tint = tokens.secondaryText)
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { chatPreferences.addRecentSearch(query) }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = tokens.primaryText,
                                unfocusedTextColor = tokens.primaryText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = glassHeaderColor(tokens.isDark)
                    )
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                // Scope Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SearchScopeFilter.entries.forEach { scopeItem ->
                        FilterChip(
                            selected = selectedScope == scopeItem,
                            onClick = { selectedScope = scopeItem },
                            label = { Text(scopeItem.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.20f),
                                selectedLabelColor = tokens.primaryAccent
                            )
                        )
                    }
                }

                if (firebaseStatus == FirebaseConnectionStatus.OFFLINE_STANDBY || firebaseStatus == FirebaseConnectionStatus.DISCONNECTED) {
                    Surface(
                        color = tokens.warning.copy(alpha = 0.12f),
                        border = BorderStroke(0.5.dp, tokens.warning.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CloudOff, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Offline — searching local contacts, chats & messages only.",
                                fontSize = 12.sp,
                                color = tokens.primaryText
                            )
                        }
                    }
                }

                if (searchError != null) {
                    Surface(
                        color = tokens.error.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = searchError!!,
                            color = tokens.error,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (query.isBlank()) {
                        if (recentSearches.isNotEmpty()) {
                            item(key = "recent_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Recent Searches",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.primaryAccent
                                    )
                                    TextButton(onClick = { chatPreferences.clearRecentSearches() }) {
                                        Text("Clear History", fontSize = 12.sp, color = tokens.secondaryText)
                                    }
                                }
                            }
                            items(recentSearches, key = { "recent_$it" }) { item ->
                                GlassCard(
                                    shape = ZeroTraceRadius.cardShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(ZeroTraceRadius.cardShape)
                                        .clickable { query = item }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.History, contentDescription = null, tint = tokens.secondaryText, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = item,
                                            fontSize = 14.sp,
                                            color = tokens.primaryText,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { chatPreferences.removeRecentSearch(item) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = tokens.secondaryText, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "suggestions_header") {
                            Text(
                                text = "Quick Suggestions",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.primaryAccent,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                            )
                        }

                        if (savedContacts.isEmpty()) {
                            item(key = "search_tips") {
                                GlassCard(shape = ZeroTraceRadius.cardShape) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = "Search across your device & ZeroTrace",
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.primaryText
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Type a saved contact name, message text, or enter an exact Email ID, Mobile No. (7+ digits), or Username (3+ chars) to discover someone on ZeroTrace.",
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                }
                            }
                        } else {
                            items(savedContacts.take(6), key = { "suggest_${it.id}" }) { contact ->
                                SearchContactCard(
                                    contact = contact,
                                    isSaved = true,
                                    onChat = {
                                        scope.launch {
                                            val convId = repository.startOrGetConversation(contact)
                                            onOpenChat(convId, contact.id, contact.name)
                                        }
                                    },
                                    onAudioCall = { onStartCall(contact, CallType.AUDIO) },
                                    onVideoCall = { onStartCall(contact, CallType.VIDEO) },
                                    onSave = {}
                                )
                            }
                        }
                    } else {
                        if (isLoadingRemote && !hasAnyResults) {
                            item(key = "loading_skeleton") {
                                SkeletonConversationList(count = 3)
                            }
                        }

                        if (visibleContacts.isNotEmpty()) {
                            item(key = "sec_contacts") {
                                SearchSectionLabel("Saved Contacts (${visibleContacts.size})")
                            }
                            items(visibleContacts, key = { "sc_${it.id}" }) { contact ->
                                SearchContactCard(
                                    contact = contact,
                                    isSaved = true,
                                    onChat = {
                                        chatPreferences.addRecentSearch(query)
                                        scope.launch {
                                            val convId = repository.startOrGetConversation(contact)
                                            onOpenChat(convId, contact.id, contact.name)
                                        }
                                    },
                                    onAudioCall = {
                                        chatPreferences.addRecentSearch(query)
                                        onStartCall(contact, CallType.AUDIO)
                                    },
                                    onVideoCall = {
                                        chatPreferences.addRecentSearch(query)
                                        onStartCall(contact, CallType.VIDEO)
                                    },
                                    onSave = {}
                                )
                            }
                        }

                        if (visibleConvs.isNotEmpty()) {
                            item(key = "sec_convs") {
                                SearchSectionLabel("Conversations (${visibleConvs.size})")
                            }
                            items(visibleConvs, key = { "sconv_${it.id}" }) { conv ->
                                GlassCard(
                                    shape = ZeroTraceRadius.cardShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(ZeroTraceRadius.cardShape)
                                        .clickable {
                                            chatPreferences.addRecentSearch(query)
                                            onOpenChat(conv.id, conv.contactId, conv.contactName)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AvatarView(
                                            name = conv.contactName,
                                            seed = conv.contactId,
                                            size = 44.dp,
                                            isOnline = conv.isOnline
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = conv.contactName,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 15.sp,
                                                color = tokens.primaryText
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (conv.isLocked) {
                                                    Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(13.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                }
                                                Text(
                                                    text = if (conv.isLocked) "Locked chat" else conv.lastMessage,
                                                    fontSize = 12.sp,
                                                    color = tokens.secondaryText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Text(
                                            text = timeFormatter.format(Date(conv.lastMessageTimestamp)),
                                            fontSize = 11.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                }
                            }
                        }

                        if (visibleMessages.isNotEmpty()) {
                            item(key = "sec_msgs") {
                                SearchSectionLabel("Messages (${visibleMessages.size})")
                            }
                            items(visibleMessages, key = { "smsg_${it.first.id}" }) { (msg, conv) ->
                                GlassCard(
                                    shape = ZeroTraceRadius.cardShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(ZeroTraceRadius.cardShape)
                                        .clickable {
                                            chatPreferences.addRecentSearch(query)
                                            onOpenChat(conv.id, conv.contactId, conv.contactName)
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = conv.contactName,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                                color = tokens.primaryAccent
                                            )
                                            Text(
                                                text = timeFormatter.format(Date(msg.timestamp)),
                                                fontSize = 11.sp,
                                                color = tokens.secondaryText
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = msg.content,
                                            fontSize = 13.sp,
                                            color = tokens.primaryText,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (visibleDirectory.isNotEmpty()) {
                            item(key = "sec_dir") {
                                SearchSectionLabel("ZeroTrace Directory (${visibleDirectory.size})")
                            }
                            items(visibleDirectory, key = { "sdir_${it.id}" }) { remote ->
                                SearchContactCard(
                                    contact = remote,
                                    isSaved = false,
                                    onChat = {},
                                    onAudioCall = {},
                                    onVideoCall = {},
                                    onSave = {
                                        chatPreferences.addRecentSearch(query)
                                        scope.launch {
                                            val saved = remote.copy(isSaved = true)
                                            val convId = repository.startOrGetConversation(saved)
                                            val me = repository.getCurrentUser()
                                            val myId = me.email ?: me.phoneNumber ?: me.phoneOrHandle
                                            val invite = repository.sendMessage(
                                                conversationId = convId,
                                                recipientId = saved.id,
                                                content = "👋 ${me.name} ($myId) saved your ZeroTrace ID. Save theirs to chat & video call!",
                                                type = MessageType.SYSTEM
                                            )
                                            relayManager.sendTransitMessage(invite, saved.id)
                                            Toast.makeText(context, "Saved ${saved.name}", Toast.LENGTH_SHORT).show()
                                            onOpenChat(convId, saved.id, saved.name)
                                        }
                                    }
                                )
                            }
                        }

                        if (!isLoadingRemote && !hasAnyResults) {
                            item(key = "empty_search") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp, horizontal = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            Icons.Default.SearchOff,
                                            contentDescription = null,
                                            tint = tokens.secondaryText,
                                            modifier = Modifier.size(48.dp)
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "No results for \"${query.trim()}\"",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = tokens.primaryText
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Try a full username (3+ chars), exact Email ID, or 7+ digit phone number.",
                                            fontSize = 12.5.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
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
private fun SearchSectionLabel(text: String) {
    val tokens = LocalZeroTraceTokens.current
    Text(
        text = text,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold,
        color = tokens.primaryAccent,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

@Composable
private fun SearchContactCard(
    contact: Contact,
    isSaved: Boolean,
    onChat: () -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit,
    onSave: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val subtitle = listOfNotNull(
        contact.email.takeIf { it.isNotBlank() },
        contact.phoneNumber.takeIf { it.isNotBlank() }
    ).distinct().joinToString(" • ").ifBlank { contact.phoneOrHandle }

    GlassCard(
        shape = ZeroTraceRadius.cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(ZeroTraceRadius.cardShape)
            .clickable(enabled = isSaved, onClick = onChat)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarView(
                name = contact.name,
                seed = contact.avatarSeed.ifBlank { contact.id },
                size = 44.dp,
                isOnline = contact.isOnline
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.name,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = tokens.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = tokens.primaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isSaved) {
                IconButton(onClick = onChat, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Chat", tint = tokens.primaryAccent, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onAudioCall, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.Call, contentDescription = "Voice Call", tint = tokens.primaryAccent, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onVideoCall, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = tokens.primaryAccent, modifier = Modifier.size(20.dp))
                }
            } else {
                Button(
                    onClick = onSave,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = Color(0xFF02281F)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save ID", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
