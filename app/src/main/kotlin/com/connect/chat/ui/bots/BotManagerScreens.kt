package com.connect.chat.ui.bots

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.models.BotActionType
import com.connect.chat.data.local.models.BotAuditEntry
import com.connect.chat.data.local.models.BotConfiguration
import com.connect.chat.data.local.models.BotDeletionJob
import com.connect.chat.data.local.models.BotDeletionJobStatus
import com.connect.chat.data.local.models.BotKeywordRule
import com.connect.chat.data.local.models.BotOverviewStats
import com.connect.chat.data.local.models.BotProfile
import com.connect.chat.data.local.models.BotStatus
import com.connect.chat.data.local.models.BotTriggerType
import com.connect.chat.data.local.models.BotType
import com.connect.chat.data.local.models.BotUsageDaily
import com.connect.chat.data.local.models.GroupInfo
import com.connect.chat.data.local.models.KeywordMatchMode
import com.connect.chat.data.local.models.MentionBehavior
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun BotManagerScreen(
    onBackClick: () -> Unit,
    onCreateBot: () -> Unit,
    onOpenBotConfig: (botId: String) -> Unit
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val backend = app.botAdminBackendClient
    val scope = rememberCoroutineScope()
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current

    var bots by remember { mutableStateOf<List<BotProfile>>(emptyList()) }
    var stats by remember { mutableStateOf(BotOverviewStats()) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf<BotStatus?>(null) }
    var typeFilter by rememberSaveable { mutableStateOf<BotType?>(null) }
    var sortBy by rememberSaveable { mutableStateOf("updatedAt") }
    var nextOffset by remember { mutableStateOf<Int?>(null) }
    var totalMatched by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var activeDeletionJob by remember { mutableStateOf<BotDeletionJob?>(null) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var deleteAllPhrase by remember { mutableStateOf("") }
    var pendingSingleDelete by remember { mutableStateOf<BotProfile?>(null) }

    fun loadBots(reset: Boolean = true) {
        scope.launch {
            isLoading = true
            errorMessage = null
            val offset = if (reset) 0 else (nextOffset ?: 0)
            backend.getOwnedBots(
                query = searchQuery.trim(),
                status = statusFilter,
                botType = typeFilter,
                sortBy = sortBy,
                pageSize = 30,
                offset = offset
            ).onSuccess { res ->
                bots = if (reset) res.bots else (bots + res.bots).distinctBy { it.botId }
                stats = res.stats
                totalMatched = res.totalMatched
                nextOffset = res.nextOffset
            }.onFailure { err ->
                errorMessage = err.message ?: "Unable to load bots"
            }
            isLoading = false
        }
    }

    LaunchedEffect(searchQuery, statusFilter, typeFilter, sortBy) {
        loadBots(reset = true)
    }

    // Drive active bulk deletion job batches cleanly
    LaunchedEffect(activeDeletionJob?.jobId, activeDeletionJob?.status) {
        val job = activeDeletionJob ?: return@LaunchedEffect
        if (job.status == BotDeletionJobStatus.PENDING || job.status == BotDeletionJobStatus.RUNNING) {
            delay(650L)
            backend.processBotDeletionJob(job.jobId).onSuccess { updated ->
                activeDeletionJob = updated
                if (updated.status == BotDeletionJobStatus.COMPLETED) {
                    Toast.makeText(context, "Bulk deletion completed (${updated.processedCount} bots removed)", Toast.LENGTH_LONG).show()
                    loadBots(reset = true)
                }
            }.onFailure {
                backend.getBotDeletionJobStatus(job.jobId).onSuccess { s -> activeDeletionJob = s }
            }
        }
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = tokens.error) },
            title = { Text("Delete All My Bots?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "This marks every bot you own (${stats.total}) as DELETION_PENDING and removes them in server-side batches. Type DELETE ALL BOTS to confirm.",
                        fontSize = 12.5.sp,
                        color = tokens.secondaryText
                    )
                    OutlinedTextField(
                        value = deleteAllPhrase,
                        onValueChange = { deleteAllPhrase = it },
                        label = { Text("Confirmation Phrase") },
                        placeholder = { Text("DELETE ALL BOTS") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = deleteAllPhrase.trim() == "DELETE ALL BOTS",
                    onClick = {
                        val phrase = deleteAllPhrase.trim()
                        showDeleteAllDialog = false
                        deleteAllPhrase = ""
                        scope.launch {
                            backend.requestDeleteAllOwnedBots(phrase).onSuccess { job ->
                                activeDeletionJob = job
                                loadBots(reset = true)
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Unable to start bulk delete", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) { Text("Start Bulk Delete", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showDeleteAllDialog = false }) { Text("Cancel") } }
        )
    }

    pendingSingleDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingSingleDelete = null },
            title = { Text("Delete ${target.displayName}?") },
            text = { Text("Permanently remove @${target.username}, its configuration, and all group memberships?") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingSingleDelete = null
                        scope.launch {
                            backend.deleteBot(target.botId).onSuccess {
                                Toast.makeText(context, "Bot deleted", Toast.LENGTH_SHORT).show()
                                loadBots(reset = true)
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Delete failed", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingSingleDelete = null }) { Text("Cancel") } }
        )
    }

    ConnectAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Admin Bot Manager", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                    Text("${stats.total} owned • ${stats.active} active • ${stats.automatic} auto", fontSize = 11.5.sp, color = tokens.secondaryText)
                }
                IconButton(onClick = { loadBots(reset = true) }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = tokens.primaryAccent)
                }
                Button(
                    onClick = onCreateBot,
                    shape = config.shapes.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New Bot", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Active Deletion Job Banner
                activeDeletionJob?.let { job ->
                    item(key = "deletion_job_banner") {
                        GlassCard(shape = config.shapes.cardShape, elevated = true) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Bulk Bot Deletion: ${job.status.name}", fontWeight = FontWeight.Bold, color = tokens.warning)
                                    Text(
                                        "${job.processedCount} / ${job.totalBots}",
                                        style = ZeroTraceNumericStyle,
                                        color = tokens.primaryText
                                    )
                                }
                                val progress = if (job.totalBots > 0) job.processedCount.toFloat() / job.totalBots.toFloat() else 1f
                                LinearProgressIndicator(
                                    progress = { progress.coerceIn(0f, 1f) },
                                    color = tokens.warning,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (job.errorSummary.isNotBlank()) {
                                    Text(job.errorSummary, fontSize = 11.5.sp, color = tokens.error)
                                }
                            }
                        }
                    }
                }

                // KPI Summary Grid
                item(key = "bot_kpi_strip") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BotMiniMetric("Total", stats.total.toString(), tokens.primaryAccent, Modifier.weight(1f))
                        BotMiniMetric("Active", stats.active.toString(), tokens.success, Modifier.weight(1f))
                        BotMiniMetric("Paused", stats.paused.toString(), tokens.warning, Modifier.weight(1f))
                        BotMiniMetric("Auto", stats.automatic.toString(), tokens.secondaryAccent, Modifier.weight(1f))
                    }
                }

                // Search + Filters
                item(key = "bot_search_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search bots by name, @username, or description...", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") }
                                }
                            },
                            singleLine = true,
                            shape = config.shapes.cardShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = statusFilter == null,
                                onClick = { statusFilter = null },
                                label = { Text("All Status") }
                            )
                            BotStatus.entries.forEach { st ->
                                FilterChip(
                                    selected = statusFilter == st,
                                    onClick = { statusFilter = if (statusFilter == st) null else st },
                                    label = { Text(st.name) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BotType.entries.forEach { tp ->
                                FilterChip(
                                    selected = typeFilter == tp,
                                    onClick = { typeFilter = if (typeFilter == tp) null else tp },
                                    label = { Text(tp.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = tokens.secondaryAccent.copy(alpha = 0.2f),
                                        selectedLabelColor = tokens.secondaryAccent
                                    )
                                )
                            }
                            listOf("updatedAt" to "Recent", "createdAt" to "Newest", "name" to "A–Z").forEach { (k, label) ->
                                FilterChip(
                                    selected = sortBy == k,
                                    onClick = { sortBy = k },
                                    label = { Text("Sort: $label") }
                                )
                            }
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    item(key = "bot_error") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tokens.error.copy(alpha = 0.14f),
                            border = BorderStroke(0.8.dp, tokens.error.copy(alpha = 0.5f))
                        ) {
                            Text(errorMessage!!, color = tokens.error, fontSize = 12.5.sp, modifier = Modifier.padding(12.dp))
                        }
                    }
                }

                if (isLoading && bots.isEmpty()) {
                    item(key = "bot_loading") {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = tokens.primaryAccent)
                        }
                    }
                } else if (bots.isEmpty()) {
                    item(key = "bot_empty") {
                        GlassCard(shape = config.shapes.elevatedCardShape, elevated = true) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.SmartToy, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(36.dp))
                                Text("No Bots Found", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                                Text("Create Manual or Automatic bots for your authorized groups.", fontSize = 12.5.sp, color = tokens.secondaryText)
                                Button(onClick = onCreateBot) { Text("Create Your First Bot") }
                            }
                        }
                    }
                } else {
                    item(key = "bot_list_header") {
                        ZeroTraceSectionTag(label = "Owned Bots", trailing = "${bots.size} of $totalMatched")
                    }
                    items(bots, key = { it.botId }) { bot ->
                        OwnedBotCard(
                            bot = bot,
                            onConfigure = { onOpenBotConfig(bot.botId) },
                            onTogglePauseResume = {
                                scope.launch {
                                    val res = if (bot.status == BotStatus.ACTIVE) backend.pauseBot(bot.botId) else backend.resumeBot(bot.botId)
                                    res.onSuccess { loadBots(reset = true) }
                                        .onFailure { err -> Toast.makeText(context, err.message ?: "Action failed", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            onDelete = { pendingSingleDelete = bot }
                        )
                    }
                    if (nextOffset != null) {
                        item(key = "bot_load_more") {
                            OutlinedButton(onClick = { loadBots(reset = false) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Load More Bots")
                            }
                        }
                    }
                }

                if (stats.total > 0) {
                    item(key = "bot_danger_zone") {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { showDeleteAllDialog = true },
                            border = BorderStroke(1.dp, tokens.error.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, tint = tokens.error)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("DELETE ALL MY BOTS (${stats.total})", color = tokens.error, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BotMiniMetric(label: String, value: String, accent: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    GlassCard(shape = config.shapes.cardShape, modifier = modifier) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = ZeroTraceNumericStyle, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = accent)
            Text(label, fontSize = 11.sp, color = tokens.secondaryText)
        }
    }
}

@Composable
private fun OwnedBotCard(
    bot: BotProfile,
    onConfigure: () -> Unit,
    onTogglePauseResume: () -> Unit,
    onDelete: () -> Unit
) {
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val statusColor = when (bot.status) {
        BotStatus.ACTIVE -> tokens.success
        BotStatus.PAUSED -> tokens.warning
        BotStatus.SUSPENDED, BotStatus.DELETION_PENDING, BotStatus.DELETED -> tokens.error
    }

    GlassCard(
        shape = config.shapes.cardShape,
        modifier = Modifier.fillMaxWidth().clip(config.shapes.cardShape).clickable(onClick = onConfigure)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(tokens.secondaryAccent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.SmartToy, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(22.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(bot.displayName, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("@${bot.username} • ${bot.groupIds.size} group(s)", fontSize = 12.sp, color = tokens.secondaryText)
                }
                ZeroTraceStatusChip(text = bot.status.name, accent = statusColor)
            }

            if (bot.description.isNotBlank()) {
                Text(bot.description, fontSize = 12.5.sp, color = tokens.secondaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZeroTraceStatusChip(text = bot.botType.name, accent = tokens.primaryAccent)
                Spacer(modifier = Modifier.weight(1f))
                if (bot.status == BotStatus.ACTIVE || bot.status == BotStatus.PAUSED) {
                    TextButton(onClick = onTogglePauseResume) {
                        Icon(if (bot.status == BotStatus.ACTIVE) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (bot.status == BotStatus.ACTIVE) "Pause" else "Resume")
                    }
                }
                TextButton(onClick = onConfigure) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Configure")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteForever, contentDescription = "Delete Bot", tint = tokens.error)
                }
            }
        }
    }
}

@Composable
fun BotCreateScreen(
    onBackClick: () -> Unit,
    onBotCreated: (botId: String) -> Unit
) {
    val context = LocalContext.current
    val backend = ConnectApp.instance.botAdminBackendClient
    val scope = rememberCoroutineScope()
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current

    var displayName by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var botType by rememberSaveable { mutableStateOf(BotType.MANUAL) }
    var initialStatus by rememberSaveable { mutableStateOf(BotStatus.ACTIVE) }
    var welcomeMessage by rememberSaveable { mutableStateOf("Welcome to the group!") }
    var cooldownSeconds by rememberSaveable { mutableStateOf("5") }
    var maxResponsesPerWindow by rememberSaveable { mutableStateOf("20") }
    var isCreating by remember { mutableStateOf(false) }

    ConnectAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                }
                Text("Create Bot", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
            }

            GlassCard(shape = config.shapes.elevatedCardShape, elevated = true) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { if (it.length <= 50) displayName = it },
                        label = { Text("Bot Display Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { if (it.length <= 32) username = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' } },
                        label = { Text("Bot @username *") },
                        supportingText = { Text("Letters, numbers, and underscores only") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { if (it.length <= 240) description = it },
                        label = { Text("Description") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Bot Mode", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = tokens.primaryText)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BotType.entries.forEach { t ->
                            FilterChip(
                                selected = botType == t,
                                onClick = { botType = t },
                                label = { Text(t.name) }
                            )
                        }
                    }

                    Text("Initial Status", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = tokens.primaryText)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(BotStatus.ACTIVE, BotStatus.PAUSED).forEach { s ->
                            FilterChip(
                                selected = initialStatus == s,
                                onClick = { initialStatus = s },
                                label = { Text(s.name) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = welcomeMessage,
                        onValueChange = { welcomeMessage = it },
                        label = { Text("Default Welcome Template") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cooldownSeconds,
                            onValueChange = { cooldownSeconds = it.filter(Char::isDigit) },
                            label = { Text("Cooldown (sec)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxResponsesPerWindow,
                            onValueChange = { maxResponsesPerWindow = it.filter(Char::isDigit) },
                            label = { Text("Max replies/min") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Button(
                        enabled = !isCreating && displayName.trim().length >= 2 && username.trim().length >= 3,
                        onClick = {
                            isCreating = true
                            val cfg = BotConfiguration(
                                enabled = initialStatus == BotStatus.ACTIVE,
                                enabledTriggers = if (botType == BotType.AUTOMATIC) {
                                    listOf(BotTriggerType.KEYWORD_MATCH, BotTriggerType.BOT_MENTIONED, BotTriggerType.NEW_MEMBER_JOINED)
                                } else {
                                    listOf(BotTriggerType.ADMIN_COMMAND)
                                },
                                enabledActions = listOf(BotActionType.SEND_TEXT, BotActionType.SEND_CONFIGURED_RESPONSE, BotActionType.SEND_WELCOME_MESSAGE),
                                welcomeMessage = welcomeMessage.trim(),
                                cooldownSeconds = (cooldownSeconds.toIntOrNull() ?: 5).coerceIn(0, 3600),
                                maximumResponsesPerWindow = (maxResponsesPerWindow.toIntOrNull() ?: 20).coerceIn(1, 500)
                            )
                            scope.launch {
                                backend.createBot(
                                    displayName = displayName.trim(),
                                    username = username.trim(),
                                    description = description.trim(),
                                    botType = botType,
                                    initialStatus = initialStatus,
                                    configuration = cfg,
                                    idempotencyKey = UUID.randomUUID().toString()
                                ).onSuccess { (bot, _) ->
                                    Toast.makeText(context, "Bot @${bot.username} created", Toast.LENGTH_SHORT).show()
                                    onBotCreated(bot.botId)
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Failed to create bot", Toast.LENGTH_LONG).show()
                                }
                                isCreating = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isCreating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.onAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Create Bot", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun BotConfigScreen(
    botId: String,
    onBackClick: () -> Unit,
    onBotDeleted: () -> Unit
) {
    val context = LocalContext.current
    val backend = ConnectApp.instance.botAdminBackendClient
    val scope = rememberCoroutineScope()
    val config = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current

    var bot by remember { mutableStateOf<BotProfile?>(null) }
    var botConfig by remember { mutableStateOf(BotConfiguration()) }
    var assignedGroups by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var permittedGroups by remember { mutableStateOf<List<GroupInfo>>(emptyList()) }
    var todayUsage by remember { mutableStateOf(BotUsageDaily(botId = botId)) }
    var activityLogs by remember { mutableStateOf<List<BotAuditEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    var nameDraft by remember { mutableStateOf("") }
    var descDraft by remember { mutableStateOf("") }
    var botTypeDraft by remember { mutableStateOf(BotType.MANUAL) }

    var showAddRuleDialog by remember { mutableStateOf(false) }
    var manualGroupId by remember { mutableStateOf("") }
    var manualText by remember { mutableStateOf("") }
    var manualAction by remember { mutableStateOf(BotActionType.SEND_TEXT) }

    fun loadAll() {
        scope.launch {
            isLoading = true
            backend.getBotDetails(botId).onSuccess { details ->
                bot = details.bot
                botConfig = details.configuration
                assignedGroups = details.assignedGroups
                todayUsage = details.todayUsage
                nameDraft = details.bot.displayName
                descDraft = details.bot.description
                botTypeDraft = details.bot.botType
                if (manualGroupId.isBlank()) {
                    manualGroupId = details.assignedGroups.firstOrNull()?.first.orEmpty()
                }
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed to load bot", Toast.LENGTH_LONG).show()
            }
            backend.listPermittedGroups().onSuccess { permittedGroups = it }
            backend.getBotActivity(botId).onSuccess { activityLogs = it }
            isLoading = false
        }
    }

    LaunchedEffect(botId) {
        loadAll()
    }

    if (showAddRuleDialog) {
        var kw by remember { mutableStateOf("") }
        var mode by remember { mutableStateOf(KeywordMatchMode.CONTAINS) }
        var resp by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Add Keyword Rule", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = kw, onValueChange = { kw = it }, label = { Text("Keyword or Trigger Phrase") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KeywordMatchMode.entries.forEach { m ->
                            FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.name) })
                        }
                    }
                    OutlinedTextField(value = resp, onValueChange = { resp = it }, label = { Text("Bot Response") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = kw.trim().isNotBlank() && resp.trim().isNotBlank(),
                    onClick = {
                        val rule = BotKeywordRule(
                            ruleId = UUID.randomUUID().toString().take(8),
                            keyword = kw.trim(),
                            matchMode = mode,
                            response = resp.trim(),
                            enabled = true
                        )
                        botConfig = botConfig.copy(keywordRules = botConfig.keywordRules + rule)
                        showAddRuleDialog = false
                    }
                ) { Text("Add Rule") }
            },
            dismissButton = { TextButton(onClick = { showAddRuleDialog = false }) { Text("Cancel") } }
        )
    }

    ConnectAmbientBackground {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(bot?.displayName ?: "Configure Bot", fontSize = 18.5.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                    Text(bot?.let { "@${it.username} • ${it.status.name}" } ?: botId, fontSize = 11.5.sp, color = tokens.secondaryText)
                }
                IconButton(onClick = { loadAll() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = tokens.primaryAccent)
                }
            }

            if (isLoading && bot == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = tokens.primaryAccent)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Today Usage & Quick Controls
                    item(key = "usage_and_status") {
                        GlassCard(shape = config.shapes.elevatedCardShape, elevated = true) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BotMiniMetric("Msgs", todayUsage.messageCount.toString(), tokens.primaryAccent, Modifier.weight(1f))
                                    BotMiniMetric("Triggers", todayUsage.triggerCount.toString(), tokens.secondaryAccent, Modifier.weight(1f))
                                    BotMiniMetric("Fails", todayUsage.failureCount.toString(), tokens.error, Modifier.weight(1f))
                                    BotMiniMetric("RateLim", todayUsage.rateLimitCount.toString(), tokens.warning, Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val st = bot?.status
                                    if (st == BotStatus.ACTIVE || st == BotStatus.PAUSED) {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = if (st == BotStatus.ACTIVE) backend.pauseBot(botId) else backend.resumeBot(botId)
                                                    res.onSuccess { loadAll() }.onFailure { Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show() }
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (st == BotStatus.ACTIVE) "Pause Bot" else "Resume Bot")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                backend.deleteBot(botId).onSuccess {
                                                    Toast.makeText(context, "Bot deleted", Toast.LENGTH_SHORT).show()
                                                    onBotDeleted()
                                                }.onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                            }
                                        },
                                        border = BorderStroke(0.9.dp, tokens.error.copy(alpha = 0.6f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Delete Bot", color = tokens.error)
                                    }
                                }
                            }
                        }
                    }

                    // Profile Editor
                    item(key = "profile_editor") {
                        ZeroTraceSectionTag(label = "Bot Profile")
                        Spacer(modifier = Modifier.height(6.dp))
                        GlassCard(shape = config.shapes.cardShape) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = nameDraft, onValueChange = { nameDraft = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = descDraft, onValueChange = { descDraft = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BotType.entries.forEach { t ->
                                        FilterChip(selected = botTypeDraft == t, onClick = { botTypeDraft = t }, label = { Text(t.name) })
                                    }
                                }
                                Button(
                                    enabled = !isSaving && nameDraft.trim().length >= 2,
                                    onClick = {
                                        isSaving = true
                                        scope.launch {
                                            backend.updateBotProfile(botId, displayName = nameDraft.trim(), description = descDraft.trim(), botType = botTypeDraft)
                                                .onSuccess { loadAll(); Toast.makeText(context, "Profile saved", Toast.LENGTH_SHORT).show() }
                                                .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                            isSaving = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Save Profile") }
                            }
                        }
                    }

                    // Rules, Triggers & Rate Limits Editor
                    item(key = "automation_config") {
                        ZeroTraceSectionTag(label = "Triggers, Actions & Guardrails")
                        Spacer(modifier = Modifier.height(6.dp))
                        GlassCard(shape = config.shapes.cardShape) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Automation Enabled", fontWeight = FontWeight.SemiBold)
                                    Switch(
                                        checked = botConfig.enabled,
                                        onCheckedChange = { botConfig = botConfig.copy(enabled = it) },
                                        colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                                    )
                                }

                                Text("Enabled Triggers", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.secondaryText)
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    BotTriggerType.entries.forEach { tr ->
                                        val on = tr in botConfig.enabledTriggers
                                        FilterChip(
                                            selected = on,
                                            onClick = {
                                                val next = if (on) botConfig.enabledTriggers - tr else botConfig.enabledTriggers + tr
                                                botConfig = botConfig.copy(enabledTriggers = next)
                                            },
                                            label = { Text(tr.name, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                Text("Enabled Actions", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.secondaryText)
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    BotActionType.entries.forEach { act ->
                                        val on = act in botConfig.enabledActions
                                        FilterChip(
                                            selected = on,
                                            onClick = {
                                                val next = if (on) botConfig.enabledActions - act else botConfig.enabledActions + act
                                                botConfig = botConfig.copy(enabledActions = next)
                                            },
                                            label = { Text(act.name, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                Text("Mention Behavior", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.secondaryText)
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MentionBehavior.entries.forEach { mb ->
                                        FilterChip(
                                            selected = botConfig.mentionBehavior == mb,
                                            onClick = { botConfig = botConfig.copy(mentionBehavior = mb) },
                                            label = { Text(mb.name, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = botConfig.welcomeMessage,
                                    onValueChange = { botConfig = botConfig.copy(welcomeMessage = it) },
                                    label = { Text("Member Welcome Message") },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = botConfig.cooldownSeconds.toString(),
                                        onValueChange = { v -> botConfig = botConfig.copy(cooldownSeconds = (v.filter(Char::isDigit).toIntOrNull() ?: 0).coerceIn(0, 3600)) },
                                        label = { Text("Cooldown (s)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = botConfig.maximumResponsesPerWindow.toString(),
                                        onValueChange = { v -> botConfig = botConfig.copy(maximumResponsesPerWindow = (v.filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 500)) },
                                        label = { Text("Max/min") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = botConfig.botLoopMaxHops.toString(),
                                        onValueChange = { v -> botConfig = botConfig.copy(botLoopMaxHops = (v.filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 5)) },
                                        label = { Text("Max Hops") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Allow Reacting to Other Bots", fontSize = 13.sp)
                                    Switch(
                                        checked = botConfig.allowBotMessages,
                                        onCheckedChange = { botConfig = botConfig.copy(allowBotMessages = it) },
                                        colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                                    )
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Quiet Hours (UTC ${botConfig.quietHours.startHourUtc}:00–${botConfig.quietHours.endHourUtc}:00)", fontSize = 13.sp)
                                    Switch(
                                        checked = botConfig.quietHours.enabled,
                                        onCheckedChange = { botConfig = botConfig.copy(quietHours = botConfig.quietHours.copy(enabled = it)) },
                                        colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                                    )
                                }

                                HorizontalDivider(color = tokens.divider)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Keyword Rules (${botConfig.keywordRules.size})", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                    TextButton(onClick = { showAddRuleDialog = true }) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Add Rule")
                                    }
                                }
                                botConfig.keywordRules.forEach { rule ->
                                    Surface(shape = RoundedCornerShape(10.dp), color = tokens.surface, border = BorderStroke(0.6.dp, tokens.divider)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${rule.matchMode.name}: \"${rule.keyword}\"", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = tokens.primaryAccent)
                                                Text(rule.response, fontSize = 12.sp, color = tokens.primaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                            IconButton(onClick = {
                                                botConfig = botConfig.copy(keywordRules = botConfig.keywordRules.filterNot { it.ruleId == rule.ruleId && it.keyword == rule.keyword })
                                            }) {
                                                Icon(Icons.Default.Close, contentDescription = "Remove rule", tint = tokens.error)
                                            }
                                        }
                                    }
                                }

                                Button(
                                    enabled = !isSaving,
                                    onClick = {
                                        isSaving = true
                                        scope.launch {
                                            backend.updateBotConfiguration(botId, botConfig).onSuccess { saved ->
                                                botConfig = saved
                                                Toast.makeText(context, "Configuration saved (v${saved.configurationVersion})", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_LONG).show()
                                            }
                                            isSaving = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Save Configuration", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Group Assignment
                    item(key = "group_assignment") {
                        ZeroTraceSectionTag(label = "Authorized Groups (${assignedGroups.size})")
                        Spacer(modifier = Modifier.height(6.dp))
                        GlassCard(shape = config.shapes.cardShape) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (assignedGroups.isEmpty()) {
                                    Text("Not attached to any group yet.", fontSize = 12.5.sp, color = tokens.secondaryText)
                                } else {
                                    assignedGroups.forEach { (gId, gName) ->
                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text(gName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                                            TextButton(onClick = {
                                                scope.launch {
                                                    backend.removeBotFromGroup(gId, botId).onSuccess { loadAll() }
                                                        .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show() }
                                                }
                                            }) { Text("Detach", color = tokens.error) }
                                        }
                                    }
                                }
                                val assignedSet = assignedGroups.map { it.first }.toSet()
                                val attachable = permittedGroups.filter { it.groupId !in assignedSet }
                                if (attachable.isNotEmpty()) {
                                    HorizontalDivider(color = tokens.divider)
                                    Text("Attach to Permitted Group", fontSize = 12.sp, color = tokens.secondaryText)
                                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        attachable.forEach { g ->
                                            OutlinedButton(onClick = {
                                                scope.launch {
                                                    backend.addBotToGroup(g.groupId, botId).onSuccess {
                                                        Toast.makeText(context, "Attached to ${g.name}", Toast.LENGTH_SHORT).show()
                                                        loadAll()
                                                    }.onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                                                }
                                            }) {
                                                Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(g.name, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Manual Bot Send Console
                    if (assignedGroups.isNotEmpty()) {
                        item(key = "manual_bot_send") {
                            ZeroTraceSectionTag(label = "Manual Send Console")
                            Spacer(modifier = Modifier.height(6.dp))
                            GlassCard(shape = config.shapes.cardShape) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        assignedGroups.forEach { (gId, gName) ->
                                            FilterChip(selected = manualGroupId == gId, onClick = { manualGroupId = gId }, label = { Text(gName) })
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(
                                            BotActionType.SEND_TEXT,
                                            BotActionType.SEND_CONFIGURED_RESPONSE,
                                            BotActionType.ADMIN_APPROVED_CUSTOM_ACTION
                                        ).forEach { act ->
                                            FilterChip(selected = manualAction == act, onClick = { manualAction = act }, label = { Text(act.label, fontSize = 11.5.sp) })
                                        }
                                    }
                                    OutlinedTextField(
                                        value = manualText,
                                        onValueChange = { manualText = it },
                                        label = { Text("Message Payload") },
                                        minLines = 2,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        enabled = manualGroupId.isNotBlank() && manualText.trim().isNotBlank(),
                                        onClick = {
                                            scope.launch {
                                                backend.sendManualBotMessage(botId, manualGroupId, manualText.trim(), manualAction)
                                                    .onSuccess {
                                                        manualText = ""
                                                        Toast.makeText(context, "Dispatched bot message", Toast.LENGTH_SHORT).show()
                                                        loadAll()
                                                    }.onFailure { err ->
                                                        Toast.makeText(context, err.message ?: "Send failed", Toast.LENGTH_LONG).show()
                                                    }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = tokens.secondaryAccent, contentColor = tokens.onAccent),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Send Manual Message", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Activity Feed
                    item(key = "bot_activity_header") {
                        ZeroTraceSectionTag(label = "Recent Bot Activity (${activityLogs.size})")
                    }
                    items(activityLogs.take(25), key = { it.logId }) { entry ->
                        GlassCard(shape = config.shapes.cardShape) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(entry.action, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tokens.primaryAccent)
                                    Text(
                                        text = if (entry.timestamp > 0L) SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(entry.timestamp)) else "",
                                        fontSize = 11.sp,
                                        color = tokens.secondaryText
                                    )
                                }
                                Text("Outcome: ${entry.outcome} • Group: ${entry.groupId.ifBlank { "—" }}", fontSize = 11.5.sp, color = tokens.secondaryText)
                            }
                        }
                    }
                }
            }
        }
    }
}
