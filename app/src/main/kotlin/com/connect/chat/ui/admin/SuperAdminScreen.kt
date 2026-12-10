package com.connect.chat.ui.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.FirebaseConnectionStatus
import com.connect.chat.data.local.models.AbuseReport
import com.connect.chat.data.local.models.ReportStatus
import com.connect.chat.data.local.models.SubscriptionPlan
import com.connect.chat.data.local.models.SubscriptionStatus
import com.connect.chat.data.local.models.UserMetadataStats
import com.connect.chat.data.local.models.UserModerationState
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import kotlinx.coroutines.launch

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
    val backendClient = remember(app) { SuperAdminBackendClient(app.monetizationBackendClient) }

    val users by app.firebaseRelay.adminUsers.collectAsStateWithLifecycle()
    val activityEvents by app.firebaseRelay.adminActivity.collectAsStateWithLifecycle()
    val subscriptions by app.firebaseRelay.adminSubscriptions.collectAsStateWithLifecycle()
    val moderationStates by app.firebaseRelay.adminModerationStates.collectAsStateWithLifecycle()
    val reports by app.firebaseRelay.adminReports.collectAsStateWithLifecycle()
    val userStats by app.firebaseRelay.adminUserStats.collectAsStateWithLifecycle()
    val systemConfig by app.firebaseRelay.systemConfig.collectAsStateWithLifecycle()
    val dashboardError by app.firebaseRelay.adminDashboardError.collectAsStateWithLifecycle()
    val connectionStatus by app.firebaseRelay.connectionStatus.collectAsStateWithLifecycle()

    var backendSnapshot by remember { mutableStateOf<SuperAdminBackendSnapshot?>(null) }
    var backendError by remember { mutableStateOf<String?>(null) }
    var isSyncingBackend by remember { mutableStateOf(false) }
    var isMutatingBackend by remember { mutableStateOf(false) }
    var revenueRange by remember { mutableStateOf("30d") }

    // 0=Users, 1=Monetization, 2=Subscriptions, 3=Business, 4=Ads, 5=Invites, 6=Reports, 7=Audit, 8=System
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var userFilter by remember { mutableStateOf("ALL") }
    var reportFilter by remember { mutableStateOf("OPEN_ACTIVE") }
    var activityFilter by remember { mutableStateOf("ALL") }
    var timeWindowFilter by remember { mutableStateOf("ALL") }
    var auditSubMode by remember { mutableIntStateOf(0) } // 0=Live App Activity, 1=Server Monetization Audit

    var inspectedUser by remember { mutableStateOf<AdminPlatformUser?>(null) }
    var inspectedReport by remember { mutableStateOf<AbuseReport?>(null) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    fun refreshBackend(rangeOverride: String = revenueRange) {
        scope.launch {
            isSyncingBackend = true
            val res = backendClient.fetchAllSnapshot(range = rangeOverride, relay = app.firebaseRelay)
            isSyncingBackend = false
            res.onSuccess { snap ->
                backendSnapshot = snap
                backendError = null
            }.onFailure { err ->
                backendError = err.message ?: "Backend telemetry sync unavailable"
            }
        }
    }

    LaunchedEffect(adminUid) {
        refreshBackend("30d")
    }

    val mergedUsers = remember(users, backendSnapshot, subscriptions, moderationStates, userStats) {
        AdminJsonParsers.mergeUsersWithPlatformAndRtdb(
            rtdbUsers = users,
            platformUsers = backendSnapshot?.platformControl?.users.orEmpty(),
            rtdbSubs = subscriptions,
            rtdbMods = moderationStates,
            rtdbStats = userStats
        )
    }

    val effectiveSnapshot = remember(backendSnapshot, users, subscriptions) {
        val snap = backendSnapshot
        if (snap != null && snap.cloudFunctionsAvailable) {
            snap
        } else {
            val liveFallback = AdminJsonParsers.buildFallbackSnapshotFromRtdb(
                users = users,
                subscriptions = subscriptions,
                invitesRaw = emptyList()
            )
            if (snap == null) {
                liveFallback
            } else {
                snap.copy(
                    kpis = liveFallback.kpis.copy(
                        settlementStatusNote = snap.kpis.settlementStatusNote.ifBlank { liveFallback.kpis.settlementStatusNote }
                    )
                )
            }
        }
    }

    val effectiveReports = remember(reports, backendSnapshot) {
        if (reports.isNotEmpty()) reports else backendSnapshot?.platformControl?.reports.orEmpty()
    }

    val effectiveActivity = remember(activityEvents, backendSnapshot) {
        if (activityEvents.isNotEmpty()) activityEvents else backendSnapshot?.platformControl?.activity.orEmpty()
    }

    val effectiveSystemConfig = remember(systemConfig, backendSnapshot) {
        val backendCfg = backendSnapshot?.platformControl?.systemConfig
        if (systemConfig.updatedAt >= (backendCfg?.updatedAt ?: 0L)) systemConfig else backendCfg!!
    }

    val onlineCount = remember(mergedUsers) { mergedUsers.count { it.isOnline } }
    val paidUsersCount = remember(mergedUsers) { mergedUsers.count { it.isPaidActive } }
    val suspendedCount = remember(mergedUsers) { mergedUsers.count { it.isSuspended } }
    val openReportsCount = remember(effectiveReports) {
        effectiveReports.count { it.status == ReportStatus.OPEN || it.status == ReportStatus.UNDER_REVIEW }
    }
    val activeInvitesCount = effectiveSnapshot.platformControl.inviteSummary.active
    val mrrValue = effectiveSnapshot.kpis.estimatedMrrInr

    val filteredUsers = remember(mergedUsers, searchQuery, userFilter) {
        AdminJsonParsers.filterAdminUsers(mergedUsers, searchQuery, userFilter)
    }

    val filteredReports = remember(effectiveReports, searchQuery, reportFilter) {
        val q = searchQuery.trim().lowercase()
        effectiveReports.filter { report ->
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

    val filteredActivity = remember(effectiveActivity, searchQuery, activityFilter, timeWindowFilter) {
        val q = searchQuery.trim().lowercase()
        val now = System.currentTimeMillis()
        val minTs = when (timeWindowFilter) {
            "1H" -> now - 3_600_000L
            "24H" -> now - 86_400_000L
            "7D" -> now - 7L * 86_400_000L
            else -> 0L
        }
        effectiveActivity.filter { event ->
            val matchesTime = event.timestamp >= minTs
            val matchesFilter = when (activityFilter) {
                "AUTH" -> event.action in setOf("SIGNED_IN", "SIGNED_OUT")
                "MSG" -> event.action == "MESSAGE_SENT"
                "CALL" -> event.action == "CALL_STARTED"
                "STATUS" -> event.action == "STATUS_POSTED"
                "INVITE" -> event.action in setOf("INVITE_CREATED", "INVITE_ACCEPTED", "ADMIN_REVOKE_INVITE")
                "MOD" -> event.action in setOf("ADMIN_MODERATION", "ADMIN_DISCONNECT")
                "PRO" -> event.action in setOf("ADMIN_SUBSCRIPTION", "SUBSCRIPTION_SYNCED", "GRANT_PROMOTIONAL_ACCESS")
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

    val filteredServerAudit = remember(backendSnapshot, searchQuery) {
        val logs = backendSnapshot?.auditLogs.orEmpty()
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) logs else logs.filter {
            it.action.lowercase().contains(q) ||
                it.actorUid.lowercase().contains(q) ||
                it.targetId.lowercase().contains(q) ||
                it.detailsSummary.lowercase().contains(q)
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
                Column {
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
                            val statusLabel = when {
                                connectionStatus == FirebaseConnectionStatus.CONNECTED && backendSnapshot?.cloudFunctionsAvailable == false -> "RTDB Live Mode"
                                connectionStatus == FirebaseConnectionStatus.CONNECTED -> "Live + Cloud Sync"
                                connectionStatus == FirebaseConnectionStatus.CONNECTING -> "Connecting..."
                                connectionStatus == FirebaseConnectionStatus.OFFLINE_STANDBY -> "Offline Standby"
                                else -> "Disconnected"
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
                            refreshBackend()
                            Toast.makeText(context, "Syncing platform telemetry...", Toast.LENGTH_SHORT).show()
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
                    if (isSyncingBackend || isMutatingBackend) {
                        LinearProgressIndicator(
                            color = AdminCyan,
                            trackColor = AdminBgTop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                        )
                    }
                }
            }

            val combinedError = dashboardError ?: backendError
            if (!combinedError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminRed.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = combinedError,
                        color = AdminRed,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else if (backendSnapshot?.cloudFunctionsAvailable == false) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminCyan.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, AdminCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "RTDB Live Mode • Cloud Functions not deployed on connect-cd680 yet. Users, Pro grants, Moderation, Reports, Invites, Live Activity & System Config are active.",
                        color = AdminCyan,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            SuperAdminKillSwitchBar(
                isAppDisabled = effectiveSystemConfig.maintenanceMode,
                isBusy = isMutatingBackend,
                disabledMessage = effectiveSystemConfig.maintenanceMessage,
                updatedAt = effectiveSystemConfig.updatedAt,
                onToggleAppDisabled = { disableApp ->
                    val updatedConfig = effectiveSystemConfig.withGlobalAppDisabled(disable = disableApp)
                    scope.launch {
                        isMutatingBackend = true
                        val rtdbRes = app.firebaseRelay.adminUpdateSystemConfig(updatedConfig)
                        val fnRes = backendClient.updateSystemConfig(updatedConfig)
                        isMutatingBackend = false
                        val ok = rtdbRes.isSuccess || fnRes.isSuccess
                        Toast.makeText(
                            context,
                            when {
                                ok && disableApp -> "App disabled for all users"
                                ok -> "App re-enabled for all users"
                                else -> "Failed: ${rtdbRes.exceptionOrNull()?.message ?: fnRes.exceptionOrNull()?.message}"
                            },
                            Toast.LENGTH_SHORT
                        ).show()
                        if (ok) refreshBackend()
                    }
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Unified 6-KPI Strip (2 compact rows of 3)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminMetricCard(
                    title = "Users ($onlineCount on)",
                    value = mergedUsers.size.toString(),
                    icon = Icons.Default.Group,
                    accent = AdminGold,
                    modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                    title = "Paid Subs",
                    value = paidUsersCount.toString(),
                    icon = Icons.Default.WorkspacePremium,
                    accent = AdminAmber,
                    modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                    title = "Est. MRR",
                    value = formatInr(mrrValue),
                    icon = Icons.Default.Payments,
                    accent = AdminEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminMetricCard(
                    title = "Open Reports",
                    value = openReportsCount.toString(),
                    icon = Icons.Default.Flag,
                    accent = if (openReportsCount > 0) AdminRed else AdminCyan,
                    modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                    title = "Active Invites",
                    value = activeInvitesCount.toString(),
                    icon = Icons.Default.Link,
                    accent = AdminCyan,
                    modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                    title = "Online / Susp",
                    value = "$onlineCount / $suspendedCount",
                    icon = Icons.Default.VerifiedUser,
                    accent = AdminEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Horizontally Scrollable 11-Tab Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AdminTabPill("Users", selectedTab == 0, AdminGold, { selectedTab = 0 })
                AdminTabPill("Bots & Admins", selectedTab == 10, AdminCyan, { selectedTab = 10 })
                AdminTabPill(
                    label = "Features (${effectiveSystemConfig.enabledFeatureCount()}/${effectiveSystemConfig.totalFeatureCount()})",
                    selected = selectedTab == 9,
                    accent = AdminCyan,
                    onClick = { selectedTab = 9 }
                )
                AdminTabPill("Monetization", selectedTab == 1, AdminAmber, { selectedTab = 1 })
                AdminTabPill("Subscriptions", selectedTab == 2, AdminEmerald, { selectedTab = 2 })
                AdminTabPill("Business", selectedTab == 3, AdminEmerald, { selectedTab = 3 })
                AdminTabPill("Ads", selectedTab == 4, AdminCyan, { selectedTab = 4 })
                AdminTabPill("Invites", selectedTab == 5, AdminGold, { selectedTab = 5 })
                AdminTabPill(
                    label = if (openReportsCount > 0) "Reports ($openReportsCount)" else "Reports",
                    selected = selectedTab == 6,
                    accent = AdminRed,
                    onClick = { selectedTab = 6 }
                )
                AdminTabPill("Audit", selectedTab == 7, AdminCyan, { selectedTab = 7 })
                AdminTabPill("System", selectedTab == 8, AdminEmerald, { selectedTab = 8 })
            }

            if (selectedTab in setOf(0, 5, 6, 7)) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = when (selectedTab) {
                                0 -> "Search users by name, email, phone, handle, UID..."
                                5 -> "Search invites by ID, inviter, UID, method..."
                                6 -> "Search reports by user, reason, or details..."
                                else -> "Search audit logs by user, action, target..."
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
                            "ALL" to "All (${mergedUsers.size})",
                            "ONLINE" to "Online ($onlineCount)",
                            "FREE" to "Free",
                            "PLUS" to "Plus",
                            "PRO" to "Pro",
                            "BUSINESS" to "Business",
                            "SUSPENDED" to "Suspended ($suspendedCount)",
                            "RESTRICTED" to "Restricted"
                        )
                        userChips.forEach { (key, label) ->
                            AdminFilterChipItem(
                                label = label,
                                selected = userFilter == key,
                                accent = when (key) {
                                    "PRO", "PLUS" -> AdminAmber
                                    "BUSINESS" -> AdminEmerald
                                    "SUSPENDED" -> AdminRed
                                    else -> AdminGold
                                },
                                onClick = { userFilter = key }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    if (filteredUsers.isEmpty()) {
                        AdminEmptyState(
                            title = if (mergedUsers.isEmpty()) "No registered users found yet" else "No users match this filter",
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
                                    activityCount = effectiveActivity.count { it.uid == user.uid },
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
                    MonetizationAndPromosTab(
                        snapshot = effectiveSnapshot,
                        selectedRange = revenueRange,
                        isBusy = isMutatingBackend,
                        onChangeRange = { nextRange ->
                            revenueRange = nextRange
                            refreshBackend(nextRange)
                        },
                        onGrantPromo = { targetUid, tier, days, reason ->
                            scope.launch {
                                isMutatingBackend = true
                                val res = backendClient.grantPromotionalAccess(targetUid, tier, days, reason)
                                if (res.isSuccess) {
                                    if (tier == "PRO") {
                                        val targetName = mergedUsers.firstOrNull { it.uid == targetUid }?.name ?: "ZeroTrace User"
                                        app.firebaseRelay.adminGrantOrUpdateSubscription(
                                            targetUid = targetUid,
                                            targetName = targetName,
                                            plan = if (days >= 365) SubscriptionPlan.PRO_YEARLY else SubscriptionPlan.PRO_MONTHLY,
                                            status = SubscriptionStatus.ACTIVE,
                                            durationDays = days,
                                            note = reason
                                        )
                                    }
                                    isMutatingBackend = false
                                    Toast.makeText(context, "Granted $tier access", Toast.LENGTH_SHORT).show()
                                    refreshBackend()
                                } else if (res.exceptionOrNull().isNotFound404() && tier == "PRO") {
                                    val targetName = mergedUsers.firstOrNull { it.uid == targetUid }?.name ?: "ZeroTrace User"
                                    val rtdbRes = app.firebaseRelay.adminGrantOrUpdateSubscription(
                                        targetUid = targetUid,
                                        targetName = targetName,
                                        plan = if (days >= 365) SubscriptionPlan.PRO_YEARLY else SubscriptionPlan.PRO_MONTHLY,
                                        status = SubscriptionStatus.ACTIVE,
                                        durationDays = days,
                                        note = reason
                                    )
                                    isMutatingBackend = false
                                    Toast.makeText(
                                        context,
                                        if (rtdbRes.isSuccess) "Granted PRO access via RTDB" else "Error: ${rtdbRes.exceptionOrNull()?.message}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    if (rtdbRes.isSuccess) refreshBackend()
                                } else {
                                    isMutatingBackend = false
                                    val msg = if (res.exceptionOrNull().isNotFound404()) {
                                        "Cloud Functions not deployed on connect-cd680 (use PRO for RTDB mode)"
                                    } else {
                                        "Error: ${res.exceptionOrNull()?.message}"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onRevokePromo = { grantId, reason ->
                            scope.launch {
                                isMutatingBackend = true
                                val res = backendClient.revokePromotionalAccess(grantId = grantId, reason = reason)
                                isMutatingBackend = false
                                val msg = when {
                                    res.isSuccess -> "Promotional grant revoked"
                                    res.exceptionOrNull().isNotFound404() -> "Requires Cloud Functions deployed on connect-cd680"
                                    else -> "Error: ${res.exceptionOrNull()?.message}"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                if (res.isSuccess) refreshBackend()
                            }
                        }
                    )
                }

                2 -> {
                    SubscriptionsMenuControlTab(
                        config = effectiveSystemConfig,
                        users = mergedUsers,
                        isBusy = isMutatingBackend,
                        onSaveSubscriptionsMenuEnabled = { enabled ->
                            scope.launch {
                                isMutatingBackend = true
                                val updatedConfig = effectiveSystemConfig.copy(subscriptionsMenuEnabled = enabled)
                                val rtdbRes = app.firebaseRelay.adminUpdateSystemConfig(updatedConfig)
                                val fnRes = backendClient.updateSystemConfig(updatedConfig)
                                isMutatingBackend = false
                                val ok = rtdbRes.isSuccess || fnRes.isSuccess
                                Toast.makeText(
                                    context,
                                    if (ok) {
                                        if (enabled) "Subscriptions menu enabled in app" else "Subscriptions menu disabled in app"
                                    } else {
                                        "Failed: ${rtdbRes.exceptionOrNull()?.message ?: fnRes.exceptionOrNull()?.message}"
                                    },
                                    Toast.LENGTH_SHORT
                                ).show()
                                if (ok) refreshBackend()
                            }
                        }
                    )
                }

                3 -> {
                    BusinessWorkspacesTab(
                        businesses = effectiveSnapshot.businesses,
                        cloudFunctionsAvailable = effectiveSnapshot.cloudFunctionsAvailable,
                        isBusy = isMutatingBackend,
                        onCreateBusiness = { ownerUid, name, category, description, supportEmail, isPublic, seatLimit ->
                            scope.launch {
                                isMutatingBackend = true
                                val res = backendClient.createBusinessAccount(
                                    ownerUid = ownerUid,
                                    name = name,
                                    category = category,
                                    description = description,
                                    supportEmail = supportEmail,
                                    isPublic = isPublic,
                                    seatLimit = seatLimit
                                )
                                isMutatingBackend = false
                                val msg = when {
                                    res.isSuccess -> "Business workspace created"
                                    res.exceptionOrNull().isNotFound404() -> "Deploy Cloud Functions on connect-cd680 to provision Business Workspaces"
                                    else -> "Error: ${res.exceptionOrNull()?.message}"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                if (res.isSuccess) refreshBackend()
                            }
                        },
                        onRemoveMember = { businessId, memberUid ->
                            scope.launch {
                                isMutatingBackend = true
                                val res = backendClient.removeBusinessMember(businessId, memberUid)
                                isMutatingBackend = false
                                val msg = when {
                                    res.isSuccess -> "Member removed & entitlements updated"
                                    res.exceptionOrNull().isNotFound404() -> "Deploy Cloud Functions on connect-cd680 to manage Business seats"
                                    else -> "Error: ${res.exceptionOrNull()?.message}"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                if (res.isSuccess) refreshBackend()
                            }
                        }
                    )
                }

                4 -> {
                    AdMobControlsTab(
                        adConfig = effectiveSnapshot.adConfig,
                        cloudFunctionsAvailable = effectiveSnapshot.cloudFunctionsAvailable,
                        isBusy = isMutatingBackend,
                        onSaveAdConfig = { nextCfg ->
                            scope.launch {
                                isMutatingBackend = true
                                val res = backendClient.updateAdConfiguration(nextCfg)
                                isMutatingBackend = false
                                val msg = when {
                                    res.isSuccess -> "AdMob configuration published"
                                    res.exceptionOrNull().isNotFound404() -> "Deploy Cloud Functions on connect-cd680 to publish AdMob configuration"
                                    else -> "Error: ${res.exceptionOrNull()?.message}"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                if (res.isSuccess) refreshBackend()
                            }
                        }
                    )
                }

                5 -> {
                    InvitesGrowthTab(
                        invites = effectiveSnapshot.platformControl.invites,
                        summary = effectiveSnapshot.platformControl.inviteSummary,
                        searchQuery = searchQuery,
                        isBusy = isMutatingBackend,
                        onRevokeInvite = { tokenHash, reason ->
                            scope.launch {
                                isMutatingBackend = true
                                val fnRes = backendClient.revokeInviteToken(tokenHash, reason)
                                val finalRes = if (fnRes.isSuccess) {
                                    Result.success(Unit)
                                } else if (fnRes.exceptionOrNull().isNotFound404()) {
                                    app.firebaseRelay.adminRevokeInviteToken(tokenHash, reason)
                                } else {
                                    Result.failure(fnRes.exceptionOrNull() ?: IllegalStateException("Failed to revoke invite"))
                                }
                                isMutatingBackend = false
                                Toast.makeText(
                                    context,
                                    if (finalRes.isSuccess) "Invite token revoked" else "Error: ${finalRes.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                if (finalRes.isSuccess) refreshBackend()
                            }
                        }
                    )
                }

                6 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val repChips = listOf(
                            "OPEN_ACTIVE" to "Needs Review ($openReportsCount)",
                            "ALL" to "All (${effectiveReports.size})",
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
                            title = if (effectiveReports.isEmpty()) "No user abuse reports submitted" else "No reports match this filter",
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

                7 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AdminTabPill(
                            label = "Live Activity (${filteredActivity.size})",
                            selected = auditSubMode == 0,
                            accent = AdminCyan,
                            onClick = { auditSubMode = 0 },
                            modifier = Modifier.weight(1f)
                        )
                        AdminTabPill(
                            label = "Server Audit (${filteredServerAudit.size})",
                            selected = auditSubMode == 1,
                            accent = AdminGold,
                            onClick = { auditSubMode = 1 },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    if (auditSubMode == 0) {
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
                                "INVITE" to "Invites",
                                "PRO" to "Monetization",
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
                                title = if (effectiveActivity.isEmpty()) "No audit activity logged yet" else "No matching audit events",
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
                    } else {
                        if (filteredServerAudit.isEmpty()) {
                            AdminEmptyState(
                                title = "No server monetization audit entries yet",
                                subtitle = "Promotional grants, AdMob updates, RBAC changes, and invite revocations are recorded here."
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 20.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(filteredServerAudit, key = { it.logId }) { item ->
                                    AdminServerAuditCard(item = item)
                                }
                            }
                        }
                    }
                }

                8 -> {
                    SystemControlsTab(
                        config = effectiveSystemConfig,
                        users = mergedUsers,
                        reports = effectiveReports,
                        userStats = userStats,
                        kpis = effectiveSnapshot.kpis,
                        isBusy = isMutatingBackend,
                        onSaveConfig = { updatedConfig ->
                            scope.launch {
                                isMutatingBackend = true
                                val rtdbRes = app.firebaseRelay.adminUpdateSystemConfig(updatedConfig)
                                val fnRes = backendClient.updateSystemConfig(updatedConfig)
                                isMutatingBackend = false
                                val ok = rtdbRes.isSuccess || fnRes.isSuccess
                                Toast.makeText(
                                    context,
                                    if (ok) "System configuration published" else "Failed: ${rtdbRes.exceptionOrNull()?.message ?: fnRes.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                if (ok) refreshBackend()
                            }
                        },
                        onSetAdminRole = { targetUid, role ->
                            scope.launch {
                                isMutatingBackend = true
                                val res = backendClient.setAdminRole(targetUid, role)
                                isMutatingBackend = false
                                val msg = when {
                                    res.isSuccess -> "Updated RBAC role ($role) for $targetUid"
                                    res.exceptionOrNull().isNotFound404() -> "Deploy Cloud Functions on connect-cd680 to assign RBAC custom claims"
                                    else -> "Error: ${res.exceptionOrNull()?.message}"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                if (res.isSuccess) refreshBackend()
                            }
                        }
                    )
                }

                9 -> {
                    FeatureControlsTab(
                        config = effectiveSystemConfig,
                        isBusy = isMutatingBackend,
                        onToggleFeature = { feature, enabled ->
                            val updatedConfig = effectiveSystemConfig.withFeatureEnabled(feature, enabled)
                            scope.launch {
                                isMutatingBackend = true
                                val rtdbRes = app.firebaseRelay.adminUpdateSystemConfig(updatedConfig)
                                val fnRes = backendClient.updateSystemConfig(updatedConfig)
                                isMutatingBackend = false
                                val ok = rtdbRes.isSuccess || fnRes.isSuccess
                                Toast.makeText(
                                    context,
                                    if (ok) {
                                        "${feature.title} ${if (enabled) "enabled" else "disabled"}"
                                    } else {
                                        "Failed: ${rtdbRes.exceptionOrNull()?.message ?: fnRes.exceptionOrNull()?.message}"
                                    },
                                    Toast.LENGTH_SHORT
                                ).show()
                                if (ok) refreshBackend()
                            }
                        },
                        onEnableAllFeatures = {
                            val updatedConfig = effectiveSystemConfig.withAllFeaturesEnabled()
                            scope.launch {
                                isMutatingBackend = true
                                val rtdbRes = app.firebaseRelay.adminUpdateSystemConfig(updatedConfig)
                                val fnRes = backendClient.updateSystemConfig(updatedConfig)
                                isMutatingBackend = false
                                val ok = rtdbRes.isSuccess || fnRes.isSuccess
                                Toast.makeText(
                                    context,
                                    if (ok) "All features enabled" else "Failed: ${rtdbRes.exceptionOrNull()?.message ?: fnRes.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                if (ok) refreshBackend()
                            }
                        }
                    )
                }

                10 -> {
                    SuperAdminBotsTab(knownUsers = mergedUsers)
                }
            }
        }
    }

    // User Inspection, Verified Entitlements & Moderation Bottom Sheet
    inspectedUser?.let { selectedUser ->
        val liveUser = mergedUsers.firstOrNull { it.uid == selectedUser.uid } ?: selectedUser
        val currentMod = moderationStates[liveUser.uid]
        val stats = userStats[liveUser.uid] ?: UserMetadataStats(
            messagesSentCount = liveUser.messagesSentCount,
            callsStartedCount = liveUser.callsStartedCount,
            statusesPostedCount = liveUser.statusesPostedCount,
            reportsSubmittedCount = liveUser.reportsSubmittedCount,
            lastActiveAt = liveUser.lastActiveAt
        )
        val userEvents = remember(effectiveActivity, liveUser.uid) {
            effectiveActivity.filter { it.uid == liveUser.uid }
        }

        var grantDurationDays by remember(liveUser.uid) { mutableIntStateOf(30) }
        var grantReason by remember(liveUser.uid) { mutableStateOf("Super Admin Grant") }
        var isSuspended by remember(liveUser.uid, liveUser.isSuspended) { mutableStateOf(currentMod?.isSuspended ?: liveUser.isSuspended) }
        var canSendMessages by remember(liveUser.uid, liveUser.canSendMessages) { mutableStateOf(currentMod?.canSendMessages ?: liveUser.canSendMessages) }
        var canMakeCalls by remember(liveUser.uid, liveUser.canMakeCalls) { mutableStateOf(currentMod?.canMakeCalls ?: liveUser.canMakeCalls) }
        var canPostStatus by remember(liveUser.uid, liveUser.canPostStatus) { mutableStateOf(currentMod?.canPostStatus ?: liveUser.canPostStatus) }
        var modReason by remember(liveUser.uid, liveUser.moderationReason) { mutableStateOf(currentMod?.reason ?: liveUser.moderationReason) }
        var isSaving by remember { mutableStateOf(false) }

        ZeroTraceModalBottomSheet(
            onDismissRequest = { inspectedUser = null },
            containerColor = AdminCardBg,
            contentColor = AdminTextPrimary
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AdminAvatarBadge(name = liveUser.name, isOnline = liveUser.isOnline)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = liveUser.name,
                            color = AdminTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (liveUser.isOnline) "ONLINE NOW" else "Last seen: ${formatAdminTimestamp(liveUser.lastSeen)}",
                            color = if (liveUser.isOnline) AdminEmerald else AdminTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    TierBadgePill(tier = liveUser.tier, status = liveUser.status, source = liveUser.source)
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
                        AdminDetailRow("UID", liveUser.uid, monospace = true)
                        AdminDetailRow("ZeroTrace ID", liveUser.connectId.ifBlank { liveUser.username.ifBlank { "—" } })
                        AdminDetailRow("Email", liveUser.email.ifBlank { "—" })
                        AdminDetailRow("Mobile", liveUser.phoneNumber.ifBlank { "—" })
                        AdminDetailRow("Bio", liveUser.statusMessage.ifBlank { "—" })
                        if (liveUser.businessId.isNotBlank()) {
                            AdminDetailRow("Business", "${liveUser.businessId} (${liveUser.businessRole})")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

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

                // Verified Entitlement & Promotional Tier Management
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
                                text = "Verified Subscription & Promo Access",
                                color = AdminAmber,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        AdminDetailRow("Tier / Status", "${liveUser.tier} (${liveUser.status})")
                        AdminDetailRow("Source", liveUser.source)
                        AdminDetailRow("Ad-Free", if (liveUser.adFree) "Yes" else "No")
                        AdminDetailRow("Expires", if (liveUser.expiresAt > 0L) formatFullDate(liveUser.expiresAt) else "—")

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(30 to "30d", 90 to "90d", 365 to "365d", 0 to "Unlimited").forEach { (days, lbl) ->
                                AdminFilterChipItem(lbl, grantDurationDays == days, AdminGold) {
                                    grantDurationDays = days
                                }
                            }
                        }

                        OutlinedTextField(
                            value = grantReason,
                            onValueChange = { grantReason = it },
                            label = { Text("Promo / Audit Note", fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = adminTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val res = backendClient.grantPromotionalAccess(
                                            targetUid = liveUser.uid,
                                            tier = "PLUS",
                                            durationDays = grantDurationDays,
                                            reason = grantReason
                                        )
                                        isSaving = false
                                        val msg = when {
                                            res.isSuccess -> "Granted PLUS (${if (grantDurationDays == 0) "Unlimited" else "${grantDurationDays}d"})"
                                            res.exceptionOrNull().isNotFound404() -> "Cloud Functions not deployed on connect-cd680 (use Grant Pro for RTDB mode)"
                                            else -> "Error: ${res.exceptionOrNull()?.message}"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        if (res.isSuccess) refreshBackend()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Grant Plus", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val fnRes = backendClient.grantPromotionalAccess(
                                            targetUid = liveUser.uid,
                                            tier = "PRO",
                                            durationDays = grantDurationDays,
                                            reason = grantReason
                                        )
                                        val rtdbRes = app.firebaseRelay.adminGrantOrUpdateSubscription(
                                            targetUid = liveUser.uid,
                                            targetName = liveUser.name,
                                            plan = if (grantDurationDays >= 365) SubscriptionPlan.PRO_YEARLY else SubscriptionPlan.PRO_MONTHLY,
                                            status = SubscriptionStatus.ACTIVE,
                                            durationDays = grantDurationDays,
                                            note = grantReason
                                        )
                                        isSaving = false
                                        val durationLabel = if (grantDurationDays == 0) "Unlimited" else "${grantDurationDays}d"
                                        val msg = when {
                                            fnRes.isSuccess -> "Granted PRO ($durationLabel)"
                                            rtdbRes.isSuccess && fnRes.exceptionOrNull().isNotFound404() -> "Granted PRO ($durationLabel) via RTDB"
                                            rtdbRes.isSuccess -> "Synced RTDB (${fnRes.exceptionOrNull()?.message})"
                                            else -> "Error: ${rtdbRes.exceptionOrNull()?.message}"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        refreshBackend()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminAmber, contentColor = AdminBgTop),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Grant Pro", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val res = backendClient.grantPromotionalAccess(
                                            targetUid = liveUser.uid,
                                            tier = "BUSINESS",
                                            durationDays = grantDurationDays,
                                            reason = grantReason
                                        )
                                        isSaving = false
                                        val msg = when {
                                            res.isSuccess -> "Granted BUSINESS"
                                            res.exceptionOrNull().isNotFound404() -> "Cloud Functions not deployed on connect-cd680 (use Grant Pro for RTDB mode)"
                                            else -> "Error: ${res.exceptionOrNull()?.message}"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        if (res.isSuccess) refreshBackend()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBgTop),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Grant Business", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val fnRes = backendClient.revokePromotionalAccess(
                                            targetUid = liveUser.uid,
                                            reason = grantReason.ifBlank { "Revoked by Super Admin" }
                                        )
                                        val rtdbRes = app.firebaseRelay.adminGrantOrUpdateSubscription(
                                            targetUid = liveUser.uid,
                                            targetName = liveUser.name,
                                            plan = SubscriptionPlan.FREE,
                                            status = SubscriptionStatus.ACTIVE,
                                            durationDays = 0,
                                            note = grantReason
                                        )
                                        isSaving = false
                                        val msg = when {
                                            fnRes.isSuccess -> "Promotional grants revoked / reset to Free"
                                            rtdbRes.isSuccess && fnRes.exceptionOrNull().isNotFound404() -> "Reset to Free via RTDB"
                                            rtdbRes.isSuccess -> "Reset RTDB (${fnRes.exceptionOrNull()?.message})"
                                            else -> "Error: ${rtdbRes.exceptionOrNull()?.message}"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        refreshBackend()
                                    }
                                },
                                border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Revoke Promo", color = AdminRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                        val rtdbRes = app.firebaseRelay.adminUpdateModeration(
                                            targetUid = liveUser.uid,
                                            targetName = liveUser.name,
                                            isSuspended = isSuspended,
                                            canSendMessages = canSendMessages,
                                            canMakeCalls = canMakeCalls,
                                            canPostStatus = canPostStatus,
                                            reason = modReason
                                        )
                                        backendClient.updateUserModeration(
                                            targetUid = liveUser.uid,
                                            targetName = liveUser.name,
                                            isSuspended = isSuspended,
                                            canSendMessages = canSendMessages,
                                            canMakeCalls = canMakeCalls,
                                            canPostStatus = canPostStatus,
                                            forceDisconnect = false,
                                            reason = modReason
                                        )
                                        isSaving = false
                                        Toast.makeText(
                                            context,
                                            if (rtdbRes.isSuccess) "Moderation updated" else "Error: ${rtdbRes.exceptionOrNull()?.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        refreshBackend()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBgTop),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save Moderation", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        val finalReason = modReason.ifBlank { "Session disconnected by Super Admin" }
                                        val rtdbRes = app.firebaseRelay.adminForceDisconnectUser(
                                            targetUid = liveUser.uid,
                                            targetName = liveUser.name,
                                            reason = finalReason
                                        )
                                        backendClient.updateUserModeration(
                                            targetUid = liveUser.uid,
                                            targetName = liveUser.name,
                                            isSuspended = isSuspended,
                                            canSendMessages = canSendMessages,
                                            canMakeCalls = canMakeCalls,
                                            canPostStatus = canPostStatus,
                                            forceDisconnect = true,
                                            reason = finalReason
                                        )
                                        isSaving = false
                                        Toast.makeText(
                                            context,
                                            if (rtdbRes.isSuccess) "Force-disconnect signal sent" else "Error: ${rtdbRes.exceptionOrNull()?.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        refreshBackend()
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
        var adminNotes by remember(report.id, report.adminNotes) { mutableStateOf(report.adminNotes) }
        var isUpdating by remember { mutableStateOf(false) }

        ZeroTraceModalBottomSheet(
            onDismissRequest = { inspectedReport = null },
            containerColor = AdminCardBg,
            contentColor = AdminTextPrimary
        ) { _ ->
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
                                backendClient.updateAbuseReport(report.id, ReportStatus.UNDER_REVIEW.name, adminNotes)
                                isUpdating = false
                                if (res.isSuccess) inspectedReport = null
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "Marked Under Review" else "Error: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                refreshBackend()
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
                                backendClient.updateAbuseReport(report.id, ReportStatus.RESOLVED.name, adminNotes)
                                isUpdating = false
                                if (res.isSuccess) inspectedReport = null
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "Report Resolved" else "Error: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                refreshBackend()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBgTop),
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
                                backendClient.updateAbuseReport(report.id, ReportStatus.DISMISSED.name, adminNotes)
                                isUpdating = false
                                if (res.isSuccess) inspectedReport = null
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "Report Dismissed" else "Error: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                refreshBackend()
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
                                    val reason = "Messaging restricted following report: ${report.reason}"
                                    val res = app.firebaseRelay.adminUpdateModeration(
                                        targetUid = report.reportedUid,
                                        targetName = report.reportedName,
                                        isSuspended = existing.isSuspended,
                                        canSendMessages = false,
                                        canMakeCalls = existing.canMakeCalls,
                                        canPostStatus = existing.canPostStatus,
                                        reason = reason
                                    )
                                    backendClient.updateUserModeration(
                                        targetUid = report.reportedUid,
                                        targetName = report.reportedName,
                                        isSuspended = existing.isSuspended,
                                        canSendMessages = false,
                                        canMakeCalls = existing.canMakeCalls,
                                        canPostStatus = existing.canPostStatus,
                                        forceDisconnect = false,
                                        reason = reason
                                    )
                                    isUpdating = false
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "Messaging restricted for ${report.reportedName}" else "Failed",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    refreshBackend()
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
                                    val reason = "Suspended following abuse report: ${report.reason}"
                                    val res = app.firebaseRelay.adminUpdateModeration(
                                        targetUid = report.reportedUid,
                                        targetName = report.reportedName,
                                        isSuspended = true,
                                        canSendMessages = existing.canSendMessages,
                                        canMakeCalls = existing.canMakeCalls,
                                        canPostStatus = existing.canPostStatus,
                                        reason = reason
                                    )
                                    backendClient.updateUserModeration(
                                        targetUid = report.reportedUid,
                                        targetName = report.reportedName,
                                        isSuspended = true,
                                        canSendMessages = existing.canSendMessages,
                                        canMakeCalls = existing.canMakeCalls,
                                        canPostStatus = existing.canPostStatus,
                                        forceDisconnect = true,
                                        reason = reason
                                    )
                                    isUpdating = false
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "Suspended ${report.reportedName}" else "Failed",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    refreshBackend()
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
                            val match = mergedUsers.firstOrNull { it.uid == report.reportedUid }
                                ?: AdminPlatformUser(
                                    uid = report.reportedUid,
                                    name = report.reportedName
                                )
                            inspectedReport = null
                            inspectedUser = match
                        }
                    ) {
                        Text("Open Full User Profile & Monetization Controls", color = AdminGold, fontSize = 12.sp)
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
