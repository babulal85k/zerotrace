package com.connect.chat.ui.invite

import android.content.Context
import android.provider.ContactsContract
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.invite.InviteShareChannel
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.InvitationRecord
import com.connect.chat.data.local.models.InviteExpiryOption
import com.connect.chat.data.local.models.InviteMethod
import com.connect.chat.data.local.models.InviteStatus
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.blueGlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class LocalPhoneContactItem(
    val key: String,
    val name: String,
    val identifier: String,
    val isPhone: Boolean
)

@Composable
fun InviteFriendsScreen(
    onBackClick: () -> Unit,
    onOpenQr: (String) -> Unit,
    onOpenStatus: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onPreviewInviteInput: (String) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val app = ConnectApp.instance
    val inviteManager = app.inviteManager
    val repository = app.repository
    val authState by app.authManager.authState.collectAsStateWithLifecycle()
    val authed = authState as? AuthState.Authenticated
    val uid = authed?.uid.orEmpty()
    val displayName = PublicIdentityUtils.resolvePublicDisplayName(authed?.displayName, internalUid = uid)
    val avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(uid, authed?.avatarSeed)
    val scope = rememberCoroutineScope()

    val invitations by repository.getInvitationsFlow(uid).collectAsStateWithLifecycle(initialValue = emptyList())
    var primaryInvite by remember { mutableStateOf<InvitationRecord?>(null) }
    var isLoadingInvite by remember { mutableStateOf(true) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showEnterCodeDialog by remember { mutableStateOf(false) }
    var copiedCode by remember { mutableStateOf(false) }
    var copiedLink by remember { mutableStateOf(false) }

    // On-demand single-contact selection (never bulk-uploaded)
    var hasContactsPerm by remember { mutableStateOf(PermissionUtils.hasContactsPermission(context)) }
    var contactsPermDenied by remember { mutableStateOf(false) }
    var showLocalContacts by remember { mutableStateOf(false) }
    var isLoadingContacts by remember { mutableStateOf(false) }
    var localContacts by remember { mutableStateOf<List<LocalPhoneContactItem>>(emptyList()) }
    var contactFilter by remember { mutableStateOf("") }
    var duplicateInvitePrompt by remember { mutableStateOf<Pair<LocalPhoneContactItem, InvitationRecord>?>(null) }
    var selectedContactShareRecord by remember { mutableStateOf<Pair<LocalPhoneContactItem, InvitationRecord>?>(null) }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.any { it } || PermissionUtils.hasContactsPermission(context)
        hasContactsPerm = granted
        contactsPermDenied = !granted
        if (granted) {
            showLocalContacts = true
        }
    }

    LaunchedEffect(uid) {
        if (uid.isNotBlank()) {
            isLoadingInvite = true
            primaryInvite = runCatching {
                inviteManager.getOrCreatePrimaryInvite(uid, displayName, avatarSeed)
            }.getOrNull()
            isLoadingInvite = false
        }
    }

    LaunchedEffect(showLocalContacts, hasContactsPerm) {
        if (showLocalContacts && hasContactsPerm && localContacts.isEmpty()) {
            isLoadingContacts = true
            localContacts = loadLocalPhoneContacts(context)
            isLoadingContacts = false
        }
    }

    val activeCount = remember(invitations) { invitations.count { it.effectiveStatus() == InviteStatus.ACTIVE } }
    val acceptedCount = remember(invitations) { invitations.sumOf { it.usedCount } }

    fun inviteSingleContact(contact: LocalPhoneContactItem, replaceDuplicate: Boolean) {
        scope.launch {
            val method = if (contact.isPhone) InviteMethod.CONTACT_SMS else InviteMethod.CONTACT_SHARE
            inviteManager.createInvitation(
                inviterUid = uid,
                inviterName = displayName,
                inviterAvatarSeed = avatarSeed,
                method = method,
                maxUses = 1,
                expiryOption = InviteExpiryOption.DAYS_7,
                recipientHint = contact.name,
                recipientIdentifierForDedupe = contact.identifier,
                replaceDuplicate = replaceDuplicate
            ).onSuccess { outcome ->
                if (outcome.reusedDuplicate) {
                    duplicateInvitePrompt = contact to outcome.record
                } else {
                    selectedContactShareRecord = contact to outcome.record
                }
            }.onFailure { err ->
                Toast.makeText(context, err.localizedMessage ?: "Could not create contact invite.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (showShareSheet && primaryInvite != null) {
        ShareInviteBottomSheet(
            initialRecord = primaryInvite!!,
            inviterUid = uid,
            inviterName = displayName,
            inviterAvatarSeed = avatarSeed,
            onRecordChanged = { primaryInvite = it },
            onOpenQr = { rec ->
                showShareSheet = false
                onOpenQr(rec.id)
            },
            onDismiss = { showShareSheet = false }
        )
    }

    if (showEnterCodeDialog) {
        ReferralCodeEntryDialog(
            onDismiss = { showEnterCodeDialog = false },
            onOpenScanner = onOpenQrScanner,
            onSubmit = { value ->
                showEnterCodeDialog = false
                onPreviewInviteInput(value)
            }
        )
    }

    duplicateInvitePrompt?.let { (contact, existing) ->
        AlertDialog(
            onDismissRequest = { duplicateInvitePrompt = null },
            title = { Text("Active Invite Already Exists", fontWeight = FontWeight.Bold) },
            text = {
                Text("You already have an active invitation (${existing.referralCode}) for ${contact.name}. Reuse it or replace it with a fresh token?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        duplicateInvitePrompt = null
                        selectedContactShareRecord = contact to existing
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                ) {
                    Text("Reuse Existing", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        duplicateInvitePrompt = null
                        inviteSingleContact(contact, replaceDuplicate = true)
                    }
                ) {
                    Text("Issue New Invite")
                }
            }
        )
    }

    selectedContactShareRecord?.let { (contact, record) ->
        AlertDialog(
            onDismissRequest = { selectedContactShareRecord = null },
            title = { Text("Invite ${contact.name}", fontWeight = FontWeight.Bold) },
            text = {
                Text("Choose how to send this single-use private invitation (${record.referralCode}) without uploading your contacts.")
            },
            confirmButton = {
                if (contact.isPhone) {
                    Button(
                        onClick = {
                            selectedContactShareRecord = null
                            inviteManager.sendSmsInviteToPhone(contact.identifier, record, includePlayStoreInstall = true)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Send SMS", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            selectedContactShareRecord = null
                            inviteManager.shareInvitation(record, InviteShareChannel.EMAIL, includePlayStoreInstall = true)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                    ) {
                        Text("Send Email", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        selectedContactShareRecord = null
                        inviteManager.shareInvitation(record, InviteShareChannel.SYSTEM_CHOOSER, includePlayStoreInstall = true)
                    }
                ) {
                    Text("Other Apps")
                }
            }
        )
    }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(tokens.secondaryBg.copy(alpha = 0.96f), tokens.mainBg.copy(alpha = 0.88f))
                            )
                        )
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = tokens.surface,
                            border = BorderStroke(0.75.dp, tokens.divider),
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .clickable(onClick = onBackClick)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Invite Friends", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primaryText)
                            Text("CONSENT-GATED • ZERO DIRECTORY EXPOSURE", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp, color = tokens.secondaryText)
                        }
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = tokens.surface,
                            border = BorderStroke(0.75.dp, tokens.divider),
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .clickable(onClick = onOpenStatus)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.History, contentDescription = "Invitation Status", tint = tokens.primaryAccent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    HorizontalDivider(color = tokens.divider.copy(alpha = 0.28f), thickness = 0.6.dp)
                }
            }
        ) { paddingValues ->
            val filteredLocalContacts = remember(localContacts, contactFilter) {
                val q = contactFilter.trim()
                if (q.isBlank()) localContacts
                else localContacts.filter {
                    it.name.contains(q, ignoreCase = true) || it.identifier.contains(q, ignoreCase = true)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Referral Code Hero Card
                item(key = "referral_hero") {
                    GlassCard(
                        shape = ZeroTraceRadius.elevatedCardShape,
                        elevated = true,
                        selected = true,
                        modifier = Modifier.blueGlow(tokens.primaryAccent, alpha = 0.16f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("YOUR REFERRAL CODE", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = tokens.primaryAccent)
                                ZeroTraceStatusChip(text = "$activeCount ACTIVE • $acceptedCount JOINED")
                            }

                            if (isLoadingInvite) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.primaryAccent)
                                    Text("Generating secure invitation token...", fontSize = 13.sp, color = tokens.secondaryText)
                                }
                            } else {
                                val invite = primaryInvite
                                if (invite != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = invite.referralCode,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace,
                                            letterSpacing = 1.4.sp,
                                            color = tokens.primaryText
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                inviteManager.copyReferralCode(invite.referralCode)
                                                copiedCode = true
                                                Toast.makeText(context, "Referral code copied", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.45f))
                                        ) {
                                            Icon(
                                                if (copiedCode) Icons.Default.Check else Icons.Default.ContentCopy,
                                                contentDescription = null,
                                                tint = if (copiedCode) tokens.success else tokens.primaryAccent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (copiedCode) "Copied" else "Copy Code",
                                                fontSize = 12.sp,
                                                color = if (copiedCode) tokens.success else tokens.primaryAccent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Text(
                                        text = invite.inviteUrl,
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = tokens.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = { showShareSheet = true },
                                            shape = ZeroTraceRadius.buttonShape,
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                                            modifier = Modifier.weight(1f).height(46.dp)
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Share Link", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenQr(invite.id) },
                                            shape = ZeroTraceRadius.buttonShape,
                                            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                                            modifier = Modifier.weight(1f).height(46.dp)
                                        ) {
                                            Icon(Icons.Default.QrCode2, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("QR Code", color = tokens.primaryAccent, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                inviteManager.copyInviteLink(invite)
                                                copiedLink = true
                                                Toast.makeText(context, "Invitation link copied", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = ZeroTraceRadius.buttonShape,
                                            border = BorderStroke(1.dp, tokens.divider),
                                            modifier = Modifier.weight(1f).height(42.dp)
                                        ) {
                                            Icon(
                                                if (copiedLink) Icons.Default.Check else Icons.Default.ContentCopy,
                                                contentDescription = null,
                                                tint = if (copiedLink) tokens.success else tokens.primaryAccent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (copiedLink) "Link Copied" else "Copy Link",
                                                fontSize = 12.5.sp,
                                                color = if (copiedLink) tokens.success else tokens.primaryText,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    inviteManager.createInvitation(
                                                        inviterUid = uid,
                                                        inviterName = displayName,
                                                        inviterAvatarSeed = avatarSeed,
                                                        method = InviteMethod.LINK
                                                    ).onSuccess {
                                                        primaryInvite = it.record
                                                        copiedLink = false
                                                        copiedCode = false
                                                        Toast.makeText(context, "New invitation issued", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            shape = ZeroTraceRadius.buttonShape,
                                            border = BorderStroke(1.dp, tokens.divider),
                                            modifier = Modifier.weight(1f).height(42.dp)
                                        ) {
                                            Text("New Link", fontSize = 12.5.sp, color = tokens.primaryAccent, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Redeem / Accept Invitations & Status Links
                item(key = "invite_actions") {
                    ZeroTraceSectionTag("Accept & Manage Invitations")
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            InviteActionRow(
                                icon = Icons.Default.QrCodeScanner,
                                title = "Scan Friend's QR Invitation",
                                subtitle = "Scan camera QR or pick a QR image from gallery",
                                onClick = onOpenQrScanner
                            )
                            HorizontalDivider(color = tokens.divider)
                            InviteActionRow(
                                icon = Icons.Default.Tag,
                                title = "Enter Referral Code or Link",
                                subtitle = "Redeem a ZT-XXXX-XXXX code or pasted invite URL",
                                onClick = { showEnterCodeDialog = true }
                            )
                            HorizontalDivider(color = tokens.divider)
                            InviteActionRow(
                                icon = Icons.Default.History,
                                title = "Invitation Status & History",
                                subtitle = "$activeCount active • $acceptedCount accepted • Revoke or track usage",
                                onClick = onOpenStatus
                            )
                        }
                    }
                }

                // Privacy Pledge
                item(key = "privacy_pledge") {
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Works even when 'Who Can Find Me?' is Nobody. Invites never expose phone numbers or emails in URLs, never upload your contacts, and require recipient consent before connecting.",
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = tokens.secondaryText
                            )
                        }
                    }
                }

                // Contact Invitation Section
                item(key = "contacts_header") {
                    ZeroTraceSectionTag("Invite Individual Contact", trailing = "No Bulk Upload")
                }

                item(key = "contacts_control") {
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!hasContactsPerm || !showLocalContacts) {
                                Text(
                                    text = "Select one person from your address book to send a single-use invite via SMS or share sheet. ZeroTrace never uploads your contacts list.",
                                    fontSize = 12.5.sp,
                                    color = tokens.secondaryText,
                                    lineHeight = 17.sp
                                )
                                Button(
                                    onClick = {
                                        if (hasContactsPerm) {
                                            showLocalContacts = true
                                        } else if (contactsPermDenied) {
                                            PermissionUtils.openAppSettings(context)
                                        } else {
                                            contactsPermLauncher.launch(PermissionUtils.contactsPermissions())
                                        }
                                    },
                                    shape = ZeroTraceRadius.buttonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) {
                                    Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = when {
                                            hasContactsPerm -> "Pick a Contact to Invite"
                                            contactsPermDenied -> "Allow Contacts in Settings"
                                            else -> "Select Contact from Phonebook"
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                OutlinedTextField(
                                    value = contactFilter,
                                    onValueChange = { contactFilter = it },
                                    placeholder = { Text("Search contacts on this device...", fontSize = 13.sp) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent) },
                                    trailingIcon = {
                                        if (contactFilter.isNotEmpty()) {
                                            IconButton(onClick = { contactFilter = "" }) {
                                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = tokens.secondaryText)
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (isLoadingContacts) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.primaryAccent)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Reading local contacts...", fontSize = 12.5.sp, color = tokens.secondaryText)
                                    }
                                } else if (filteredLocalContacts.isEmpty()) {
                                    Text("No contacts matched your filter.", fontSize = 12.5.sp, color = tokens.secondaryText)
                                }
                            }
                        }
                    }
                }

                if (hasContactsPerm && showLocalContacts && !isLoadingContacts) {
                    items(filteredLocalContacts.take(60), key = { it.key }) { contact ->
                        GlassCard(shape = ZeroTraceRadius.cardShape) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(contact.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(contact.identifier, fontSize = 11.5.sp, color = tokens.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Button(
                                    onClick = { inviteSingleContact(contact, replaceDuplicate = false) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Invite", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
private fun InviteActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.primaryAccent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
            Text(subtitle, fontSize = 11.5.sp, color = tokens.secondaryText)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = tokens.secondaryText, modifier = Modifier.size(20.dp))
    }
}

private suspend fun loadLocalPhoneContacts(context: Context): List<LocalPhoneContactItem> = withContext(Dispatchers.IO) {
    val items = LinkedHashMap<String, LocalPhoneContactItem>()
    val resolver = context.contentResolver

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
            val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && items.size < 200) {
                val number = cursor.getString(numIdx)?.trim().orEmpty()
                val digits = number.filter { it.isDigit() }
                if (digits.length >= 7) {
                    val key = "p_${cursor.getString(idIdx)}_${digits.takeLast(10)}"
                    val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: number
                    items[key] = LocalPhoneContactItem(key, name, number, isPhone = true)
                }
            }
        }
    }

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
            while (cursor.moveToNext() && items.size < 250) {
                val email = cursor.getString(emailIdx)?.trim().orEmpty()
                if (email.contains("@")) {
                    val key = "e_${cursor.getString(idIdx)}_${email.lowercase()}"
                    val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: email
                    items[key] = LocalPhoneContactItem(key, name, email, isPhone = false)
                }
            }
        }
    }

    items.values.toList().sortedBy { it.name.lowercase() }
}
