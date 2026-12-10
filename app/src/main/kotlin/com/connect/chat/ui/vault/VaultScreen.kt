package com.connect.chat.ui.vault

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import com.connect.chat.ui.common.FeatureDisabledPlaceholder
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.connect.chat.ConnectApp
import com.connect.chat.R
import com.connect.chat.data.local.AppLockManager
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.PinVerificationResult
import com.connect.chat.data.local.VaultCryptoManager
import com.connect.chat.data.local.VaultEncryptionVerification
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.data.local.models.VaultCategory
import com.connect.chat.data.local.models.VaultFileItem
import com.connect.chat.monetization.model.MonetizationFeature
import com.connect.chat.monetization.model.VerifiedEntitlements
import com.connect.chat.ui.common.BiometricHelper
import com.connect.chat.ui.common.PinEntryDialog
import com.connect.chat.ui.common.formatLockoutDuration
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import kotlinx.coroutines.delay
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.themeGlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class VaultTabSection(val label: String, val category: VaultCategory?) {
    PROTECTED("Protected", null),
    PHOTOS("Photos", VaultCategory.PHOTOS),
    VIDEOS("Videos", VaultCategory.VIDEOS),
    DOCUMENTS("Documents", VaultCategory.DOCUMENTS),
    AUDIO("Audio", VaultCategory.AUDIO)
}

@Composable
fun VaultTabContent(
    storageStats: StorageStats,
    entitlements: VerifiedEntitlements = VerifiedEntitlements(),
    subscriptionsMenuEnabled: Boolean = true,
    isFeatureEnabled: Boolean = true,
    onUpgradeToPro: () -> Unit = {},
    onClearCache: () -> Unit,
    onReseedSampleData: () -> Unit
) {
    if (!isFeatureEnabled) {
        FeatureDisabledPlaceholder(
            title = "Encrypted Vault Disabled",
            message = "Vault access has been temporarily disabled by the administrator. Your encrypted files remain safely stored on this device.",
            icon = Icons.Default.Lock
        )
        return
    }
    val context = LocalContext.current
    val themeConfig = LocalThemeConfig.current
    val dims = themeConfig.dimensions
    val shapes = themeConfig.shapes
    val effects = themeConfig.effects
    val tokens = LocalZeroTraceTokens.current
    val app = ConnectApp.instance
    val repository = app.repository
    val appLockManager = app.appLockManager
    val scope = rememberCoroutineScope()
    val hasAdvancedStorage = entitlements.hasFeature(MonetizationFeature.ADVANCED_FILE_MANAGEMENT)

    val vaultFiles by repository.getVaultFilesFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val chatMedia by repository.getAllMediaMessagesFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val hasPinSet by appLockManager.hasPinSet.collectAsStateWithLifecycle()
    val isVaultLockEnabled by appLockManager.isVaultLockEnabled.collectAsStateWithLifecycle()
    val isVaultLocked by appLockManager.isVaultLocked.collectAsStateWithLifecycle()
    val isBiometricEnabled by appLockManager.isBiometricEnabled.collectAsStateWithLifecycle()

    if (isVaultLockEnabled && isVaultLocked) {
        VaultLockGate(
            isBiometricEnabled = isBiometricEnabled,
            appLockManager = appLockManager,
            onUnlocked = { appLockManager.unlockVault() }
        )
        return
    }

    var activeSection by remember { mutableStateOf(VaultTabSection.PROTECTED) }
    var isImporting by remember { mutableStateOf(false) }
    var showImportPickerDialog by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showPurgeConfirm by remember { mutableStateOf(false) }
    var itemPendingDelete by remember { mutableStateOf<VaultFileItem?>(null) }
    var verificationTarget by remember { mutableStateOf<Pair<VaultFileItem, VaultEncryptionVerification>?>(null) }
    var previewVaultFile by remember { mutableStateOf<Pair<VaultFileItem, File>?>(null) }
    var previewChatMedia by remember { mutableStateOf<Message?>(null) }

    val dateFormatter = remember { SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault()) }

    fun importUri(uri: Uri, forcedCategory: VaultCategory? = null) {
        scope.launch {
            isImporting = true
            val res = VaultCryptoManager.importAndEncryptUri(context, uri, forcedCategory)
            res.onSuccess { item ->
                repository.saveVaultFile(item)
                Toast.makeText(context, "Encrypted & saved to Vault: ${item.originalName}", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Failed to encrypt file", Toast.LENGTH_LONG).show()
            }
            isImporting = false
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importUri(uri)
    }

    val pickVisualLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) importUri(uri)
    }

    if (showSetPinDialog) {
        PinEntryDialog(
            title = if (hasPinSet) "Enable Vault Lock" else "Create Vault Lock PIN",
            subtitle = "Protect your encrypted Vault with a 4-6 digit PIN and biometrics.",
            isSettingNewPin = !hasPinSet,
            appLockManager = appLockManager,
            onDismiss = { showSetPinDialog = false },
            onSuccess = {
                showSetPinDialog = false
                appLockManager.setVaultLockEnabled(true)
                Toast.makeText(context, "Vault Lock enabled", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showImportPickerDialog) {
        AlertDialog(
            onDismissRequest = { showImportPickerDialog = false },
            title = { Text("Encrypt & Import to Vault", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Selected files are copied into private storage and encrypted on-device with AES-256-GCM (Android Keystore).",
                        fontSize = 12.5.sp,
                        color = tokens.secondaryText
                    )
                    Button(
                        onClick = {
                            showImportPickerDialog = false
                            pickVisualLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        shape = ZeroTraceRadius.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = tokens.onAccent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Import Photo or Video", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            showImportPickerDialog = false
                            openDocLauncher.launch(arrayOf("*/*"))
                        },
                        shape = ZeroTraceRadius.buttonShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Import Document / Audio / Any File", color = tokens.primaryAccent)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showImportPickerDialog = false }) { Text("Close") }
            }
        )
    }

    verificationTarget?.let { (item, report) ->
        AlertDialog(
            onDismissRequest = { verificationTarget = null },
            icon = {
                Icon(
                    Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = if (report.isEncrypted) tokens.primaryAccent else tokens.error
                )
            },
            title = { Text("Encryption Verification", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VerifyRow("File", item.originalName)
                    VerifyRow("Disk Status", if (report.isEncrypted) "Verified AES-256-GCM" else "Verification Failed")
                    VerifyRow("Header (.ztvault)", if (report.headerVerified) "ZTV1 Valid" else "Invalid")
                    VerifyRow("Cipher", report.algorithm)
                    VerifyRow("AndroidKeyStore Key", if (report.keyInAndroidKeystore) "Present (${report.keyAlias})" else "Missing")
                    VerifyRow("Random GCM IV", "${report.ivLengthBytes} bytes")
                    VerifyRow("Ciphertext + Tag", LocalMediaManager.formatFileSize(report.ciphertextBytes))
                }
            },
            confirmButton = {
                Button(
                    onClick = { verificationTarget = null },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    )
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    itemPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemPendingDelete = null },
            title = { Text("Delete Encrypted File?") },
            text = { Text("Permanently shred \"${target.originalName}\" from the encrypted Vault?") },
            confirmButton = {
                Button(
                    onClick = {
                        itemPendingDelete = null
                        scope.launch { repository.deleteVaultFile(target) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { itemPendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showPurgeConfirm) {
        AlertDialog(
            onDismissRequest = { showPurgeConfirm = false },
            title = { Text("Shred & Purge All Device Data?") },
            text = {
                Text("This permanently wipes all chats, contacts, call logs, chat media, and AES-256-GCM encrypted Vault files on this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPurgeConfirm = false
                        onClearCache()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) {
                    Text("Purge Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPurgeConfirm = false }) { Text("Cancel") }
            }
        )
    }

    previewVaultFile?.let { (item, tempFile) ->
        DecryptedVaultPreviewDialog(
            item = item,
            tempFile = tempFile,
            onExport = {
                scope.launch {
                    val res = VaultCryptoManager.exportDecryptedToDevice(context, item)
                    Toast.makeText(context, res.getOrElse { it.message ?: "Export failed" }, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = {
                previewVaultFile = null
                VaultCryptoManager.clearPreviewCache(context)
            }
        )
    }

    previewChatMedia?.let { msg ->
        ChatMediaQuickPreviewDialog(
            message = msg,
            onExport = {
                scope.launch {
                    val res = LocalMediaManager.saveMediaToPublicDevice(
                        context = context,
                        pathOrUri = msg.mediaLocalPath,
                        fileName = msg.mediaFileName,
                        mimeType = msg.mediaMimeType,
                        messageType = msg.type
                    )
                    Toast.makeText(context, res.getOrElse { it.message ?: "Export failed" }, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { previewChatMedia = null }
        )
    }

    val filteredVaultFiles = remember(vaultFiles, activeSection) {
        if (activeSection == VaultTabSection.PROTECTED) vaultFiles
        else vaultFiles.filter { it.category == activeSection.category }
    }

    val filteredChatMedia = remember(chatMedia, activeSection) {
        when (activeSection) {
            VaultTabSection.PROTECTED -> emptyList()
            VaultTabSection.PHOTOS -> chatMedia.filter { it.type == MessageType.IMAGE }
            VaultTabSection.VIDEOS -> chatMedia.filter { it.type == MessageType.VIDEO }
            VaultTabSection.DOCUMENTS -> chatMedia.filter { it.type == MessageType.FILE }
            VaultTabSection.AUDIO -> chatMedia.filter { it.type == MessageType.AUDIO }
        }
    }

    val visualGalleryChunks = remember(filteredChatMedia, activeSection) {
        if (activeSection == VaultTabSection.PHOTOS || activeSection == VaultTabSection.VIDEOS) {
            filteredChatMedia.chunked(2)
        } else {
            emptyList()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = dims.screenHorizontalPadding,
            end = dims.screenHorizontalPadding,
            top = 8.dp,
            bottom = dims.listBottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(dims.sectionGap)
    ) {
        // Bento Hero Vault Security Card
        item(key = "vault_hero") {
            GlassCard(
                shape = shapes.elevatedCardShape,
                elevated = true,
                selected = true,
                modifier = Modifier.themeGlow(
                    color = themeConfig.colors.glowColor,
                    alpha = (effects.componentGlowAlpha * 0.6f).coerceIn(0f, 0.22f)
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(tokens.primaryAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.EnhancedEncryption,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Encrypted Local Vault",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tokens.primaryText
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ZeroTraceStatusChip(text = "AES-256-GCM")
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${entitlements.tier.displayName} • ${entitlements.storageQuotaMb} MB quota",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.secondaryText
                                )
                            }
                        }
                        if (!hasAdvancedStorage && subscriptionsMenuEnabled) {
                            OutlinedButton(
                                onClick = onUpgradeToPro,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.75.dp, tokens.primaryAccent.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Expand", fontSize = 11.sp, color = tokens.primaryAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isVaultLockEnabled) tokens.warning.copy(alpha = 0.14f) else tokens.primaryAccent.copy(alpha = 0.14f),
                            border = BorderStroke(
                                0.7.dp,
                                if (isVaultLockEnabled) tokens.warning.copy(alpha = 0.45f) else tokens.primaryAccent.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (isVaultLockEnabled) appLockManager.lockVault()
                                    else showSetPinDialog = true
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isVaultLockEnabled) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = if (isVaultLockEnabled) "Lock Vault" else "Set Lock",
                                    tint = if (isVaultLockEnabled) tokens.warning else tokens.primaryAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isVaultLockEnabled) "Lock" else "Set Lock",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isVaultLockEnabled) tokens.warning else tokens.primaryAccent
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Files imported here are encrypted on disk with AES-256-GCM using a hardware-backed Android Keystore key. Chat media stays in sandboxed private storage.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = tokens.secondaryText
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(tokens.accentGradient)
                            .clickable(enabled = !isImporting) { showImportPickerDialog = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isImporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.onAccent
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Encrypting file...",
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.onAccent
                                )
                            } else {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    tint = tokens.onAccent,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Import & Encrypt File",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = tokens.onAccent
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bento 2x2 Storage Telemetry Grid
        item(key = "vault_metrics_hdr") {
            ZeroTraceSectionTag(
                label = "Storage Telemetry",
                trailing = "100% On-Device"
            )
        }

        item(key = "vault_metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VaultMetricCard(
                        title = "Encrypted Vault",
                        value = "${storageStats.vaultEncryptedFilesCount} files • ${LocalMediaManager.formatFileSize(storageStats.vaultEncryptedBytes)}",
                        icon = Icons.Default.Shield,
                        accent = tokens.primaryAccent,
                        modifier = Modifier.weight(1f)
                    )
                    VaultMetricCard(
                        title = "Chat Media Local",
                        value = LocalMediaManager.formatFileSize(storageStats.chatMediaBytes),
                        icon = Icons.Default.Image,
                        accent = tokens.secondaryAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VaultMetricCard(
                        title = "SQLite Chat DB",
                        value = "${storageStats.totalMessagesOnDevice} msgs • ${LocalMediaManager.formatFileSize(storageStats.databaseSizeBytes)}",
                        icon = Icons.Default.Storage,
                        accent = tokens.tertiaryAccent,
                        modifier = Modifier.weight(1f)
                    )
                    VaultMetricCard(
                        title = "Cloud Retention",
                        value = "0 Bytes",
                        icon = Icons.Default.CloudOff,
                        accent = tokens.success,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Custom Category Pill Bar
        item(key = "vault_sections") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VaultTabSection.entries.forEach { section ->
                    val count = when (section) {
                        VaultTabSection.PROTECTED -> vaultFiles.size
                        VaultTabSection.PHOTOS -> vaultFiles.count { it.category == VaultCategory.PHOTOS } +
                            chatMedia.count { it.type == MessageType.IMAGE }
                        VaultTabSection.VIDEOS -> vaultFiles.count { it.category == VaultCategory.VIDEOS } +
                            chatMedia.count { it.type == MessageType.VIDEO }
                        VaultTabSection.DOCUMENTS -> vaultFiles.count { it.category == VaultCategory.DOCUMENTS } +
                            chatMedia.count { it.type == MessageType.FILE }
                        VaultTabSection.AUDIO -> vaultFiles.count { it.category == VaultCategory.AUDIO } +
                            chatMedia.count { it.type == MessageType.AUDIO }
                    }
                    val selected = activeSection == section
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = if (selected) tokens.primaryAccent.copy(alpha = 0.16f) else tokens.surface.copy(alpha = 0.72f),
                        border = BorderStroke(
                            0.8.dp,
                            if (selected) tokens.primaryAccent.copy(alpha = 0.6f) else tokens.divider.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(13.dp))
                            .clickable { activeSection = section }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = section.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) tokens.primaryAccent else tokens.secondaryText
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$count",
                                style = ZeroTraceNumericStyle,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) tokens.primaryAccent else tokens.primaryText
                            )
                        }
                    }
                }
            }
        }

        if (filteredVaultFiles.isEmpty() && filteredChatMedia.isEmpty()) {
            item(key = "vault_empty", contentType = "vault_empty") {
                GlassCard(shape = ZeroTraceRadius.cardShape) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(tokens.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.EnhancedEncryption,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No ${activeSection.label.lowercase()} in Vault",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = tokens.primaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap \"Import & Encrypt File\" above to protect sensitive photos, videos, audio, or documents with AES-256-GCM.",
                            fontSize = 12.sp,
                            color = tokens.secondaryText
                        )
                    }
                }
            }
        }

        if (filteredVaultFiles.isNotEmpty()) {
            item(key = "hdr_encrypted", contentType = "section_header") {
                ZeroTraceSectionTag(
                    label = "AES-256-GCM Encrypted Files",
                    trailing = "${filteredVaultFiles.size}"
                )
            }
            items(filteredVaultFiles, key = { "vf_${it.id}" }, contentType = { "vault_encrypted_file" }) { item ->
                VaultEncryptedFileCard(
                    item = item,
                    formattedDate = dateFormatter.format(Date(item.createdAt)),
                    onPreview = {
                        scope.launch {
                            val res = VaultCryptoManager.decryptToTempPreviewFile(context, item)
                            res.onSuccess { file -> previewVaultFile = item to file }
                                .onFailure { Toast.makeText(context, it.message ?: "Decrypt failed", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    onVerify = {
                        scope.launch {
                            val report = VaultCryptoManager.verifyEncryption(item)
                            verificationTarget = item to report
                        }
                    },
                    onExport = {
                        scope.launch {
                            val res = VaultCryptoManager.exportDecryptedToDevice(context, item)
                            Toast.makeText(context, res.getOrElse { it.message ?: "Export failed" }, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDelete = { itemPendingDelete = item }
                )
            }
        }

        if (filteredChatMedia.isNotEmpty()) {
            item(key = "hdr_chat_media", contentType = "section_header") {
                ZeroTraceSectionTag(
                    label = "Device-Local Chat Media",
                    trailing = "${filteredChatMedia.size}"
                )
            }

            if (visualGalleryChunks.isNotEmpty()) {
                items(visualGalleryChunks, key = { chunk -> "vg_${chunk.first().id}" }, contentType = { "vault_gallery_row" }) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { msg ->
                            ChatMediaGalleryTile(
                                message = msg,
                                context = context,
                                onPreview = { previewChatMedia = msg },
                                onExport = {
                                    scope.launch {
                                        val res = LocalMediaManager.saveMediaToPublicDevice(
                                            context = context,
                                            pathOrUri = msg.mediaLocalPath,
                                            fileName = msg.mediaFileName,
                                            mimeType = msg.mediaMimeType,
                                            messageType = msg.type
                                        )
                                        Toast.makeText(context, res.getOrElse { it.message ?: "Export failed" }, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                items(filteredChatMedia, key = { "cm_${it.id}" }, contentType = { "vault_chat_media_card" }) { msg ->
                    ChatMediaVaultCard(
                        message = msg,
                        formattedDate = dateFormatter.format(Date(msg.timestamp)),
                        onPreview = { previewChatMedia = msg },
                        onExport = {
                            scope.launch {
                                val res = LocalMediaManager.saveMediaToPublicDevice(
                                    context = context,
                                    pathOrUri = msg.mediaLocalPath,
                                    fileName = msg.mediaFileName,
                                    mimeType = msg.mediaMimeType,
                                    messageType = msg.type
                                )
                                Toast.makeText(context, res.getOrElse { it.message ?: "Export failed" }, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }

        // Data Management Actions
        item(key = "vault_maintenance_hdr") {
            ZeroTraceSectionTag(label = "Data Lifecycle")
        }
        item(key = "vault_maintenance") {
            GlassCard(shape = ZeroTraceRadius.cardShape) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onReseedSampleData)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Reseed Sample Test Data", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tokens.primaryText)
                            Text("Restore demo conversations when local DB is empty", fontSize = 11.5.sp, color = tokens.secondaryText)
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
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.error.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = tokens.error, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Shred & Purge All Local Data", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tokens.error)
                            Text("Delete all SQLite messages, media & encrypted Vault files", fontSize = 11.5.sp, color = tokens.secondaryText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultLockGate(
    isBiometricEnabled: Boolean,
    appLockManager: AppLockManager,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val themeConfig = LocalThemeConfig.current
    val dims = themeConfig.dimensions
    val shapes = themeConfig.shapes
    val effects = themeConfig.effects
    val tokens = LocalZeroTraceTokens.current
    val scope = rememberCoroutineScope()
    val lockoutState by appLockManager.lockoutState.collectAsStateWithLifecycle()
    var pinInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        appLockManager.refreshLockoutState()
    }

    LaunchedEffect(lockoutState.isLockedOut, lockoutState.remainingLockoutMs) {
        if (lockoutState.isLockedOut) {
            delay(1_000L)
            appLockManager.refreshLockoutState()
        }
    }

    val keyguardManager = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val canBiometric = isBiometricEnabled && BiometricHelper.isBiometricOrCredentialAvailable(context)

    val credLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) onUnlocked()
    }

    fun triggerBio() {
        BiometricHelper.authenticate(
            context = context,
            title = "Unlock ZeroTrace Vault",
            subtitle = "Authenticate to view AES-256-GCM encrypted files",
            onSuccess = onUnlocked,
            onError = { msg -> errorText = msg },
            onFallbackToDeviceCredentialIntent = {
                @Suppress("DEPRECATION")
                val intent = keyguardManager?.createConfirmDeviceCredentialIntent(
                    "Unlock ZeroTrace Vault",
                    "Confirm your screen lock"
                )
                if (intent != null) credLauncher.launch(intent)
            }
        )
    }

    LaunchedEffect(canBiometric) {
        if (canBiometric) triggerBio()
    }

    val lockoutWarning = if (lockoutState.isLockedOut) {
        "Too many incorrect attempts. Try again in ${formatLockoutDuration(lockoutState.remainingLockoutMs)}."
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(dims.screenHorizontalPadding + 8.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            shape = shapes.elevatedCardShape,
            elevated = true,
            selected = true,
            modifier = Modifier.themeGlow(
                color = themeConfig.colors.glowColor,
                alpha = (effects.componentGlowAlpha * 0.6f).coerceIn(0f, 0.22f)
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(dims.cardInnerPaddingHorizontal + 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(tokens.primaryAccent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(30.dp))
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text("Vault Locked", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Enter your PIN or verify biometrics to unlock encrypted files.",
                    fontSize = 12.5.sp,
                    color = tokens.secondaryText
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { value ->
                        if (value.length <= 6 && value.all { it.isDigit() }) {
                            pinInput = value
                            errorText = null
                        }
                    },
                    label = { Text("Enter Vault PIN") },
                    enabled = !isVerifying,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                )
                val displayedError = lockoutWarning ?: errorText
                if (displayedError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(displayedError, fontSize = 12.sp, color = tokens.error)
                }
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    enabled = !isVerifying && !lockoutState.isLockedOut,
                    onClick = {
                        if (pinInput.length < 4) {
                            errorText = "Enter your 4-6 digit PIN."
                            return@Button
                        }
                        isVerifying = true
                        scope.launch {
                            val result = appLockManager.verifyPinAsync(pinInput)
                            isVerifying = false
                            when (result) {
                                is PinVerificationResult.Success -> {
                                    if (!result.migrationError.isNullOrBlank()) {
                                        Toast.makeText(context, result.migrationError, Toast.LENGTH_LONG).show()
                                    }
                                    pinInput = ""
                                    onUnlocked()
                                }
                                is PinVerificationResult.IncorrectPin -> {
                                    errorText = if (result.remainingLockoutMs > 0L) {
                                        "Too many incorrect attempts. Try again in ${formatLockoutDuration(result.remainingLockoutMs)}."
                                    } else {
                                        "Incorrect PIN"
                                    }
                                }
                                is PinVerificationResult.LockedOut -> {
                                    errorText = "Too many incorrect attempts. Try again in ${formatLockoutDuration(result.remainingLockoutMs)}."
                                }
                                is PinVerificationResult.CorruptedRecord,
                                is PinVerificationResult.NoPinSet -> {
                                    errorText = "Unable to verify PIN. Use biometrics or try again."
                                }
                            }
                        }
                    },
                    shape = ZeroTraceRadius.buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = tokens.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(if (isVerifying) "Verifying..." else "Unlock Vault", fontWeight = FontWeight.Bold)
                }
                if (canBiometric) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { triggerBio() },
                        enabled = !isVerifying,
                        shape = ZeroTraceRadius.buttonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = tokens.primaryAccent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Unlock with Biometrics", color = tokens.primaryAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    GlassCard(shape = ZeroTraceRadius.cardShape, modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                style = ZeroTraceNumericStyle,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(text = title, fontSize = 11.sp, color = tokens.secondaryText)
        }
    }
}

@Composable
private fun VaultEncryptedFileCard(
    item: VaultFileItem,
    formattedDate: String,
    onPreview: () -> Unit,
    onVerify: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val icon = when (item.category) {
        VaultCategory.PHOTOS -> Icons.Default.Image
        VaultCategory.VIDEOS -> Icons.Default.VideoFile
        VaultCategory.AUDIO -> Icons.Default.AudioFile
        VaultCategory.DOCUMENTS -> Icons.Default.Description
        VaultCategory.PROTECTED -> Icons.Default.EnhancedEncryption
    }

    GlassCard(
        shape = ZeroTraceRadius.cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(ZeroTraceRadius.cardShape)
            .clickable(onClick = onPreview)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(tokens.primaryAccent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(22.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.originalName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp,
                        color = tokens.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${LocalMediaManager.formatFileSize(item.sizeBytes)} • $formattedDate",
                        style = ZeroTraceNumericStyle,
                        fontSize = 11.5.sp,
                        color = tokens.secondaryText
                    )
                }
                ZeroTraceStatusChip(text = "AES-256-GCM")
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onVerify) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Verify", fontSize = 12.sp, color = tokens.primaryAccent)
                }
                TextButton(onClick = onExport) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = tokens.primaryText, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export", fontSize = 12.sp, color = tokens.primaryText)
                }
                TextButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = tokens.error, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", fontSize = 12.sp, color = tokens.error)
                }
            }
        }
    }
}

@Composable
private fun ChatMediaGalleryTile(
    message: Message,
    context: Context,
    onPreview: () -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    val isVideo = message.type == MessageType.VIDEO
    val cachedThumb = remember(message.mediaLocalPath, isVideo) {
        LocalMediaManager.getCachedPreviewBitmap(message.mediaLocalPath, isVideo = isVideo, maxDimension = 420)
    }
    val thumb by produceState<Bitmap?>(initialValue = cachedThumb, key1 = message.mediaLocalPath, key2 = isVideo) {
        value = LocalMediaManager.getCachedPreviewBitmap(message.mediaLocalPath, isVideo = isVideo, maxDimension = 420)
            ?: LocalMediaManager.loadPreviewBitmap(context, message.mediaLocalPath, isVideo = isVideo, maxDimension = 420)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = tokens.surface,
        border = BorderStroke(0.8.dp, tokens.divider),
        modifier = modifier
            .aspectRatio(1.05f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onPreview)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = message.mediaFileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tokens.elevatedSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Default.VideoFile else Icons.Default.Image,
                        contentDescription = null,
                        tint = tokens.secondaryAccent,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )

            if (isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }

            IconButton(
                onClick = onExport,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
            ) {
                Icon(Icons.Default.Download, contentDescription = "Export", tint = Color.White, modifier = Modifier.size(16.dp))
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = message.mediaFileName ?: if (isVideo) "Video" else "Photo",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = LocalMediaManager.formatFileSize(message.mediaSizeBytes ?: 0L),
                    style = ZeroTraceNumericStyle,
                    fontSize = 10.sp,
                    color = tokens.primaryAccent
                )
            }
        }
    }
}

@Composable
private fun ChatMediaVaultCard(
    message: Message,
    formattedDate: String,
    onPreview: () -> Unit,
    onExport: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val icon = when (message.type) {
        MessageType.IMAGE -> Icons.Default.Image
        MessageType.VIDEO -> Icons.Default.VideoFile
        MessageType.AUDIO -> Icons.Default.AudioFile
        else -> Icons.Default.Description
    }
    GlassCard(
        shape = ZeroTraceRadius.cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(ZeroTraceRadius.cardShape)
            .clickable(onClick = onPreview)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.secondaryAccent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = message.mediaFileName ?: message.content,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = tokens.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${LocalMediaManager.formatFileSize(message.mediaSizeBytes ?: 0L)} • $formattedDate • Device Local",
                    style = ZeroTraceNumericStyle,
                    fontSize = 11.sp,
                    color = tokens.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onExport) {
                Icon(Icons.Default.Download, contentDescription = "Export", tint = tokens.primaryAccent)
            }
        }
    }
}

@Composable
private fun DecryptedVaultPreviewDialog(
    item: VaultFileItem,
    tempFile: File,
    onExport: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val themeConfig = LocalThemeConfig.current
    val dims = themeConfig.dimensions
    val shapes = themeConfig.shapes
    val effects = themeConfig.effects
    val tokens = LocalZeroTraceTokens.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = Color.Black, modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.originalName, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Decrypted temporary preview • Wiped on close", color = tokens.primaryAccent, fontSize = 11.sp)
                    }
                    IconButton(onClick = onExport) {
                        Icon(Icons.Default.Download, contentDescription = "Export Decrypted", tint = Color.White)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when (item.category) {
                        VaultCategory.PHOTOS -> {
                            val bmp by produceState<Bitmap?>(initialValue = null, key1 = tempFile.absolutePath) {
                                value = withContext(Dispatchers.IO) {
                                    BitmapFactory.decodeFile(tempFile.absolutePath)
                                }
                            }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp!!.asImageBitmap(),
                                    contentDescription = item.originalName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text("Unable to decode image preview", color = Color.White)
                            }
                        }
                        VaultCategory.VIDEOS, VaultCategory.AUDIO -> {
                            val exoPlayer = remember(tempFile.absolutePath) {
                                ExoPlayer.Builder(context).build().apply {
                                    setMediaItem(MediaItem.fromUri(Uri.fromFile(tempFile)))
                                    prepare()
                                    playWhenReady = true
                                }
                            }
                            DisposableEffect(exoPlayer) {
                                onDispose { exoPlayer.release() }
                            }
                            AndroidView(
                                factory = { ctx ->
                                    (LayoutInflater.from(ctx).inflate(R.layout.view_exo_texture_player, null) as PlayerView).apply {
                                        player = exoPlayer
                                        useController = true
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        VaultCategory.DOCUMENTS, VaultCategory.PROTECTED -> {
                            val textSnippet by produceState<String?>(initialValue = null, key1 = tempFile.absolutePath) {
                                value = withContext(Dispatchers.IO) {
                                    if (item.mimeType.startsWith("text/") || item.originalName.endsWith(".txt", true)) {
                                        runCatching { tempFile.readText().take(4000) }.getOrNull()
                                    } else {
                                        null
                                    }
                                }
                            }
                            if (textSnippet != null) {
                                Surface(
                                    color = tokens.surface,
                                    shape = ZeroTraceRadius.cardShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp)
                                ) {
                                    Text(
                                        text = textSnippet!!,
                                        color = tokens.primaryText,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                                    Icon(Icons.Default.Description, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(56.dp))
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(item.originalName, color = Color.White, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = {
                                            runCatching {
                                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
                                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                                    setDataAndType(uri, item.mimeType)
                                                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(intent)
                                            }.onFailure {
                                                Toast.makeText(context, "No viewer installed for ${item.mimeType}", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Open with Viewer", fontWeight = FontWeight.Bold)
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

@Composable
private fun ChatMediaQuickPreviewDialog(
    message: Message,
    onExport: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val themeConfig = LocalThemeConfig.current
    val dims = themeConfig.dimensions
    val shapes = themeConfig.shapes
    val effects = themeConfig.effects
    val tokens = LocalZeroTraceTokens.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = Color.Black, modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Text(
                        text = message.mediaFileName ?: "Chat Media",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = onExport) {
                        Icon(Icons.Default.Download, contentDescription = "Export", tint = Color.White)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when (message.type) {
                        MessageType.IMAGE -> {
                            val bmp by produceState<Bitmap?>(initialValue = null, key1 = message.mediaLocalPath) {
                                value = LocalMediaManager.loadPreviewBitmap(context, message.mediaLocalPath, isVideo = false)
                            }
                            if (bmp != null) {
                                Image(bitmap = bmp!!.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                            }
                        }
                        MessageType.VIDEO, MessageType.AUDIO -> {
                            val uri = remember(message.mediaLocalPath) {
                                message.mediaLocalPath?.let { LocalMediaManager.resolvePlayableUri(context, it) }
                            }
                            if (uri != null) {
                                val exoPlayer = remember(uri) {
                                    ExoPlayer.Builder(context).build().apply {
                                        setMediaItem(MediaItem.fromUri(uri))
                                        prepare()
                                        playWhenReady = true
                                    }
                                }
                                DisposableEffect(exoPlayer) { onDispose { exoPlayer.release() } }
                                AndroidView(
                                    factory = { ctx ->
                                        (LayoutInflater.from(ctx).inflate(R.layout.view_exo_texture_player, null) as PlayerView).apply {
                                            player = exoPlayer
                                            useController = true
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        else -> {
                            Button(
                                onClick = {
                                    LocalMediaManager.openWithSystemViewer(context, message.mediaLocalPath, message.mediaMimeType)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                            ) {
                                Text("Open Externally", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerifyRow(label: String, value: String) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 12.sp, color = tokens.secondaryText)
        Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
    }
}
