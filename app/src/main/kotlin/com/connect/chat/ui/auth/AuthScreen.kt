package com.connect.chat.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.EmailAuthState
import com.connect.chat.data.firebase.GoogleAuthState
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.emeraldGlow

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AuthScreen() {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val activity = remember(context) { context.findActivity() }
    val authManager = ConnectApp.instance.authManager

    val emailState by authManager.emailAuthState.collectAsStateWithLifecycle()
    val googleState by authManager.googleAuthState.collectAsStateWithLifecycle()

    var isCreateAccount by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = tokens.primaryAccent,
        unfocusedBorderColor = tokens.divider,
        focusedLabelColor = tokens.primaryAccent,
        unfocusedLabelColor = tokens.secondaryText,
        focusedTextColor = tokens.primaryText,
        unfocusedTextColor = tokens.primaryText
    )

    ConnectAmbientBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier
                    .size(84.dp)
                    .emeraldGlow(tokens.primaryAccent, alpha = 0.28f),
                shape = CircleShape,
                color = tokens.primaryAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.5.dp, tokens.primaryAccent.copy(alpha = 0.55f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(tokens.primaryAccent, tokens.secondaryAccent)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "ZeroTrace Shield",
                        tint = Color(0xFF02281F),
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Welcome to ZeroTrace",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.primaryText
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                color = tokens.primaryAccent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.6.dp, tokens.primaryAccent.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Device-Only Chat Storage • Realtime Firebase",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.primaryAccent
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            GlassCard(
                shape = ZeroTraceRadius.elevatedCardShape,
                elevated = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Text(
                        text = if (isCreateAccount) "Create account with Email" else "Sign in with Email",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isCreateAccount) {
                            "Register a new ZeroTrace profile with your email and password."
                        } else {
                            "Enter your email and password to access ZeroTrace."
                        },
                        fontSize = 12.sp,
                        color = tokens.secondaryText
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    if (isCreateAccount) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Display name") },
                            leadingIcon = {
                                Icon(Icons.Default.Person, contentDescription = null, tint = tokens.primaryAccent)
                            },
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email address") },
                        placeholder = { Text("you@example.com") },
                        leadingIcon = {
                            Icon(Icons.Default.Email, contentDescription = null, tint = tokens.primaryAccent)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (isCreateAccount) "Password (min 6 chars)" else "Password") },
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.primaryAccent)
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password",
                                    tint = tokens.secondaryText
                                )
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = fieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isCreateAccount) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = { Text("Confirm password") },
                            leadingIcon = {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = tokens.primaryAccent)
                            },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    authManager.clearGoogleAuthError()
                                    authManager.sendPasswordReset(email)
                                },
                                enabled = emailState !is EmailAuthState.Loading
                            ) {
                                Text("Forgot password?", fontSize = 12.sp, color = tokens.primaryAccent)
                            }
                        }
                    }

                    val isEmailLoading = emailState is EmailAuthState.Loading
                    val canSubmitEmail = if (isCreateAccount) {
                        displayName.isNotBlank() &&
                            email.isNotBlank() &&
                            password.length >= 6 &&
                            password == confirmPassword
                    } else {
                        email.isNotBlank() && password.isNotBlank()
                    }

                    Button(
                        onClick = {
                            authManager.clearGoogleAuthError()
                            if (isCreateAccount) {
                                authManager.signUpWithEmail(displayName, email, password)
                            } else {
                                authManager.signInWithEmail(email, password)
                            }
                        },
                        enabled = !isEmailLoading && canSubmitEmail,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = Color(0xFF02281F)
                        ),
                        shape = ZeroTraceRadius.buttonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (isEmailLoading) {
                            CircularProgressIndicator(
                                color = Color(0xFF02281F),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isCreateAccount) "Creating Account..." else "Signing In...",
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isCreateAccount) "Create Account" else "Sign In",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isCreateAccount) "Already have an account?" else "New to ZeroTrace?",
                            fontSize = 12.sp,
                            color = tokens.secondaryText
                        )
                        TextButton(
                            onClick = {
                                isCreateAccount = !isCreateAccount
                                authManager.clearEmailAuthMessage()
                            }
                        ) {
                            Text(
                                text = if (isCreateAccount) "Sign In" else "Create Account",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.primaryAccent
                            )
                        }
                    }

                    if (emailState is EmailAuthState.Error) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = tokens.error.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (emailState as EmailAuthState.Error).message,
                                color = tokens.error,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else if (emailState is EmailAuthState.Info) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = tokens.primaryAccent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (emailState as EmailAuthState.Info).message,
                                color = tokens.primaryAccent,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(color = tokens.divider, modifier = Modifier.weight(1f))
                        Text(
                            text = "  OR  ",
                            fontSize = 12.sp,
                            color = tokens.secondaryText
                        )
                        HorizontalDivider(color = tokens.divider, modifier = Modifier.weight(1f))
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    val isGoogleLoading = googleState is GoogleAuthState.Loading
                    OutlinedButton(
                        onClick = {
                            activity?.let { authManager.signInWithGoogle(it) }
                        },
                        enabled = !isGoogleLoading && activity != null,
                        border = BorderStroke(1.dp, tokens.divider),
                        shape = ZeroTraceRadius.buttonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (isGoogleLoading) {
                            CircularProgressIndicator(
                                color = tokens.primaryAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Signing in with Google...", color = tokens.primaryText)
                        } else {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = Color(0xFF4285F4),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Continue with Google",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = tokens.primaryText
                            )
                        }
                    }

                    if (googleState is GoogleAuthState.Error) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = tokens.error.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (googleState as GoogleAuthState.Error).message,
                                color = tokens.error,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Your messages and call logs remain stored in your phone's local SQLite database.\nFirebase handles authentication, transient transit relay, and WebRTC signaling.",
                fontSize = 11.sp,
                color = tokens.secondaryText,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp
            )
        }
    }
}
