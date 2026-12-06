package com.connect.chat.ui.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.VaultCryptoManager
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.glassHeaderColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageManagementScreen(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val app = ConnectApp.instance
    val repository = app.repository
    val prefs = app.chatPreferences
    val scope = rememberCoroutineScope()

    val stats by repository.getStorageStatsFlow().collectAsStateWithLifecycle(
        initialValue = StorageStats(0, 0, 0, 0L, 0L)
    )
    val autoDownload by prefs.autoDownloadMedia.collectAsStateWithLifecycle()
    var showPurgeConfirm by remember { mutableStateOf(false) }

    if (showPurgeConfirm) {
        AlertDialog(
            onDismissRequest = { showPurgeConfirm = false },
            title = { Text("Shred & Purge All Local Data?") },
            text = { Text("Deletes all conversations, messages, call logs, chat media, and encrypted Vault files from this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        showPurgeConfirm = false
                        scope.launch {
                            repository.clearDeviceData()
                            Toast.makeText(context, "All local data purged", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) {
                    Text("Purge")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPurgeConfirm = false }) { Text("Cancel") }
            }
        )
    }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Storage & Media", fontWeight = FontWeight.Bold, color = tokens.primaryText) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = glassHeaderColor(tokens.isDark))
                )
            }
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    GlassCard(shape = ZeroTraceRadius.elevatedCardShape, elevated = true) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Storage, contentDescription = null, tint = tokens.primaryAccent)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Device Storage Breakdown", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            StorageRow("SQLite Database", LocalMediaManager.formatFileSize(stats.databaseSizeBytes))
                            StorageRow("AES-256-GCM Vault", "${stats.vaultEncryptedFilesCount} files (${LocalMediaManager.formatFileSize(stats.vaultEncryptedBytes)})")
                            StorageRow("Chat Media Files", LocalMediaManager.formatFileSize(stats.chatMediaBytes))
                            StorageRow("Messages / Chats / Calls", "${stats.totalMessagesOnDevice} / ${stats.totalConversations} / ${stats.totalCallRecords}")
                            StorageRow("Cloud Message Retention", "0 Bytes (Ephemeral relay)")
                        }
                    }
                }

                item {
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-Save Incoming Relay Media", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                                Text(
                                    text = "Automatically stores incoming transit media locally before Firebase deletes it",
                                    fontSize = 11.5.sp,
                                    color = tokens.secondaryText
                                )
                            }
                            Switch(
                                checked = autoDownload,
                                onCheckedChange = { prefs.setAutoDownloadMedia(it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
                            )
                        }
                    }
                }

                item {
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        VaultCryptoManager.clearPreviewCache(context)
                                        Toast.makeText(context, "Temporary preview cache cleared", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CleaningServices, contentDescription = null, tint = tokens.primaryAccent)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Clear Preview Cache", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tokens.primaryText)
                                    Text("Removes temporary decrypted preview files", fontSize = 11.5.sp, color = tokens.secondaryText)
                                }
                            }
                            HorizontalDivider(color = tokens.divider)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            repository.seedSampleData()
                                            Toast.makeText(context, "Sample test data reseeded", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = tokens.primaryAccent)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Reseed Sample Data", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tokens.primaryText)
                                    Text("Restore demo contacts & chats when database is empty", fontSize = 11.5.sp, color = tokens.secondaryText)
                                }
                            }
                            HorizontalDivider(color = tokens.divider)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showPurgeConfirm = true }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = tokens.error)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Shred & Purge Local Data", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tokens.error)
                                    Text("Permanently wipe SQLite DB, media, and encrypted Vault", fontSize = 11.5.sp, color = tokens.secondaryText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageRow(label: String, value: String) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 13.sp, color = tokens.secondaryText)
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
    }
}
