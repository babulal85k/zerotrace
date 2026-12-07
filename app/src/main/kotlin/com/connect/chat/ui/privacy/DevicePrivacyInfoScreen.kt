package com.connect.chat.ui.privacy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicePrivacyInfoScreen(
    onBackClick: () -> Unit,
    onOpenEncryptionInfo: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val app = ConnectApp.instance
    val storageStats by app.repository.getStorageStatsFlow().collectAsStateWithLifecycle(
        initialValue = StorageStats(0, 0, 0, 0L, 0L)
    )

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Device-Only Architecture",
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = tokens.primaryText
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = glassHeaderColor(tokens.isDark)
                    )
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
                    GlassCard(shape = ZeroTraceRadius.elevatedCardShape, elevated = true, selected = true) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(tokens.primaryAccent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = tokens.primaryAccent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "What \"Device-Only\" Means",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.primaryText
                                    )
                                    Text(
                                        text = "Verified storage & relay transparency",
                                        fontSize = 12.sp,
                                        color = tokens.primaryAccent
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "ZeroTrace does not store your chat history or call logs on a cloud backup server. Below is the exact breakdown of what lives strictly on your phone vs. what crosses Firebase Realtime Database.",
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = tokens.secondaryText
                            )
                        }
                    }
                }

                item {
                    PrivacyLayerCard(
                        icon = Icons.Default.PhoneAndroid,
                        accent = tokens.primaryAccent,
                        badge = "LOCAL SANDBOXED",
                        title = "Chats, Contacts & Call Logs (On-Device SQLite)",
                        description = "Stored in connect_device_vault.db inside Android's private app sandbox (${storageStats.totalMessagesOnDevice} messages, ${storageStats.totalConversations} chats, ${LocalMediaManager.formatFileSize(storageStats.databaseSizeBytes)}). Protected by OS app sandboxing — SQLCipher database encryption is not currently enabled."
                    )
                }

                item {
                    PrivacyLayerCard(
                        icon = Icons.Default.EnhancedEncryption,
                        accent = tokens.primaryAccent,
                        badge = "AES-256-GCM",
                        title = "Protected Vault Files (Android Keystore)",
                        description = "Files imported into the Vault tab (${storageStats.vaultEncryptedFilesCount} files, ${LocalMediaManager.formatFileSize(storageStats.vaultEncryptedBytes)}) are encrypted on disk with AES-256-GCM using a key stored in AndroidKeyStore."
                    )
                }

                item {
                    PrivacyLayerCard(
                        icon = Icons.Default.SwapHoriz,
                        accent = tokens.warning,
                        badge = "EPHEMERAL RELAY",
                        title = "Message & Status Transit (/transit, /live)",
                        description = "Outgoing messages, media payloads, and live typing indicators travel briefly through Firebase RTDB to reach your recipient and are deleted from Firebase upon delivery/disconnect (0 bytes retained long-term)."
                    )
                }

                item {
                    PrivacyLayerCard(
                        icon = Icons.Default.CloudQueue,
                        accent = tokens.secondaryAccent,
                        badge = "FIREBASE METADATA",
                        title = "Directory, Presence & WebRTC Signaling",
                        description = "Your searchable profile (/users: name, email, phone, bio), online/last-seen status (/presence), active call offers/ICE candidates (/calls), and session audit logs (/activity) are stored in Firebase RTDB so contacts can discover and call you. Profile photos stay local on your device."
                    )
                }

                item {
                    Button(
                        onClick = onOpenEncryptionInfo,
                        shape = ZeroTraceRadius.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = tokens.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Inspect Encryption & Keystore Status", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncryptionInfoScreen(
    onBackClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val hasVaultKey = remember { VaultCryptoManager.hasKeystoreKey() }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Encryption & Security Info",
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = tokens.primaryText
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = glassHeaderColor(tokens.isDark)
                    )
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
                                Icon(Icons.Default.Key, contentDescription = null, tint = tokens.primaryAccent)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Cryptographic Verification",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryText
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            EncryptionSpecRow("Vault File Cipher", "AES-256-GCM (NoPadding)", tokens.primaryAccent)
                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))
                            EncryptionSpecRow("Vault Key Storage", "AndroidKeyStore (${VaultCryptoManager.KEY_ALIAS})", tokens.primaryAccent)
                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))
                            EncryptionSpecRow(
                                "Master Key Provisioned",
                                if (hasVaultKey) "Active in Keystore" else "Created on first Vault import",
                                if (hasVaultKey) tokens.primaryAccent else tokens.warning
                            )
                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))
                            EncryptionSpecRow("App / Vault Lock Hash", "PBKDF2-HMAC-SHA256 + OS BiometricPrompt", tokens.primaryAccent)
                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))
                            EncryptionSpecRow("Voice & Video Transport", "WebRTC DTLS-SRTP + TLS", tokens.success)
                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))
                            EncryptionSpecRow("Relay Transport", "HTTPS / TLS (Firebase RTDB)", tokens.secondaryAccent)
                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))
                            EncryptionSpecRow("Chat DB Encryption", "OS Sandbox Only (No SQLCipher)", tokens.warning)
                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))
                            EncryptionSpecRow("Chat E2EE Payload Layer", "Not yet enabled in transit", tokens.warning)
                        }
                    }
                }

                item {
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                tint = tokens.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "For full transparency: Files inside the Vault tab are genuinely encrypted with AES-256-GCM. Messages in SQLite rely on Android's private filesystem sandbox and TLS during Firebase transit; end-to-end Signal/X25519 payload encryption and SQLCipher require additional backend key-exchange work.",
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = tokens.secondaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyLayerCard(
    icon: ImageVector,
    accent: Color,
    badge: String,
    title: String,
    description: String
) {
    val tokens = LocalZeroTraceTokens.current
    GlassCard(shape = ZeroTraceRadius.cardShape) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryText,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accent.copy(alpha = 0.14f),
                border = BorderStroke(0.5.dp, accent.copy(alpha = 0.35f))
            ) {
                Text(
                    text = badge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = tokens.secondaryText
            )
        }
    }
}

@Composable
private fun EncryptionSpecRow(label: String, value: String, valueColor: Color) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 12.5.sp, color = tokens.secondaryText, modifier = Modifier.weight(0.46f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.weight(0.54f)
        ) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = valueColor, modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(text = value, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
        }
    }
}
