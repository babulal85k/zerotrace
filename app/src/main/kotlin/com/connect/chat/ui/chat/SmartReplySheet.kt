package com.connect.chat.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.ai.SmartReplyStyle
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme

@Composable
fun SmartReplyConsentDialog(
    onGrantConsentAndContinue: () -> Unit,
    onDecline: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    AlertDialog(
        onDismissRequest = onDecline,
        icon = {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                tint = tokens.secondaryAccent,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "Cloud AI Smart Replies",
                fontWeight = FontWeight.Bold,
                color = tokens.primaryText
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ZeroTrace stores chats on your device by default. When you tap Smart Reply, up to 8 recent text messages from only this chat are sent through an authenticated Firebase Cloud Function to Google Gemini to suggest 3 editable replies.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = tokens.secondaryText
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.surface,
                    border = BorderStroke(0.75.dp, tokens.divider)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Never sent: Photos, videos, files, voice notes, Vault items, tokens, deleted messages, or other chats.",
                            fontSize = 11.5.sp,
                            color = tokens.primaryText,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Suggestions are placed in your message box for editing and are never sent automatically.",
                            fontSize = 11.5.sp,
                            color = tokens.secondaryText
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onGrantConsentAndContinue,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primaryAccent,
                    contentColor = tokens.onAccent
                )
            ) {
                Text("Enable & Generate", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDecline) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SmartReplySheet(
    selectedStyle: SmartReplyStyle,
    suggestions: List<String>,
    isLoading: Boolean,
    errorMessage: String?,
    onSelectStyle: (SmartReplyStyle) -> Unit,
    onRetry: () -> Unit,
    onInsertSuggestion: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val isDark = isConnectDarkTheme()

    ZeroTraceModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glassSurfaceColor(isDark, elevated = true)
    ) { dismissSheet ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = tokens.secondaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Smart Reply Suggestions",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText
                        )
                        Text(
                            text = "Tap a suggestion to insert into composer (never auto-sent)",
                            fontSize = 11.5.sp,
                            color = tokens.secondaryText
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = !isLoading, onClick = onRetry) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Regenerate suggestions",
                            tint = tokens.primaryAccent
                        )
                    }
                    IconButton(onClick = dismissSheet) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = tokens.secondaryText)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmartReplyStyle.entries.forEach { style ->
                    val selected = style == selectedStyle
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) tokens.primaryAccent.copy(alpha = 0.18f) else tokens.surface,
                        border = BorderStroke(
                            0.8.dp,
                            if (selected) tokens.primaryAccent else tokens.divider
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isLoading) { onSelectStyle(style) }
                    ) {
                        Text(
                            text = style.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) tokens.primaryAccent else tokens.secondaryText,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = tokens.divider)

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                color = tokens.secondaryAccent,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Generating ${selectedStyle.label.lowercase()} replies...",
                                fontSize = 13.sp,
                                color = tokens.secondaryText
                            )
                        }
                    }
                }

                !errorMessage.isNullOrBlank() -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.error.copy(alpha = 0.12f),
                        border = BorderStroke(0.8.dp, tokens.error.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = errorMessage,
                                fontSize = 13.sp,
                                color = tokens.primaryText
                            )
                            OutlinedButton(
                                onClick = onRetry,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.8.dp, tokens.primaryAccent)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry", color = tokens.primaryAccent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                suggestions.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tap regenerate to fetch smart replies.",
                            fontSize = 13.sp,
                            color = tokens.secondaryText
                        )
                    }
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEachIndexed { idx, suggestion ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = tokens.surface,
                                border = BorderStroke(0.9.dp, tokens.primaryAccent.copy(alpha = 0.42f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onInsertSuggestion(suggestion) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}.",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.secondaryAccent
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = suggestion,
                                        fontSize = 14.sp,
                                        color = tokens.primaryText,
                                        modifier = Modifier.weight(1f)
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
