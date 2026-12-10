package com.connect.chat.ui.common

import android.content.Context
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.DiscoverySearchChannel
import com.connect.chat.monetization.ZeroTraceSponsoredAdCard
import com.connect.chat.monetization.model.AdSurface
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.glassBorderBrush
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class NewChatSheetMode(val label: String, val icon: ImageVector) {
    FIND_PEOPLE("Find people", Icons.Default.PersonSearch),
    SEARCH_USERNAME("Search by username", Icons.Default.AlternateEmail),
    SEARCH_EMAIL("Search by email", Icons.Default.Email),
    FIND_CONTACTS("Find contacts", Icons.Default.Contacts),
    NEW_CONVERSATION("Start a new conversation", Icons.Default.PersonAdd)
}

private data class DeviceAddressContact(
    val id: String,
    val name: String,
    val lookupHandle: String,
    val identifierType: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewConversationBottomSheet(
    contacts: List<Contact>,
    contactAvatarPhotos: Map<String, String> = emptyMap(),
    initialMode: NewChatSheetMode = NewChatSheetMode.FIND_PEOPLE,
    searchRevision: Long = 0L,
    peopleSearchEnabled: Boolean = true,
    invitesEnabled: Boolean = true,
    callsEnabled: Boolean = true,
    videoCallsEnabled: Boolean = true,
    onSearchRemoteUsers: suspend (String, DiscoverySearchChannel) -> List<Contact>,
    onDiscoverContacts: suspend (List<Pair<String, String>>) -> List<Contact> = { emptyList() },
    onVerifyDiscoverable: suspend (String, DiscoverySearchChannel) -> Boolean = { _, _ -> true },
    onDismiss: () -> Unit,
    onSaveContact: (Contact) -> Unit,
    onDeleteContact: (Contact) -> Unit = {},
    onSelectContact: (Contact) -> Unit,
    onStartAudioCall: (Contact) -> Unit = {},
    onStartVideoCall: (Contact) -> Unit = {},
    onOpenInviteFriends: () -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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

    var activeMode by remember(initialMode, peopleSearchEnabled) {
        mutableStateOf(
            if (peopleSearchEnabled) initialMode else NewChatSheetMode.NEW_CONVERSATION
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var remoteResults by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var contactPendingDelete by remember { mutableStateOf<Contact?>(null) }

    var hasContactsPermission by remember { mutableStateOf(PermissionUtils.hasContactsPermission(context)) }
    var contactsPermissionDenied by remember { mutableStateOf(false) }
    var deviceContacts by remember { mutableStateOf<List<DeviceAddressContact>>(emptyList()) }
    var discoveredBookContacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var isLoadingDeviceContacts by remember { mutableStateOf(false) }

    val blockedContactIds = remember(contacts) {
        contacts.filter { it.isBlocked }.map { it.id }.toSet()
    }
    val savedContactIds = remember(contacts) {
        contacts.filter { it.isSaved }.map { it.id }.toSet()
    }
    val savedContacts = remember(contacts) {
        val demoIds = setOf("c_sarah", "c_alex", "c_connect_team")
        contacts
            .filter { it.isSaved && !it.isBlocked }
            .sortedWith(compareBy<Contact> { it.id in demoIds }.thenBy { it.name.lowercase() })
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.any { it } || PermissionUtils.hasContactsPermission(context)
        hasContactsPermission = granted
        contactsPermissionDenied = !granted
    }

    LaunchedEffect(activeMode, hasContactsPermission, searchRevision, resumeCounter, peopleSearchEnabled) {
        if (!peopleSearchEnabled) {
            discoveredBookContacts = emptyList()
            isLoadingDeviceContacts = false
            return@LaunchedEffect
        }
        if (activeMode == NewChatSheetMode.FIND_CONTACTS && hasContactsPermission) {
            if (discoveredBookContacts.isEmpty()) {
                isLoadingDeviceContacts = true
            }
            searchError = null
            val loaded = if (deviceContacts.isEmpty()) readDeviceContacts(context) else deviceContacts
            deviceContacts = loaded
            val pairs = loaded.map { it.identifierType to it.lookupHandle }
            runCatching {
                onDiscoverContacts(pairs)
            }.onSuccess { matched ->
                discoveredBookContacts = matched.filter { it.id !in blockedContactIds }
            }.onFailure { err ->
                if (discoveredBookContacts.isEmpty()) {
                    discoveredBookContacts = emptyList()
                }
                searchError = err.localizedMessage
            }
            isLoadingDeviceContacts = false
        }
    }

    fun resolveChannel(mode: NewChatSheetMode, raw: String): DiscoverySearchChannel {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        val hasOnlyPhoneChars = trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
        val looksLikePhone = digits.length >= 7 && hasOnlyPhoneChars
        return when (mode) {
            NewChatSheetMode.SEARCH_EMAIL -> DiscoverySearchChannel.EMAIL
            NewChatSheetMode.SEARCH_USERNAME -> DiscoverySearchChannel.USERNAME
            NewChatSheetMode.FIND_CONTACTS -> DiscoverySearchChannel.CONTACT_DISCOVERY
            NewChatSheetMode.FIND_PEOPLE, NewChatSheetMode.NEW_CONVERSATION -> when {
                trimmed.contains("@") && !trimmed.startsWith("@") -> DiscoverySearchChannel.EMAIL
                looksLikePhone -> DiscoverySearchChannel.PHONE
                else -> DiscoverySearchChannel.USERNAME
            }
        }
    }

    fun isEligibleRemoteQuery(raw: String, mode: NewChatSheetMode): Boolean {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        val hasOnlyPhoneChars = trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
        val looksLikePhone = digits.length >= 7 && hasOnlyPhoneChars
        return when (mode) {
            NewChatSheetMode.SEARCH_EMAIL -> {
                trimmed.contains("@") && !trimmed.startsWith("@") &&
                    trimmed.substringBefore("@").isNotBlank() &&
                    trimmed.substringAfter("@").contains(".")
            }
            NewChatSheetMode.SEARCH_USERNAME -> trimmed.removePrefix("@").length >= 3
            NewChatSheetMode.FIND_PEOPLE, NewChatSheetMode.NEW_CONVERSATION -> when {
                trimmed.contains("@") && !trimmed.startsWith("@") -> {
                    trimmed.substringBefore("@").isNotBlank() && trimmed.substringAfter("@").contains(".")
                }
                looksLikePhone -> true
                hasOnlyPhoneChars && digits.isNotEmpty() -> false
                else -> trimmed.removePrefix("@").length >= 3
            }
            NewChatSheetMode.FIND_CONTACTS -> false
        }
    }

    LaunchedEffect(searchQuery, activeMode, searchRevision, resumeCounter, blockedContactIds, peopleSearchEnabled) {
        val trimmed = searchQuery.trim()
        searchError = null
        remoteResults = emptyList()
        if (!peopleSearchEnabled || !isEligibleRemoteQuery(trimmed, activeMode)) {
            isSearching = false
            hasSearched = false
            return@LaunchedEffect
        }
        delay(320)
        isSearching = true
        val channel = resolveChannel(activeMode, trimmed)
        runCatching {
            onSearchRemoteUsers(trimmed, channel)
        }.onSuccess { found ->
            remoteResults = found.filter { it.id !in blockedContactIds }
            isSearching = false
            hasSearched = true
        }.onFailure { err ->
            remoteResults = emptyList()
            isSearching = false
            hasSearched = true
            searchError = err.localizedMessage ?: "Discovery search failed."
        }
    }

    val displayedContacts = remember(searchQuery, savedContacts, remoteResults, activeMode) {
        val trimmed = searchQuery.trim()
        if (trimmed.isBlank()) {
            savedContacts
        } else {
            val digits = trimmed.filter { it.isDigit() }
            val matchingSaved = savedContacts.filter { c ->
                c.name.contains(trimmed, ignoreCase = true) ||
                    c.email.contains(trimmed, ignoreCase = true) ||
                    c.phoneNumber.contains(trimmed, ignoreCase = true) ||
                    c.phoneOrHandle.contains(trimmed, ignoreCase = true) ||
                    (digits.length >= 4 && (
                        c.phoneNumber.filter { it.isDigit() }.contains(digits) ||
                            c.phoneOrHandle.filter { it.isDigit() }.contains(digits)
                        ))
            }
            val combined = LinkedHashMap<String, Contact>()
            matchingSaved.forEach { combined[it.id] = it }
            if (peopleSearchEnabled && isEligibleRemoteQuery(trimmed, activeMode)) {
                remoteResults.forEach { remote ->
                    val existing = combined[remote.id]
                    if (existing != null) {
                        combined[remote.id] = existing
                    } else {
                        combined[remote.id] = remote.copy(isSaved = remote.id in savedContactIds)
                    }
                }
            }
            combined.values.toList().sortedByDescending { it.isSaved }
        }
    }

    val density = LocalDensity.current
    val sheetDragOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = remember(density) { with(density) { 88.dp.toPx() } }
    val dismissVelocityPx = remember(density) { with(density) { 650.dp.toPx() } }

    fun dismissSheet() {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            if (!sheetState.isVisible) {
                onDismiss()
            }
        }
    }

    // Downward-only nested scroll for sheet dismissal; strictly blocks upward overscroll/fling bounce.
    val downwardDismissNestedScroll = remember(dismissThresholdPx, dismissVelocityPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val current = sheetDragOffsetY.value
                if (current > 0f && available.y < 0f && source == NestedScrollSource.UserInput) {
                    val consumedY = maxOf(available.y, -current)
                    val next = (current + consumedY).coerceAtLeast(0f)
                    scope.launch { sheetDragOffsetY.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    val next = (sheetDragOffsetY.value + available.y).coerceAtLeast(0f)
                    scope.launch { sheetDragOffsetY.snapTo(next) }
                    return Offset(0f, available.y)
                }
                // Consume upward overscroll remainder so ModalBottomSheet never bounces or shifts.
                if (source == NestedScrollSource.UserInput && available.y < 0f) {
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val current = sheetDragOffsetY.value
                if (current > 0f) {
                    if (current > dismissThresholdPx || available.y > dismissVelocityPx) {
                        dismissSheet()
                    } else {
                        sheetDragOffsetY.animateTo(0f, tween(180))
                    }
                    return available
                }
                return if (available.y < 0f) available else Velocity.Zero
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        containerColor = if (tokens.isDark) tokens.secondaryBg else tokens.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.90f)
                .graphicsLayer { translationY = sheetDragOffsetY.value }
                .nestedScroll(downwardDismissNestedScroll)
                .padding(horizontal = 18.dp)
                .padding(bottom = 14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(dismissThresholdPx) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, dragAmount ->
                                val current = sheetDragOffsetY.value
                                val next = (current + dragAmount).coerceAtLeast(0f)
                                if (dragAmount > 0f || current > 0f) {
                                    change.consume()
                                    scope.launch { sheetDragOffsetY.snapTo(next) }
                                }
                            },
                            onDragEnd = {
                                scope.launch {
                                    if (sheetDragOffsetY.value > dismissThresholdPx) {
                                        dismissSheet()
                                    } else if (sheetDragOffsetY.value > 0f) {
                                        sheetDragOffsetY.animateTo(0f, tween(180))
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    if (sheetDragOffsetY.value > 0f) {
                                        sheetDragOffsetY.animateTo(0f, tween(180))
                                    }
                                }
                            }
                        )
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Private Discovery",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                            color = tokens.primaryAccent
                        )
                        Text(
                            text = "New Conversation",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.primaryText
                        )
                        Text(
                            text = "Connect privately without public directory exposure",
                            fontSize = 12.sp,
                            color = tokens.secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.surface,
                        border = BorderStroke(0.75.dp, tokens.divider),
                        modifier = Modifier.size(44.dp)
                    ) {
                        IconButton(onClick = { dismissSheet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = tokens.secondaryText, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Action Options Selector
                val availableModes = remember(peopleSearchEnabled) {
                    if (peopleSearchEnabled) NewChatSheetMode.entries else listOf(NewChatSheetMode.NEW_CONVERSATION)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableModes.forEach { mode ->
                        val selected = activeMode == mode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) tokens.primaryAccent else tokens.surface,
                            border = BorderStroke(0.75.dp, if (selected) tokens.primaryAccent else tokens.divider),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clickable {
                                    activeMode = mode
                                    if (mode == NewChatSheetMode.FIND_CONTACTS && !hasContactsPermission) {
                                        contactsPermLauncher.launch(PermissionUtils.contactsPermissions())
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    mode.icon,
                                    contentDescription = null,
                                    tint = if (selected) tokens.onAccent else tokens.primaryAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = mode.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) tokens.onAccent else tokens.primaryText
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (activeMode == NewChatSheetMode.FIND_CONTACTS) {
                if (!hasContactsPermission) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (invitesEnabled) {
                                SheetInviteFriendsBanner(
                                    onClick = onOpenInviteFriends
                                )
                            }
                            GlassCard(shape = ZeroTraceRadius.cardShape) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Default.Contacts,
                                        contentDescription = null,
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "Find Contacts on ZeroTrace",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = tokens.primaryText
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (contactsPermissionDenied) {
                                            "Contacts permission was denied. Grant it in Settings to look up phonebook contacts on ZeroTrace."
                                        } else {
                                            "Permission is only requested now so you can match people from your address book."
                                        },
                                        fontSize = 12.sp,
                                        color = tokens.secondaryText
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Button(
                                        onClick = {
                                            if (contactsPermissionDenied) {
                                                PermissionUtils.openAppSettings(context)
                                            } else {
                                                contactsPermLauncher.launch(PermissionUtils.contactsPermissions())
                                            }
                                        },
                                        shape = ZeroTraceRadius.buttonShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.primaryAccent,
                                            contentColor = tokens.onAccent
                                        )
                                    ) {
                                        Text(
                                            text = if (contactsPermissionDenied) "Open Settings" else "Allow Contacts Access",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Filter phonebook contacts...", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear filter", tint = tokens.secondaryText)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = tokens.primaryAccent,
                            unfocusedBorderColor = tokens.divider
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val q = searchQuery.trim()
                    val filteredMatches = remember(discoveredBookContacts, q, savedContactIds) {
                        discoveredBookContacts
                            .map { it.copy(isSaved = it.id in savedContactIds) }
                            .filter { q.isBlank() || it.name.contains(q, ignoreCase = true) || it.phoneOrHandle.contains(q, ignoreCase = true) }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (invitesEnabled) {
                            item(key = "invite_friends_contacts") {
                                SheetInviteFriendsBanner(
                                    onClick = onOpenInviteFriends
                                )
                            }
                        }
                        if (!searchError.isNullOrBlank()) {
                            item(key = "contacts_search_error") {
                                Text(
                                    text = searchError!!,
                                    fontSize = 12.sp,
                                    color = tokens.error,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                        if (isLoadingDeviceContacts) {
                            item(key = "contacts_loading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = tokens.primaryAccent, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Matching discoverable contacts...", fontSize = 13.sp, color = tokens.secondaryText)
                                }
                            }
                        } else if (filteredMatches.isEmpty()) {
                            item(key = "contacts_empty") {
                                Text(
                                    text = "No discoverable ZeroTrace users matched from your contacts. Only users who enable Contact-based discovery and allow you to find them appear here.",
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                    color = tokens.secondaryText,
                                    modifier = Modifier.padding(vertical = 20.dp)
                                )
                            }
                        } else {
                            items(filteredMatches, key = { "book_${it.id}" }) { contact ->
                                SheetContactRow(
                                    contact = contact,
                                    isSaved = contact.id in savedContactIds,
                                    photoPath = contactAvatarPhotos[contact.id],
                                    onSave = {
                                        scope.launch {
                                            val ok = runCatching {
                                                onVerifyDiscoverable(contact.id, DiscoverySearchChannel.CONTACT_DISCOVERY)
                                            }.getOrDefault(false)
                                            if (ok) {
                                                onSaveContact(contact)
                                            } else {
                                                discoveredBookContacts = discoveredBookContacts.filterNot { it.id == contact.id }
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "This user is no longer discoverable",
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
                                    onChat = { onSelectContact(contact) },
                                    onAudioCall = { onStartAudioCall(contact) },
                                    onVideoCall = { onStartVideoCall(contact) },
                                    callsEnabled = callsEnabled,
                                    videoCallsEnabled = videoCallsEnabled,
                                    onDelete = { contactPendingDelete = contact }
                                )
                            }
                        }
                    }
                }
            } else {
                val placeholderText = when {
                    !peopleSearchEnabled -> "Filter saved contacts..."
                    activeMode == NewChatSheetMode.SEARCH_USERNAME -> "Enter exact username / display name (3+ chars)"
                    activeMode == NewChatSheetMode.SEARCH_EMAIL -> "Enter exact email ID (name@domain.com)"
                    activeMode == NewChatSheetMode.NEW_CONVERSATION -> "Filter saved contacts or enter Email / Mobile"
                    else -> "Exact Email ID, Username, or Mobile No."
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(placeholderText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent) },
                    trailingIcon = {
                        if (isSearching) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 6.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.primaryAccent)
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = {
                                        searchQuery = ""
                                        remoteResults = emptyList()
                                        hasSearched = false
                                    }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = tokens.secondaryText)
                                    }
                                }
                            }
                        } else if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                searchQuery = ""
                                remoteResults = emptyList()
                                hasSearched = false
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = tokens.secondaryText)
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Search,
                        keyboardType = if (activeMode == NewChatSheetMode.SEARCH_EMAIL) KeyboardType.Email else KeyboardType.Text
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            val trimmed = searchQuery.trim()
                            if (peopleSearchEnabled && isEligibleRemoteQuery(trimmed, activeMode)) {
                                scope.launch {
                                    isSearching = true
                                    searchError = null
                                    val ch = resolveChannel(activeMode, trimmed)
                                    runCatching {
                                        onSearchRemoteUsers(trimmed, ch)
                                    }.onSuccess { found ->
                                        remoteResults = found.filter { it.id !in blockedContactIds }
                                    }.onFailure { err ->
                                        remoteResults = emptyList()
                                        searchError = err.localizedMessage ?: "Discovery search failed."
                                    }
                                    isSearching = false
                                    hasSearched = true
                                }
                            }
                        }
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.primaryAccent,
                        unfocusedBorderColor = tokens.divider
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (invitesEnabled) {
                        item(key = "invite_friends_banner") {
                            SheetInviteFriendsBanner(
                                onClick = onOpenInviteFriends
                            )
                        }
                    }

                    if (!searchError.isNullOrBlank()) {
                        item(key = "discovery_search_error") {
                            Text(
                                text = searchError!!,
                                fontSize = 12.sp,
                                color = tokens.error
                            )
                        }
                    }

                    if (displayedContacts.isEmpty()) {
                        item(key = "discovery_empty_state") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val trimmed = searchQuery.trim()
                                Text(
                                    text = when {
                                        trimmed.isBlank() -> "No saved contacts yet. Search by username, email, or phone to add someone."
                                        !isEligibleRemoteQuery(trimmed, activeMode) -> "Keep typing a complete Email ID, Username (3+ chars), or Mobile No. (7+ digits)."
                                        hasSearched -> "No discoverable ZeroTrace user found matching \"$trimmed\""
                                        else -> "Searching ZeroTrace directory..."
                                    },
                                    fontSize = 13.sp,
                                    color = tokens.secondaryText
                                )
                            }
                        }
                    } else {
                        if (searchQuery.isBlank()) {
                            item(key = "saved_contacts_header") {
                                ZeroTraceSectionTag(
                                    label = "Saved Contacts",
                                    trailing = "${displayedContacts.size}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp)
                                )
                            }
                        }
                        items(displayedContacts, key = { it.id }) { contact ->
                            SheetContactRow(
                                contact = contact,
                                isSaved = contact.id in savedContactIds,
                                photoPath = contactAvatarPhotos[contact.id],
                                onSave = {
                                    scope.launch {
                                        val ch = resolveChannel(activeMode, searchQuery)
                                        val ok = runCatching {
                                            onVerifyDiscoverable(contact.id, ch)
                                        }.getOrDefault(false)
                                        if (ok) {
                                            onSaveContact(contact)
                                        } else {
                                            remoteResults = remoteResults.filterNot { it.id == contact.id }
                                            android.widget.Toast.makeText(
                                                context,
                                                "This user is no longer discoverable",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                onChat = { onSelectContact(contact) },
                                onAudioCall = { onStartAudioCall(contact) },
                                onVideoCall = { onStartVideoCall(contact) },
                                callsEnabled = callsEnabled,
                                videoCallsEnabled = videoCallsEnabled,
                                onDelete = { contactPendingDelete = contact }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            ZeroTraceSponsoredAdCard(
                surface = AdSurface.DISCOVER_PEOPLE,
                entitlementService = ConnectApp.instance.entitlementService,
                adManager = ConnectApp.instance.adManager,
                cardColor = tokens.surface,
                borderColor = tokens.divider,
                primaryTextColor = tokens.primaryText,
                secondaryTextColor = tokens.secondaryText,
                accentColor = tokens.primaryAccent
            )

            contactPendingDelete?.let { target ->
                val safeHandle = PublicIdentityUtils.resolvePublicHandle(
                    phoneOrHandle = target.phoneOrHandle,
                    email = target.email,
                    phoneNumber = target.phoneNumber,
                    internalUid = target.id
                )
                val targetDesc = if (safeHandle.isNotBlank()) "${target.name} ($safeHandle)" else target.name
                AlertDialog(
                    onDismissRequest = { contactPendingDelete = null },
                    title = { Text("Delete Saved Contact?") },
                    text = {
                        Text("Remove $targetDesc and delete their local chat history from this device?")
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                onDeleteContact(target)
                                contactPendingDelete = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("Delete")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { contactPendingDelete = null }) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SheetInviteFriendsBanner(
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.primaryAccent.copy(alpha = 0.08f),
        border = BorderStroke(0.75.dp, tokens.primaryAccent.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Share,
                contentDescription = null,
                tint = tokens.primaryAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Invite Friends to ZeroTrace",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryText
                )
                Text(
                    text = "Share link, QR code, or referral code — works even when hidden",
                    fontSize = 11.sp,
                    color = tokens.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Invite",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.primaryAccent
            )
        }
    }
}

@Composable
private fun SheetContactRow(
    contact: Contact,
    isSaved: Boolean,
    photoPath: String? = null,
    callsEnabled: Boolean = true,
    videoCallsEnabled: Boolean = true,
    onSave: () -> Unit,
    onChat: () -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val handleLine = if (isSaved) {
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
            .clickable(enabled = isSaved, onClick = onChat)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarView(
                name = contact.name,
                seed = PublicIdentityUtils.opaqueAvatarSeed(contact.id, contact.avatarSeed),
                size = 42.dp,
                isOnline = contact.isOnline,
                photoPath = photoPath
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = contact.name,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = tokens.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isSaved) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Saved Contact",
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = handleLine,
                    fontSize = 11.5.sp,
                    color = tokens.primaryAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            if (!isSaved) {
                Button(
                    onClick = onSave,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save Contact", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onChat, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Chat", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                    }
                    if (callsEnabled) {
                        IconButton(onClick = onAudioCall, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Call, contentDescription = "Audio Call", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                        }
                        if (videoCallsEnabled) {
                            IconButton(onClick = onVideoCall, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = tokens.primaryAccent, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Contact ID", tint = tokens.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private suspend fun readDeviceContacts(context: Context): List<DeviceAddressContact> = withContext(Dispatchers.IO) {
    val result = LinkedHashMap<String, DeviceAddressContact>()
    val resolver = context.contentResolver

    runCatching {
        resolver.query(
            ContactsContract.CommonDataKinds.Email.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Email.CONTACT_ID,
                ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Email.ADDRESS
            ),
            null,
            null,
            "${ContactsContract.CommonDataKinds.Email.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.CONTACT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.DISPLAY_NAME)
            val emailIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.ADDRESS)
            while (cursor.moveToNext() && result.size < 150) {
                val email = cursor.getString(emailIdx)?.trim()?.lowercase().orEmpty()
                if (email.contains("@")) {
                    val key = "e_${cursor.getString(idIdx)}_$email"
                    val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: email
                    result[key] = DeviceAddressContact(key, name, email, "EMAIL")
                }
            }
        }
    }

    runCatching {
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val phoneIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && result.size < 250) {
                val phone = cursor.getString(phoneIdx)?.trim().orEmpty()
                val digits = phone.filter { it.isDigit() }
                if (digits.length >= 7) {
                    val key = "p_${cursor.getString(idIdx)}_${digits.takeLast(10)}"
                    val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: phone
                    result[key] = DeviceAddressContact(key, name, phone, "PHONE")
                }
            }
        }
    }

    result.values.toList()
}

@Composable
fun NewChatDialog(
    contacts: List<Contact>,
    onSearchRemoteUsers: suspend (String) -> List<Contact> = { emptyList() },
    onDismiss: () -> Unit,
    onSaveContact: (Contact) -> Unit,
    onDeleteContact: (Contact) -> Unit = {},
    onSelectContact: (Contact) -> Unit,
    onStartAudioCall: (Contact) -> Unit = {},
    onStartVideoCall: (Contact) -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var remoteResults by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var contactPendingDelete by remember { mutableStateOf<Contact?>(null) }

    val scope = rememberCoroutineScope()
    val savedContactIds = remember(contacts) {
        contacts.filter { it.isSaved }.map { it.id }.toSet()
    }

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

    LaunchedEffect(searchQuery) {
        val trimmed = searchQuery.trim()
        if (!isEligibleRemoteQuery(trimmed)) {
            remoteResults = emptyList()
            isSearching = false
            hasSearched = false
            return@LaunchedEffect
        }
        delay(320)
        isSearching = true
        remoteResults = onSearchRemoteUsers(trimmed)
        isSearching = false
        hasSearched = true
    }

    val displayedContacts = remember(searchQuery, contacts, remoteResults) {
        val trimmed = searchQuery.trim()
        val savedOnly = contacts.filter { it.isSaved }

        if (trimmed.isBlank()) {
            savedOnly
        } else {
            val digits = trimmed.filter { it.isDigit() }
            val matchingSaved = savedOnly.filter { c ->
                c.name.contains(trimmed, ignoreCase = true) ||
                    c.email.contains(trimmed, ignoreCase = true) ||
                    c.phoneNumber.contains(trimmed, ignoreCase = true) ||
                    c.phoneOrHandle.contains(trimmed, ignoreCase = true) ||
                    (digits.length >= 4 && (
                        c.phoneNumber.filter { it.isDigit() }.contains(digits) ||
                            c.phoneOrHandle.filter { it.isDigit() }.contains(digits)
                        ))
            }

            val combined = LinkedHashMap<String, Contact>()
            matchingSaved.forEach { combined[it.id] = it }

            if (isEligibleRemoteQuery(trimmed)) {
                remoteResults.forEach { remote ->
                    val existing = combined[remote.id]
                    if (existing != null) {
                        combined[remote.id] = existing
                    } else {
                        combined[remote.id] = remote.copy(isSaved = remote.id in savedContactIds)
                    }
                }
            }

            combined.values.toList().sortedByDescending { it.isSaved }
        }
    }

    val tokens = LocalZeroTraceTokens.current
    val isDark = isConnectDarkTheme()

    Dialog(onDismissRequest = onDismiss) {
        GlassCard(
            shape = RoundedCornerShape(24.dp),
            elevated = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Find by Email, Name, or Mobile",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "For security, users are never listed publicly. Enter an exact Email ID, Mobile No., or Name to find someone new.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Exact Email ID, Name, or Mobile No.", fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent)
                    },
                    trailingIcon = {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = tokens.primaryAccent
                            )
                        } else if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            val trimmed = searchQuery.trim()
                            if (isEligibleRemoteQuery(trimmed)) {
                                scope.launch {
                                    isSearching = true
                                    remoteResults = onSearchRemoteUsers(trimmed)
                                    isSearching = false
                                    hasSearched = true
                                }
                            }
                        }
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (displayedContacts.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val trimmed = searchQuery.trim()
                        Text(
                            text = when {
                                trimmed.isBlank() ->
                                    "Enter an exact Email ID, Name, or Mobile No. to search ZeroTrace users"
                                !isEligibleRemoteQuery(trimmed) ->
                                    "Keep typing a complete Email ID, Name (3+ chars), or Mobile No. (7+ digits)"
                                hasSearched ->
                                    "No ZeroTrace user found matching \"$trimmed\""
                                else ->
                                    "Searching..."
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(displayedContacts, key = { it.id }) { contact ->
                            val isSaved = contact.id in savedContactIds
                            val handleLine = PublicIdentityUtils.formatContactSubtitle(
                                phoneOrHandle = contact.phoneOrHandle,
                                email = contact.email,
                                phoneNumber = contact.phoneNumber,
                                internalUid = contact.id
                            )

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = glassSurfaceColor(isDark),
                                border = BorderStroke(1.dp, glassBorderBrush(isDark)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isSaved) {
                                            onSelectContact(contact)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarView(
                                        name = contact.name,
                                        seed = PublicIdentityUtils.opaqueAvatarSeed(contact.id, contact.avatarSeed),
                                        size = 40.dp,
                                        isOnline = contact.isOnline
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = contact.name,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isSaved) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Saved Contact",
                                                    tint = tokens.success,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = handleLine,
                                            fontSize = 11.sp,
                                            color = tokens.secondaryAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(6.dp))

                                    if (!isSaved) {
                                        Button(
                                            onClick = { onSaveContact(contact) },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.primaryAccent,
                                                contentColor = tokens.onAccent
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.BookmarkAdd,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Save Contact", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onSelectContact(contact) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.Chat,
                                                    contentDescription = "Chat",
                                                    tint = tokens.primaryAccent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onStartAudioCall(contact) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Call,
                                                    contentDescription = "Audio Call",
                                                    tint = tokens.success,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onStartVideoCall(contact) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Videocam,
                                                    contentDescription = "Video Call",
                                                    tint = tokens.secondaryAccent,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { contactPendingDelete = contact },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.DeleteOutline,
                                                    contentDescription = "Delete Contact",
                                                    tint = tokens.error,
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

                contactPendingDelete?.let { target ->
                    val safeHandle = PublicIdentityUtils.resolvePublicHandle(
                        phoneOrHandle = target.phoneOrHandle,
                        email = target.email,
                        phoneNumber = target.phoneNumber,
                        internalUid = target.id
                    )
                    val targetDesc = if (safeHandle.isNotBlank()) "${target.name} ($safeHandle)" else target.name
                    AlertDialog(
                        onDismissRequest = { contactPendingDelete = null },
                        title = { Text("Delete Saved Contact?") },
                        text = {
                            Text("Remove $targetDesc and delete their local chat history from this device?")
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    onDeleteContact(target)
                                    contactPendingDelete = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Delete")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { contactPendingDelete = null }) {
                                Text("Cancel")
                            }
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
        }
    }
}
