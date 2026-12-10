package com.connect.chat.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.local.models.AnnouncementLevel
import com.connect.chat.data.local.models.SystemConfig
import com.connect.chat.data.local.models.UserModerationState
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius

@Composable
fun AccountSuspendedScreen(
    moderation: UserModerationState,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    ConnectAmbientBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(shape = ZeroTraceRadius.elevatedCardShape, elevated = true) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(tokens.error.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, tint = tokens.error, modifier = Modifier.size(32.dp))
                    }
                    Text(
                        text = "Account Suspended",
                        color = tokens.primaryText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = moderation.reason.ifBlank { "Your account has been temporarily suspended by a ZeroTrace administrator." },
                        color = tokens.secondaryText,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRefresh,
                            shape = ZeroTraceRadius.buttonShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Check Status", color = tokens.primaryText)
                        }
                        Button(
                            onClick = onSignOut,
                            shape = ZeroTraceRadius.buttonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.error, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MaintenanceModeScreen(
    config: SystemConfig,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val isKillSwitch = config.maintenanceMessage.contains("disabled", ignoreCase = true)
    val badgeColor = if (isKillSwitch) tokens.error else tokens.warning
    val badgeIcon = if (isKillSwitch) Icons.Default.Block else Icons.Default.Build
    val titleText = if (isKillSwitch) "App Temporarily Disabled" else "Scheduled Maintenance"

    ConnectAmbientBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(shape = ZeroTraceRadius.elevatedCardShape, elevated = true) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(badgeIcon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(30.dp))
                    }
                    Text(
                        text = titleText,
                        color = tokens.primaryText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = config.maintenanceMessage.ifBlank {
                            "ZeroTrace is currently undergoing maintenance. Please check back shortly."
                        },
                        color = tokens.secondaryText,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onRefresh,
                            shape = ZeroTraceRadius.buttonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = ZeroTraceRadius.buttonShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Sign Out", color = tokens.secondaryText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SystemAnnouncementBanner(
    text: String,
    level: AnnouncementLevel,
    onDismiss: (() -> Unit)? = null
) {
    if (text.isBlank()) return
    val tokens = LocalZeroTraceTokens.current
    val accent = when (level) {
        AnnouncementLevel.INFO -> tokens.primaryAccent
        AnnouncementLevel.WARNING -> tokens.warning
        AnnouncementLevel.CRITICAL -> tokens.error
    }
    val icon = when (level) {
        AnnouncementLevel.INFO -> Icons.Default.Info
        AnnouncementLevel.WARNING, AnnouncementLevel.CRITICAL -> Icons.Default.Warning
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                color = tokens.primaryText,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null && level != AnnouncementLevel.CRITICAL) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss announcement", tint = tokens.secondaryText, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
fun AbuseReportDialog(
    reportedName: String,
    messagePreview: String? = null,
    onDismiss: () -> Unit,
    onSubmit: (reason: String, details: String) -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val reasons = remember {
        listOf(
            "Spam or Unwanted Solicitation",
            "Harassment or Bullying",
            "Scam, Phishing or Fraud",
            "Threats or Hate Speech",
            "Inappropriate Content",
            "Other"
        )
    }
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Flag, contentDescription = null, tint = tokens.error, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (messagePreview != null) "Report Message" else "Report $reportedName",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.primaryAccent.copy(alpha = 0.1f),
                    border = BorderStroke(0.8.dp, tokens.primaryAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (messagePreview != null) {
                            "Privacy Notice: ZeroTrace never reads your chats automatically. Submitting this report sends only this selected message snippet and your report reason to moderators."
                        } else {
                            "Privacy Notice: ZeroTrace never reads your chats. Only this account report and the details you enter below will be sent to moderators."
                        },
                        fontSize = 11.5.sp,
                        lineHeight = 15.5.sp,
                        color = tokens.secondaryText,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (!messagePreview.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.surface,
                        border = BorderStroke(0.8.dp, tokens.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "\"${messagePreview.take(180)}\"",
                            fontSize = 12.sp,
                            color = tokens.primaryText,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Text(
                    text = "Select a reason:",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.primaryText
                )

                reasons.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedReason = reason }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason },
                            colors = RadioButtonDefaults.colors(selectedColor = tokens.primaryAccent)
                        )
                        Text(text = reason, fontSize = 13.sp, color = tokens.primaryText)
                    }
                }

                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 400) details = it },
                    label = { Text("Additional details (optional)") },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedReason, details) },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.error, contentColor = Color.White)
            ) {
                Text("Submit Report", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun FeatureDisabledPlaceholder(
    title: String,
    message: String,
    icon: ImageVector = Icons.Default.Block,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(shape = ZeroTraceRadius.elevatedCardShape, elevated = true) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(tokens.warning.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(28.dp))
                }
                Text(
                    text = title,
                    color = tokens.primaryText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = message,
                    color = tokens.secondaryText,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
