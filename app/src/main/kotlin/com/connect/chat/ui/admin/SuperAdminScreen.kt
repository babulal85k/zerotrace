package com.connect.chat.ui.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AdminBgTop = Color(0xFF060A11)
private val AdminBgBottom = Color(0xFF0B1220)
private val AdminCardBg = Color(0xFF101929)
private val AdminCardElevated = Color(0xFF152236)
private val AdminBorder = Color(0xFF22324B)
private val AdminGold = Color(0xFFF5B942)
private val AdminEmerald = Color(0xFF22E58A)
private val AdminCyan = Color(0xFF38BDF8)
private val AdminRed = Color(0xFFFF5A5F)
private val AdminTextPrimary = Color(0xFFF1F5F9)
private val AdminTextSecondary = Color(0xFF94A3B8)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminScreen(
    adminEmail: String,
    adminName: String,
    adminUid: String
) {
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val app = ConnectApp.instance

    val users by app.firebaseRelay.adminUsers.collectAsStateWithLifecycle()
    val activityEvents by app.firebaseRelay.adminActivity.collectAsStateWithLifecycle()
    val dashboardError by app.firebaseRelay.adminDashboardError.collectAsStateWithLifecycle()
    val connectionStatus by app.firebaseRelay.connectionStatus.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Users, 1 = Activity
    var searchQuery by remember { mutableStateOf("") }
    var activityFilter by remember { mutableStateOf("ALL") }
    var inspectedUser by remember { mutableStateOf<AdminRegisteredUser?>(null) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val onlineCount = remember(users) { users.count { it.isOnline } }

    val filteredUsers = remember(users, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) users
        else users.filter { user ->
            user.name.lowercase().contains(q) ||
                user.email.lowercase().contains(q) ||
                user.phoneNumber.lowercase().contains(q) ||
                user.connectId.lowercase().contains(q) ||
                user.uid.lowercase().contains(q)
        }
    }

    val filteredActivity = remember(activityEvents, searchQuery, activityFilter) {
        val q = searchQuery.trim().lowercase()
        activityEvents.filter { event ->
            val matchesFilter = when (activityFilter) {
                "AUTH" -> event.action in setOf("SIGNED_IN", "SIGNED_OUT")
                "MSG" -> event.action == "MESSAGE_SENT"
                "CALL" -> event.action == "CALL_STARTED"
                "STATUS" -> event.action == "STATUS_POSTED"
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
            matchesFilter && matchesQuery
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
                            FirebaseConnectionStatus.CONNECTED -> "Live Stream Connected"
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
                        Toast.makeText(context, "Refreshing directory & activity...", Toast.LENGTH_SHORT).show()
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
                Spacer(modifier = Modifier.height(10.dp))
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

            Spacer(modifier = Modifier.height(12.dp))

            // KPI Metrics Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminMetricCard(
                    title = "Registered",
                    value = users.size.toString(),
                    icon = Icons.Default.Group,
                    accent = AdminGold,
                    modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                    title = "Online Now",
                    value = onlineCount.toString(),
                    icon = Icons.Default.VerifiedUser,
                    accent = AdminEmerald,
                    modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                    title = "Activity",
                    value = activityEvents.size.toString(),
                    icon = Icons.Default.Bolt,
                    accent = AdminCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search Box
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = if (selectedTab == 0) {
                            "Filter users by name, email, phone, or UID..."
                        } else {
                            "Filter activity by user, action, or detail..."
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

            Spacer(modifier = Modifier.height(10.dp))

            // Mode Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminTabPill(
                    label = "Users (${filteredUsers.size})",
                    selected = selectedTab == 0,
                    accent = AdminGold,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f)
                )
                AdminTabPill(
                    label = "Activity (${filteredActivity.size})",
                    selected = selectedTab == 1,
                    accent = AdminCyan,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedTab == 1) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chips = listOf(
                        "ALL" to "All",
                        "AUTH" to "Auth",
                        "MSG" to "Messages",
                        "CALL" to "Calls",
                        "STATUS" to "Status",
                        "PROFILE" to "Profile",
                        "SEARCH" to "Search"
                    )
                    chips.forEach { (key, label) ->
                        val active = activityFilter == key
                        FilterChip(
                            selected = active,
                            onClick = { activityFilter = key },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = AdminCardBg,
                                labelColor = AdminTextSecondary,
                                selectedContainerColor = AdminCyan.copy(alpha = 0.2f),
                                selectedLabelColor = AdminCyan
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = AdminBorder,
                                selectedBorderColor = AdminCyan.copy(alpha = 0.6f)
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (selectedTab == 0) {
                if (filteredUsers.isEmpty()) {
                    AdminEmptyState(
                        title = if (users.isEmpty()) "No registered users found yet" else "No users match \"$searchQuery\"",
                        subtitle = "Registered users appear here automatically when they sign in to ZeroTrace."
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
            } else {
                if (filteredActivity.isEmpty()) {
                    AdminEmptyState(
                        title = if (activityEvents.isEmpty()) "No user activity logged yet" else "No matching activity events",
                        subtitle = "Sign-ins, dispatches, calls, status posts, and profile changes stream here in real time."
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
        }
    }

    inspectedUser?.let { selectedUser ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val userEvents = remember(activityEvents, selectedUser.uid) {
            activityEvents.filter { it.uid == selectedUser.uid }
        }
        ModalBottomSheet(
            onDismissRequest = { inspectedUser = null },
            sheetState = sheetState,
            containerColor = AdminCardBg,
            contentColor = AdminTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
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
                }

                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminCardElevated,
                    border = BorderStroke(1.dp, AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdminDetailRow("UID", selectedUser.uid, monospace = true)
                        AdminDetailRow("ZeroTrace ID", selectedUser.connectId.ifBlank { "—" })
                        AdminDetailRow("Email", selectedUser.email.ifBlank { "—" })
                        AdminDetailRow("Mobile", selectedUser.phoneNumber.ifBlank { "—" })
                        AdminDetailRow("Bio", selectedUser.statusMessage.ifBlank { "—" })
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
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 24.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 28.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    ) {
                        items(userEvents, key = { it.id }) { event ->
                            AdminActivityCard(event = event)
                        }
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
private fun AdminMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AdminCardBg,
        border = BorderStroke(1.dp, AdminBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    color = AdminTextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                color = AdminTextPrimary,
                fontSize = 22.sp,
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
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else AdminCardBg,
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.65f) else AdminBorder),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) accent else AdminTextSecondary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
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
private fun AdminUserCard(
    user: AdminRegisteredUser,
    activityCount: Int,
    onCopyUid: () -> Unit,
    onInspect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AdminCardBg,
        border = BorderStroke(1.dp, if (user.isOnline) AdminEmerald.copy(alpha = 0.35f) else AdminBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AdminAvatarBadge(name = user.name, isOnline = user.isOnline)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = user.name,
                            color = AdminTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (user.isOnline) AdminEmerald.copy(alpha = 0.16f) else Color(0xFF334155).copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = if (user.isOnline) "ONLINE" else "OFFLINE",
                                color = if (user.isOnline) AdminEmerald else AdminTextSecondary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (user.isOnline) "Active right now • $activityCount events"
                        else "Seen ${formatAdminTimestamp(user.lastSeen)} • $activityCount events",
                        color = AdminTextSecondary,
                        fontSize = 11.sp
                    )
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
            if (user.statusMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = user.statusMessage,
                    color = AdminTextSecondary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AdminActivityCard(event: AdminActivityEvent) {
    val badgeColor = when (event.action) {
        "SIGNED_IN" -> AdminEmerald
        "SIGNED_OUT" -> AdminRed
        "MESSAGE_SENT" -> AdminCyan
        "CALL_STARTED" -> AdminGold
        "STATUS_POSTED" -> Color(0xFFA78BFA)
        "PROFILE_UPDATED" -> Color(0xFFFB923C)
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
private fun AdminDetailRow(label: String, value: String, monospace: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = AdminTextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.width(86.dp)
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
