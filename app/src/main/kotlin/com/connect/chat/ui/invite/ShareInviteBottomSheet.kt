package com.connect.chat.ui.invite

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.ConnectApp
import com.connect.chat.data.invite.InviteShareChannel
import com.connect.chat.data.local.models.InvitationRecord
import com.connect.chat.data.local.models.InviteExpiryOption
import com.connect.chat.data.local.models.InviteMethod
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareInviteBottomSheet(
    initialRecord: InvitationRecord,
    inviterUid: String,
    inviterName: String,
    inviterAvatarSeed: String,
    onRecordChanged: (InvitationRecord) -> Unit = {},
    onOpenQr: (InvitationRecord) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val inviteManager = ConnectApp.instance.inviteManager
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var activeRecord by remember(initialRecord.id) { mutableStateOf(initialRecord) }
    var selectedExpiry by remember { mutableStateOf(InviteExpiryOption.DAYS_7) }
    var selectedMaxUses by remember { mutableIntStateOf(initialRecord.maxUses.coerceIn(1, 25)) }
    var includePlayStoreLink by remember { mutableStateOf(inviteManager.isPlayStoreAvailable() || true) }
    var isUpdating by remember { mutableStateOf(false) }
    var copiedLinkBanner by remember { mutableStateOf(false) }
    var copiedCodeBanner by remember { mutableStateOf(false) }

    fun regenerateWithSettings(expiry: InviteExpiryOption, maxUses: Int) {
        scope.launch {
            isUpdating = true
            inviteManager.createInvitation(
                inviterUid = inviterUid,
                inviterName = inviterName,
                inviterAvatarSeed = inviterAvatarSeed,
                method = InviteMethod.LINK,
                maxUses = maxUses,
                expiryOption = expiry
            ).onSuccess { outcome ->
                activeRecord = outcome.record
                onRecordChanged(outcome.record)
            }.onFailure { err ->
                Toast.makeText(context, err.localizedMessage ?: "Failed to update invite.", Toast.LENGTH_SHORT).show()
            }
            isUpdating = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (tokens.isDark) tokens.secondaryBg else tokens.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SECURE INVITATION LINK",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = tokens.primaryAccent
                    )
                    Text(
                        text = "Share ZeroTrace Invite",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tokens.primaryText
                    )
                    Text(
                        text = "Token-only URL • Never reveals email or phone",
                        fontSize = 12.sp,
                        color = tokens.secondaryText
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = tokens.secondaryText)
                }
            }

            // Link + Referral Code Preview Card
            GlassCard(shape = ZeroTraceRadius.cardShape, selected = true) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("INVITATION LINK", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tokens.secondaryText)
                            Text(
                                text = activeRecord.inviteUrl,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                color = tokens.primaryAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                inviteManager.copyInviteLink(activeRecord)
                                copiedLinkBanner = true
                                Toast.makeText(context, "Invitation link copied", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(
                                imageVector = if (copiedLinkBanner) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = "Copy Link",
                                tint = if (copiedLinkBanner) tokens.success else tokens.primaryAccent
                            )
                        }
                    }

                    HorizontalDivider(color = tokens.divider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("REFERRAL CODE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tokens.secondaryText)
                            Text(
                                text = activeRecord.referralCode,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = tokens.primaryText
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                inviteManager.copyReferralCode(activeRecord.referralCode)
                                copiedCodeBanner = true
                                Toast.makeText(context, "Referral code copied", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                if (copiedCodeBanner) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = if (copiedCodeBanner) tokens.success else tokens.primaryAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (copiedCodeBanner) "Copied" else "Copy Code",
                                fontSize = 11.5.sp,
                                color = if (copiedCodeBanner) tokens.success else tokens.primaryAccent
                            )
                        }
                    }
                }
            }

            // Expiry & Usage Controls
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("EXPIRES AFTER", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = tokens.secondaryText)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InviteExpiryOption.entries.forEach { option ->
                        FilterChip(
                            selected = selectedExpiry == option,
                            onClick = {
                                selectedExpiry = option
                                regenerateWithSettings(option, selectedMaxUses)
                            },
                            label = { Text(option.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.primaryAccent,
                                selectedLabelColor = tokens.onAccent
                            )
                        )
                    }
                }

                Text("MAX USES", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = tokens.secondaryText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 5, 10, 25).forEach { limit ->
                        FilterChip(
                            selected = selectedMaxUses == limit,
                            onClick = {
                                selectedMaxUses = limit
                                regenerateWithSettings(selectedExpiry, limit)
                            },
                            label = { Text(if (limit == 1) "1 use" else "$limit uses", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = tokens.primaryAccent,
                                selectedLabelColor = tokens.onAccent
                            )
                        )
                    }
                }
            }

            // Google Play destination toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { includePlayStoreLink = !includePlayStoreLink }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Include Google Play Install Link",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.primaryText
                    )
                    Text(
                        text = "Adds deferred deep-link referrer for new installs",
                        fontSize = 11.5.sp,
                        color = tokens.secondaryText
                    )
                }
                Switch(
                    checked = includePlayStoreLink,
                    onCheckedChange = { includePlayStoreLink = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = tokens.onAccent, checkedTrackColor = tokens.primaryAccent)
                )
            }

            if (isUpdating) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = tokens.primaryAccent)
                    Text("Issuing fresh invite token...", fontSize = 12.sp, color = tokens.secondaryText)
                }
            }

            // Channel Buttons
            Text("SEND VIA", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = tokens.secondaryText)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickChannelButton(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    label = "WhatsApp",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        inviteManager.shareInvitation(activeRecord, InviteShareChannel.WHATSAPP, includePlayStoreLink)
                    }
                )
                QuickChannelButton(
                    icon = Icons.AutoMirrored.Filled.Send,
                    label = "Telegram",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        inviteManager.shareInvitation(activeRecord, InviteShareChannel.TELEGRAM, includePlayStoreLink)
                    }
                )
                QuickChannelButton(
                    icon = Icons.Default.Sms,
                    label = "SMS",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        inviteManager.shareInvitation(activeRecord, InviteShareChannel.SMS, includePlayStoreLink)
                    }
                )
                QuickChannelButton(
                    icon = Icons.Default.Email,
                    label = "Email",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        inviteManager.shareInvitation(activeRecord, InviteShareChannel.EMAIL, includePlayStoreLink)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onOpenQr(activeRecord) },
                    shape = ZeroTraceRadius.buttonShape,
                    border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("QR Invite", color = tokens.primaryAccent, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        inviteManager.shareInvitation(activeRecord, InviteShareChannel.SYSTEM_CHOOSER, includePlayStoreLink)
                    },
                    shape = ZeroTraceRadius.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sharesheet", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun QuickChannelButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.surface,
        border = BorderStroke(0.75.dp, tokens.divider),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tokens.primaryAccent, modifier = Modifier.size(20.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
