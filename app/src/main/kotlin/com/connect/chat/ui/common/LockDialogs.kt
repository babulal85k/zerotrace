package com.connect.chat.ui.common

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.data.local.AppLockManager
import com.connect.chat.data.local.PinUpdateResult
import com.connect.chat.data.local.PinVerificationResult
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun formatLockoutDuration(remainingMs: Long): String {
    val totalSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return if (minutes > 0L) {
        "${minutes}m ${seconds}s"
    } else {
        "${totalSeconds}s"
    }
}

@Composable
fun PinEntryDialog(
    title: String,
    subtitle: String,
    isSettingNewPin: Boolean,
    appLockManager: AppLockManager,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit,
    isChangingPin: Boolean = false,
    onVerifyExistingPin: (suspend (String) -> PinVerificationResult)? = null,
    onBiometricVerified: (() -> Boolean)? = null
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val scope = rememberCoroutineScope()
    val isBiometricEnabled by appLockManager.isBiometricEnabled.collectAsStateWithLifecycle()
    val lockoutState by appLockManager.lockoutState.collectAsStateWithLifecycle()

    var pinInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var hasVerifiedCurrent by remember { mutableStateOf(false) }
    var verifiedCurrentPin by remember { mutableStateOf<String?>(null) }
    var verifiedViaBiometric by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            verifiedCurrentPin = null
            pinInput = ""
        }
    }

    LaunchedEffect(Unit) {
        appLockManager.refreshLockoutState()
    }

    LaunchedEffect(lockoutState.isLockedOut, lockoutState.remainingLockoutMs) {
        if (lockoutState.isLockedOut) {
            delay(1_000L)
            appLockManager.refreshLockoutState()
        }
    }

    val isEnteringNewPin = isSettingNewPin || (isChangingPin && hasVerifiedCurrent)
    val keyguardManager = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val blockBiometricDuringLockout = isChangingPin || onBiometricVerified != null
    val canUseBiometricOrDevice = !isEnteringNewPin &&
        !(blockBiometricDuringLockout && lockoutState.isLockedOut) &&
        isBiometricEnabled &&
        BiometricHelper.isBiometricOrCredentialAvailable(context)

    fun handleVerifiedExistingStep(viaBiometric: Boolean) {
        if (isChangingPin && !hasVerifiedCurrent) {
            hasVerifiedCurrent = true
            verifiedViaBiometric = viaBiometric
            pinInput = ""
            errorText = null
        } else {
            if (viaBiometric && onBiometricVerified != null) {
                val allowed = onBiometricVerified()
                if (!allowed) {
                    appLockManager.refreshLockoutState()
                    errorText = "Unable to verify while locked out or biometrics are disabled."
                    return
                }
            }
            pinInput = ""
            onSuccess()
        }
    }

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            handleVerifiedExistingStep(viaBiometric = true)
        }
    }

    fun triggerBiometricUnlock() {
        BiometricHelper.authenticate(
            context = context,
            title = title,
            subtitle = "Verify identity with biometrics or device lock",
            onSuccess = { handleVerifiedExistingStep(viaBiometric = true) },
            onError = { msg -> errorText = msg },
            onFallbackToDeviceCredentialIntent = {
                @Suppress("DEPRECATION")
                val intent = keyguardManager?.createConfirmDeviceCredentialIntent(
                    title,
                    "Confirm your screen lock or fingerprint"
                )
                if (intent != null) deviceCredentialLauncher.launch(intent)
            }
        )
    }

    val activeSubtitle = when {
        isChangingPin && !hasVerifiedCurrent -> "Enter your current PIN or verify biometrics to continue."
        isChangingPin && hasVerifiedCurrent -> "Enter a new 4-6 digit PIN."
        else -> subtitle
    }

    val activeLabel = when {
        isEnteringNewPin -> "Enter 4-6 digit PIN"
        isChangingPin -> "Enter Current PIN"
        else -> "Enter Lock PIN"
    }

    val lockoutWarning = if (lockoutState.isLockedOut && !isSettingNewPin) {
        "Too many incorrect attempts. Try again in ${formatLockoutDuration(lockoutState.remainingLockoutMs)}."
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = {
            if (!isVerifying) onDismiss()
        },
        containerColor = glassSurfaceColor(isConnectDarkTheme(), elevated = true),
        title = {
            Text(text = title, fontWeight = FontWeight.Bold, color = tokens.primaryText)
        },
        text = {
            Column {
                Text(
                    text = activeSubtitle,
                    fontSize = 13.sp,
                    color = tokens.secondaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { value ->
                        if (value.length <= 6 && value.all { it.isDigit() }) {
                            pinInput = value
                            errorText = null
                        }
                    },
                    label = { Text(activeLabel) },
                    enabled = !isVerifying,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                )
                val displayedError = lockoutWarning ?: errorText
                if (displayedError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = displayedError, fontSize = 12.sp, color = tokens.error)
                }
                if (canUseBiometricOrDevice) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { triggerBiometricUnlock() },
                        enabled = !isVerifying,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.Fingerprint,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Use Biometric / Device Lock", color = tokens.primaryAccent)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isVerifying && !(lockoutState.isLockedOut && !isSettingNewPin),
                onClick = {
                    val candidate = pinInput
                    if (isEnteringNewPin) {
                        if (candidate.length < 4) {
                            errorText = "PIN must be at least 4 digits."
                            return@Button
                        }
                        isVerifying = true
                        scope.launch {
                            val result = when {
                                isSettingNewPin -> appLockManager.setPinAsync(candidate)
                                verifiedViaBiometric -> appLockManager.replacePinAfterBiometricAuthAsync(candidate)
                                else -> appLockManager.changePinAsync(verifiedCurrentPin.orEmpty(), candidate)
                            }
                            isVerifying = false
                            when (result) {
                                is PinUpdateResult.Success -> {
                                    verifiedCurrentPin = null
                                    pinInput = ""
                                    onSuccess()
                                }
                                is PinUpdateResult.InvalidInput -> errorText = result.reason
                                is PinUpdateResult.StorageError -> errorText = result.reason
                                is PinUpdateResult.VerificationFailed -> {
                                    errorText = when (val vr = result.verificationResult) {
                                        is PinVerificationResult.LockedOut ->
                                            "Too many incorrect attempts. Try again in ${formatLockoutDuration(vr.remainingLockoutMs)}."
                                        else -> "Unable to verify PIN. Please try again."
                                    }
                                }
                            }
                        }
                    } else {
                        if (candidate.length < 4) {
                            errorText = "Enter your 4-6 digit PIN."
                            return@Button
                        }
                        isVerifying = true
                        scope.launch {
                            val result = onVerifyExistingPin?.invoke(candidate)
                                ?: appLockManager.verifyPinAsync(candidate)
                            isVerifying = false
                            when (result) {
                                is PinVerificationResult.Success -> {
                                    if (!result.migrationError.isNullOrBlank()) {
                                        Toast.makeText(context, result.migrationError, Toast.LENGTH_LONG).show()
                                    }
                                    if (isChangingPin) {
                                        verifiedCurrentPin = candidate
                                        handleVerifiedExistingStep(viaBiometric = false)
                                    } else {
                                        pinInput = ""
                                        onSuccess()
                                    }
                                }
                                is PinVerificationResult.IncorrectPin -> {
                                    errorText = if (result.remainingLockoutMs > 0L) {
                                        "Too many incorrect attempts. Try again in ${formatLockoutDuration(result.remainingLockoutMs)}."
                                    } else {
                                        "Incorrect PIN. Try again."
                                    }
                                }
                                is PinVerificationResult.LockedOut -> {
                                    errorText = "Too many incorrect attempts. Try again in ${formatLockoutDuration(result.remainingLockoutMs)}."
                                }
                                is PinVerificationResult.CorruptedRecord,
                                is PinVerificationResult.NoPinSet -> {
                                    errorText = "Unable to verify PIN. Please try again or use biometrics."
                                }
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primaryAccent,
                    contentColor = tokens.onAccent
                )
            ) {
                val buttonText = when {
                    isVerifying -> "Verifying..."
                    isEnteringNewPin -> if (isChangingPin) "Update PIN" else "Set PIN"
                    isChangingPin || onVerifyExistingPin != null -> "Verify"
                    else -> "Unlock"
                }
                Text(buttonText, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isVerifying
            ) {
                Text("Cancel", color = tokens.secondaryText)
            }
        }
    )
}

@Composable
fun AppLockGateScreen(
    appLockManager: AppLockManager,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val scope = rememberCoroutineScope()
    val isBiometricEnabled by appLockManager.isBiometricEnabled.collectAsStateWithLifecycle()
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
    val canUseBiometric = isBiometricEnabled && BiometricHelper.isBiometricOrCredentialAvailable(context)

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            appLockManager.unlockApp()
            onUnlocked()
        }
    }

    fun triggerBiometric() {
        BiometricHelper.authenticate(
            context = context,
            title = "Unlock ZeroTrace",
            subtitle = "Authenticate to access your conversations",
            onSuccess = {
                appLockManager.unlockApp()
                onUnlocked()
            },
            onError = { msg -> errorText = msg },
            onFallbackToDeviceCredentialIntent = {
                @Suppress("DEPRECATION")
                val intent = keyguardManager?.createConfirmDeviceCredentialIntent(
                    "Unlock ZeroTrace",
                    "Confirm your device PIN, pattern, or fingerprint"
                )
                if (intent != null) deviceCredentialLauncher.launch(intent)
            }
        )
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) {
            triggerBiometric()
        }
    }

    val lockoutWarning = if (lockoutState.isLockedOut) {
        "Too many incorrect attempts. Try again in ${formatLockoutDuration(lockoutState.remainingLockoutMs)}."
    } else {
        null
    }

    ConnectAmbientBackground(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                shape = RoundedCornerShape(26.dp),
                elevated = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(tokens.primaryAccent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "ZeroTrace Locked",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Enter your PIN or use biometrics to unlock",
                        fontSize = 13.sp,
                        color = tokens.secondaryText
                    )

                    Spacer(modifier = Modifier.height(18.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { value ->
                            if (value.length <= 6 && value.all { it.isDigit() }) {
                                pinInput = value
                                errorText = null
                            }
                        },
                        label = { Text("Enter PIN") },
                        enabled = !isVerifying,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                        modifier = Modifier.fillMaxWidth()
                    )

                    val displayedError = lockoutWarning ?: errorText
                    if (displayedError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = displayedError, fontSize = 12.sp, color = tokens.error)
                    }

                    Spacer(modifier = Modifier.height(16.dp))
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
                                        appLockManager.unlockApp()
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
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = tokens.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(if (isVerifying) "Verifying..." else "Unlock", fontWeight = FontWeight.Bold)
                    }

                    if (canUseBiometric) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { triggerBiometric() },
                            enabled = !isVerifying,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, tint = tokens.primaryAccent)
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Unlock with Biometric", color = tokens.primaryAccent)
                        }
                    }
                }
            }
        }
    }
}
