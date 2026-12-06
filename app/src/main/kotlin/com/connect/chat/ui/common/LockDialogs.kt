package com.connect.chat.ui.common

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.data.local.AppLockManager
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.ConnectMissedRed
import com.connect.chat.ui.theme.ConnectTeal
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme

@Composable
fun PinEntryDialog(
    title: String,
    subtitle: String,
    isSettingNewPin: Boolean,
    appLockManager: AppLockManager,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val isBiometricEnabled by appLockManager.isBiometricEnabled.collectAsStateWithLifecycle()
    var pinInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val keyguardManager = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val canUseBiometricOrDevice = !isSettingNewPin &&
        isBiometricEnabled &&
        BiometricHelper.isBiometricOrCredentialAvailable(context)

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onSuccess()
        }
    }

    fun triggerBiometricUnlock() {
        BiometricHelper.authenticate(
            context = context,
            title = title,
            subtitle = "Verify identity with biometrics or device lock",
            onSuccess = onSuccess,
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

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glassSurfaceColor(isConnectDarkTheme(), elevated = true),
        title = {
            Text(text = title, fontWeight = FontWeight.Bold, color = tokens.primaryText)
        },
        text = {
            Column {
                Text(
                    text = subtitle,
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
                    label = { Text(if (isSettingNewPin) "Enter 4-6 digit PIN" else "Enter Lock PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = tokens.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = errorText!!, fontSize = 12.sp, color = ConnectMissedRed)
                }
                if (canUseBiometricOrDevice) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { triggerBiometricUnlock() },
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
                onClick = {
                    if (isSettingNewPin) {
                        if (pinInput.length < 4) {
                            errorText = "PIN must be at least 4 digits."
                        } else {
                            appLockManager.setPin(pinInput)
                            onSuccess()
                        }
                    } else {
                        if (appLockManager.verifyPin(pinInput)) {
                            onSuccess()
                        } else {
                            errorText = "Incorrect PIN. Try again."
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primaryAccent,
                    contentColor = Color(0xFF02281F)
                )
            ) {
                Text(if (isSettingNewPin) "Set PIN" else "Unlock", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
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
    val isBiometricEnabled by appLockManager.isBiometricEnabled.collectAsStateWithLifecycle()
    var pinInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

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
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ConnectTeal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (errorText != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = errorText!!, fontSize = 12.sp, color = ConnectMissedRed)
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            if (appLockManager.verifyPin(pinInput)) {
                                appLockManager.unlockApp()
                                onUnlocked()
                            } else {
                                errorText = "Incorrect PIN"
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = Color(0xFF02281F)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Unlock", fontWeight = FontWeight.Bold)
                    }

                    if (canUseBiometric) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { triggerBiometric() },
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
