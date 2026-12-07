package com.connect.chat.ui.invite

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.InvitationPreview
import com.connect.chat.data.local.models.InviteAcceptResult
import com.connect.chat.data.local.models.InvitePreviewResult
import com.connect.chat.data.local.models.InviteStatus
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InviteRedeemPreviewSheet(
    rawInput: String,
    accepterDisplayName: String,
    onDismiss: () -> Unit,
    onConnectedOpenChat: (Contact) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val inviteManager = ConnectApp.instance.inviteManager
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var previewResult by remember(rawInput) { mutableStateOf<InvitePreviewResult?>(null) }
    var isAccepting by remember { mutableStateOf(false) }
    var acceptError by remember { mutableStateOf<String?>(null) }
    var connectedContact by remember { mutableStateOf<Contact?>(null) }

    LaunchedEffect(rawInput) {
        previewResult = null
        acceptError = null
        connectedContact = null
        previewResult = inviteManager.previewInvitation(rawInput)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (tokens.isDark) tokens.secondaryBg else tokens.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CONSENT-GATED INVITATION",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = tokens.primaryAccent
                    )
                    Text(
                        text = if (connectedContact != null) "Connection Added" else "ZeroTrace Invitation",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.primaryText
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = tokens.secondaryText)
                }
            }

            val accepted = connectedContact
            if (accepted != null) {
                GlassCard(shape = ZeroTraceRadius.cardShape, selected = true) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = tokens.success, modifier = Modifier.size(44.dp))
                        Text(
                            text = "Connected with ${accepted.name}",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "${accepted.name} was added to your Contacts on this device. No conversation or message was created automatically.",
                            fontSize = 12.5.sp,
                            color = tokens.secondaryText,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = ZeroTraceRadius.buttonShape,
                        border = BorderStroke(1.dp, tokens.divider),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Done", color = tokens.primaryText, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { onConnectedOpenChat(accepted) },
                        shape = ZeroTraceRadius.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start Chat", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                when (val state = previewResult) {
                    null -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = tokens.primaryAccent, strokeWidth = 2.5.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Verifying invitation on server...", fontSize = 13.5.sp, color = tokens.secondaryText)
                        }
                    }
                    is InvitePreviewResult.Error -> {
                        GlassCard(shape = ZeroTraceRadius.cardShape) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = tokens.error, modifier = Modifier.size(38.dp))
                                Text("Invitation Unavailable", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                                Text(state.message, fontSize = 13.sp, color = tokens.secondaryText, textAlign = TextAlign.Center)
                            }
                        }
                        Button(
                            onClick = onDismiss,
                            shape = ZeroTraceRadius.buttonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Close", fontWeight = FontWeight.Bold)
                        }
                    }
                    is InvitePreviewResult.Ready -> {
                        PreviewReadyBody(
                            preview = state.preview,
                            isAccepting = isAccepting,
                            acceptError = acceptError,
                            onDecline = onDismiss,
                            onAccept = {
                                scope.launch {
                                    isAccepting = true
                                    acceptError = null
                                    when (val res = inviteManager.acceptInvitation(
                                        token = state.preview.token,
                                        referralCode = state.preview.referralCode,
                                        accepterName = accepterDisplayName
                                    )) {
                                        is InviteAcceptResult.Connected -> {
                                            connectedContact = res.contact
                                            Toast.makeText(context, "Connected with ${res.contact.name}", Toast.LENGTH_SHORT).show()
                                        }
                                        is InviteAcceptResult.Error -> {
                                            acceptError = res.message
                                        }
                                    }
                                    isAccepting = false
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewReadyBody(
    preview: InvitationPreview,
    isAccepting: Boolean,
    acceptError: String?,
    onDecline: () -> Unit,
    onAccept: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val canAccept = preview.status == InviteStatus.ACTIVE &&
        !preview.isSelfInvite &&
        !preview.alreadyAcceptedByMe &&
        !preview.alreadyConnected &&
        preview.remainingUses > 0
    val expiryText = remember(preview.expiresAt) {
        if (preview.expiresAt <= 0L) "" else {
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(preview.expiresAt))
        }
    }

    GlassCard(shape = ZeroTraceRadius.cardShape, selected = canAccept) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AvatarView(
                    name = preview.inviterName,
                    seed = preview.inviterAvatarSeed,
                    size = 56.dp,
                    isOnline = false,
                    accentRing = true
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(preview.inviterName, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                    if (preview.inviterUsername.isNotBlank()) {
                        Text("@${preview.inviterUsername}", fontSize = 12.5.sp, color = tokens.primaryAccent)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    ZeroTraceStatusChip(
                        text = preview.status.label.uppercase(),
                        accent = if (preview.status == InviteStatus.ACTIVE) tokens.success else tokens.warning
                    )
                }
            }

            if (expiryText.isNotBlank()) {
                Text(
                    text = "Valid until $expiryText • ${preview.remainingUses} of ${preview.maxUses} uses remaining",
                    fontSize = 11.5.sp,
                    color = tokens.secondaryText
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tokens.primaryAccent.copy(alpha = 0.09f),
                border = BorderStroke(0.6.dp, tokens.primaryAccent.copy(alpha = 0.3f))
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Your consent is required. Accepting adds ${preview.inviterName} to Contacts without exposing private profile data or creating a chat automatically.",
                        fontSize = 11.5.sp,
                        lineHeight = 15.5.sp,
                        color = tokens.secondaryText
                    )
                }
            }

            val blockedReason = when {
                preview.isSelfInvite -> "This is your own invitation."
                preview.alreadyConnected -> "You are already connected with ${preview.inviterName}."
                preview.alreadyAcceptedByMe -> "You have already accepted this invitation."
                preview.status == InviteStatus.REVOKED -> "This invitation was revoked by the sender."
                preview.status == InviteStatus.EXPIRED -> "This invitation has expired."
                preview.status == InviteStatus.USED || preview.remainingUses <= 0 -> "This invitation has reached its usage limit."
                else -> acceptError
            }

            if (!blockedReason.isNullOrBlank()) {
                Text(blockedReason, fontSize = 12.5.sp, color = tokens.error, fontWeight = FontWeight.Medium)
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onDecline,
            shape = ZeroTraceRadius.buttonShape,
            border = BorderStroke(1.dp, tokens.divider),
            modifier = Modifier.weight(1f).height(48.dp)
        ) {
            Text(if (canAccept) "Decline" else "Close", color = tokens.primaryText, fontWeight = FontWeight.SemiBold)
        }
        if (canAccept) {
            Button(
                onClick = onAccept,
                enabled = !isAccepting,
                shape = ZeroTraceRadius.buttonShape,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                modifier = Modifier.weight(1.3f).height(48.dp)
            ) {
                if (isAccepting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.onAccent)
                } else {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Accept & Connect", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ReferralCodeEntryDialog(
    title: String = "Enter Referral or Invite Code",
    subtitle: String = "Have an invite link or referral code (e.g. ZT-7K9M-4P2X)? Enter it below to preview and connect privately.",
    onDismiss: () -> Unit,
    onOpenScanner: (() -> Unit)? = null,
    onSubmit: (String) -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    var input by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subtitle, fontSize = 12.5.sp, color = tokens.secondaryText, lineHeight = 17.sp)
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Referral code or invite link") },
                    placeholder = { Text("ZT-XXXX-XXXX or https://zerotrace.chat/invite/...") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                )
                if (onOpenScanner != null) {
                    TextButton(onClick = {
                        onDismiss()
                        onOpenScanner()
                    }) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scan QR Invitation Instead", color = tokens.primaryAccent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(input.trim()) },
                enabled = input.trim().length >= 6,
                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
            ) {
                Text("Verify Invite", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Skip") }
        }
    )
}
