package com.connect.chat.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.Message
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme

@Composable
fun ForwardMessageSheet(
    messagesToForward: List<Message>,
    savedContacts: List<Contact>,
    conversationsByContactId: Map<String, Conversation>,
    contactAvatarPhotos: Map<String, String>,
    isSubmitting: Boolean,
    onConfirmForward: (recipient: Contact, includeAttribution: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val isDark = isConnectDarkTheme()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedContactId by rememberSaveable { mutableStateOf<String?>(null) }
    var includeAttribution by rememberSaveable { mutableStateOf(true) }

    val eligibleContacts = remember(savedContacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        savedContacts
            .filter { it.isSaved && !it.isBlocked }
            .distinctBy { it.id }
            .filter { c ->
                q.isBlank() ||
                    c.name.lowercase().contains(q) ||
                    c.phoneOrHandle.lowercase().contains(q)
            }
            .sortedBy { it.name.lowercase() }
    }
    val selectedContact = eligibleContacts.find { it.id == selectedContactId }
    val selectedConvLocked = selectedContact?.let { conversationsByContactId[it.id]?.isLocked == true } == true

    ZeroTraceModalBottomSheet(
        onDismissRequest = onDismiss,
        dismissEnabled = !isSubmitting,
        containerColor = glassSurfaceColor(isDark, elevated = true)
    ) { dismissSheet ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (messagesToForward.size <= 1) "Forward Message" else "Forward ${messagesToForward.size} Messages",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryText
                    )
                    Text(
                        text = messagesToForward.firstOrNull()?.let { buildReplyPreview(it) } ?: "",
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = tokens.secondaryText
                    )
                }
                IconButton(enabled = !isSubmitting, onClick = dismissSheet) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = tokens.secondaryText)
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.surface,
                border = BorderStroke(0.75.dp, tokens.divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Show forwarded label",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.primaryText
                        )
                        Text(
                            text = "Marks message as forwarded without exposing unrelated chats",
                            fontSize = 11.sp,
                            color = tokens.secondaryText
                        )
                    }
                    Switch(
                        checked = includeAttribution,
                        onCheckedChange = { includeAttribution = it },
                        enabled = !isSubmitting,
                        colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search saved contacts...", color = tokens.secondaryText, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.primaryAccent,
                    unfocusedBorderColor = tokens.divider,
                    focusedContainerColor = tokens.surface,
                    unfocusedContainerColor = tokens.surface,
                    focusedTextColor = tokens.primaryText,
                    unfocusedTextColor = tokens.primaryText
                )
            )

            if (eligibleContacts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) "No saved contacts available to forward to."
                        else "No saved contacts match \"$searchQuery\".",
                        fontSize = 13.5.sp,
                        color = tokens.secondaryText
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(eligibleContacts, key = { it.id }) { contact ->
                        val isSelected = selectedContactId == contact.id
                        val isLockedTarget = conversationsByContactId[contact.id]?.isLocked == true
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) tokens.primaryAccent.copy(alpha = 0.16f) else tokens.surface,
                            border = BorderStroke(
                                if (isSelected) 1.2.dp else 0.7.dp,
                                if (isSelected) tokens.primaryAccent else tokens.divider
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isSubmitting && !isLockedTarget) {
                                    selectedContactId = if (isSelected) null else contact.id
                                }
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
                                    size = 38.dp,
                                    photoPath = contactAvatarPhotos[contact.id]
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isLockedTarget) tokens.secondaryText else tokens.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val safeHandle = PublicIdentityUtils.formatContactSubtitle(
                                        phoneOrHandle = contact.phoneOrHandle,
                                        email = contact.email,
                                        phoneNumber = contact.phoneNumber,
                                        internalUid = contact.id
                                    )
                                    Text(
                                        text = if (isLockedTarget) "Locked chat • Unlock to forward here" else safeHandle,
                                        fontSize = 11.5.sp,
                                        color = if (isLockedTarget) tokens.warning else tokens.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isLockedTarget) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = "Locked chat",
                                        tint = tokens.warning,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else if (isSelected) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = tokens.divider)

            Button(
                onClick = {
                    val target = selectedContact ?: return@Button
                    onConfirmForward(target, includeAttribution)
                },
                enabled = selectedContact != null && !selectedConvLocked && !isSubmitting && messagesToForward.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primaryAccent,
                    contentColor = tokens.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = tokens.onAccent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Forwarding...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (selectedContact != null) "Confirm Forward to ${selectedContact.name}" else "Select a recipient",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
