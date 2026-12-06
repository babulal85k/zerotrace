package com.connect.chat.ui.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.connect.chat.data.firebase.AdminActivityEvent
import com.connect.chat.data.firebase.AdminRegisteredUser
import com.connect.chat.data.firebase.FirebaseConnectionStatus
import com.connect.chat.data.local.models.AbuseReport
import com.connect.chat.data.local.models.AnnouncementLevel
import com.connect.chat.data.local.models.ReportStatus
import com.connect.chat.data.local.models.SubscriptionPlan
import com.connect.chat.data.local.models.SubscriptionStatus
import com.connect.chat.data.local.models.SystemConfig
import com.connect.chat.data.local.models.UserMetadataStats
import com.connect.chat.data.local.models.UserModerationState
import com.connect.chat.data.local.models.UserSubscription
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AdminBgTop = Color(0xFF061426)
private val AdminBgBottom = Color(0xFF0B2038)
private val AdminCardBg = Color(0xFF102B46)
private val AdminCardElevated = Color(0xFF183B5B)
private val AdminBorder = Color(0xFF294966)
private val AdminGold = Color(0xFF56A9FF)
private val AdminAmber = Color(0xFFFFB020)
private val AdminEmerald = Color(0xFF35D6A0)
private val AdminCyan = Color(0xFF19C8FF)
private val AdminRed = Color(0xFFFF647C)
private val AdminTextPrimary = Color(0xFFF0F6FF)
private val AdminTextSecondary = Color(0xFF9CB2C9)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminScreen(
    adminEmail: String,
    adminName: String,
    adminUid: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val app = ConnectApp.instance

    val users by app.firebaseRelay.adminUsers.collectAsStateWithLifecycle()
    val activityEvents by app.firebaseRelay.adminActivity.collectAsStateWithLifecycle()
    val subscriptions by app.firebaseRelay.adminSubscriptions.collectAsStateWithLifecycle()
    val moderationStates by app.firebaseRelay.adminModerationStates.collectAsStateWithLifecycle()
    val reports by app.firebaseRelay.adminReports.collectAsStateWithLifecycle()
    val userStats by app.firebaseRelay.adminUserStats.collectAsStateWithLifecycle()
    val systemConfig by app.firebaseRelay.systemConfig.collectAsStateWithLifecycle()
    val dashboardError by app.firebaseRelay.adminDashboardError.collectAsStateWithLifecycle()
    val connectionStatus by app.firebaseRelay.connectionStatus.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Users, 1=Reports, 2=Activity, 3=System
    var searchQuery by remember { mutableStateOf("") }
    var userFilter by remember { mutableStateOf("ALL") }
    var reportFilter by remember { mutableStateOf("OPEN_ACTIVE") }
    var activityFilter by remember { mutableStateOf("ALL") }
    var timeWindowFilter by remember { mutableStateOf("ALL") }

    var inspectedUser by remember { mutableStateOf<AdminRegisteredUser?>(null) }
    var inspectedReport by remember { mutableStateOf<AbuseReport?>(null) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val onlineCount = remember(users) { users.count { it.isOnline } }
    val activeProCount = remember(users, subscriptions) {
        users.count { subscriptions[it.uid]?.isProActive() == true }
    }
    val openReportsCount = remember(reports) {
        reports.count { it.status == ReportStatus.OPEN || it.status == ReportStatus.UNDER_REVIEW }
    }

    val filteredUsers = remember(users, searchQuery, userFilter, subscriptions, moderationStates) {
        val q = searchQuery.trim().lowercase()
        users.filter { user ->
            val sub = subscriptions[user.uid]
            val mod = moderationStates[user.uid]
            val matchesFilter = when (userFilter) {
                "ONLINE" -> user.isOnline
                "PRO" -> sub?.isProActive() == true
                "SUSPENDED" -> mod?.isSuspended == true
                "RESTRICTED" -> mod != null && (!mod.canSendMessages || !mod.canMakeCalls || !mod.canPostStatus)
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                user.name.lowercase().contains(q) ||
                user.email.lowercase().contains(q) ||
                user.phoneNumber.lowercase().contains(q) ||
                user.connectId.lowercase().contains(q) ||
                user.uid.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    val filteredReports = remember(reports, searchQuery, reportFilter) {
        val q = searchQuery.trim().lowercase()
        reports.filter { report ->
            val matchesStatus = when (reportFilter) {
                "OPEN_ACTIVE" -> report.status == ReportStatus.OPEN || report.status == ReportStatus.UNDER_REVIEW
                "OPEN" -> report.status == ReportStatus.OPEN
                "UNDER_REVIEW" -> report.status == ReportStatus.UNDER_REVIEW
                "RESOLVED" -> report.status == ReportStatus.RESOLVED
                "DISMISSED" -> report.status == ReportStatus.DISMISSED
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                report.reporterName.lowercase().contains(q) ||
                report.reportedName.lowercase().contains(q) ||
                report.reporterUid.lowercase().contains(q) ||
                report.reportedUid.lowercase().contains(q) ||
                report.reason.lowercase().contains(q) ||
                report.details.lowercase().contains(q) ||
                report.messagePreview.lowercase().contains(q)
            matchesStatus && matchesQuery
        }
    }

    val filteredActivity = remember(activityEvents, searchQuery, activityFilter, timeWindowFilter) {
        val q = searchQuery.trim().lowercase()
        val now = System.currentTimeMillis()
        val minTs = when (timeWindowFilter) {
            "1H" -> now - 3_600_000L
            "24H" -> now - 86_400_000L
            "7D" -> now - 7L * 86_400_000L
            else -> 0L
        }
        activityEvents.filter { event ->
            val matchesTime = event.timestamp >= minTs
            val matchesFilter = when (activityFilter) {
                "AUTH" -> event.action in setOf("SIGNED_IN", "SIGNED_OUT")
                "MSG" -> event.action == "MESSAGE_SENT"
                "CALL" -> event.action == "CALL_STARTED"
                "STATUS" -> event.action == "STATUS_POSTED"
                "MOD" -> event.action in setOf("ADMIN_MODERATION", "ADMIN_DISCONNECT")
                "PRO" -> event.action in setOf("ADMIN_SUBSCRIPTION", "SUBSCRIPTION_SYNCED")
                "REPORT" -> event.action in setOf("REPORT_SUBMITTED", "ADMIN_REPORT")
                "SYSTEM" -> event.action == "ADMIN_SYSTEM"
                "PROFILE" -> event.action == "PROFILE_UPDATED"
                "SEARCH" -> event.action == "USER_SEARCH"
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                event.userName.lowercase().contains(q) ||
                event.userHandle.lowercase().contains(q) ||
                event.uid.lowercase().contains(q) ||
                event.action.lowercase().contains(q) ||
                event.detail.lowercase().contains(q)
            matchesTime && matchesFilter && matchesQuery
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AdminBgTop, AdminBgBottom)))
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Top Command Header
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AdminGold.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            tint = AdminGold,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = adminName.ifBlank { "Super Admin" },
                                color = AdminTextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = AdminGold.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = AdminGold,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "LOCKED",
                                        color = AdminGold,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        val statusLabel = when (connectionStatus) {
                            FirebaseConnectionStatus.CONNECTED -> "Live Control Connected"
                            FirebaseConnectionStatus.CONNECTING -> "Connecting..."
                            FirebaseConnectionStatus.OFFLINE_STANDBY -> "Offline Standby"
                            FirebaseConnectionStatus.DISCONNECTED -> "Disconnected"
                        }
                        Text(
                            text = "${adminEmail.ifBlank { adminUid }} • $statusLabel",
                            color = AdminTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(onClick = {
                        app.firebaseRelay.refreshSuperAdminDashboard()
                        Toast.makeText(context, "Refreshing Super Admin console...", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = AdminCyan
                        )
                    }

                    IconButton(onClick = { showSignOutConfirm = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign Out",
                            tint = AdminRed
                        )
                    }
                }
            }

            if (!dashboardError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminRed.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = dashboardError!!,
                        color = AdminRed,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // KPI Metrics Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminMetricCard(
                    title = "Users",
                    value = users.size.toString(),
                    icon = Icons.Default.Group,
                    accent = AdminGold,
                    modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                    title = "Online",
                    value = onlineCount.toString(),
                    icon = Icons.Default.VerifiedUser,
                    accent = AdminEmerald,
                    modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                    title = "Pro",
                    value = activeProCount.toString(),
                    icon = Icons.Default.WorkspacePremium,
                    accent = AdminAmber,
                    modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                    title = "Reports",
                    value = openReportsCount.toString(),
                    icon = Icons.Default.Flag,
                    accent = if (openReportsCount > 0) AdminRed else AdminCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 4-Tab Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AdminTabPill(
                    label = "Users",
                    selected = selectedTab == 0,
                    accent = AdminGold,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f)
                )
                AdminTabPill(
                    label = if (openReportsCount > 0) "Reports ($openReportsCount)" else "Reports",
                    selected = selectedTab == 1,
                    accent = AdminRed,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1.1f)
                )
                AdminTabPill(
                    label = "Audit",
                    selected = selectedTab == 2,
                    accent = AdminCyan,
                    onClick = { selectedTab = 2 },
                    modifier = Modifier.weight(0.95f)
                )
                AdminTabPill(
                    label = "System",
                    selected = selectedTab == 3,
                    accent = AdminEmerald,
                    onClick = { selectedTab = 3 },
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedTab != 3) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = when (selectedTab) {
                                0 -> "Search users by name, email, phone, or UID..."
                                1 -> "Search reports by user, reason, or details..."
                                else -> "Search audit events by user, action, or detail..."
                            },
                            color = AdminTextSecondary,
                            fontSize = 13.sp
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = AdminGold)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = AdminTextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AdminGold,
                        unfocusedBorderColor = AdminBorder,
                        focusedTextColor = AdminTextPrimary,
                        unfocusedTextColor = AdminTextPrimary,
                        focusedContainerColor = AdminCardBg,
                        unfocusedContainerColor = AdminCardBg
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (selectedTab) {
                0 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val userChips = listOf(
                            "ALL" to "All (${users.size})",
                            "ONLINE" to "Online ($onlineCount)",
                            "PRO" to "Pro ($activeProCount)",
                            "SUSPENDED" to "Suspended (${users.count { moderationStates[it.uid]?.isSuspended == true }})",
                            "RESTRICTED" to "Restricted"
                        )
                        userChips.forEach { (key, label) ->
                            AdminFilterChipItem(
                                label = label,
                                selected = userFilter == key,
                                accent = if (key == "PRO") AdminAmber else if (key == "SUSPENDED") AdminRed else AdminGold,
                                onClick = { userFilter = key }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    if (filteredUsers.isEmpty()) {
                        AdminEmptyState(
                            title = if (users.isEmpty()) "No registered users found yet" else "No users match this filter",
                            subtitle = "Registered users appear automatically when they sign in to ZeroTrace."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 20.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredUsers, key = { it.uid }) { user ->
                                AdminUserCard(
                                    user = user,
                                    subscription = subscriptions[user.uid],
                                    moderation = moderationStates[user.uid],
                                    stats = userStats[user.uid],
                                    activityCount = activityEvents.count { it.uid == user.uid },
                                    onCopyUid = {
                                        clipboard?.setPrimaryClip(ClipData.newPlainText("UID", user.uid))
                                        Toast.makeText(context, "Copied UID", Toast.LENGTH_SHORT).show()
                                    },
                                    onInspect = { inspectedUser = user }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val repChips = listOf(
                            "OPEN_ACTIVE" to "Needs Review ($openReportsCount)",
                            "ALL" to "All (${reports.size})",
                            "OPEN" to "Open",
                            "UNDER_REVIEW" to "Under Review",
                            "RESOLVED" to "Resolved",
                            "DISMISSED" to "Dismissed"
                        )
                        repChips.forEach { (key, label) ->
                            AdminFilterChipItem(
                                label = label,
                                selected = reportFilter == key,
                                accent = AdminRed,
                                onClick = { reportFilter = key }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    if (filteredReports.isEmpty()) {
                        AdminEmptyState(
                            title = if (reports.isEmpty()) "No user abuse reports submitted" else "No reports match this filter",
                            subtitle = "User-submitted message or contact reports appear here with explicit reporter consent."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 20.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredReports, key = { it.id }) { report ->
                                AdminReportCard(
                                    report = report,
                                    onClick = { inspectedReport = report }
                                )
                            }
                        }
                    }
                }

                2 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val actionChips = listOf(
                            "ALL" to "All",
                            "AUTH" to "Auth",
                            "MSG" to "Messages",
                            "CALL" to "Calls",
                            "STATUS" to "Status",
                            "PRO" to "Pro",
                            "MOD" to "Moderation",
                            "REPORT" to "Reports",
                            "SYSTEM" to "System",
                            "PROFILE" to "Profile",
                            "SEARCH" to "Search"
                        )
                        actionChips.forEach { (key, label) ->
                            AdminFilterChipItem(
                                label = label,
                                selected = activityFilter == key,
                                accent = AdminCyan,
                                onClick = { activityFilter = key }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to "All Time",
                                "1H" to "1h",
                                "24H" to "24h",
                                "7D" to "7d"
                            ).forEach { (key, label) ->
                                AdminFilterChipItem(
                                    label = label,
                                    selected = timeWindowFilter == key,
                                    accent = AdminGold,
                                    onClick = { timeWindowFilter = key }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        IconButton(onClick = {
                            val json = buildAuditExportJson(filteredActivity)
                            clipboard?.setPrimaryClip(ClipData.newPlainText("ZeroTrace Audit Log", json))
                            Toast.makeText(context, "Copied ${filteredActivity.size} audit events", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Default.Download, contentDescription = "Copy Audit JSON", tint = AdminCyan)
                        }

                        IconButton(onClick = {
                            val json = buildAuditExportJson(filteredActivity)
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "ZeroTrace Super Admin Audit Export")
                                putExtra(Intent.EXTRA_TEXT, json)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Export Audit Log"))
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share Audit Log", tint = AdminEmerald)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    if (filteredActivity.isEmpty()) {
                        AdminEmptyState(
                            title = if (activityEvents.isEmpty()) "No audit activity logged yet" else "No matching audit events",
                            subtitle = "User actions and Super Admin control actions stream here in real time."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 20.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredActivity, key = { it.id }) { event ->
                                AdminActivityCard(event = event)
                            }
                        }
                    }
                }

                3 -> {
                    SystemControlsTab(
                        config = systemConfig,
                        users = users,
                        subscriptions = subscriptions,
                        moderationStates = moderationStates,
                        reports = reports,
                        userStats = userStats,
                        onSaveConfig = { updatedConfig ->
                            scope.launch {
                                val res = app.firebaseRelay.adminUpdateSystemConfig(updatedConfig)
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "System configuration published" else "Failed: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }
            }
        }
    }

    // User Inspection, Pro Management & Moderation Sheet
    inspectedUser?.let { selectedUser ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val currentSub = subscriptions[selectedUser.uid] ?: UserSubscription(uid = selectedUser.uid)
        val currentMod = moderationStates[selectedUser.uid] ?: UserModerationState(uid = selectedUser.uid)
        val stats = userStats[selectedUser.uid] ?: UserMetadataStats()
        val userEvents = remember(activityEvents, selectedUser.uid) {
            activityEvents.filter { it.uid == selectedUser.uid }
        }

        var subNote by remember(selectedUser.uid, currentSub.note) { mutableStateOf(currentSub.note) }
        var isSuspended by remember(selectedUser.uid, currentMod.isSuspended) { mutableStateOf(currentMod.isSuspended) }
        var canSendMessages by remember(selectedUser.uid, currentMod.canSendMessages) { mutableStateOf(currentMod.canSendMessages) }
        var canMakeCalls by remember(selectedUser.uid, currentMod.canMakeCalls) { mutableStateOf(currentMod.canMakeCalls) }
        var canPostStatus by remember(selectedUser.uid, currentMod.canPostStatus) { mutableStateOf(currentMod.canPostStatus) }
        var modReason by remember(selectedUser.uid, currentMod.reason) { mutableStateOf(currentMod.reason) }
        var isSaving by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { inspectedUser = null },
            sheetState = sheetState,
            containerColor = AdminCardBg,
            contentColor = AdminTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AdminAvatarBadge(name = selectedUser.name, isOnline = selectedUser.isOnline)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedUser.name,
                            color = AdminTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (selectedUser.isOnline) "ONLINE NOW" else "Last seen: ${formatAdminTimestamp(selectedUser.lastSeen)}",
                            color = if (selectedUser.isOnline) AdminEmerald else AdminTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    SubscriptionBadgePill(currentSub)
                }

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminCardElevated,
                    border = BorderStroke(1.dp, AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AdminDetailRow("UID", selectedUser.uid, monospace = true)
                        AdminDetailRow("ZeroTrace ID", selectedUser.connectId.ifBlank { "—" })
                        AdminDetailRow("Email", selectedUser.email.ifBlank { "—" })
                        AdminDetailRow("Mobile", selectedUser.phoneNumber.ifBlank { "—" })
                        AdminDetailRow("Bio", selectedUser.statusMessage.ifBlank { "—" })
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Per-User Metadata Counts
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminCardElevated,
                    border = BorderStroke(1.dp, AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Metadata Counters (Privacy-Safe)",
                            color = AdminCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetadataMiniStat("Messages", stats.messagesSentCount.toString())
                            MetadataMiniStat("Calls", stats.callsStartedCount.toString())
                            MetadataMiniStat("Statuses", stats.statusesPostedCount.toString())
                            MetadataMiniStat("Reports", stats.reportsSubmittedCount.toString())
                        }
                        if (stats.lastActiveAt > 0L) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Last metered activity: ${formatAdminTimestamp(stats.lastActiveAt)}",
                                color = AdminTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Pro Subscription Management
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminCardElevated,
                    border = BorderStroke(1.dp, AdminAmber.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = AdminAmber, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Pro Subscription Management",
                                color = AdminAmber,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        AdminDetailRow("Plan", currentSub.plan.label)
                        AdminDetailRow("Status", currentSub.status.label)
                        AdminDetailRow("Source", currentSub.source.label)
                        AdminDetailRow(
                            "Expires",
                            if (currentSub.expiresAt > 0L) formatFullDate(currentSub.expiresAt) else "—"
                        )

                        OutlinedTextField(
                            value = subNote,
                            onValueChange = { subNote = it },
                            label = { Text("Subscription Admin Note", fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = adminTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val res = app.firebaseRelay.adminGrantOrUpdateSubscription(
                                            targetUid = selectedUser.uid,
                                            targetName = selectedUser.name,
                                            plan = SubscriptionPlan.PRO_MONTHLY,
                                            status = SubscriptionStatus.ACTIVE,
                                            durationDays = 30,
                                            note = subNote
                                        )
                                        isSaving = false
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "Granted Pro Monthly (30d)" else "Error: ${res.exceptionOrNull()?.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Grant Monthly", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val res = app.firebaseRelay.adminGrantOrUpdateSubscription(
                                            targetUid = selectedUser.uid,
                                            targetName = selectedUser.name,
                                            plan = SubscriptionPlan.PRO_YEARLY,
                                            status = SubscriptionStatus.ACTIVE,
                                            durationDays = 365,
                                            note = subNote
                                        )
                                        isSaving = false
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "Granted Pro Yearly (365d)" else "Error: ${res.exceptionOrNull()?.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminAmber, contentColor = Color(0xFF061426)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Grant Yearly", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val res = app.firebaseRelay.adminGrantOrUpdateSubscription(
                                            targetUid = selectedUser.uid,
                                            targetName = selectedUser.name,
                                            plan = SubscriptionPlan.FREE,
                                            status = SubscriptionStatus.ACTIVE,
                                            durationDays = 0,
                                            note = subNote
                                        )
                                        isSaving = false
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "Reset to Free Tier" else "Error: ${res.exceptionOrNull()?.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                border = BorderStroke(1.dp, AdminBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Set Free", color = AdminTextPrimary, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val targetPlan = if (currentSub.plan == SubscriptionPlan.FREE) {
                                            SubscriptionPlan.PRO_MONTHLY
                                        } else {
                                            currentSub.plan
                                        }
                                        val res = app.firebaseRelay.adminGrantOrUpdateSubscription(
                                            targetUid = selectedUser.uid,
                                            targetName = selectedUser.name,
                                            plan = targetPlan,
                                            status = SubscriptionStatus.REVOKED,
                                            durationDays = 0,
                                            note = subNote.ifBlank { "Revoked by Super Admin" }
                                        )
                                        isSaving = false
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "Subscription revoked" else "Error: ${res.exceptionOrNull()?.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Revoke Pro", color = AdminRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // User Moderation & Access Control
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminCardElevated,
                    border = BorderStroke(1.dp, if (isSuspended) AdminRed.copy(alpha = 0.6f) else AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Block, contentDescription = null, tint = AdminRed, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "User Moderation & Access Control",
                                color = AdminTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        AdminSwitchRow("Suspend Account (Full Lockout)", isSuspended, AdminRed) { isSuspended = it }
                        AdminSwitchRow("Allow Sending Messages", canSendMessages, AdminEmerald) { canSendMessages = it }
                        AdminSwitchRow("Allow Voice & Video Calls", canMakeCalls, AdminEmerald) { canMakeCalls = it }
                        AdminSwitchRow("Allow Posting Statuses", canPostStatus, AdminEmerald) { canPostStatus = it }

                        OutlinedTextField(
                            value = modReason,
                            onValueChange = { modReason = it },
                            label = { Text("Moderation Reason (visible if suspended)", fontSize = 12.sp) },
                            singleLine = false,
                            maxLines = 2,
                            shape = RoundedCornerShape(10.dp),
                            colors = adminTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val res = app.firebaseRelay.adminUpdateModeration(
                                            targetUid = selectedUser.uid,
                                            targetName = selectedUser.name,
                                            isSuspended = isSuspended,
                                            canSendMessages = canSendMessages,
                                            canMakeCalls = canMakeCalls,
                                            canPostStatus = canPostStatus,
                                            reason = modReason
                                        )
                                        isSaving = false
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "Moderation updated" else "Error: ${res.exceptionOrNull()?.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = Color(0xFF061426)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save Moderation", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val res = app.firebaseRelay.adminForceDisconnectUser(
                                            targetUid = selectedUser.uid,
                                            targetName = selectedUser.name,
                                            reason = modReason.ifBlank { "Session disconnected by Super Admin" }
                                        )
                                        isSaving = false
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "Force-disconnect signal sent" else "Error: ${res.exceptionOrNull()?.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminRed, contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Disconnect", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Recent Activity (${userEvents.size})",
                    color = AdminGold,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (userEvents.isEmpty()) {
                    Text(
                        text = "No recorded activity for this user yet.",
                        color = AdminTextSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        userEvents.take(15).forEach { event ->
                            AdminActivityCard(event = event)
                        }
                    }
                }
            }
        }
    }

    // Abuse Report Review Sheet
    inspectedReport?.let { report ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var adminNotes by remember(report.id, report.adminNotes) { mutableStateOf(report.adminNotes) }
        var isUpdating by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { inspectedReport = null },
            sheetState = sheetState,
            containerColor = AdminCardBg,
            contentColor = AdminTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Abuse Report Review",
                        color = AdminTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    ReportStatusBadge(report.status)
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminCardElevated,
                    border = BorderStroke(1.dp, AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AdminDetailRow("Report ID", report.id, monospace = true)
                        AdminDetailRow("Reason", report.reason)
                        AdminDetailRow("Reported", "${report.reportedName} (${report.reportedUid.take(12)})")
                        AdminDetailRow("Reporter", "${report.reporterName} (${report.reporterUid.take(12)})")
                        AdminDetailRow("Submitted", formatFullDate(report.createdAt))
                        if (report.details.isNotBlank()) {
                            AdminDetailRow("Details", report.details)
                        }
                    }
                }

                if (report.messagePreview.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AdminRed.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Reported Message Content (User-Submitted)",
                                color = AdminRed,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = report.messagePreview,
                                color = AdminTextPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = adminNotes,
                    onValueChange = { adminNotes = it },
                    label = { Text("Super Admin Review Notes", fontSize = 12.sp) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !isUpdating,
                        onClick = {
                            isUpdating = true
                            scope.launch {
                                val res = app.firebaseRelay.adminUpdateReportStatus(
                                    reportId = report.id,
                                    status = ReportStatus.UNDER_REVIEW,
                                    adminNotes = adminNotes
                                )
                                isUpdating = false
                                if (res.isSuccess) inspectedReport = null
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "Marked Under Review" else "Error: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        border = BorderStroke(1.dp, AdminAmber),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Review", color = AdminAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        enabled = !isUpdating,
                        onClick = {
                            isUpdating = true
                            scope.launch {
                                val res = app.firebaseRelay.adminUpdateReportStatus(
                                    reportId = report.id,
                                    status = ReportStatus.RESOLVED,
                                    adminNotes = adminNotes
                                )
                                isUpdating = false
                                if (res.isSuccess) inspectedReport = null
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "Report Resolved" else "Error: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = Color(0xFF061426)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Resolve", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        enabled = !isUpdating,
                        onClick = {
                            isUpdating = true
                            scope.launch {
                                val res = app.firebaseRelay.adminUpdateReportStatus(
                                    reportId = report.id,
                                    status = ReportStatus.DISMISSED,
                                    adminNotes = adminNotes
                                )
                                isUpdating = false
                                if (res.isSuccess) inspectedReport = null
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "Report Dismissed" else "Error: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        border = BorderStroke(1.dp, AdminBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Dismiss", color = AdminTextSecondary, fontSize = 12.sp)
                    }
                }

                if (report.reportedUid.isNotBlank()) {
                    HorizontalDivider(color = AdminBorder)
                    Text(
                        text = "Quick Moderation on ${report.reportedName}",
                        color = AdminTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isUpdating,
                            onClick = {
                                isUpdating = true
                                scope.launch {
                                    val existing = moderationStates[report.reportedUid] ?: UserModerationState(uid = report.reportedUid)
                                    val res = app.firebaseRelay.adminUpdateModeration(
                                        targetUid = report.reportedUid,
                                        targetName = report.reportedName,
                                        isSuspended = existing.isSuspended,
                                        canSendMessages = false,
                                        canMakeCalls = existing.canMakeCalls,
                                        canPostStatus = existing.canPostStatus,
                                        reason = "Messaging restricted following report: ${report.reason}"
                                    )
                                    isUpdating = false
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "Messaging restricted for ${report.reportedName}" else "Failed",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            border = BorderStroke(1.dp, AdminAmber.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Restrict Msg", color = AdminAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            enabled = !isUpdating,
                            onClick = {
                                isUpdating = true
                                scope.launch {
                                    val existing = moderationStates[report.reportedUid] ?: UserModerationState(uid = report.reportedUid)
                                    val res = app.firebaseRelay.adminUpdateModeration(
                                        targetUid = report.reportedUid,
                                        targetName = report.reportedName,
                                        isSuspended = true,
                                        canSendMessages = existing.canSendMessages,
                                        canMakeCalls = existing.canMakeCalls,
                                        canPostStatus = existing.canPostStatus,
                                        reason = "Suspended following abuse report: ${report.reason}"
                                    )
                                    isUpdating = false
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "Suspended ${report.reportedName}" else "Failed",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AdminRed, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Suspend User", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(
                        onClick = {
                            val match = users.firstOrNull { it.uid == report.reportedUid }
                                ?: AdminRegisteredUser(
                                    uid = report.reportedUid,
                                    name = report.reportedName,
                                    email = "",
                                    phoneNumber = "",
                                    connectId = "",
                                    statusMessage = "",
                                    avatarSeed = report.reportedUid,
                                    isOnline = false,
                                    lastSeen = 0L
                                )
                            inspectedReport = null
                            inspectedUser = match
                        }
                    ) {
                        Text("Open Full User Profile & Pro Controls", color = AdminGold, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Sign Out of Super Admin?") },
            text = { Text("You will be returned to the sign-in screen. Bootstrap remains permanently locked.") },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        app.firebaseRelay.onUserSignedOut()
                        app.authManager.signOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminRed, contentColor = Color.White)
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SystemControlsTab(
    config: SystemConfig,
    users: List<AdminRegisteredUser>,
    subscriptions: Map<String, UserSubscription>,
    moderationStates: Map<String, UserModerationState>,
    reports: List<AbuseReport>,
    userStats: Map<String, UserMetadataStats>,
    onSaveConfig: (SystemConfig) -> Unit
) {
    var maintenanceMode by remember { mutableStateOf(config.maintenanceMode) }
    var maintenanceMessage by remember { mutableStateOf(config.maintenanceMessage) }
    var announcementText by remember { mutableStateOf(config.announcementText) }
    var announcementLevel by remember { mutableStateOf(config.announcementLevel) }
    var requireProForApp by remember { mutableStateOf(config.requireProForApp) }

    LaunchedEffect(config) {
        maintenanceMode = config.maintenanceMode
        maintenanceMessage = config.maintenanceMessage
        announcementText = config.announcementText
        announcementLevel = config.announcementLevel
        requireProForApp = config.requireProForApp
    }

    val proMonthlyCount = remember(users, subscriptions) {
        users.count { val s = subscriptions[it.uid]; s?.isProActive() == true && s.plan == SubscriptionPlan.PRO_MONTHLY }
    }
    val proYearlyCount = remember(users, subscriptions) {
        users.count { val s = subscriptions[it.uid]; s?.isProActive() == true && s.plan == SubscriptionPlan.PRO_YEARLY }
    }
    val suspendedCount = remember(moderationStates) {
        moderationStates.values.count { it.isSuspended }
    }
    val totalMsgs = remember(userStats) { userStats.values.sumOf { it.messagesSentCount } }
    val totalCalls = remember(userStats) { userStats.values.sumOf { it.callsStartedCount } }
    val totalStatuses = remember(userStats) { userStats.values.sumOf { it.statusesPostedCount } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "App Access & Maintenance Controls",
                        color = AdminTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                AdminSwitchRow(
                    label = "Maintenance Mode (Lock Regular Users)",
                    checked = maintenanceMode,
                    accent = AdminRed,
                    onCheckedChange = { maintenanceMode = it }
                )

                OutlinedTextField(
                    value = maintenanceMessage,
                    onValueChange = { maintenanceMessage = it },
                    label = { Text("Maintenance Banner Message", fontSize = 12.sp) },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(color = AdminBorder)

                AdminSwitchRow(
                    label = "Require Pro (Monthly/Yearly) for App Access",
                    checked = requireProForApp,
                    accent = AdminAmber,
                    onCheckedChange = { requireProForApp = it }
                )
                Text(
                    text = "When enabled, users without an active Monthly or Yearly Pro subscription see the full-screen Pro paywall upon sign-in. When disabled, Pro gates apply to premium features (Vault, Video Calls, Disappearing Timers, Live Text, Themes).",
                    color = AdminTextSecondary,
                    fontSize = 11.5.sp
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Global Announcement Banner",
                        color = AdminTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (announcementText.isNotBlank()) {
                        TextButton(onClick = { announcementText = "" }) {
                            Text("Clear", color = AdminRed, fontSize = 12.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = announcementText,
                    onValueChange = { announcementText = it },
                    placeholder = { Text("Leave blank to hide global banner...", color = AdminTextSecondary, fontSize = 12.sp) },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnnouncementLevel.entries.forEach { level ->
                        val active = announcementLevel == level
                        val accent = when (level) {
                            AnnouncementLevel.INFO -> AdminCyan
                            AnnouncementLevel.WARNING -> AdminAmber
                            AnnouncementLevel.CRITICAL -> AdminRed
                        }
                        AdminFilterChipItem(
                            label = level.label,
                            selected = active,
                            accent = accent,
                            onClick = { announcementLevel = level }
                        )
                    }
                }
            }
        }

        Button(
            onClick = {
                onSaveConfig(
                    config.copy(
                        maintenanceMode = maintenanceMode,
                        maintenanceMessage = maintenanceMessage,
                        announcementText = announcementText,
                        announcementLevel = announcementLevel,
                        requireProForApp = requireProForApp
                    )
                )
            },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = Color(0xFF061426)),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Publish System Configuration", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Platform Telemetry Summary",
                    color = AdminGold,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                AdminDetailRow("Active Pro Monthly", proMonthlyCount.toString())
                AdminDetailRow("Active Pro Yearly", proYearlyCount.toString())
                AdminDetailRow("Suspended Accounts", suspendedCount.toString())
                AdminDetailRow("Total Abuse Reports", reports.size.toString())
                AdminDetailRow("Total Messages Relayed", totalMsgs.toString())
                AdminDetailRow("Total Calls Initiated", totalCalls.toString())
                AdminDetailRow("Total Statuses Posted", totalStatuses.toString())
                if (config.updatedAt > 0L) {
                    AdminDetailRow("Last Config Update", formatFullDate(config.updatedAt))
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun AdminMetricCard(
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
                    maxLines = 1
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
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun AdminTabPill(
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
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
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
private fun AdminFilterChipItem(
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
private fun AdminAvatarBadge(name: String, isOnline: Boolean) {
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
private fun SubscriptionBadgePill(subscription: UserSubscription?) {
    val sub = subscription ?: UserSubscription()
    val (label, color) = when {
        sub.status == SubscriptionStatus.REVOKED -> "REVOKED" to AdminRed
        sub.isProActive() && sub.plan == SubscriptionPlan.PRO_YEARLY -> "PRO YEARLY" to AdminAmber
        sub.isProActive() && sub.plan == SubscriptionPlan.PRO_MONTHLY -> "PRO MONTHLY" to AdminGold
        sub.plan != SubscriptionPlan.FREE && !sub.isProActive() -> "EXPIRED" to AdminTextSecondary
        else -> "FREE" to AdminTextSecondary
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ReportStatusBadge(status: ReportStatus) {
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
private fun AdminUserCard(
    user: AdminRegisteredUser,
    subscription: UserSubscription?,
    moderation: UserModerationState?,
    stats: UserMetadataStats?,
    activityCount: Int,
    onCopyUid: () -> Unit,
    onInspect: () -> Unit
) {
    val isSuspended = moderation?.isSuspended == true
    val isRestricted = moderation != null && (!moderation.canSendMessages || !moderation.canMakeCalls || !moderation.canPostStatus)
    val borderColor = when {
        isSuspended -> AdminRed.copy(alpha = 0.6f)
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = user.name,
                            color = AdminTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        SubscriptionBadgePill(subscription)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (user.isOnline) "ONLINE • $activityCount events"
                            else "Seen ${formatAdminTimestamp(user.lastSeen)} • $activityCount events",
                            color = if (user.isOnline) AdminEmerald else AdminTextSecondary,
                            fontSize = 11.sp
                        )
                        if (isSuspended) {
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
                        } else if (isRestricted) {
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
            if (stats != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Msgs: ${stats.messagesSentCount} • Calls: ${stats.callsStartedCount} • Statuses: ${stats.statusesPostedCount} • Reports: ${stats.reportsSubmittedCount}",
                    color = AdminCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun AdminReportCard(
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
private fun AdminActivityCard(event: AdminActivityEvent) {
    val badgeColor = when (event.action) {
        "SIGNED_IN" -> AdminEmerald
        "SIGNED_OUT", "ADMIN_DISCONNECT" -> AdminRed
        "MESSAGE_SENT" -> AdminCyan
        "CALL_STARTED" -> AdminGold
        "STATUS_POSTED" -> Color(0xFF0878F9)
        "ADMIN_SUBSCRIPTION", "SUBSCRIPTION_SYNCED" -> AdminAmber
        "ADMIN_MODERATION", "REPORT_SUBMITTED", "ADMIN_REPORT" -> AdminRed
        "ADMIN_SYSTEM" -> AdminEmerald
        "PROFILE_UPDATED" -> Color(0xFF56A9FF)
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
private fun AdminSwitchRow(
    label: String,
    checked: Boolean,
    accent: Color,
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
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent
            )
        )
    }
}

@Composable
private fun MetadataMiniStat(label: String, value: String) {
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
private fun adminTextFieldColors() = OutlinedTextFieldDefaults.colors(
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
private fun AdminDetailRow(label: String, value: String, monospace: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = AdminTextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.width(110.dp)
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
private fun AdminEmptyState(title: String, subtitle: String) {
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

private fun buildAuditExportJson(events: List<AdminActivityEvent>): String {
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

private fun formatAdminTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return "Unknown"
    val diff = System.currentTimeMillis() - timestamp
    return when {
        diff < 60_000L -> "Just now"
        diff < 3_600_000L -> "${diff / 60_000L}m ago"
        diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
        else -> SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(timestamp))
    }
}

private fun formatFullDate(timestamp: Long): String {
    if (timestamp <= 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(timestamp))
}
