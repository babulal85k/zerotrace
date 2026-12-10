package com.connect.chat.ui.search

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.FirebaseConnectionStatus
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.DiscoverySearchChannel
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.monetization.ZeroTraceSponsoredAdCard
import com.connect.chat.monetization.model.AdSurface
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.components.SkeletonConversationList
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.ZeroTraceRadius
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
    DIRECTORY("Directory")
}

@Composable
fun GlobalSearchScreen(
    onBackClick: () -> Unit,
    onOpenChat: (conversationId: String, contactId: String, contactName: String) -> Unit,
    onStartCall: (contact: Contact, callType: CallType) -> Unit
) {
    val context = LocalContext.current
    val themeConfig = LocalThemeConfig.current
    val dims = themeConfig.dimensions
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
    val contactPresence by relayManager.contactPresence.collectAsStateWithLifecycle()
    val contactAvatarPhotos by relayManager.contactAvatarPhotos.collectAsStateWithLifecycle()
    val searchRevision by relayManager.searchRevision.collectAsStateWithLifecycle()
    val systemConfig by relayManager.systemConfig.collectAsStateWithLifecycle()
    val peopleSearchEnabled = systemConfig.peopleSearchEnabled
    val callsEnabled = systemConfig.callsEnabled
    val videoCallsEnabled = systemConfig.callsEnabled && systemConfig.videoCallsEnabled
    val lifecycleOwner = LocalLifecycleOwner.current

    var resumeCounter by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeCounter++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var query by remember { mutableStateOf("") }
    var selectedScope by remember { mutableStateOf(SearchScopeFilter.ALL) }
    var messageMatches by remember { mutableStateOf<List<Pair<Message, Conversation>>>(emptyList()) }
    var directoryMatches by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var isLoadingRemote by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    val focusRequester = remember { FocusRequester() }
    val timeFormatter = remember { SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault()) }

    val blockedIds = remember(contacts) { contacts.filter { it.isBlocked }.map { it.id }.toSet() }
    val savedContacts = remember(contacts) {
        val demoIds = setOf("c_sarah", "c_alex", "c_connect_team")
        contacts
            .filter { it.isSaved && !it.isBlocked }
            .sortedWith(compareBy<Contact> { it.id in demoIds }.thenBy { it.name.lowercase() })
    }
    val savedIds = remember(savedContacts) { savedContacts.map { it.id }.toSet() }

    fun resolveChannelForQuery(raw: String): DiscoverySearchChannel {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        val looksLikePhone = digits.length >= 7 &&
            trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
        return when {
            trimmed.contains("@") && !trimmed.startsWith("@") -> DiscoverySearchChannel.EMAIL
            looksLikePhone -> DiscoverySearchChannel.PHONE
            else -> DiscoverySearchChannel.USERNAME
        }
    }

    fun isEligibleRemoteQuery(raw: String): Boolean {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        val hasOnlyPhoneChars = trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
        val looksLikePhone = digits.length >= 7 && hasOnlyPhoneChars
        return when {
            trimmed.contains("@") && !trimmed.startsWith("@") -> {
                val local = trimmed.substringBefore("@")
                val domain = trimmed.substringAfter("@")
                local.isNotBlank() && domain.contains(".")
            }
            looksLikePhone -> true
            hasOnlyPhoneChars && digits.isNotEmpty() -> false
            else -> trimmed.removePrefix("@").length >= 3
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(peopleSearchEnabled) {
        if (!peopleSearchEnabled && selectedScope == SearchScopeFilter.DIRECTORY) {
            selectedScope = SearchScopeFilter.ALL
        }
    }

    LaunchedEffect(query, searchRevision, resumeCounter, blockedIds, peopleSearchEnabled) {
        val trimmed = query.trim()
        searchError = null
        // Clear previous directory results immediately so stale results are never shown during re-query
        directoryMatches = emptyList()
        if (trimmed.length < 2) {
            messageMatches = emptyList()
            isLoadingRemote = false
            return@LaunchedEffect
        }

        delay(320L)
        messageMatches = repository.searchMessages(trimmed)

        if (peopleSearchEnabled && isEligibleRemoteQuery(trimmed)) {
            isLoadingRemote = true
            val channel = resolveChannelForQuery(trimmed)
            runCatching {
                relayManager.searchUsersByEmailOrPhone(trimmed, channel)
            }.onSuccess { found ->
                directoryMatches = found.filter { it.id !in savedIds && it.id !in blockedIds }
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
    val showDirectory = peopleSearchEnabled &&
        (selectedScope == SearchScopeFilter.ALL || selectedScope == SearchScopeFilter.DIRECTORY)

    val visibleConvs = if (showChats) matchingConversations else emptyList()
    val visibleContacts = if (showContacts) matchingContacts else emptyList()
    val visibleMessages = if (showMessages) messageMatches else emptyList()
    val visibleDirectory = if (showDirectory) {
        directoryMatches.filter { it.id !in savedIds && it.id !in blockedIds }
    } else emptyList()

    val hasAnyResults = visibleConvs.isNotEmpty() || visibleContacts.isNotEmpty() ||
        visibleMessages.isNotEmpty() || visibleDirectory.isNotEmpty()

    var isSearchFocused by remember { mutableStateOf(false) }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(themeConfig.gradients.headerBrush)
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dims.screenHorizontalPadding, vertical = dims.headerVerticalPadding + 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = tokens.surface,
                            border = BorderStroke(0.75.dp, tokens.divider),
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .clickable(role = Role.Button, onClick = onBackClick)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = tokens.primaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = tokens.surface.copy(alpha = 0.94f),
                            border = BorderStroke(
                                if (isSearchFocused || query.isNotEmpty()) 1.25.dp else 0.9.dp,
                                if (isSearchFocused || query.isNotEmpty()) tokens.primaryAccent.copy(alpha = 0.78f) else tokens.divider
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = {
                                    Text(
                                        "Search chats, usernames, messages...",
                                        fontSize = 13.5.sp,
                                        color = tokens.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(19.dp))
                                },
                                trailingIcon = {
                                    if (isLoadingRemote) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 6.dp)) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = tokens.primaryAccent
                                            )
                                            if (query.isNotEmpty()) {
                                                IconButton(
                                                    onClick = {
                                                        query = ""
                                                        searchError = null
                                                        directoryMatches = emptyList()
                                                    }
                                                ) {
                                                    Icon(Icons.Default.Close, contentDescription = "Clear search", tint = tokens.secondaryText, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    } else if (query.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                query = ""
                                                searchError = null
                                                directoryMatches = emptyList()
                                            }
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear search", tint = tokens.secondaryText, modifier = Modifier.size(18.dp))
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
                                    .onFocusChanged { isSearchFocused = it.isFocused }
                            )
                        }
                    }
                    HorizontalDivider(color = tokens.divider.copy(alpha = 0.28f), thickness = 0.6.dp)
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SearchScopeFilter.entries
                        .filter { it != SearchScopeFilter.DIRECTORY || peopleSearchEnabled }
                        .forEach { scopeItem ->
                        val isScopeSelected = selectedScope == scopeItem
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isScopeSelected) tokens.primaryAccent else tokens.surface.copy(alpha = 0.78f),
                            border = BorderStroke(0.75.dp, if (isScopeSelected) tokens.primaryAccent else tokens.divider),
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Tab) { selectedScope = scopeItem }
                                .semantics { selected = isScopeSelected }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = scopeItem.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isScopeSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isScopeSelected) tokens.onAccent else tokens.secondaryText,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                if (firebaseStatus == FirebaseConnectionStatus.OFFLINE_STANDBY || firebaseStatus == FirebaseConnectionStatus.DISCONNECTED) {
                    Surface(
                        color = tokens.warning.copy(alpha = 0.12f),
                        border = BorderStroke(0.5.dp, tokens.warning.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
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
                            .padding(horizontal = 14.dp, vertical = 4.dp)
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
                    contentPadding = PaddingValues(dims.screenHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(dims.sectionGap)
                ) {
                    if (query.isBlank()) {
                        if (recentSearches.isNotEmpty()) {
                            item(key = "recent_header", contentType = "section_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    ZeroTraceSectionTag("Recent Queries")
                                    TextButton(onClick = { chatPreferences.clearRecentSearches() }) {
                                        Text("Clear History", fontSize = 12.sp, color = tokens.secondaryText)
                                    }
                                }
                            }
                            items(recentSearches, key = { "recent_$it" }, contentType = { "recent_query" }) { item ->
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
                                        Icon(Icons.Default.History, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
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

                        item(key = "suggestions_header", contentType = "section_header") {
                            ZeroTraceSectionTag(
                                label = if (savedContacts.isNotEmpty()) "Saved Contacts" else "Quick Access",
                                trailing = if (savedContacts.isNotEmpty()) "${savedContacts.size}" else null,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (savedContacts.isEmpty()) {
                            item(key = "search_tips", contentType = "search_tips") {
                                GlassCard(shape = ZeroTraceRadius.cardShape) {
                                    Column(modifier = Modifier.padding(18.dp)) {
                                        Text(
                                            text = "Search across your device & ZeroTrace",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = tokens.primaryText
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Type a saved contact name, local message text, or enter an exact Email ID, Mobile No. (7+ digits), or Username (3+ chars) to discover someone on ZeroTrace.",
                                            fontSize = 12.5.sp,
                                            lineHeight = 18.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                }
                            }
                        } else {
                            items(savedContacts, key = { "suggest_${it.id}" }, contentType = { "contact_result" }) { contact ->
                                SearchContactCard(
                                    contact = contact,
                                    isOnline = contactPresence[contact.id]?.isOnline ?: false,
                                    photoPath = contactAvatarPhotos[contact.id],
                                    isSaved = true,
                                    onChat = {
                                        scope.launch {
                                            val convId = repository.startOrGetConversation(contact)
                                            onOpenChat(convId, contact.id, contact.name)
                                        }
                                    },
                                    onAudioCall = { onStartCall(contact, CallType.AUDIO) },
                                    onVideoCall = { onStartCall(contact, CallType.VIDEO) },
                                    callsEnabled = callsEnabled,
                                    videoCallsEnabled = videoCallsEnabled,
                                    onSave = {}
                                )
                            }
                        }
                    } else {
                        if (isLoadingRemote) {
                            item(key = "loading_directory_status") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = tokens.primaryAccent
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Searching ZeroTrace directory...",
                                        fontSize = 12.sp,
                                        color = tokens.secondaryText
                                    )
                                }
                            }
                            if (!hasAnyResults) {
                                item(key = "loading_skeleton") {
                                    SkeletonConversationList(count = 3)
                                }
                            }
                        }

                        if (visibleContacts.isNotEmpty()) {
                            item(key = "sec_contacts", contentType = "section_header") {
                                ZeroTraceSectionTag("Saved Contacts", trailing = "${visibleContacts.size}", modifier = Modifier.fillMaxWidth())
                            }
                            items(visibleContacts, key = { "sc_${it.id}" }, contentType = { "contact_result" }) { contact ->
                                SearchContactCard(
                                    contact = contact,
                                    isOnline = contactPresence[contact.id]?.isOnline ?: false,
                                    photoPath = contactAvatarPhotos[contact.id],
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
                                    callsEnabled = callsEnabled,
                                    videoCallsEnabled = videoCallsEnabled,
                                    onSave = {}
                                )
                            }
                        }

                        if (visibleConvs.isNotEmpty()) {
                            item(key = "sec_convs", contentType = "section_header") {
                                ZeroTraceSectionTag("Conversations", trailing = "${visibleConvs.size}", modifier = Modifier.fillMaxWidth())
                            }
                            items(visibleConvs, key = { "sconv_${it.id}" }, contentType = { "conv_result" }) { conv ->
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
                                            size = 46.dp,
                                            isOnline = contactPresence[conv.contactId]?.isOnline ?: false,
                                            photoPath = contactAvatarPhotos[conv.contactId]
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
                                                    fontSize = 12.5.sp,
                                                    color = tokens.secondaryText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Text(
                                            text = timeFormatter.format(Date(conv.lastMessageTimestamp)),
                                            style = ZeroTraceNumericStyle,
                                            fontSize = 11.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                }
                            }
                        }

                        if (visibleMessages.isNotEmpty()) {
                            item(key = "sec_msgs", contentType = "section_header") {
                                ZeroTraceSectionTag("Messages", trailing = "${visibleMessages.size}", modifier = Modifier.fillMaxWidth())
                            }
                            items(visibleMessages, key = { "smsg_${it.first.id}" }, contentType = { "msg_result" }) { (msg, conv) ->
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
                                                style = ZeroTraceNumericStyle,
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
                            item(key = "sec_dir", contentType = "section_header") {
                                ZeroTraceSectionTag("ZeroTrace Directory", trailing = "${visibleDirectory.size}", modifier = Modifier.fillMaxWidth())
                            }
                            items(visibleDirectory, key = { "sdir_${it.id}" }, contentType = { "dir_result" }) { remote ->
                                SearchContactCard(
                                    contact = remote,
                                    isOnline = false,
                                    photoPath = contactAvatarPhotos[remote.id],
                                    isSaved = false,
                                    onChat = {},
                                    onAudioCall = {},
                                    onVideoCall = {},
                                    onSave = {
                                        chatPreferences.addRecentSearch(query)
                                        scope.launch {
                                            val channel = resolveChannelForQuery(query)
                                            val stillDiscoverable = runCatching {
                                                relayManager.verifyTargetDiscoverable(remote.id, channel)
                                            }.getOrDefault(false)
                                            if (!stillDiscoverable) {
                                                directoryMatches = directoryMatches.filterNot { it.id == remote.id }
                                                Toast.makeText(
                                                    context,
                                                    "This user is no longer discoverable",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                return@launch
                                            }
                                            val saved = remote.copy(isSaved = true)
                                            val convId = repository.startOrGetConversation(saved)
                                            val me = repository.getCurrentUser()
                                            val myHandle = PublicIdentityUtils.resolvePublicHandle(
                                                phoneOrHandle = me.phoneOrHandle,
                                                email = me.email,
                                                phoneNumber = me.phoneNumber,
                                                internalUid = me.id
                                            )
                                            val senderLabel = if (myHandle.isNotBlank()) "${me.name} ($myHandle)" else me.name
                                            val invite = repository.sendMessage(
                                                conversationId = convId,
                                                recipientId = saved.id,
                                                content = "👋 $senderLabel added you as a ZeroTrace contact. Save them back to chat & video call!",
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
                                GlassCard(shape = ZeroTraceRadius.cardShape) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            Icons.Default.SearchOff,
                                            contentDescription = null,
                                            tint = tokens.secondaryText,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "No results for \"${query.trim()}\"",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.5.sp,
                                            color = tokens.primaryText
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Try a full username (3+ chars), exact Email ID, or 7+ digit phone number.",
                                            fontSize = 12.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (selectedScope == SearchScopeFilter.DIRECTORY || (selectedScope == SearchScopeFilter.ALL && query.isBlank())) {
                        item(key = "discover_people_ad") {
                            ZeroTraceSponsoredAdCard(
                                surface = AdSurface.DISCOVER_PEOPLE,
                                entitlementService = app.entitlementService,
                                adManager = app.adManager,
                                adUnitId = com.connect.chat.monetization.ConsentAndAdManager.SEARCH_BANNER_AD_UNIT_ID,
                                cardColor = tokens.surface,
                                borderColor = tokens.divider,
                                primaryTextColor = tokens.primaryText,
                                secondaryTextColor = tokens.secondaryText,
                                accentColor = tokens.primaryAccent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchContactCard(
    contact: Contact,
    isOnline: Boolean,
    photoPath: String?,
    isSaved: Boolean,
    callsEnabled: Boolean = true,
    videoCallsEnabled: Boolean = true,
    onChat: () -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit,
    onSave: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val subtitle = if (isSaved) {
        PublicIdentityUtils.formatContactSubtitle(
            phoneOrHandle = contact.phoneOrHandle,
            email = contact.email,
            phoneNumber = contact.phoneNumber,
            internalUid = contact.id
        )
    } else {
        listOfNotNull(
            PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = contact.phoneOrHandle,
                email = contact.email,
                phoneNumber = contact.phoneNumber,
                internalUid = contact.id
            ).takeIf { it.isNotBlank() },
            contact.statusMessage.takeIf { it.isNotBlank() }
        ).joinToString(" • ").ifBlank { PublicIdentityUtils.DEFAULT_PUBLIC_DISPLAY_NAME }
    }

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
                seed = PublicIdentityUtils.opaqueAvatarSeed(contact.id, contact.avatarSeed),
                size = 46.dp,
                isOnline = isOnline,
                photoPath = photoPath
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
                if (callsEnabled) {
                    IconButton(onClick = onAudioCall, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.Call, contentDescription = "Voice Call", tint = tokens.primaryAccent, modifier = Modifier.size(19.dp))
                    }
                    if (videoCallsEnabled) {
                        IconButton(onClick = onVideoCall, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = tokens.primaryAccent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            } else {
                Button(
                    onClick = onSave,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Contact", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
