package com.connect.chat.ui.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.models.AdminRecord
import com.connect.chat.data.local.models.AdminStatus
import com.connect.chat.data.local.models.BotAuditEntry
import com.connect.chat.data.local.models.BotDeletionJob
import com.connect.chat.data.local.models.BotDeletionJobStatus
import com.connect.chat.data.local.models.BotProfile
import com.connect.chat.data.local.models.BotStatus
import com.connect.chat.data.local.models.GlobalBotPolicy
import kotlinx.coroutines.launch

@Composable
internal fun SuperAdminBotsTab(
    knownUsers: List<AdminPlatformUser> = emptyList()
) {
    val context = LocalContext.current
    val backend = ConnectApp.instance.botAdminBackendClient
    val scope = rememberCoroutineScope()

    // 0=Admins, 1=All Bots, 2=Global Policy, 3=Deletion Jobs, 4=Audit Logs
    var subTab by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var isMutating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var admins by remember { mutableStateOf<List<AdminRecord>>(emptyList()) }
    var allBots by remember { mutableStateOf<List<BotProfile>>(emptyList()) }
    var policy by remember { mutableStateOf(GlobalBotPolicy()) }
    var deletionJobs by remember { mutableStateOf<List<BotDeletionJob>>(emptyList()) }
    var auditLogs by remember { mutableStateOf<List<BotAuditEntry>>(emptyList()) }

    var botQuery by remember { mutableStateOf("") }
    var botStatusFilter by remember { mutableStateOf("") }
    var auditQuery by remember { mutableStateOf("") }

    var showCreateAdminDialog by remember { mutableStateOf(false) }
    var quotaEditAdmin by remember { mutableStateOf<AdminRecord?>(null) }
    var suspendBotTarget by remember { mutableStateOf<BotProfile?>(null) }
    var transferBotTarget by remember { mutableStateOf<BotProfile?>(null) }
    var deleteBotTarget by remember { mutableStateOf<BotProfile?>(null) }
    var removeAdminTarget by remember { mutableStateOf<AdminRecord?>(null) }

    fun refreshAll() {
        scope.launch {
            isLoading = true
            errorMessage = null
            var firstErr: String? = null

            backend.adminListBotAdmins()
                .onSuccess { admins = it }
                .onFailure { if (firstErr == null) firstErr = it.message }

            backend.adminListAllBots(status = botStatusFilter, query = botQuery)
                .onSuccess { allBots = it }
                .onFailure { if (firstErr == null) firstErr = it.message }

            backend.getGlobalBotPolicy()
                .onSuccess { policy = it }
                .onFailure { if (firstErr == null) firstErr = it.message }

            backend.adminListBotDeletionJobs()
                .onSuccess { deletionJobs = it }
                .onFailure { if (firstErr == null) firstErr = it.message }

            backend.adminViewBotAuditLogs(limit = 100)
                .onSuccess { auditLogs = it }
                .onFailure { if (firstErr == null) firstErr = it.message }

            errorMessage = firstErr
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        refreshAll()
    }

    if (showCreateAdminDialog) {
        var uidInput by remember { mutableStateOf("") }
        var emailInput by remember { mutableStateOf("") }
        var nameInput by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { if (!isMutating) showCreateAdminDialog = false },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Create Bot Admin", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Promote an existing Firebase Auth user by UID or Email to manage group bots.",
                        fontSize = 12.sp,
                        color = AdminTextSecondary
                    )
                    if (knownUsers.isNotEmpty()) {
                        Text("Quick pick user:", fontSize = 11.sp, color = AdminCyan)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            knownUsers.take(15).forEach { u ->
                                AdminFilterChipItem(
                                    label = u.name.ifBlank { u.email.ifBlank { u.uid.take(8) } },
                                    selected = uidInput == u.uid,
                                    accent = AdminGold,
                                    onClick = {
                                        uidInput = u.uid
                                        if (u.email.isNotBlank()) emailInput = u.email
                                        if (u.name.isNotBlank()) nameInput = u.name
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = uidInput,
                        onValueChange = { uidInput = it },
                        label = { Text("Target User UID (or leave blank to use Email)") },
                        singleLine = true,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text("Email Address") },
                        singleLine = true,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Display Name (optional)") },
                        singleLine = true,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isMutating && (uidInput.isNotBlank() || emailInput.isNotBlank()),
                    onClick = {
                        scope.launch {
                            isMutating = true
                            backend.adminCreateBotAdmin(
                                targetUid = uidInput,
                                email = emailInput,
                                displayName = nameInput
                            ).onSuccess {
                                Toast.makeText(context, "Bot Admin granted (${it.displayName})", Toast.LENGTH_SHORT).show()
                                showCreateAdminDialog = false
                                refreshAll()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Failed to create admin", Toast.LENGTH_LONG).show()
                            }
                            isMutating = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = AdminBgTop)
                ) {
                    Text("Grant Admin", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !isMutating, onClick = { showCreateAdminDialog = false }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }

    quotaEditAdmin?.let { target ->
        var maxBotsInput by remember(target.uid) {
            mutableStateOf(target.quotaOverride?.maxBotsPerAdmin?.toString() ?: "")
        }
        var maxActiveInput by remember(target.uid) {
            mutableStateOf(target.quotaOverride?.maxActiveBots?.toString() ?: "")
        }
        AlertDialog(
            onDismissRequest = { if (!isMutating) quotaEditAdmin = null },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Admin Bot Quota: ${target.displayName}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Leave blank to fall back to Global Policy defaults (${policy.maxBotsPerAdminDefault} total / ${policy.maxActiveBotsDefault} active).",
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = maxBotsInput,
                        onValueChange = { maxBotsInput = it.filter(Char::isDigit) },
                        label = { Text("Max Total Bots") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = maxActiveInput,
                        onValueChange = { maxActiveInput = it.filter(Char::isDigit) },
                        label = { Text("Max Active Bots") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isMutating,
                    onClick = {
                        scope.launch {
                            isMutating = true
                            backend.adminSetAdminBotQuota(
                                targetAdminUid = target.uid,
                                maxBotsPerAdmin = maxBotsInput.toIntOrNull(),
                                maxActiveBots = maxActiveInput.toIntOrNull()
                            ).onSuccess {
                                Toast.makeText(context, "Quota updated", Toast.LENGTH_SHORT).show()
                                quotaEditAdmin = null
                                refreshAll()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Quota update failed", Toast.LENGTH_LONG).show()
                            }
                            isMutating = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminCyan, contentColor = AdminBgTop)
                ) { Text("Save Quota", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(enabled = !isMutating, onClick = { quotaEditAdmin = null }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }

    suspendBotTarget?.let { bot ->
        var reasonInput by remember(bot.botId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isMutating) suspendBotTarget = null },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Suspend @${bot.username}?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Suspending disables manual sends and automatic triggers immediately.", fontSize = 12.sp)
                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text("Suspension Reason") },
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isMutating,
                    onClick = {
                        scope.launch {
                            isMutating = true
                            backend.adminSuspendBot(bot.botId, reasonInput.trim())
                                .onSuccess {
                                    Toast.makeText(context, "Bot suspended", Toast.LENGTH_SHORT).show()
                                    suspendBotTarget = null
                                    refreshAll()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Suspend failed", Toast.LENGTH_LONG).show()
                                }
                            isMutating = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminRed, contentColor = Color.White)
                ) { Text("Suspend") }
            },
            dismissButton = {
                TextButton(enabled = !isMutating, onClick = { suspendBotTarget = null }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }

    transferBotTarget?.let { bot ->
        var newOwnerUid by remember(bot.botId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isMutating) transferBotTarget = null },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Transfer @${bot.username}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Current owner: ${bot.ownerAdminId}", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                    if (admins.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            admins.filter { it.uid != bot.ownerAdminId && it.status == AdminStatus.ACTIVE }.forEach { adm ->
                                AdminFilterChipItem(
                                    label = adm.displayName,
                                    selected = newOwnerUid == adm.uid,
                                    accent = AdminEmerald,
                                    onClick = { newOwnerUid = adm.uid }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newOwnerUid,
                        onValueChange = { newOwnerUid = it },
                        label = { Text("New Owner Admin UID") },
                        singleLine = true,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isMutating && newOwnerUid.isNotBlank(),
                    onClick = {
                        scope.launch {
                            isMutating = true
                            backend.adminTransferBotOwnership(bot.botId, newOwnerUid.trim())
                                .onSuccess {
                                    Toast.makeText(context, "Ownership transferred", Toast.LENGTH_SHORT).show()
                                    transferBotTarget = null
                                    refreshAll()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Transfer failed", Toast.LENGTH_LONG).show()
                                }
                            isMutating = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = AdminBgTop)
                ) { Text("Transfer", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(enabled = !isMutating, onClick = { transferBotTarget = null }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }

    deleteBotTarget?.let { bot ->
        AlertDialog(
            onDismissRequest = { if (!isMutating) deleteBotTarget = null },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Delete @${bot.username}?", fontWeight = FontWeight.Bold) },
            text = { Text("Permanently remove this bot and detach it from all groups?") },
            confirmButton = {
                Button(
                    enabled = !isMutating,
                    onClick = {
                        scope.launch {
                            isMutating = true
                            backend.adminDeleteBot(bot.botId)
                                .onSuccess {
                                    Toast.makeText(context, "Bot deleted", Toast.LENGTH_SHORT).show()
                                    deleteBotTarget = null
                                    refreshAll()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Delete failed", Toast.LENGTH_LONG).show()
                                }
                            isMutating = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminRed, contentColor = Color.White)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(enabled = !isMutating, onClick = { deleteBotTarget = null }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }

    removeAdminTarget?.let { adm ->
        AlertDialog(
            onDismissRequest = { if (!isMutating) removeAdminTarget = null },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Remove Bot Admin?", fontWeight = FontWeight.Bold) },
            text = { Text("Revoke Bot Admin role from ${adm.displayName} (${adm.uid})?") },
            confirmButton = {
                Button(
                    enabled = !isMutating,
                    onClick = {
                        scope.launch {
                            isMutating = true
                            backend.adminRemoveBotAdmin(adm.uid, "Removed by Super Admin")
                                .onSuccess {
                                    Toast.makeText(context, "Bot Admin removed", Toast.LENGTH_SHORT).show()
                                    removeAdminTarget = null
                                    refreshAll()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Remove failed", Toast.LENGTH_LONG).show()
                                }
                            isMutating = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminRed, contentColor = Color.White)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(enabled = !isMutating, onClick = { removeAdminTarget = null }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AdminTabPill("Admins (${admins.size})", subTab == 0, AdminGold, { subTab = 0 })
            AdminTabPill("All Bots (${allBots.size})", subTab == 1, AdminCyan, { subTab = 1 })
            AdminTabPill("Global Policy", subTab == 2, AdminEmerald, { subTab = 2 })
            AdminTabPill("Deletion Jobs (${deletionJobs.size})", subTab == 3, AdminAmber, { subTab = 3 })
            AdminTabPill("Bot Audit (${auditLogs.size})", subTab == 4, AdminGold, { subTab = 4 })
            IconButton(onClick = { refreshAll() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Bot Governance", tint = AdminCyan)
            }
        }

        if (isLoading || isMutating) {
            LinearProgressIndicator(
                color = AdminCyan,
                trackColor = AdminBgTop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .height(2.dp)
            )
        }

        errorMessage?.let { err ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AdminRed.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Text(err, color = AdminRed, fontSize = 11.5.sp, modifier = Modifier.padding(10.dp))
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when (subTab) {
            0 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Managed Bot Admins",
                        color = AdminTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = { showCreateAdminDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = AdminBgTop),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Create Admin", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                if (admins.isEmpty() && !isLoading) {
                    AdminEmptyState(
                        title = "No Bot Admins Assigned",
                        subtitle = "Create a Bot Admin so they can provision and configure group bots."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(admins, key = { it.uid }) { adm ->
                            val statusColor = when (adm.status) {
                                AdminStatus.ACTIVE -> AdminEmerald
                                AdminStatus.SUSPENDED -> AdminAmber
                                AdminStatus.REMOVED -> AdminRed
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AdminCardBg,
                                border = BorderStroke(1.dp, AdminBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.AdminPanelSettings,
                                            contentDescription = null,
                                            tint = AdminGold,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(adm.displayName, color = AdminTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text(adm.email.ifBlank { adm.uid }, color = AdminTextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = statusColor.copy(alpha = 0.18f),
                                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                                        ) {
                                            Text(
                                                adm.status.name,
                                                color = statusColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        "Bots: ${adm.botCount} • Quota: ${adm.quotaOverride?.maxBotsPerAdmin ?: policy.maxBotsPerAdminDefault} total / ${adm.quotaOverride?.maxActiveBots ?: policy.maxActiveBotsDefault} active",
                                        color = AdminTextSecondary,
                                        fontSize = 11.5.sp
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { quotaEditAdmin = adm },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.Tune, contentDescription = null, tint = AdminCyan, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Quota", fontSize = 11.5.sp, color = AdminCyan)
                                        }
                                        if (adm.status == AdminStatus.ACTIVE) {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        isMutating = true
                                                        backend.adminSuspendBotAdmin(adm.uid, "Suspended by Super Admin")
                                                            .onSuccess { refreshAll() }
                                                            .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                                        isMutating = false
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("Suspend", fontSize = 11.5.sp, color = AdminAmber)
                                            }
                                        } else if (adm.status == AdminStatus.SUSPENDED) {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        isMutating = true
                                                        backend.adminReactivateBotAdmin(adm.uid)
                                                            .onSuccess { refreshAll() }
                                                            .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                                        isMutating = false
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("Reactivate", fontSize = 11.5.sp, color = AdminEmerald)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { removeAdminTarget = adm },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Remove", fontSize = 11.5.sp, color = AdminRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                OutlinedTextField(
                    value = botQuery,
                    onValueChange = { botQuery = it },
                    placeholder = { Text("Filter bots by name, @username, or owner UID...", color = AdminTextSecondary, fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AdminCyan) },
                    trailingIcon = {
                        if (botQuery.isNotEmpty()) {
                            IconButton(onClick = { botQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = AdminTextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("" to "All", "ACTIVE" to "Active", "PAUSED" to "Paused", "SUSPENDED" to "Suspended", "DELETION_PENDING" to "Deleting")
                        .forEach { (key, label) ->
                            AdminFilterChipItem(
                                label = label,
                                selected = botStatusFilter == key,
                                accent = AdminCyan,
                                onClick = { botStatusFilter = key }
                            )
                        }
                }
                Spacer(modifier = Modifier.height(8.dp))

                val q = botQuery.trim().lowercase()
                val shownBots = remember(allBots, botStatusFilter, q) {
                    allBots.filter { b ->
                        val matchStatus = botStatusFilter.isBlank() || b.status.name == botStatusFilter
                        val matchQ = q.isEmpty() || b.displayName.lowercase().contains(q) ||
                            b.username.lowercase().contains(q) || b.ownerAdminId.lowercase().contains(q)
                        matchStatus && matchQ
                    }
                }

                if (shownBots.isEmpty() && !isLoading) {
                    AdminEmptyState(title = "No Bots Found", subtitle = "Bots created by Admins will appear here.")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(shownBots, key = { it.botId }) { bot ->
                            val stColor = when (bot.status) {
                                BotStatus.ACTIVE -> AdminEmerald
                                BotStatus.PAUSED -> AdminAmber
                                BotStatus.SUSPENDED, BotStatus.DELETION_PENDING, BotStatus.DELETED -> AdminRed
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AdminCardBg,
                                border = BorderStroke(1.dp, AdminBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.SmartToy, contentDescription = null, tint = AdminCyan, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${bot.displayName} (@${bot.username})", color = AdminTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("Owner: ${bot.ownerAdminId} • ${bot.botType.label} • ${bot.groupIds.size} groups", color = AdminTextSecondary, fontSize = 11.sp)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = stColor.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                bot.status.label,
                                                color = stColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (bot.status == BotStatus.SUSPENDED) {
                                            OutlinedButton(onClick = {
                                                scope.launch {
                                                    isMutating = true
                                                    backend.adminUnsuspendBot(bot.botId)
                                                        .onSuccess { refreshAll() }
                                                        .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                                    isMutating = false
                                                }
                                            }) {
                                                Icon(Icons.Default.PlayCircle, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Unsuspend", fontSize = 11.sp, color = AdminEmerald)
                                            }
                                        } else if (bot.status != BotStatus.DELETED) {
                                            OutlinedButton(onClick = { suspendBotTarget = bot }) {
                                                Icon(Icons.Default.PauseCircle, contentDescription = null, tint = AdminAmber, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Suspend", fontSize = 11.sp, color = AdminAmber)
                                            }
                                        }
                                        OutlinedButton(onClick = { transferBotTarget = bot }) {
                                            Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = AdminGold, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Transfer", fontSize = 11.sp, color = AdminGold)
                                        }
                                        OutlinedButton(onClick = { deleteBotTarget = bot }) {
                                            Icon(Icons.Default.Delete, contentDescription = null, tint = AdminRed, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Delete", fontSize = 11.sp, color = AdminRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                var policyDraft by remember(policy) { mutableStateOf(policy) }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AdminCardBg,
                        border = BorderStroke(1.dp, AdminBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Global Bot Governance Policy", color = AdminTextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            AdminSwitchRow(
                                label = "Allow Bot Creation",
                                checked = policyDraft.botCreationEnabled,
                                accent = AdminEmerald,
                                onCheckedChange = { policyDraft = policyDraft.copy(botCreationEnabled = it) }
                            )
                            AdminSwitchRow(
                                label = "Allow Bot-to-Bot Triggers (Default)",
                                checked = policyDraft.allowBotToBotDefault,
                                accent = AdminAmber,
                                onCheckedChange = { policyDraft = policyDraft.copy(allowBotToBotDefault = it) }
                            )
                            AdminSwitchRow(
                                label = "Scheduled Triggers Enabled",
                                checked = policyDraft.scheduledTriggersEnabled,
                                accent = AdminCyan,
                                onCheckedChange = { policyDraft = policyDraft.copy(scheduledTriggersEnabled = it) }
                            )
                            HorizontalDivider(color = AdminBorder)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = policyDraft.maxBotsPerAdminDefault.toString(),
                                    onValueChange = { v -> policyDraft = policyDraft.copy(maxBotsPerAdminDefault = (v.filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 5000)) },
                                    label = { Text("Max Bots / Admin") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = adminTextFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = policyDraft.maxActiveBotsDefault.toString(),
                                    onValueChange = { v -> policyDraft = policyDraft.copy(maxActiveBotsDefault = (v.filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 5000)) },
                                    label = { Text("Max Active / Admin") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = adminTextFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = policyDraft.maxMessagesPerMinutePerBot.toString(),
                                    onValueChange = { v -> policyDraft = policyDraft.copy(maxMessagesPerMinutePerBot = (v.filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 1000)) },
                                    label = { Text("Max Msgs/Min") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = adminTextFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = policyDraft.maxMessagesPerHourPerBot.toString(),
                                    onValueChange = { v -> policyDraft = policyDraft.copy(maxMessagesPerHourPerBot = (v.filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 50000)) },
                                    label = { Text("Max Msgs/Hour") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = adminTextFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = policyDraft.defaultCooldownSeconds.toString(),
                                    onValueChange = { v -> policyDraft = policyDraft.copy(defaultCooldownSeconds = (v.filter(Char::isDigit).toIntOrNull() ?: 0).coerceIn(0, 3600)) },
                                    label = { Text("Cooldown (s)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = adminTextFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = policyDraft.maxBotLoopHops.toString(),
                                    onValueChange = { v -> policyDraft = policyDraft.copy(maxBotLoopHops = (v.filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 5)) },
                                    label = { Text("Max Loop Hops") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = adminTextFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = policyDraft.maxGroupsPerBot.toString(),
                                    onValueChange = { v -> policyDraft = policyDraft.copy(maxGroupsPerBot = (v.filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 1000)) },
                                    label = { Text("Max Groups/Bot") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = adminTextFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = policyDraft.maxGroupMembersDefault.toString(),
                                    onValueChange = { v -> policyDraft = policyDraft.copy(maxGroupMembersDefault = (v.filter(Char::isDigit).toIntOrNull() ?: 2).coerceIn(2, 5000)) },
                                    label = { Text("Max Group Members") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = adminTextFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Button(
                                enabled = !isMutating,
                                onClick = {
                                    scope.launch {
                                        isMutating = true
                                        backend.adminUpdateGlobalBotPolicy(policyDraft)
                                            .onSuccess { updated ->
                                                policy = updated
                                                Toast.makeText(context, "Global Bot Policy saved", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_LONG).show()
                                            }
                                        isMutating = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBgTop),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Save Global Policy", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            3 -> {
                if (deletionJobs.isEmpty() && !isLoading) {
                    AdminEmptyState(title = "No Bulk Deletion Jobs", subtitle = "Admin 'DELETE ALL MY BOTS' jobs appear here with live progress.")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(deletionJobs, key = { it.jobId }) { job ->
                            val active = job.status == BotDeletionJobStatus.PENDING || job.status == BotDeletionJobStatus.RUNNING
                            val progress = if (job.totalBots > 0) job.processedCount.toFloat() / job.totalBots.toFloat() else 0f
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AdminCardBg,
                                border = BorderStroke(1.dp, if (active) AdminAmber.copy(alpha = 0.6f) else AdminBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "Job ${job.jobId.take(10)}",
                                            color = AdminTextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(job.status.label, color = if (active) AdminAmber else AdminCyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text("Admin: ${job.ownerAdminId} • ${job.processedCount}/${job.totalBots} processed (${job.failedCount} failed)", color = AdminTextSecondary, fontSize = 11.5.sp)
                                    LinearProgressIndicator(
                                        progress = { progress.coerceIn(0f, 1f) },
                                        color = AdminAmber,
                                        trackColor = AdminBgTop,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (active) {
                                        OutlinedButton(onClick = {
                                            scope.launch {
                                                isMutating = true
                                                backend.adminCancelBotDeletionJob(job.jobId)
                                                    .onSuccess { refreshAll() }
                                                    .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                                isMutating = false
                                            }
                                        }) {
                                            Icon(Icons.Default.Cancel, contentDescription = null, tint = AdminRed, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Cancel Deletion Job", fontSize = 11.5.sp, color = AdminRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                OutlinedTextField(
                    value = auditQuery,
                    onValueChange = { auditQuery = it },
                    placeholder = { Text("Filter bot audit logs by action, botId, actorUid...", color = AdminTextSecondary, fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AdminGold) },
                    singleLine = true,
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                val aq = auditQuery.trim().lowercase()
                val shownLogs = remember(auditLogs, aq) {
                    if (aq.isEmpty()) auditLogs else auditLogs.filter {
                        it.action.lowercase().contains(aq) ||
                            it.botId.lowercase().contains(aq) ||
                            it.actorUid.lowercase().contains(aq) ||
                            it.groupId.lowercase().contains(aq)
                    }
                }
                if (shownLogs.isEmpty() && !isLoading) {
                    AdminEmptyState(title = "No Bot Audit Logs", subtitle = "Bot creations, rule edits, dispatches, and suspensions are audited here.")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(shownLogs, key = { it.logId }) { entry ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = AdminCardBg,
                                border = BorderStroke(1.dp, AdminBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(entry.action, color = AdminGold, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                        Text(formatAdminTimestamp(entry.timestamp), color = AdminTextSecondary, fontSize = 10.5.sp)
                                    }
                                    Text(
                                        "Actor: ${entry.actorUid.ifBlank { "-" }} (${entry.actorRole}) • Outcome: ${entry.outcome}",
                                        color = AdminTextPrimary,
                                        fontSize = 11.5.sp
                                    )
                                    if (entry.botId.isNotBlank() || entry.groupId.isNotBlank()) {
                                        Text(
                                            "Bot: ${entry.botId.ifBlank { "-" }} • Group: ${entry.groupId.ifBlank { "-" }}",
                                            color = AdminCyan,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
