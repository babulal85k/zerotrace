package com.connect.chat.ui.invite

import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.invite.InviteQrUtils
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.InvitationRecord
import com.connect.chat.data.local.models.InviteStatus
import com.connect.chat.ui.components.QrCodeView
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.blueGlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InviteQrScreen(
    inviteId: String,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val app = ConnectApp.instance
    val inviteManager = app.inviteManager
    val repository = app.repository
    val authState by app.authManager.authState.collectAsStateWithLifecycle()
    val authed = authState as? AuthState.Authenticated
    val scope = rememberCoroutineScope()

    var record by remember { mutableStateOf<InvitationRecord?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSavingImage by remember { mutableStateOf(false) }
    var isSharingImage by remember { mutableStateOf(false) }
    var showRevokeConfirm by remember { mutableStateOf(false) }
    var copiedLink by remember { mutableStateOf(false) }

    LaunchedEffect(inviteId, authed?.uid) {
        isLoading = true
        val found = repository.getInvitationById(inviteId)
        record = found ?: authed?.let {
            inviteManager.getOrCreatePrimaryInvite(
                it.uid,
                PublicIdentityUtils.resolvePublicDisplayName(it.displayName, internalUid = it.uid),
                PublicIdentityUtils.opaqueAvatarSeed(it.uid, it.avatarSeed)
            )
        }
        isLoading = false
    }

    if (showRevokeConfirm && record != null) {
        AlertDialog(
            onDismissRequest = { showRevokeConfirm = false },
            title = { Text("Revoke QR Invitation?", fontWeight = FontWeight.Bold) },
            text = { Text("Anyone scanning this QR code or opening its link will no longer be able to connect.") },
            confirmButton = {
                Button(
                    onClick = {
                        val targetId = record!!.id
                        showRevokeConfirm = false
                        scope.launch {
                            inviteManager.revokeInvitation(targetId).onSuccess {
                                record = repository.getInvitationById(targetId)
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
                TextButton(onClick = { showRevokeConfirm = false }) { Text("Cancel") }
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
                            Text("QR Invitation", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primaryText)
                            Text("PRIVATE SCAN-TO-CONNECT PASS", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp, color = tokens.secondaryText)
                        }
                    }
                    HorizontalDivider(color = tokens.divider.copy(alpha = 0.28f), thickness = 0.6.dp)
                }
            }
        ) { paddingValues ->
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.primaryAccent)
                }
            } else {
                val active = record
                if (active == null) {
                    Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                        Text("Invitation unavailable.", color = tokens.secondaryText)
                    }
                } else {
                    val effectiveStatus = active.effectiveStatus()
                    val statusColor = when (effectiveStatus) {
                        InviteStatus.ACTIVE -> tokens.success
                        InviteStatus.USED -> tokens.primaryAccent
                        InviteStatus.EXPIRED -> tokens.warning
                        InviteStatus.REVOKED -> tokens.error
                    }
                    val formattedExpiry = remember(active.expiresAt) {
                        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(active.expiresAt))
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues)
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GlassCard(
                            shape = ZeroTraceRadius.elevatedCardShape,
                            elevated = true,
                            selected = effectiveStatus == InviteStatus.ACTIVE,
                            modifier = Modifier
                                .fillMaxWidth()
                                .blueGlow(tokens.primaryAccent, alpha = 0.2f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.QrCode2, contentDescription = null, tint = tokens.primaryAccent)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("ZeroTrace Invite QR", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tokens.primaryText)
                                    }
                                    ZeroTraceStatusChip(text = effectiveStatus.label.uppercase(), accent = statusColor)
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = tokens.secondaryBg,
                                    border = BorderStroke(1.2.dp, tokens.primaryAccent.copy(alpha = 0.45f))
                                ) {
                                    Box(modifier = Modifier.padding(14.dp)) {
                                        QrCodeView(payload = active.inviteUrl, size = 216.dp)
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = active.referralCode,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 1.4.sp,
                                    color = tokens.secondaryAccent
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = active.inviteUrl,
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = tokens.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Uses: ${active.usedCount}/${active.maxUses} • Expires: $formattedExpiry",
                                    fontSize = 12.sp,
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
                                onClick = {
                                    scope.launch {
                                        isSavingImage = true
                                        val bmp = withContext(Dispatchers.Default) {
                                            InviteQrUtils.generateInviteQrBitmap(
                                                inviteUrl = active.inviteUrl,
                                                inviterName = active.inviterName,
                                                referralCode = active.referralCode
                                            )
                                        }
                                        InviteQrUtils.saveQrBitmapToGallery(context, bmp)
                                            .onSuccess {
                                                Toast.makeText(context, "Saved QR image to Pictures/ZeroTrace", Toast.LENGTH_LONG).show()
                                            }
                                            .onFailure { err ->
                                                Toast.makeText(context, err.localizedMessage ?: "Failed to save QR", Toast.LENGTH_SHORT).show()
                                            }
                                        isSavingImage = false
                                    }
                                },
                                enabled = !isSavingImage,
                                shape = ZeroTraceRadius.buttonShape,
                                border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isSavingImage) "Saving..." else "Save Image", color = tokens.primaryAccent, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    scope.launch {
                                        isSharingImage = true
                                        val bmp = withContext(Dispatchers.Default) {
                                            InviteQrUtils.generateInviteQrBitmap(
                                                inviteUrl = active.inviteUrl,
                                                inviterName = active.inviterName,
                                                referralCode = active.referralCode
                                            )
                                        }
                                        InviteQrUtils.shareQrBitmap(
                                            context = context,
                                            bitmap = bmp,
                                            inviteUrl = active.inviteUrl,
                                            referralCode = active.referralCode,
                                            inviterName = active.inviterName
                                        ).onFailure { err ->
                                            Toast.makeText(context, err.localizedMessage ?: "Failed to share QR", Toast.LENGTH_SHORT).show()
                                        }
                                        isSharingImage = false
                                    }
                                },
                                enabled = !isSharingImage && effectiveStatus == InviteStatus.ACTIVE,
                                shape = ZeroTraceRadius.buttonShape,
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isSharingImage) "Preparing..." else "Share QR", fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    inviteManager.copyInviteLink(active)
                                    copiedLink = true
                                    Toast.makeText(context, "Invitation link copied", Toast.LENGTH_SHORT).show()
                                },
                                shape = ZeroTraceRadius.buttonShape,
                                border = BorderStroke(1.dp, tokens.divider),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Icon(
                                    if (copiedLink) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = if (copiedLink) tokens.success else tokens.primaryAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (copiedLink) "Link Copied" else "Copy Link",
                                    color = if (copiedLink) tokens.success else tokens.primaryText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            if (effectiveStatus == InviteStatus.ACTIVE) {
                                OutlinedButton(
                                    onClick = { showRevokeConfirm = true },
                                    shape = ZeroTraceRadius.buttonShape,
                                    border = BorderStroke(1.dp, tokens.error.copy(alpha = 0.48f)),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Icon(Icons.Default.Block, contentDescription = null, tint = tokens.error, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Revoke", color = tokens.error, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        GlassCard(shape = ZeroTraceRadius.cardShape) {
                            Text(
                                text = "Scanning this QR code opens the ZeroTrace consent screen so your friend can choose whether to connect. No private email, phone number, or chat thread is created automatically.",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = tokens.secondaryText,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
