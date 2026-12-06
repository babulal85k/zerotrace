package com.connect.chat.ui.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.service.ConnectBackgroundService
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.getAvatarColor
import com.connect.chat.ui.components.QrCodeView
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.glassHeaderColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onBackClick: () -> Unit,
    onOpenPrivacyInfo: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    fun copyText(label: String, value: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
    }
    val tokens = LocalZeroTraceTokens.current
    val app = ConnectApp.instance
    val authManager = app.authManager

    val authState by authManager.authState.collectAsStateWithLifecycle()
    val isAppLockEnabled by app.appLockManager.isAppLockEnabled.collectAsStateWithLifecycle()
    val sendReadReceipts by app.chatPreferences.sendReadReceipts.collectAsStateWithLifecycle()
    val shareOnlineStatus by app.chatPreferences.shareOnlineStatus.collectAsStateWithLifecycle()
    val isBgRunning by ConnectBackgroundService.isRunning.collectAsStateWithLifecycle()

    val authed = authState as? AuthState.Authenticated
    val uid = authed?.uid ?: "local"
    val displayName = authed?.displayName ?: "ZeroTrace User"
    val email = authed?.email.orEmpty()
    val phone = authed?.phoneNumber.orEmpty()
    val statusMsg = authed?.statusMessage ?: "🔒 Storing chats strictly on this device"
    val avatarSeed = authed?.avatarSeed ?: uid
    val avatarPhotoPath = authed?.avatarPhotoPath
    val usernameSlug = remember(displayName, email) {
        val base = email.substringBefore("@").ifBlank { displayName }
            .lowercase()
            .replace(Regex("[^a-z0-9._-]"), "")
            .take(24)
        "@${base.ifBlank { uid.take(8) }}"
    }
    val primaryHandle = email.ifBlank { phone }.ifBlank { uid }
    val qrPayload = remember(uid, primaryHandle, displayName) {
        "zerotrace://user?uid=${Uri.encode(uid)}&id=${Uri.encode(primaryHandle)}&name=${Uri.encode(displayName.take(28))}"
    }

    var showEditDialog by remember { mutableStateOf(false) }
    var nameDraft by remember(displayName) { mutableStateOf(displayName) }
    var statusDraft by remember(statusMsg) { mutableStateOf(statusMsg) }
    var emailDraft by remember(email) { mutableStateOf(email) }
    var phoneDraft by remember(phone) { mutableStateOf(phone) }
    var seedDraft by remember(avatarSeed) { mutableStateOf(avatarSeed) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            authManager.updateProfilePhoto(uri)
        }
    }

    val presetSeeds = remember(uid) {
        listOf(uid, "emerald_0", "ocean_1", "violet_2", "rose_3", "amber_4", "indigo_6")
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Profile", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AvatarView(
                            name = nameDraft.ifBlank { displayName },
                            seed = seedDraft,
                            size = 62.dp,
                            isOnline = true,
                            photoPath = avatarPhotoPath
                        )
                        Column {
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Change Photo", fontSize = 12.sp, color = tokens.primaryAccent)
                            }
                            if (!avatarPhotoPath.isNullOrBlank()) {
                                TextButton(onClick = { authManager.updateProfilePhoto(null) }) {
                                    Text("Remove Photo", fontSize = 11.sp, color = tokens.error)
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presetSeeds.forEach { option ->
                            val selected = seedDraft == option
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(getAvatarColor(option))
                                    .border(if (selected) 2.5.dp else 1.dp, Color.White, CircleShape)
                                    .clickable { seedDraft = option },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = statusDraft,
                        onValueChange = { if (it.length <= 200) statusDraft = it },
                        label = { Text("About / Bio") },
                        maxLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = emailDraft,
                        onValueChange = { emailDraft = it },
                        label = { Text("Searchable Email ID") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phoneDraft,
                        onValueChange = { phoneDraft = it },
                        label = { Text("Searchable Mobile Number") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        authManager.updateProfile(nameDraft, statusDraft, emailDraft, phoneDraft, seedDraft)
                        showEditDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primaryAccent,
                        contentColor = Color(0xFF02281F)
                    )
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Profile",
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                        }
                    },
                    actions = {
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Profile", tint = tokens.primaryAccent)
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Default.Settings, contentDescription = "Account Settings", tint = tokens.primaryText)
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
                // Hero Profile Card
                item {
                    GlassCard(shape = ZeroTraceRadius.elevatedCardShape, elevated = true, selected = true) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                            ) {
                                AvatarView(
                                    name = displayName,
                                    seed = avatarSeed,
                                    size = 86.dp,
                                    isOnline = shareOnlineStatus,
                                    photoPath = avatarPhotoPath
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = displayName,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.primaryText
                            )
                            Text(
                                text = usernameSlug,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = tokens.primaryAccent
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = statusMsg,
                                fontSize = 13.sp,
                                color = tokens.secondaryText,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { showEditDialog = true },
                                    shape = ZeroTraceRadius.buttonShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.primaryAccent,
                                        contentColor = Color(0xFF02281F)
                                    )
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Edit Profile", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                OutlinedButton(
                                    onClick = onOpenPrivacyInfo,
                                    shape = ZeroTraceRadius.buttonShape,
                                    border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.45f))
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Device-Only", color = tokens.primaryAccent, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // Scannable QR Code Card
                item {
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.QrCode2, contentDescription = null, tint = tokens.primaryAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "ZeroTrace QR Code",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryText
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            QrCodeView(payload = qrPayload, size = 180.dp)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Share your ID ($primaryHandle) so trusted contacts can find and save you on ZeroTrace.",
                                fontSize = 12.sp,
                                color = tokens.secondaryText,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        copyText("ZeroTrace ID", primaryHandle)
                                        Toast.makeText(context, "Copied ZeroTrace ID", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = ZeroTraceRadius.buttonShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy ID", color = tokens.primaryAccent, fontSize = 13.sp)
                                }
                                Button(
                                    onClick = {
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Connect with me on ZeroTrace! Search my ID: $primaryHandle ($displayName)"
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share ZeroTrace Profile"))
                                    },
                                    shape = ZeroTraceRadius.buttonShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.primaryAccent,
                                        contentColor = Color(0xFF02281F)
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // Account Information
                item {
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "Account Information",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.primaryText
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            CopyableAccountRow(
                                label = "Firebase UID",
                                value = uid,
                                onCopy = {
                                    copyText("Firebase UID", uid)
                                    Toast.makeText(context, "UID copied", Toast.LENGTH_SHORT).show()
                                }
                            )
                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))
                            CopyableAccountRow(
                                label = "Searchable Email",
                                value = email.ifBlank { "Not linked" },
                                onCopy = if (email.isNotBlank()) {
                                    {
                                        copyText("Email", email)
                                        Toast.makeText(context, "Email copied", Toast.LENGTH_SHORT).show()
                                    }
                                } else null
                            )
                            HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 8.dp))
                            CopyableAccountRow(
                                label = "Searchable Mobile",
                                value = phone.ifBlank { "Not linked" },
                                onCopy = if (phone.isNotBlank()) {
                                    {
                                        copyText("Phone", phone)
                                        Toast.makeText(context, "Phone copied", Toast.LENGTH_SHORT).show()
                                    }
                                } else null
                            )
                        }
                    }
                }

                // Privacy Status Card
                item {
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = tokens.primaryAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Privacy Status",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryText
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            ProfileStatusRow("App Lock", if (isAppLockEnabled) "Enabled" else "Off")
                            ProfileStatusRow("Online Visibility", if (shareOnlineStatus) "Visible" else "Hidden")
                            ProfileStatusRow("Read Receipts", if (sendReadReceipts) "Enabled" else "Off")
                            ProfileStatusRow("Profile Photo", "Stored locally on device only")
                        }
                    }
                }

                // Linked Devices
                item {
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Devices, contentDescription = null, tint = tokens.primaryAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Linked Devices",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryText
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${Build.MANUFACTURER} ${Build.MODEL} (This Device)",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.primaryText
                                    )
                                    Text(
                                        text = "Android ${Build.VERSION.RELEASE} • Relay ${if (isBgRunning) "Active" else "Standby"}",
                                        fontSize = 12.sp,
                                        color = tokens.primaryAccent
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = tokens.primaryAccent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "PRIMARY",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.primaryAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = tokens.elevatedSurface.copy(alpha = 0.7f),
                                border = BorderStroke(0.5.dp, tokens.divider)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Info, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Multi-device linking is unavailable in Device-Only mode because chat history is never synced to the cloud.",
                                        fontSize = 11.5.sp,
                                        color = tokens.secondaryText
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        shape = ZeroTraceRadius.buttonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Full Account Settings", color = tokens.primaryAccent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyableAccountRow(label: String, value: String, onCopy: (() -> Unit)?) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, fontSize = 11.sp, color = tokens.secondaryText)
            Text(
                text = value,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = tokens.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onCopy != null) {
            IconButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy $label", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ProfileStatusRow(label: String, value: String) {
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
