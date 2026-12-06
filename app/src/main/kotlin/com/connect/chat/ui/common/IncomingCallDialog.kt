package com.connect.chat.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.IncomingCallEvent
import com.connect.chat.data.local.models.CallType
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.blueGlow

@Composable
fun IncomingCallDialog(
    callEvent: IncomingCallEvent,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val avatarPhotos = if (ConnectApp.isInitialized) {
        val map by ConnectApp.instance.firebaseRelay.contactAvatarPhotos.collectAsStateWithLifecycle()
        map
    } else {
        emptyMap()
    }

    Dialog(
        onDismissRequest = onDecline,
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        GlassCard(
            shape = ZeroTraceRadius.elevatedCardShape,
            elevated = true,
            selected = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AvatarView(
                    name = callEvent.callerName,
                    seed = callEvent.callerId,
                    size = 76.dp,
                    isOnline = true,
                    photoPath = avatarPhotos[callEvent.callerId],
                    modifier = Modifier.blueGlow(tokens.primaryAccent, alpha = 0.28f)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = callEvent.callerName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryText
                )

                if (callEvent.callerHandle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = callEvent.callerHandle,
                        fontSize = 13.sp,
                        color = tokens.primaryAccent,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (callEvent.callType == CallType.VIDEO) Icons.Default.Videocam else Icons.Default.Call,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Incoming ${if (callEvent.callType == CallType.VIDEO) "Video" else "Audio"} Call...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.secondaryText
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onDecline,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(tokens.error)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CallEnd,
                                contentDescription = "Decline call",
                                tint = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "Decline", style = MaterialTheme.typography.labelMedium, color = tokens.secondaryText)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onAccept,
                            modifier = Modifier
                                .size(58.dp)
                                .blueGlow(tokens.success, alpha = 0.3f)
                                .clip(CircleShape)
                                .background(tokens.success)
                        ) {
                            Icon(
                                imageVector = if (callEvent.callType == CallType.VIDEO) Icons.Default.Videocam else Icons.Default.Call,
                                contentDescription = "Accept call",
                                tint = Color(0xFF041426)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "Accept", style = MaterialTheme.typography.labelMedium, color = tokens.success)
                    }
                }
            }
        }
    }
}
