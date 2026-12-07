package com.connect.chat.ui.invite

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.connect.chat.data.local.models.InvitationRecord
import com.connect.chat.data.local.models.InviteRedemptionEvent
import com.connect.chat.data.local.models.InviteStatus
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.ZeroTraceRadius
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class InviteStatusFilter(val label: String, val match: InviteStatus?) {
    ALL("All", null),
    ACTIVE("Active", InviteStatus.ACTIVE),
    USED("Used", InviteStatus.USED),
    EXPIRED("Expired", InviteStatus.EXPIRED),
    REVOKED("Revoked", InviteStatus.REVOKED)
}

@Composable
fun InviteStatusScreen(
    onBackClick: () -> Unit,
    onOpenQr: (String) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val app = ConnectApp.instance
    val inviteManager = app.inviteManager
    val repository = app.repository
    val authState by app.authManager.authState.collectAsStateWithLifecycle()
    val uid = (authState as? AuthState.Authenticated)?.uid.orEmpty()
    val scope = rememberCoroutineScope()

    val invitations by repository.getInvitationsFlow(uid).collectAsStateWithLifecycle(initialValue = emptyList())
    val redemptions by repository.getInviteRedemptionsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedFilter by remember { mutableStateOf(InviteStatusFilter.ALL) }
    var pendingRevoke by remember { mutableStateOf<InvitationRecord?>(null) }

    val redemptionsByInvite = remember(redemptions) {
        redemptions.groupBy { it.inviteId }
    }

    val activeCount = remember(invitations) { invitations.count { it.effectiveStatus() == InviteStatus.ACTIVE } }
    val totalClaims = remember(invitations) { invitations.sumOf { it.usedCount } }
    val filteredInvites = remember(invitations, selectedFilter) {
        val filter = selectedFilter.match
        if (filter == null) invitations else invitations.filter { it.effectiveStatus() == filter }
    }

    pendingRevoke?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRevoke = null },
            title = { Text("Revoke Invitation?", fontWeight = FontWeight.Bold) },
            text = { Text("Referral code ${target.referralCode} and its invite link will immediately stop working.") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRevoke = null
                        scope.launch {
                            inviteManager.revokeInvitation(target.id).onSuccess {
                                Toast.makeText(context, "Invitation revoked", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) {
                    Text("Revoke", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevoke = null }) { Text("Cancel") }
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
                            Text("Invitation Status", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primaryText)
                            Text("USAGE TRACKING, EXPIRY & REVOCATION", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp, color = tokens.secondaryText)
                        }
                    }
                    HorizontalDivider(color = tokens.divider.copy(alpha = 0.28f), thickness = 0.6.dp)
                }
            }
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "summary") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatusMetricTile("Total Invites", invitations.size.toString(), tokens.primaryAccent, Modifier.weight(1f))
                        StatusMetricTile("Active", activeCount.toString(), tokens.success, Modifier.weight(1f))
                        StatusMetricTile("Accepted", totalClaims.toString(), tokens.secondaryAccent, Modifier.weight(1f))
                    }
                }

                item(key = "filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InviteStatusFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text(filter.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tokens.primaryAccent,
                                    selectedLabelColor = tokens.onAccent
                                )
                            )
                        }
                    }
                }

                item(key = "header") {
                    ZeroTraceSectionTag("Issued Invitations", trailing = "${filteredInvites.size} shown")
                }

                if (filteredInvites.isEmpty()) {
                    item(key = "empty") {
                        GlassCard(shape = ZeroTraceRadius.cardShape) {
                            Text(
                                text = "No invitations match this filter yet. Create or share an invite from Invite Friends.",
                                fontSize = 13.sp,
                                color = tokens.secondaryText,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(filteredInvites, key = { it.id }) { invite ->
                        InviteStatusRowCard(
                            invite = invite,
                            redemptions = redemptionsByInvite[invite.id].orEmpty(),
                            onCopy = {
                                inviteManager.copyInviteLink(invite)
                                Toast.makeText(context, "Invitation link copied", Toast.LENGTH_SHORT).show()
                            },
                            onShare = {
                                inviteManager.shareInvitation(invite, InviteShareChannel.SYSTEM_CHOOSER)
                            },
                            onOpenQr = { onOpenQr(invite.id) },
                            onRevoke = { pendingRevoke = invite }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    GlassCard(shape = ZeroTraceRadius.cardShape, modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(value, style = ZeroTraceNumericStyle, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = accent)
            Text(label, fontSize = 11.sp, color = tokens.secondaryText)
        }
    }
}

@Composable
private fun InviteStatusRowCard(
    invite: InvitationRecord,
    redemptions: List<InviteRedemptionEvent>,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpenQr: () -> Unit,
    onRevoke: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val effective = invite.effectiveStatus()
    val chipAccent = when (effective) {
        InviteStatus.ACTIVE -> tokens.success
        InviteStatus.USED -> tokens.primaryAccent
        InviteStatus.EXPIRED -> tokens.warning
        InviteStatus.REVOKED -> tokens.error
    }
    val dateFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    GlassCard(shape = ZeroTraceRadius.cardShape, selected = effective == InviteStatus.ACTIVE) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = invite.referralCode,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = tokens.primaryText
                    )
                    val subtitle = buildString {
                        append(invite.method.label)
                        if (invite.recipientHint.isNotBlank()) {
                            append(" • To ${invite.recipientHint}")
                        }
                    }
                    Text(subtitle, fontSize = 11.5.sp, color = tokens.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                ZeroTraceStatusChip(text = effective.label.uppercase(), accent = chipAccent)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Uses: ${invite.usedCount}/${invite.maxUses}",
                    style = ZeroTraceNumericStyle,
                    fontSize = 12.sp,
                    color = tokens.primaryAccent
                )
                Text(
                    text = if (effective == InviteStatus.REVOKED && invite.revokedAt != null) {
                        "Revoked ${dateFmt.format(Date(invite.revokedAt))}"
                    } else {
                        "Expires ${dateFmt.format(Date(invite.expiresAt))}"
                    },
                    fontSize = 11.5.sp,
                    color = tokens.secondaryText
                )
            }

            if (redemptions.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.surface.copy(alpha = 0.75f),
                    border = BorderStroke(0.5.dp, tokens.divider)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("ACCEPTED BY", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.secondaryText)
                        redemptions.take(3).forEach { ev ->
                            Text(
                                text = "• ${ev.accepterName} (${dateFmt.format(Date(ev.acceptedAt))})",
                                fontSize = 11.5.sp,
                                color = tokens.primaryText
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Link", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onOpenQr, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.QrCode2, contentDescription = "Open QR", tint = tokens.primaryAccent, modifier = Modifier.size(19.dp))
                }
                if (effective == InviteStatus.ACTIVE) {
                    IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = onRevoke,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.8.dp, tokens.error.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, tint = tokens.error, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Revoke", fontSize = 11.5.sp, color = tokens.error, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
