package com.connect.chat.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.ai.SmartReplyStyle
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.firebase.FirebaseConnectionStatus
import com.connect.chat.data.local.AccentColorOption
import com.connect.chat.data.local.AppLockManager
import com.connect.chat.data.local.ChatPreferences
import com.connect.chat.data.local.ChatWallpaperOption
import com.connect.chat.data.local.FontScaleOption
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.ThemeModeOption
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.DiscoverabilityVisibility
import com.connect.chat.data.local.models.ProfilePhotoVisibility
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.monetization.model.MonetizationFeature
import com.connect.chat.service.ConnectBackgroundService
import com.connect.chat.ui.chat.SmartReplyConsentDialog
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.common.BiometricHelper
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.common.PinEntryDialog
import com.connect.chat.ui.common.getAvatarColor
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.subscription.ProUpgradeSheet
import com.connect.chat.ui.theme.AnimationLevel
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.blueGlow

private tailrec fun Context.findSettingsActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findSettingsActivity()
    else -> null
}

@Composable
fun SettingsTabContent(
    firebaseStatus: FirebaseConnectionStatus,
    authState: AuthState,
    appLockManager: AppLockManager,
    chatPreferences: ChatPreferences,
    isAppLockEnabled: Boolean,
    hasPinSet: Boolean,
    defaultRealtimeText: Boolean,
    onOpenProfile: () -> Unit,
    onOpenBlockedContacts: () -> Unit,
    onOpenStorageManagement: () -> Unit,
    onOpenEncryptionInfo: () -> Unit,
    onOpenPrivacyInfo: () -> Unit,
    onUpdateProfile: (name: String, status: String, email: String?, phone: String?, avatarSeed: String) -> Unit,
    onUpdateProfilePhoto: (Uri?) -> Unit,
    onUpdateContactIds: (email: String?, phone: String?) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    isDeletingAccount: Boolean = false,
    onUpdateDiscoverability: ((DiscoverabilitySettings) -> Unit)? = null,
    onUpdateProfilePhotoVisibility: ((ProfilePhotoVisibility) -> Unit)? = null,
    onOpenInviteFriends: () -> Unit = {},
    onOpenPlans: () -> Unit = {},
    onOpenSubscriptionStatus: () -> Unit = {},
    onOpenBusinessAccount: () -> Unit = {},
    onOpenBusinessDiscovery: () -> Unit = {},
    onOpenAppearanceSettings: () -> Unit = {},
    onOpenBotManager: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findSettingsActivity() }
    val tokens = LocalZeroTraceTokens.current
    val themeConfig = LocalThemeConfig.current
    val uriHandler = LocalUriHandler.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val app = ConnectApp.instance
    val repository = app.repository
    val relayManager = app.firebaseRelay

    val authed = authState as? AuthState.Authenticated
    val displayName = authed?.displayName ?: "ZeroTrace User"
    val statusMessage = authed?.statusMessage ?: "🔒 Storing chats strictly on this device"
    val userEmail = authed?.email.orEmpty()
    val userPhone = authed?.phoneNumber.orEmpty()
    val handle = userEmail.ifBlank { userPhone }.ifBlank { "Local Account" }
    val internalUid = authed?.uid.orEmpty()
    val defaultOpaqueSeed = PublicIdentityUtils.opaqueAvatarSeed(internalUid)
    val currentAvatarSeed = PublicIdentityUtils.opaqueAvatarSeed(internalUid, authed?.avatarSeed)
    val avatarPhotoPath = authed?.avatarPhotoPath

    val isBgServiceRunning by ConnectBackgroundService.isRunning.collectAsStateWithLifecycle()
    val isBiometricEnabled by appLockManager.isBiometricEnabled.collectAsStateWithLifecycle()
    val isVaultLockEnabled by appLockManager.isVaultLockEnabled.collectAsStateWithLifecycle()
    val wakeOnMessage by chatPreferences.wakeScreenOnMessage.collectAsStateWithLifecycle()
    val showLockscreenPreview by chatPreferences.showLockscreenPreview.collectAsStateWithLifecycle()
    val sendReadReceipts by chatPreferences.sendReadReceipts.collectAsStateWithLifecycle()
    val shareOnlineStatus by chatPreferences.shareOnlineStatus.collectAsStateWithLifecycle()
    val shareLastSeen by chatPreferences.shareLastSeen.collectAsStateWithLifecycle()
    val autoDownloadMedia by chatPreferences.autoDownloadMedia.collectAsStateWithLifecycle()
    val defaultDisappearing by chatPreferences.defaultDisappearingTimer.collectAsStateWithLifecycle()
    val accentColor by chatPreferences.accentColor.collectAsStateWithLifecycle()
    val wallpaper by chatPreferences.chatWallpaper.collectAsStateWithLifecycle()
    val reduceAnimations by chatPreferences.reduceAnimations.collectAsStateWithLifecycle()
    val themeCustomization by app.themeManager.customization.collectAsStateWithLifecycle()
    val discoverability by chatPreferences.discoverabilitySettings.collectAsStateWithLifecycle()
    val profilePhotoVisibility by chatPreferences.profilePhotoVisibility.collectAsStateWithLifecycle()
    val smartReplySettings by chatPreferences.smartReplySettings.collectAsStateWithLifecycle()
    val blockedContacts by repository.getBlockedContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val storageStats by repository.getStorageStatsFlow().collectAsStateWithLifecycle(
        initialValue = StorageStats(0, 0, 0, 0L, 0L)
    )
    val userSubscription by relayManager.currentUserSubscription.collectAsStateWithLifecycle()
    val systemConfig by relayManager.systemConfig.collectAsStateWithLifecycle()
    val verifiedEntitlements by app.entitlementService.entitlements.collectAsStateWithLifecycle()
    val adConfig by app.entitlementService.adConfiguration.collectAsStateWithLifecycle()
    val consentPrefs by app.adManager.consentPreferences.collectAsStateWithLifecycle()
    val hasDisappearingTimers = verifiedEntitlements.hasFeature(MonetizationFeature.DISAPPEARING_TIMERS)
    val hasLiveText = verifiedEntitlements.hasFeature(MonetizationFeature.LIVE_TEXT)

    var hasNotifPerm by remember { mutableStateOf(PermissionUtils.hasNotificationPermission(context)) }
    var hasFullScreenPerm by remember { mutableStateOf(PermissionUtils.canUseFullScreenIntent(context)) }
    var isBatteryUnrestricted by remember { mutableStateOf(PermissionUtils.isIgnoringBatteryOptimizations(context)) }
    val biometricAvailable = remember(context) { BiometricHelper.isBiometricOrCredentialAvailable(context) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = PermissionUtils.hasNotificationPermission(context)
                hasFullScreenPerm = PermissionUtils.canUseFullScreenIntent(context)
                isBatteryUnrestricted = PermissionUtils.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted || PermissionUtils.hasNotificationPermission(context)
    }

    val profilePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) onUpdateProfilePhoto(uri)
    }

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showEditIdsDialog by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var pendingPinPurpose by remember { mutableStateOf("pin") }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showAccentDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showFontScaleDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showLinkedDevicesDialog by remember { mutableStateOf(false) }
    var showWhoCanFindMeDialog by remember { mutableStateOf(false) }
    var showProfilePhotoVisibilityDialog by remember { mutableStateOf(false) }
    var showSmartReplyConsentDialog by remember { mutableStateOf(false) }
    var showSmartReplyStyleDialog by remember { mutableStateOf(false) }
    var proUpgradeFeature by remember { mutableStateOf<String?>(null) }

    var nameDraft by remember(displayName) { mutableStateOf(displayName) }
    var statusDraft by remember(statusMessage) { mutableStateOf(statusMessage) }
    var emailDraft by remember(userEmail) { mutableStateOf(userEmail) }
    var phoneDraft by remember(userPhone) { mutableStateOf(userPhone) }
    var avatarSeedDraft by remember(currentAvatarSeed) { mutableStateOf(currentAvatarSeed) }

    val presetAvatarSeeds = remember(defaultOpaqueSeed) {
        listOf(defaultOpaqueSeed, "blue_0", "cyan_1", "navy_2", "sky_3", "cobalt_4", "arctic_5")
    }

    if (showEditProfileDialog) {
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = { Text("Edit Profile", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AvatarView(name = nameDraft.ifBlank { displayName }, seed = avatarSeedDraft, size = 60.dp, isOnline = true, photoPath = avatarPhotoPath)
                        Column {
                            OutlinedButton(
                                onClick = { profilePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Change Photo", fontSize = 12.sp, color = tokens.primaryAccent)
                            }
                            if (!avatarPhotoPath.isNullOrBlank()) {
                                TextButton(onClick = { onUpdateProfilePhoto(null) }) {
                                    Text("Remove Photo", fontSize = 11.sp, color = tokens.error)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presetAvatarSeeds.forEach { seedOption ->
                            val selected = avatarSeedDraft == seedOption
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(getAvatarColor(seedOption))
                                    .border(if (selected) 2.5.dp else 1.dp, Color.White, CircleShape)
                                    .clickable { avatarSeedDraft = seedOption },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    OutlinedTextField(value = nameDraft, onValueChange = { nameDraft = it }, label = { Text("Display Name") }, singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = statusDraft, onValueChange = { if (it.length <= 200) statusDraft = it }, label = { Text("About / Bio") }, maxLines = 2, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = emailDraft, onValueChange = { emailDraft = it }, label = { Text("Searchable Email ID") }, singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phoneDraft, onValueChange = { phoneDraft = it }, label = { Text("Searchable Mobile") }, singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(nameDraft, statusDraft, emailDraft, phoneDraft, avatarSeedDraft)
                        showEditProfileDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                ) { Text("Save", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showEditProfileDialog = false }) { Text("Cancel") } }
        )
    }

    if (showEditIdsDialog) {
        AlertDialog(
            onDismissRequest = { showEditIdsDialog = false },
            title = { Text("Searchable Identifiers", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Contacts can look up your account using these identifiers.", fontSize = 12.sp, color = tokens.secondaryText)
                    OutlinedTextField(value = emailDraft, onValueChange = { emailDraft = it }, label = { Text("Email ID") }, singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phoneDraft, onValueChange = { phoneDraft = it }, label = { Text("Mobile Number") }, singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateContactIds(emailDraft, phoneDraft)
                        showEditIdsDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                ) { Text("Save", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showEditIdsDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSetPinDialog) {
        val isDisablingAppLock = pendingPinPurpose == "disable_app"
        val isDisablingVaultLock = pendingPinPurpose == "disable_vault"
        val isDisablingLock = isDisablingAppLock || isDisablingVaultLock
        val changingExistingPin = hasPinSet && pendingPinPurpose == "pin"
        val dialogTitle = when {
            isDisablingAppLock -> "Disable App Lock"
            isDisablingVaultLock -> "Disable Vault Lock"
            hasPinSet -> "Change Lock PIN"
            else -> "Set Lock PIN"
        }
        val dialogSubtitle = when {
            isDisablingAppLock -> "Verify your PIN or biometrics to disable App Lock."
            isDisablingVaultLock -> "Verify your PIN or biometrics to disable Vault Lock."
            changingExistingPin -> "Verify your current PIN or biometrics before choosing a new PIN."
            else -> "Use this 4-6 digit PIN for App Lock, Chat Lock, and Encrypted Vault Lock."
        }
        PinEntryDialog(
            title = dialogTitle,
            subtitle = dialogSubtitle,
            isSettingNewPin = !hasPinSet && !isDisablingLock,
            isChangingPin = changingExistingPin,
            appLockManager = appLockManager,
            onVerifyExistingPin = when {
                isDisablingAppLock -> { pin -> appLockManager.disableAppLockWithPinAsync(pin) }
                isDisablingVaultLock -> { pin -> appLockManager.disableVaultLockWithPinAsync(pin) }
                else -> null
            },
            onBiometricVerified = when {
                isDisablingAppLock -> { -> appLockManager.disableAppLockAfterBiometricAuth() }
                isDisablingVaultLock -> { -> appLockManager.disableVaultLockAfterBiometricAuth() }
                else -> null
            },
            onDismiss = {
                showSetPinDialog = false
                pendingPinPurpose = "pin"
            },
            onSuccess = {
                showSetPinDialog = false
                when (pendingPinPurpose) {
                    "app" -> appLockManager.setAppLockEnabled(true)
                    "vault" -> appLockManager.setVaultLockEnabled(true)
                }
                pendingPinPurpose = "pin"
            }
        )
    }

    if (showDisappearingDialog) {
        val options = listOf("Off" to 0L, "10 Seconds" to 10_000L, "1 Minute" to 60_000L, "1 Hour" to 3_600_000L, "24 Hours" to 86_400_000L)
        OptionPickerDialog(
            title = "Default Disappearing Timer",
            options = options.map { it.first to (defaultDisappearing == it.second) },
            onSelect = { index ->
                chatPreferences.setDefaultDisappearingTimer(options[index].second)
                showDisappearingDialog = false
            },
            onDismiss = { showDisappearingDialog = false }
        )
    }

    if (showThemeDialog) {
        val entries = ThemeModeOption.entries
        OptionPickerDialog(
            title = "Brightness Mode",
            options = entries.map { it.label to (it == themeCustomization.themeMode) },
            onSelect = { idx ->
                val chosen = entries[idx]
                chatPreferences.setThemeMode(chosen)
                app.themeManager.setThemeMode(chosen)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showAccentDialog) {
        val entries = AccentColorOption.entries
        OptionPickerDialog(
            title = "Accent Color",
            options = entries.map { it.label to (it == accentColor) },
            onSelect = { idx ->
                val chosen = entries[idx]
                chatPreferences.setAccentColor(chosen)
                app.themeManager.setCustomPrimaryAccent(chosen.hex)
                showAccentDialog = false
            },
            onDismiss = { showAccentDialog = false }
        )
    }

    if (showWallpaperDialog) {
        val entries = ChatWallpaperOption.entries
        OptionPickerDialog(
            title = "Chat & Surface Wallpaper",
            options = entries.map { it.label to (it == wallpaper) },
            onSelect = { idx ->
                chatPreferences.setChatWallpaper(entries[idx])
                showWallpaperDialog = false
            },
            onDismiss = { showWallpaperDialog = false }
        )
    }

    if (showFontScaleDialog) {
        val entries = FontScaleOption.entries
        OptionPickerDialog(
            title = "Font Size",
            options = entries.map { it.label to (it == themeCustomization.fontScale) },
            onSelect = { idx ->
                val chosen = entries[idx]
                chatPreferences.setFontScale(chosen)
                app.themeManager.setFontScale(chosen)
                showFontScaleDialog = false
            },
            onDismiss = { showFontScaleDialog = false }
        )
    }

    if (showSmartReplyStyleDialog) {
        val entries = SmartReplyStyle.entries
        OptionPickerDialog(
            title = "Smart Reply Style",
            options = entries.map { "${it.label} — ${it.description}" to (it == smartReplySettings.preferredStyle) },
            onSelect = { idx ->
                chatPreferences.setSmartReplyStyle(entries[idx])
                showSmartReplyStyleDialog = false
            },
            onDismiss = { showSmartReplyStyleDialog = false }
        )
    }

    if (showSmartReplyConsentDialog) {
        SmartReplyConsentDialog(
            onGrantConsentAndContinue = {
                chatPreferences.grantSmartReplyConsent()
                chatPreferences.setSmartReplyEnabled(true)
                showSmartReplyConsentDialog = false
            },
            onDecline = {
                showSmartReplyConsentDialog = false
            }
        )
    }

    if (showLinkedDevicesDialog) {
        AlertDialog(
            onDismissRequest = { showLinkedDevicesDialog = false },
            title = { Text("Linked Devices", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Primary Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Background Relay: ${if (isBgServiceRunning) "Running" else "Standby"}",
                        fontSize = 12.5.sp,
                        color = tokens.primaryAccent
                    )
                    Text(
                        text = "Multi-device cloud sync is unavailable in Device-Only mode because chat history is stored exclusively on this device.",
                        fontSize = 12.sp,
                        color = tokens.secondaryText
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLinkedDevicesDialog = false }) { Text("Close") }
            }
        )
    }

    if (showPrivacyPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyPolicyDialog = false },
            title = { Text("ZeroTrace Privacy Policy", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• Local Storage: Chat histories, contacts, and call logs live inside your device's private SQLite sandbox; Vault files are encrypted with AES-256-GCM.", fontSize = 12.5.sp)
                    Text("• Ephemeral Relay: Firebase RTDB is used for Authentication, searchable directory metadata (/users), presence (/presence), WebRTC call signaling (/calls), and transient message transit (/transit, deleted on delivery).", fontSize = 12.5.sp)
                    Text("• Full Control: Delete any chat, contact ID, Vault file, or your Firebase account anytime.", fontSize = 12.5.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPrivacyPolicyDialog = false
                        runCatching { uriHandler.openUri("https://github.com/babulal85k/Connect/blob/main/PRIVACY_POLICY.md") }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                ) { Text("Open Online", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showPrivacyPolicyDialog = false }) { Text("Close") } }
        )
    }

    if (showTermsDialog) {
        AlertDialog(
            onDismissRequest = { showTermsDialog = false },
            title = { Text("Terms of Service", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "ZeroTrace is provided as a privacy-focused messaging and calling client. Because chat history is stored only on your device, uninstalling the app or purging device data permanently removes local conversations and AES-256-GCM Vault files without cloud recovery.",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showTermsDialog = false }) { Text("Understood") }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-Source Licenses", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• Jetpack Compose, Material 3 & Navigation 3 — Apache License 2.0", fontSize = 12.sp)
                    Text("• AndroidX Media3 (ExoPlayer & Transformer) — Apache License 2.0", fontSize = 12.sp)
                    Text("• Stream WebRTC Android SDK — Apache License 2.0", fontSize = 12.sp)
                    Text("• Firebase Android SDKs (Auth & RTDB) — Apache License 2.0", fontSize = 12.sp)
                    Text("• Kotlin Coroutines & Serialization — Apache License 2.0", fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
            }
        )
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingAccount) showDeleteAccountConfirm = false },
            title = { Text("Delete Your ZeroTrace Account?") },
            text = { Text("This permanently deletes your ZeroTrace account, directory listing, and all local chats, call logs, and encrypted Vault files on this device.") },
            confirmButton = {
                Button(
                    enabled = !isDeletingAccount,
                    onClick = {
                        showDeleteAccountConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) {
                    if (isDeletingAccount) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeletingAccount,
                    onClick = { showDeleteAccountConfirm = false }
                ) { Text("Cancel") }
            }
        )
    }

    if (showWhoCanFindMeDialog) {
        WhoCanFindMeDialog(
            currentVisibility = discoverability.visibility,
            onSelect = { chosen ->
                val updated = discoverability.copy(visibility = chosen)
                onUpdateDiscoverability?.invoke(updated) ?: app.authManager.updateDiscoverability(updated)
                showWhoCanFindMeDialog = false
            },
            onDismiss = { showWhoCanFindMeDialog = false }
        )
    }

    if (showProfilePhotoVisibilityDialog) {
        ProfilePhotoVisibilityDialog(
            currentVisibility = profilePhotoVisibility,
            hasLocalPhoto = !avatarPhotoPath.isNullOrBlank(),
            onSelect = { chosen ->
                onUpdateProfilePhotoVisibility?.invoke(chosen)
                    ?: app.authManager.updateProfilePhotoVisibility(chosen)
                showProfilePhotoVisibilityDialog = false
            },
            onDismiss = { showProfilePhotoVisibilityDialog = false }
        )
    }

    proUpgradeFeature?.let { feature ->
        if (systemConfig.subscriptionsMenuEnabled) {
            ProUpgradeSheet(
                featureName = feature,
                subscription = userSubscription,
                onDismiss = { proUpgradeFeature = null },
                onViewAllPlans = onOpenPlans
            )
        } else {
            proUpgradeFeature = null
            Toast.makeText(
                context,
                "$feature requires an active plan assigned by your administrator.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val (versionName, versionCode) = remember {
        runCatching {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val vName = pInfo.versionName ?: "1.14"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pInfo.longVersionCode
            else @Suppress("DEPRECATION") pInfo.versionCode.toLong()
            vName to vCode
        }.getOrNull() ?: ("1.14" to 8L)
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("About ZeroTrace", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ZeroTrace is a privacy-first messaging, status, encrypted Vault, and real-time WebRTC voice & video calling app with strict on-device storage.",
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                    HorizontalDivider(color = tokens.divider)
                    Text("Version: v$versionName ($versionCode)", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    Text("Developer: Babu Lal Mandal", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryAccent)
                    Text("Contact: madhukarbabulal5@gmail.com", fontSize = 12.sp, color = tokens.secondaryText)
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Close") }
            }
        )
    }

    val activeLocksCount = listOf(
        isAppLockEnabled,
        isVaultLockEnabled,
        isBiometricEnabled && biometricAvailable,
        defaultDisappearing > 0L
    ).count { it }

    val dims = themeConfig.dimensions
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
        // Privacy & Security Telemetry Dashboard Banner
        item(key = "security_telemetry_banner") {
            GlassCard(
                shape = ZeroTraceRadius.elevatedCardShape,
                elevated = true,
                selected = true,
                modifier = Modifier.blueGlow(tokens.primaryAccent, alpha = 0.14f)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(tokens.primaryAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = tokens.primaryAccent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Security Posture",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryText
                                )
                                Text(
                                    text = "$activeLocksCount of 4 active hardening controls",
                                    style = ZeroTraceNumericStyle,
                                    fontSize = 11.5.sp,
                                    color = tokens.secondaryText
                                )
                            }
                        }
                        ZeroTraceStatusChip(
                            text = if (firebaseStatus == FirebaseConnectionStatus.CONNECTED) "RELAY ONLINE" else firebaseStatus.name,
                            accent = if (firebaseStatus == FirebaseConnectionStatus.CONNECTED) tokens.success else tokens.warning
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SecurityPosturePill(
                            label = "App Lock",
                            value = if (isAppLockEnabled) "ON" else "OFF",
                            active = isAppLockEnabled,
                            modifier = Modifier.weight(1f)
                        )
                        SecurityPosturePill(
                            label = "Vault Lock",
                            value = if (isVaultLockEnabled) "ON" else "OFF",
                            active = isVaultLockEnabled,
                            modifier = Modifier.weight(1f)
                        )
                        SecurityPosturePill(
                            label = "Biometrics",
                            value = if (biometricAvailable && isBiometricEnabled) "READY" else "OFF",
                            active = biometricAvailable && isBiometricEnabled,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // ZeroTrace Membership & Business Card (controlled by Super Admin Subscriptions Menu toggle)
        if (systemConfig.subscriptionsMenuEnabled) {
            item(key = "pro_subscription_card") {
                val isPaid = verifiedEntitlements.isPaidEntitled()
                GlassCard(
                    shape = ZeroTraceRadius.elevatedCardShape,
                    elevated = true,
                    selected = isPaid
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPlans() }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.primaryAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = null,
                                    tint = tokens.primaryAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "ZeroTrace ${verifiedEntitlements.tier.displayName}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.primaryText
                                    )
                                    ZeroTraceStatusChip(
                                        text = verifiedEntitlements.status.label.uppercase(),
                                        accent = if (isPaid) tokens.success else tokens.warning
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isPaid) {
                                        "${verifiedEntitlements.source.label} • Ad-free • ${verifiedEntitlements.storageQuotaMb} MB quota"
                                    } else {
                                        "Compare Free, Plus, Pro & Business plans via Google Play"
                                    },
                                    fontSize = 11.5.sp,
                                    color = tokens.secondaryText
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = tokens.secondaryText
                            )
                        }
                        HorizontalDivider(color = tokens.divider)
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            SettingsNavRow(
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                title = "Subscription Status & Billing",
                                subtitle = "View active entitlements, renewal & restore purchases",
                                onClick = onOpenSubscriptionStatus
                            )
                            if (systemConfig.businessFeaturesEnabled) {
                                HorizontalDivider(color = tokens.divider)
                                SettingsNavRow(
                                    icon = Icons.Default.Business,
                                    title = "Business Account & Team",
                                    subtitle = if (verifiedEntitlements.businessId.isNotBlank()) "Manage team seats, auto-replies & analytics" else "Create or join a ZeroTrace Business workspace",
                                    onClick = onOpenBusinessAccount
                                )
                                HorizontalDivider(color = tokens.divider)
                                SettingsNavRow(
                                    icon = Icons.Default.Storefront,
                                    title = "Business Directory",
                                    subtitle = "Browse verified public ZeroTrace Business accounts",
                                    onClick = onOpenBusinessDiscovery
                                )
                            }
                            HorizontalDivider(color = tokens.divider)
                            SettingsNavRow(
                                icon = Icons.Default.PrivacyTip,
                                title = "Ad Privacy & Consent",
                                subtitle = when {
                                    verifiedEntitlements.isAdFree() -> "Ad-free (${verifiedEntitlements.tier.displayName} active)"
                                    !adConfig.enabled -> "Ads currently disabled by Super Admin"
                                    else -> "Consent: ${consentPrefs.umpConsentStatus.name} • Tap to review ad privacy"
                                },
                                onClick = {
                                    if (verifiedEntitlements.isAdFree()) {
                                        Toast.makeText(context, "Your ${verifiedEntitlements.tier.displayName} plan is 100% ad-free.", Toast.LENGTH_SHORT).show()
                                    } else if (activity != null) {
                                        app.adManager.showPrivacyOptionsForm(activity) { err ->
                                            if (!err.isNullOrBlank()) {
                                                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        } else if (adConfig.enabled && !verifiedEntitlements.isAdFree()) {
            item(key = "ad_privacy_fallback_card") {
                GlassCard(shape = ZeroTraceRadius.cardShape) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        SettingsNavRow(
                            icon = Icons.Default.PrivacyTip,
                            title = "Ad Privacy & Consent",
                            subtitle = "Consent: ${consentPrefs.umpConsentStatus.name} • Tap to review ad privacy",
                            onClick = {
                                if (activity != null) {
                                    app.adManager.showPrivacyOptionsForm(activity) { err ->
                                        if (!err.isNullOrBlank()) {
                                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // ADMIN BOT MANAGEMENT (Visible only for Bot Admins / Super Admins)
        if (authed?.isBotAdmin == true || authed?.isSuperAdmin == true) {
            item(key = "cat_admin_bots") {
                ZeroTraceSectionTag(label = "Administration", trailing = "Bot Manager")
            }
            item(key = "card_admin_bots") {
                GlassCard(
                    shape = ZeroTraceRadius.elevatedCardShape,
                    elevated = true,
                    selected = true
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        SettingsNavRow(
                            icon = Icons.Default.SmartToy,
                            title = "Admin Bot Management",
                            subtitle = "Create, configure, attach & bulk-manage group automation bots",
                            onClick = onOpenBotManager
                        )
                    }
                }
            }
        }

        // ACCOUNT
        item(key = "cat_account") {
            ZeroTraceSectionTag(label = "Account", trailing = "Local Identity")
        }
        item(key = "card_account") {
            GlassCard(shape = ZeroTraceRadius.elevatedCardShape, elevated = true) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenProfile)
                            .padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarView(
                            name = displayName,
                            seed = currentAvatarSeed,
                            size = 62.dp,
                            isOnline = shareOnlineStatus,
                            accentRing = true,
                            photoPath = avatarPhotoPath
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(displayName, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                            Text(statusMessage, fontSize = 12.sp, color = tokens.primaryAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(handle, fontSize = 11.5.sp, color = tokens.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tokens.primaryAccent.copy(alpha = 0.14f),
                            border = BorderStroke(0.6.dp, tokens.primaryAccent.copy(alpha = 0.38f)),
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showEditProfileDialog = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit Profile", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    HorizontalDivider(color = tokens.divider, modifier = Modifier.padding(vertical = 10.dp))

                    SettingsNavRow(
                        icon = Icons.Default.AccountCircle,
                        title = "Profile & QR Code",
                        subtitle = "Manage display name, bio, photo & profile QR",
                        onClick = onOpenProfile
                    )
                    if (systemConfig.invitesEnabled) {
                        HorizontalDivider(color = tokens.divider)
                        SettingsNavRow(
                            icon = Icons.Default.PersonAdd,
                            title = "Invite Friends",
                            subtitle = "Share invite links, QR pass, referral code & track status",
                            onClick = onOpenInviteFriends
                        )
                    }
                    HorizontalDivider(color = tokens.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showEditIdsDialog = true }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsIconBadge(icon = Icons.Default.Email, tint = tokens.primaryAccent)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Account Information & IDs", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                            Text("Tap to manage searchable email & mobile", fontSize = 11.5.sp, color = tokens.secondaryText)
                        }
                    }
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.Devices,
                        title = "Linked Devices",
                        subtitle = "This device only • Multi-device sync unavailable",
                        onClick = { showLinkedDevicesDialog = true }
                    )
                }
            }
        }

        // PRIVACY
        item(key = "cat_privacy") {
            ZeroTraceSectionTag(label = "Privacy Controls")
        }
        item(key = "card_privacy") {
            GlassCard(shape = ZeroTraceRadius.cardShape) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    // Who Can Find Me? (Overall Account Discoverability)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showWhoCanFindMeDialog = true }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsIconBadge(icon = Icons.Default.PrivacyTip, tint = tokens.primaryAccent)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Who Can Find Me?",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.primaryText
                                )
                                val chipAccent = when (discoverability.visibility) {
                                    DiscoverabilityVisibility.NOBODY -> tokens.success
                                    DiscoverabilityVisibility.CONTACTS -> tokens.warning
                                    DiscoverabilityVisibility.EVERYONE -> tokens.primaryAccent
                                }
                                ZeroTraceStatusChip(
                                    text = discoverability.visibility.label.uppercase(),
                                    accent = chipAccent
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = discoverability.visibility.summary,
                                fontSize = 11.5.sp,
                                color = tokens.secondaryText,
                                lineHeight = 15.5.sp
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Choose Who Can Find Me",
                            tint = tokens.secondaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (discoverability.visibility == DiscoverabilityVisibility.NOBODY) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tokens.primaryAccent.copy(alpha = 0.09f),
                            border = BorderStroke(0.6.dp, tokens.primaryAccent.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        ) {
                            Text(
                                text = "Hidden mode active: Nobody can discover you via search or contacts. The method controls below only take effect when set to Everyone or My Contacts. Existing chats continue working.",
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = tokens.secondaryText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.AccountCircle,
                        title = "Search by username",
                        subtitle = if (discoverability.visibility == DiscoverabilityVisibility.NOBODY) {
                            "Blocked while 'Who Can Find Me?' is Nobody"
                        } else {
                            "Allow discovery when someone searches your exact username"
                        },
                        checked = discoverability.searchableByUsername,
                        onCheckedChange = { enabled ->
                            val updated = discoverability.copy(searchableByUsername = enabled)
                            onUpdateDiscoverability?.invoke(updated) ?: app.authManager.updateDiscoverability(updated)
                        }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.Email,
                        title = "Search by email",
                        subtitle = if (discoverability.visibility == DiscoverabilityVisibility.NOBODY) {
                            "Blocked while 'Who Can Find Me?' is Nobody (email never shown in search results)"
                        } else {
                            "Allow matching by exact email (your email address stays hidden from search results)"
                        },
                        checked = discoverability.searchableByEmail,
                        onCheckedChange = { enabled ->
                            val updated = discoverability.copy(searchableByEmail = enabled)
                            onUpdateDiscoverability?.invoke(updated) ?: app.authManager.updateDiscoverability(updated)
                        }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.Devices,
                        title = "Search by phone number",
                        subtitle = if (discoverability.visibility == DiscoverabilityVisibility.NOBODY) {
                            "Blocked while 'Who Can Find Me?' is Nobody (phone never shown in search results)"
                        } else {
                            "Allow matching by phone number (your number stays hidden from search results)"
                        },
                        checked = discoverability.searchableByPhone,
                        onCheckedChange = { enabled ->
                            val updated = discoverability.copy(searchableByPhone = enabled)
                            onUpdateDiscoverability?.invoke(updated) ?: app.authManager.updateDiscoverability(updated)
                        }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.Shield,
                        title = "Contact-based discovery",
                        subtitle = if (discoverability.visibility == DiscoverabilityVisibility.NOBODY) {
                            "Blocked while 'Who Can Find Me?' is Nobody"
                        } else {
                            "Allow users who already have your number or email in their address book to find you"
                        },
                        checked = discoverability.contactDiscoveryEnabled,
                        onCheckedChange = { enabled ->
                            val updated = discoverability.copy(contactDiscoveryEnabled = enabled)
                            onUpdateDiscoverability?.invoke(updated) ?: app.authManager.updateDiscoverability(updated)
                        }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.Schedule,
                        title = "Last Seen",
                        subtitle = "Update lastSeen timestamp in Firebase presence",
                        checked = shareLastSeen,
                        onCheckedChange = {
                            chatPreferences.setShareLastSeen(it)
                            relayManager.refreshPresenceVisibility()
                        }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.Visibility,
                        title = "Online Visibility",
                        subtitle = "Show online badge to contacts via Firebase presence",
                        checked = shareOnlineStatus,
                        onCheckedChange = {
                            chatPreferences.setShareOnlineStatus(it)
                            relayManager.refreshPresenceVisibility()
                        }
                    )
                    HorizontalDivider(color = tokens.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showProfilePhotoVisibilityDialog = true }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsIconBadge(icon = Icons.Default.AccountCircle, tint = tokens.primaryAccent)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Profile Photo Visibility",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.primaryText
                                )
                                val photoAccent = when (profilePhotoVisibility) {
                                    ProfilePhotoVisibility.NOBODY -> tokens.success
                                    ProfilePhotoVisibility.CONTACTS -> tokens.warning
                                    ProfilePhotoVisibility.EVERYONE -> tokens.primaryAccent
                                }
                                ZeroTraceStatusChip(
                                    text = profilePhotoVisibility.label.uppercase(),
                                    accent = photoAccent
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = profilePhotoVisibility.summary,
                                fontSize = 11.5.sp,
                                color = tokens.secondaryText,
                                lineHeight = 15.5.sp
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Choose Profile Photo Visibility",
                            tint = tokens.secondaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.DoneAll,
                        title = "Read Receipts",
                        subtitle = "Send & receive blue checkmarks on read messages",
                        checked = sendReadReceipts,
                        onCheckedChange = { chatPreferences.setSendReadReceipts(it) }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.Block,
                        title = "Blocked Contacts",
                        subtitle = if (blockedContacts.isEmpty()) "None blocked" else "${blockedContacts.size} blocked",
                        onClick = onOpenBlockedContacts
                    )
                    if (systemConfig.disappearingMessagesEnabled) {
                        HorizontalDivider(color = tokens.divider)
                        SettingsNavRow(
                            icon = Icons.Default.Schedule,
                            title = "Disappearing Messages (Default)",
                            subtitle = if (hasDisappearingTimers) formatTimerLabel(defaultDisappearing) else "Plus or Pro required",
                            onClick = {
                                if (hasDisappearingTimers) showDisappearingDialog = true
                                else proUpgradeFeature = "Disappearing Messages Timer"
                            }
                        )
                    }
                    if (systemConfig.liveTypingEnabled) {
                        HorizontalDivider(color = tokens.divider)
                        SettingsSwitchRow(
                            icon = Icons.Default.Bolt,
                            title = "Real-Time Live Text (Default)",
                            subtitle = if (hasLiveText) "Stream typed text live & auto-send without tapping Send" else "Plus or Pro required for Live Text",
                            checked = defaultRealtimeText && hasLiveText,
                            onCheckedChange = { enabled ->
                                if (enabled && !hasLiveText) {
                                    proUpgradeFeature = "Real-Time Live Text"
                                } else {
                                    chatPreferences.setDefaultRealtimeText(enabled)
                                }
                            }
                        )
                    }
                }
            }
        }

        // SMART REPLIES (CLOUD AI)
        if (systemConfig.smartRepliesEnabled) {
            item(key = "cat_smart_replies") {
                ZeroTraceSectionTag(label = "Smart Replies (Cloud AI)")
            }
            item(key = "card_smart_replies") {
                GlassCard(shape = ZeroTraceRadius.cardShape) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        SettingsSwitchRow(
                            icon = Icons.Default.AutoAwesome,
                            title = "Enable Smart Replies",
                            subtitle = if (smartReplySettings.enabled && smartReplySettings.consentGranted) {
                                "Show manual Smart Reply suggestions in chat"
                            } else {
                                "Opt-in Cloud AI reply suggestions (never auto-sent)"
                            },
                            checked = smartReplySettings.enabled && smartReplySettings.consentGranted,
                            onCheckedChange = { enabled ->
                                if (enabled && !smartReplySettings.consentGranted) {
                                    showSmartReplyConsentDialog = true
                                } else {
                                    chatPreferences.setSmartReplyEnabled(enabled)
                                }
                            }
                        )
                        HorizontalDivider(color = tokens.divider)
                        SettingsNavRow(
                            icon = Icons.Default.Edit,
                            title = "Preferred Reply Style",
                            subtitle = "${smartReplySettings.preferredStyle.label} • ${smartReplySettings.preferredStyle.description}",
                            onClick = { showSmartReplyStyleDialog = true }
                        )
                        HorizontalDivider(color = tokens.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingsIconBadge(
                                icon = Icons.Default.PrivacyTip,
                                tint = if (smartReplySettings.consentGranted) tokens.success else tokens.secondaryText
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Cloud AI Consent",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.primaryText
                                    )
                                    ZeroTraceStatusChip(
                                        text = if (smartReplySettings.consentGranted) "GRANTED" else "NOT GRANTED",
                                        accent = if (smartReplySettings.consentGranted) tokens.success else tokens.secondaryText
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "When you tap Smart Reply, up to 8 recent text messages from only that chat are processed via Firebase + Google Gemini. Media, files & Vault items are never sent.",
                                    fontSize = 11.5.sp,
                                    color = tokens.secondaryText,
                                    lineHeight = 15.5.sp
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showSmartReplyConsentDialog = true }) {
                                Text(
                                    text = "Review AI Disclosure",
                                    color = tokens.primaryAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            }
                            if (smartReplySettings.consentGranted) {
                                TextButton(onClick = {
                                    chatPreferences.revokeSmartReplyConsent()
                                    Toast.makeText(context, "Cloud AI Smart Reply consent revoked.", Toast.LENGTH_SHORT).show()
                                }) {
                                    Text(
                                        text = "Revoke Consent",
                                        color = tokens.error,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // SECURITY
        item(key = "cat_security") {
            ZeroTraceSectionTag(label = "Security & Hardware Locks")
        }
        item(key = "card_security") {
            GlassCard(shape = ZeroTraceRadius.cardShape) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    SettingsSwitchRow(
                        icon = Icons.Default.Lock,
                        title = "App Lock",
                        subtitle = if (isAppLockEnabled) "App locked with PIN / Biometrics" else "Require PIN or biometrics on launch",
                        checked = isAppLockEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                if (!hasPinSet) {
                                    pendingPinPurpose = "app"
                                    showSetPinDialog = true
                                } else {
                                    appLockManager.setAppLockEnabled(true)
                                }
                            } else if (isAppLockEnabled) {
                                pendingPinPurpose = "disable_app"
                                showSetPinDialog = true
                            }
                        }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.Shield,
                        title = "Vault Lock",
                        subtitle = if (!systemConfig.vaultEnabled) {
                            "Vault tab disabled by administrator • lock preference kept"
                        } else if (isVaultLockEnabled) {
                            "Vault tab requires unlock"
                        } else {
                            "Lock Vault separately from chats"
                        },
                        checked = isVaultLockEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                if (!hasPinSet) {
                                    pendingPinPurpose = "vault"
                                    showSetPinDialog = true
                                } else {
                                    appLockManager.setVaultLockEnabled(true)
                                }
                            } else if (isVaultLockEnabled) {
                                pendingPinPurpose = "disable_vault"
                                showSetPinDialog = true
                            }
                        }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.Fingerprint,
                        title = "Biometric Authentication",
                        subtitle = if (biometricAvailable) "Allow fingerprint / face / device credential" else "No biometric or screen lock enrolled on device",
                        checked = isBiometricEnabled && biometricAvailable,
                        enabled = biometricAvailable,
                        onCheckedChange = { appLockManager.setBiometricEnabled(it) }
                    )
                    HorizontalDivider(color = tokens.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = {
                            pendingPinPurpose = "pin"
                            showSetPinDialog = true
                        }) {
                            Text(if (hasPinSet) "Change Lock PIN" else "Set Lock PIN", color = tokens.primaryAccent, fontWeight = FontWeight.SemiBold)
                        }
                        if (isAppLockEnabled) {
                            TextButton(onClick = { appLockManager.lockApp() }) {
                                Text("Lock Now", color = tokens.warning, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.NotificationsActive,
                        title = "Wake Screen on Message",
                        subtitle = "Turn screen on for incoming messages",
                        checked = wakeOnMessage,
                        onCheckedChange = { chatPreferences.setWakeScreenOnMessage(it) }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.NotificationsActive,
                        title = "Lockscreen Message Preview",
                        subtitle = "Display sender & message text on lockscreen",
                        checked = showLockscreenPreview,
                        onCheckedChange = { chatPreferences.setShowLockscreenPreview(it) }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.EnhancedEncryption,
                        title = "Encryption Information",
                        subtitle = "Verify AES-256-GCM Vault & sandboxed SQLite details",
                        onClick = onOpenEncryptionInfo
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.PrivacyTip,
                        title = "Device-Only Architecture",
                        subtitle = "See exactly what stays local vs Firebase transit",
                        onClick = onOpenPrivacyInfo
                    )
                    HorizontalDivider(color = tokens.divider)
                    Column(modifier = Modifier.padding(vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Device Session & Relay", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
                                Text(
                                    text = "Firebase: ${firebaseStatus.name} • Background Service: ${if (isBgServiceRunning) "Active" else "Stopped"}",
                                    fontSize = 11.5.sp,
                                    color = tokens.secondaryText
                                )
                            }
                            if (!isBgServiceRunning) {
                                TextButton(onClick = { ConnectBackgroundService.start(context) }) {
                                    Text("Start", color = tokens.primaryAccent, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Active", tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = {
                                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    PermissionUtils.openNotificationSettings(context)
                                }
                            }) {
                                Text(if (hasNotifPerm) "Notification Settings" else "Grant Notifications", fontSize = 12.sp, color = tokens.primaryAccent)
                            }
                            if (!isBatteryUnrestricted) {
                                TextButton(onClick = { PermissionUtils.requestIgnoreBatteryOptimizations(context) }) {
                                    Text("Unrestricted Battery", fontSize = 12.sp, color = tokens.warning)
                                }
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !hasFullScreenPerm) {
                                TextButton(onClick = { PermissionUtils.openFullScreenIntentSettings(context) }) {
                                    Text("Enable Lockscreen Calls", fontSize = 12.sp, color = tokens.warning)
                                }
                            }
                        }
                    }
                }
            }
        }

        // APPEARANCE
        item(key = "cat_appearance") {
            ZeroTraceSectionTag(label = "Appearance")
        }
        item(key = "card_appearance") {
            GlassCard(shape = themeConfig.shapes.cardShape) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    SettingsNavRow(
                        icon = Icons.Default.Palette,
                        title = "Appearance & Theme Engine",
                        subtitle = "${themeCustomization.themeId.displayName} • ${themeCustomization.animationLevel.label} • ${themeCustomization.density.label}",
                        onClick = onOpenAppearanceSettings
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.ColorLens,
                        title = "Brightness Mode",
                        subtitle = themeCustomization.themeMode.label,
                        onClick = { showThemeDialog = true }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.Wallpaper,
                        title = "Chat Wallpaper",
                        subtitle = if (!themeCustomization.chatWallpaperPath.isNullOrBlank()) {
                            "Custom Local Photo (${(themeCustomization.chatWallpaperDimAlpha * 100).toInt()}% dim)"
                        } else {
                            wallpaper.label
                        },
                        onClick = { showWallpaperDialog = true }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.FormatSize,
                        title = "Font Size",
                        subtitle = themeCustomization.fontScale.label,
                        onClick = { showFontScaleDialog = true }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.Animation,
                        title = "Reduce Animations",
                        subtitle = "Minimize motion transitions across screens",
                        checked = themeCustomization.animationLevel == AnimationLevel.OFF || reduceAnimations,
                        onCheckedChange = { reduced ->
                            chatPreferences.setReduceAnimations(reduced)
                            app.themeManager.setReduceAnimationsOverride(reduced)
                        }
                    )
                }
            }
        }

        // STORAGE
        item(key = "cat_storage") {
            ZeroTraceSectionTag(label = "Storage & Media")
        }
        item(key = "card_storage") {
            GlassCard(shape = ZeroTraceRadius.cardShape) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    SettingsNavRow(
                        icon = Icons.Default.Storage,
                        title = "Storage, Media & Cache Management",
                        subtitle = "${LocalMediaManager.formatFileSize(storageStats.databaseSizeBytes + storageStats.vaultEncryptedBytes + storageStats.chatMediaBytes)} used locally",
                        onClick = onOpenStorageManagement
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsSwitchRow(
                        icon = Icons.Default.Download,
                        title = "Auto-Save Relay Media",
                        subtitle = "Store incoming media on device automatically",
                        checked = autoDownloadMedia,
                        onCheckedChange = { chatPreferences.setAutoDownloadMedia(it) }
                    )
                }
            }
        }

        // ABOUT
        item(key = "cat_about") {
            ZeroTraceSectionTag(label = "About")
        }
        item(key = "card_about") {
            GlassCard(shape = ZeroTraceRadius.cardShape) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    SettingsNavRow(
                        icon = Icons.Default.Shield,
                        title = "About ZeroTrace",
                        subtitle = "Privacy-first, device-only messaging & calling",
                        onClick = { showAboutDialog = true }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.Person,
                        title = "Developer",
                        subtitle = "Babu Lal Mandal",
                        onClick = { showAboutDialog = true }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.Info,
                        title = "App Version",
                        subtitle = "ZeroTrace v$versionName ($versionCode) • com.zerotrace.chat",
                        onClick = { showAboutDialog = true }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.PrivacyTip,
                        title = "Privacy Policy",
                        subtitle = "Zero cloud message retention & relay transparency",
                        onClick = { showPrivacyPolicyDialog = true }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.Gavel,
                        title = "Terms of Service",
                        subtitle = "Device-only storage terms",
                        onClick = { showTermsDialog = true }
                    )
                    HorizontalDivider(color = tokens.divider)
                    SettingsNavRow(
                        icon = Icons.Default.Description,
                        title = "Open-Source Licenses",
                        subtitle = "Compose, Navigation 3, WebRTC, Media3, Firebase",
                        onClick = { showLicensesDialog = true }
                    )
                }
            }
        }

        // Account Exit Actions
        item(key = "actions_exit") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onSignOut,
                    shape = ZeroTraceRadius.buttonShape,
                    border = BorderStroke(0.9.dp, tokens.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = tokens.error, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out", color = tokens.error, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    enabled = !isDeletingAccount,
                    onClick = { showDeleteAccountConfirm = true },
                    shape = ZeroTraceRadius.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (isDeletingAccount) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = tokens.error
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Deleting Account...", color = tokens.error, fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = tokens.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete My ZeroTrace Account", color = tokens.error, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityPosturePill(
    label: String,
    value: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    val accent = if (active) tokens.success else tokens.secondaryText
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tokens.surface.copy(alpha = 0.9f),
        border = BorderStroke(0.6.dp, if (active) tokens.success.copy(alpha = 0.42f) else tokens.divider),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = value,
                style = ZeroTraceNumericStyle,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = tokens.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    tint: Color
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconBadge(icon = icon, tint = tokens.primaryAccent)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tokens.primaryText)
            Text(text = subtitle, fontSize = 11.5.sp, color = tokens.secondaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = tokens.secondaryText, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconBadge(
            icon = icon,
            tint = if (enabled) tokens.primaryAccent else tokens.secondaryText
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) tokens.primaryText else tokens.secondaryText
            )
            Text(text = subtitle, fontSize = 11.5.sp, color = tokens.secondaryText)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = tokens.primaryAccent)
        )
    }
}

@Composable
private fun OptionPickerDialog(
    title: String,
    options: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                options.forEachIndexed { idx, (label, isSelected) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(idx) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelect(idx) },
                            colors = RadioButtonDefaults.colors(selectedColor = tokens.primaryAccent)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(label, fontSize = 14.sp, color = tokens.primaryText)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun formatTimerLabel(millis: Long): String = when (millis) {
    10_000L -> "10 Seconds"
    60_000L -> "1 Minute"
    3_600_000L -> "1 Hour"
    86_400_000L -> "24 Hours"
    else -> "Off"
}

@Composable
private fun WhoCanFindMeDialog(
    currentVisibility: DiscoverabilityVisibility,
    onSelect: (DiscoverabilityVisibility) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Who Can Find Me?", fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Overall discovery permission. Individual search toggles can only further restrict this setting.",
                    fontSize = 12.sp,
                    color = tokens.secondaryText,
                    lineHeight = 16.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DiscoverabilityVisibility.entries.forEach { option ->
                    val selected = option == currentVisibility
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) tokens.primaryAccent.copy(alpha = 0.14f) else tokens.surface,
                        border = BorderStroke(
                            if (selected) 1.2.dp else 0.75.dp,
                            if (selected) tokens.primaryAccent else tokens.divider
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(option) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSelect(option) },
                                colors = RadioButtonDefaults.colors(selectedColor = tokens.primaryAccent)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = option.label,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = tokens.primaryText
                                    )
                                    if (option == DiscoverabilityVisibility.NOBODY) {
                                        ZeroTraceStatusChip(text = "DEFAULT", accent = tokens.success)
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = option.summary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.5.sp,
                                    color = tokens.secondaryText
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun ProfilePhotoVisibilityDialog(
    currentVisibility: ProfilePhotoVisibility,
    hasLocalPhoto: Boolean,
    onSelect: (ProfilePhotoVisibility) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Profile Photo Visibility", fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (hasLocalPhoto) {
                        "Control who can view your profile photo across chats, calls, and ZeroTrace directory."
                    } else {
                        "Set your preference now — when you upload a profile photo, only this audience can view it."
                    },
                    fontSize = 12.sp,
                    color = tokens.secondaryText,
                    lineHeight = 16.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfilePhotoVisibility.entries.forEach { option ->
                    val selected = option == currentVisibility
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) tokens.primaryAccent.copy(alpha = 0.14f) else tokens.surface,
                        border = BorderStroke(
                            if (selected) 1.2.dp else 0.75.dp,
                            if (selected) tokens.primaryAccent else tokens.divider
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(option) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSelect(option) },
                                colors = RadioButtonDefaults.colors(selectedColor = tokens.primaryAccent)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = option.label,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = tokens.primaryText
                                    )
                                    if (option == ProfilePhotoVisibility.CONTACTS) {
                                        ZeroTraceStatusChip(text = "DEFAULT", accent = tokens.warning)
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = option.summary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.5.sp,
                                    color = tokens.secondaryText
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
