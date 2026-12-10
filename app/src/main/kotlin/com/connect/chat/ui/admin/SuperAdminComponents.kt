package com.connect.chat.ui.admin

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.firebase.AdminActivityEvent
import com.connect.chat.data.local.models.AbuseReport
import com.connect.chat.data.local.models.ReportStatus
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val AdminBgTop = Color(0xFF061426)
internal val AdminBgBottom = Color(0xFF0B2038)
internal val AdminCardBg = Color(0xFF102B46)
internal val AdminCardElevated = Color(0xFF183B5B)
internal val AdminBorder = Color(0xFF294966)
internal val AdminGold = Color(0xFF56A9FF)
internal val AdminAmber = Color(0xFFFFB020)
internal val AdminEmerald = Color(0xFF35D6A0)
internal val AdminCyan = Color(0xFF19C8FF)
internal val AdminRed = Color(0xFFFF647C)
internal val AdminTextPrimary = Color(0xFFF0F6FF)
internal val AdminTextSecondary = Color(0xFF9CB2C9)

@Composable
internal fun AdminMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AdminCardBg,
        border = BorderStroke(1.dp, AdminBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    color = AdminTextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                color = AdminTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun AdminTabPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else AdminCardBg,
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.65f) else AdminBorder),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) accent else AdminTextSecondary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun AdminFilterChipItem(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = AdminCardBg,
            labelColor = AdminTextSecondary,
            selectedContainerColor = accent.copy(alpha = 0.2f),
            selectedLabelColor = accent
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = AdminBorder,
            selectedBorderColor = accent.copy(alpha = 0.6f)
        )
    )
}

@Composable
internal fun AdminAvatarBadge(name: String, isOnline: Boolean) {
    val initials = remember(name) {
        name.trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "U" }
    }
    Box(modifier = Modifier.size(44.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(AdminCardElevated),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = AdminGold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Box(
            modifier = Modifier
                .size(12.dp)
                .align(Alignment.BottomEnd)
                .clip(CircleShape)
                .background(if (isOnline) AdminEmerald else Color(0xFF64748B))
        )
    }
}

@Composable
internal fun TierBadgePill(
    tier: String,
    status: String,
    source: String = ""
) {
    val normalizedTier = tier.uppercase()
    val normalizedStatus = status.uppercase()
    val isEntitled = normalizedTier != "FREE" && normalizedStatus in setOf("ACTIVE", "GRACE_PERIOD", "CANCELED_ACTIVE")

    val (label, color) = when {
        normalizedStatus == "REVOKED" -> "REVOKED" to AdminRed
        normalizedTier == "ENTERPRISE" && isEntitled -> "ENTERPRISE" to AdminCyan
        normalizedTier == "BUSINESS" && isEntitled -> "BUSINESS" to AdminEmerald
        normalizedTier == "PRO" && isEntitled -> "PRO" to AdminAmber
        normalizedTier == "PLUS" && isEntitled -> "PLUS" to AdminGold
        normalizedTier != "FREE" && !isEntitled -> "$normalizedTier ($normalizedStatus)" to AdminTextSecondary
        else -> "FREE" to AdminTextSecondary
    }
    val finalLabel = if (isEntitled && source == "PROMOTIONAL_GRANT") "$label • PROMO" else label

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = finalLabel,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
internal fun ReportStatusBadge(status: ReportStatus) {
    val color = when (status) {
        ReportStatus.OPEN -> AdminRed
        ReportStatus.UNDER_REVIEW -> AdminAmber
        ReportStatus.RESOLVED -> AdminEmerald
        ReportStatus.DISMISSED -> AdminTextSecondary
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = status.label.uppercase(),
            color = color,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun AdminUserCard(
    user: AdminPlatformUser,
    activityCount: Int,
    onCopyUid: () -> Unit,
    onInspect: () -> Unit
) {
    val borderColor = when {
        user.isSuspended -> AdminRed.copy(alpha = 0.6f)
        user.isOnline -> AdminEmerald.copy(alpha = 0.35f)
        else -> AdminBorder
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AdminCardBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AdminAvatarBadge(name = user.name, isOnline = user.isOnline)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = user.name,
                            color = AdminTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        TierBadgePill(tier = user.tier, status = user.status, source = user.source)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (user.isOnline) "ONLINE • $activityCount events"
                            else "Seen ${formatAdminTimestamp(user.lastSeen)} • $activityCount events",
                            color = if (user.isOnline) AdminEmerald else AdminTextSecondary,
                            fontSize = 11.sp
                        )
                        if (user.isSuspended) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = AdminRed.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "SUSPENDED",
                                    color = AdminRed,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        } else if (user.isRestricted) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = AdminAmber.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "RESTRICTED",
                                    color = AdminAmber,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = onCopyUid) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy UID",
                        tint = AdminTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = AdminBorder)
            Spacer(modifier = Modifier.height(8.dp))

            if (user.email.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Email, contentDescription = null, tint = AdminCyan, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = user.email, color = AdminTextPrimary, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
            if (user.phoneNumber.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Phone, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = user.phoneNumber, color = AdminTextPrimary, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
            Text(
                text = "UID: ${user.uid}",
                color = AdminTextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Msgs: ${user.messagesSentCount} • Calls: ${user.callsStartedCount} • Statuses: ${user.statusesPostedCount} • Reports: ${user.reportsSubmittedCount}",
                color = AdminCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
internal fun AdminReportCard(
    report: AbuseReport,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AdminCardBg,
        border = BorderStroke(
            1.dp,
            if (report.status == ReportStatus.OPEN) AdminRed.copy(alpha = 0.5f) else AdminBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReportStatusBadge(report.status)
                Text(
                    text = formatAdminTimestamp(report.createdAt),
                    color = AdminTextSecondary,
                    fontSize = 11.sp
                )
            }
            Text(
                text = "Reported: ${report.reportedName}  •  Reason: ${report.reason}",
                color = AdminTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Submitted by ${report.reporterName}",
                color = AdminTextSecondary,
                fontSize = 12.sp
            )
            if (report.details.isNotBlank()) {
                Text(
                    text = report.details,
                    color = AdminTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (report.messagePreview.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AdminCardElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "\"${report.messagePreview}\"",
                        color = AdminTextPrimary,
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun AdminActivityCard(event: AdminActivityEvent) {
    val badgeColor = when (event.action) {
        "SIGNED_IN" -> AdminEmerald
        "SIGNED_OUT", "ADMIN_DISCONNECT", "ADMIN_REVOKE_INVITE" -> AdminRed
        "MESSAGE_SENT" -> AdminCyan
        "CALL_STARTED" -> AdminGold
        "STATUS_POSTED" -> Color(0xFF0878F9)
        "ADMIN_SUBSCRIPTION", "SUBSCRIPTION_SYNCED", "GRANT_PROMOTIONAL_ACCESS" -> AdminAmber
        "ADMIN_MODERATION", "REPORT_SUBMITTED", "ADMIN_REPORT" -> AdminRed
        "ADMIN_SYSTEM" -> AdminEmerald
        "PROFILE_UPDATED", "INVITE_CREATED", "INVITE_ACCEPTED" -> Color(0xFF56A9FF)
        else -> AdminTextSecondary
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AdminCardBg,
        border = BorderStroke(1.dp, AdminBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = event.action,
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = formatAdminTimestamp(event.timestamp),
                    color = AdminTextSecondary,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${event.userName} (${event.userHandle.ifBlank { event.uid }})",
                color = AdminTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (event.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = event.detail,
                    color = AdminTextSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
internal fun AdminServerAuditCard(item: AdminServerAuditItem) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AdminCardBg,
        border = BorderStroke(1.dp, AdminBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = AdminGold.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = item.action,
                        color = AdminGold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = formatAdminTimestamp(item.createdAt),
                    color = AdminTextSecondary,
                    fontSize = 11.sp
                )
            }
            Text(
                text = "${item.targetType}: ${item.targetId}",
                color = AdminTextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "Actor: ${item.actorUid.take(14)} (${item.actorRole})",
                color = AdminCyan,
                fontSize = 11.sp
            )
            if (item.detailsSummary.isNotBlank()) {
                Text(
                    text = item.detailsSummary,
                    color = AdminTextSecondary,
                    fontSize = 11.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun AdminSwitchRow(
    label: String,
    checked: Boolean,
    accent: Color,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = AdminTextPrimary,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent
            )
        )
    }
}

@Composable
internal fun MetadataMiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = AdminTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            color = AdminTextSecondary,
            fontSize = 10.sp
        )
    }
}

@Composable
internal fun adminTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AdminGold,
    unfocusedBorderColor = AdminBorder,
    focusedTextColor = AdminTextPrimary,
    unfocusedTextColor = AdminTextPrimary,
    focusedLabelColor = AdminGold,
    unfocusedLabelColor = AdminTextSecondary,
    focusedContainerColor = AdminCardBg,
    unfocusedContainerColor = AdminCardBg
)

@Composable
internal fun AdminDetailRow(label: String, value: String, monospace: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = AdminTextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.width(120.dp)
        )
        Text(
            text = value,
            color = AdminTextPrimary,
            fontSize = 12.sp,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun AdminEmptyState(title: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                color = AdminTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = AdminTextSecondary,
                fontSize = 12.sp
            )
        }
    }
}

internal fun buildAuditExportJson(events: List<AdminActivityEvent>): String {
    val root = JSONObject()
    root.put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()))
    root.put("eventCount", events.size)
    val array = JSONArray()
    events.forEach { event ->
        val obj = JSONObject()
        obj.put("id", event.id)
        obj.put("timestamp", event.timestamp)
        obj.put("time", formatFullDate(event.timestamp))
        obj.put("action", event.action)
        obj.put("uid", event.uid)
        obj.put("userName", event.userName)
        obj.put("userHandle", event.userHandle)
        obj.put("detail", event.detail)
        array.put(obj)
    }
    root.put("events", array)
    return root.toString(2)
}

internal fun formatAdminTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return "Unknown"
    val diff = System.currentTimeMillis() - timestamp
    return when {
        diff < 60_000L -> "Just now"
        diff < 3_600_000L -> "${diff / 60_000L}m ago"
        diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
        else -> SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(timestamp))
    }
}

internal fun formatFullDate(timestamp: Long): String {
    if (timestamp <= 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(timestamp))
}

@Composable
fun SuperAdminKillSwitchBar(
    isAppDisabled: Boolean,
    isBusy: Boolean,
    disabledMessage: String,
    onToggleAppDisabled: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    updatedAt: Long = 0L
) {
    val accent = if (isAppDisabled) AdminRed else AdminEmerald
    val containerColor = if (isAppDisabled) AdminRed.copy(alpha = 0.14f) else AdminCardBg
    val borderColor = if (isAppDisabled) AdminRed.copy(alpha = 0.7f) else AdminBorder
    val statusTitle = if (isAppDisabled) "APP DISABLED FOR ALL" else "APP ACTIVE"
    val subtitle = if (isAppDisabled) {
        disabledMessage.ifBlank { "All non-admin users are currently blocked." }
    } else {
        "One tap immediately blocks chats, calls, Vault & relays for all users"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isAppDisabled) Icons.Default.Block else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = statusTitle,
                            color = accent,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                    if (updatedAt > 0L) {
                        Text(
                            text = formatAdminTimestamp(updatedAt),
                            color = AdminTextSecondary,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = AdminTextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                enabled = !isBusy,
                onClick = { onToggleAppDisabled(!isAppDisabled) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isAppDisabled) AdminEmerald else AdminRed,
                    contentColor = if (isAppDisabled) AdminBgTop else Color.White
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PowerSettingsNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (isAppDisabled) "Re-enable App" else "Disable App",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

internal fun formatInr(amount: Double): String {
    val nf = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"))
    nf.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
    return nf.format(amount)
}
