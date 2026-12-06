package com.connect.chat.ui.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CallFilter(val label: String) {
    ALL("All"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MISSED("Missed"),
    VIDEO("Video")
}

@Composable
fun CallsTabContent(
    calls: List<CallRecord>,
    onCallBack: (CallRecord, CallType) -> Unit,
    onNewCall: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    var activeFilter by remember { mutableStateOf(CallFilter.ALL) }
    val dateFormatter = remember { SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault()) }

    val filteredCalls = remember(calls, activeFilter) {
        when (activeFilter) {
            CallFilter.ALL -> calls
            CallFilter.INCOMING -> calls.filter { it.direction == CallDirection.INCOMING }
            CallFilter.OUTGOING -> calls.filter { it.direction == CallDirection.OUTGOING }
            CallFilter.MISSED -> calls.filter { it.direction == CallDirection.MISSED }
            CallFilter.VIDEO -> calls.filter { it.callType == CallType.VIDEO }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CallFilter.entries.forEach { filter ->
                val count = when (filter) {
                    CallFilter.ALL -> calls.size
                    CallFilter.INCOMING -> calls.count { it.direction == CallDirection.INCOMING }
                    CallFilter.OUTGOING -> calls.count { it.direction == CallDirection.OUTGOING }
                    CallFilter.MISSED -> calls.count { it.direction == CallDirection.MISSED }
                    CallFilter.VIDEO -> calls.count { it.callType == CallType.VIDEO }
                }
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { activeFilter = filter },
                    label = {
                        Text(
                            text = if (count > 0 && filter != CallFilter.ALL) "${filter.label} ($count)" else filter.label,
                            fontSize = 12.sp
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = tokens.primaryAccent.copy(alpha = 0.2f),
                        selectedLabelColor = tokens.primaryAccent
                    )
                )
            }
        }

        if (filteredCalls.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(tokens.primaryAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Call,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (calls.isEmpty()) "No call history yet" else "No ${activeFilter.label.lowercase()} calls",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Start encrypted WebRTC voice or video calls with saved contacts.",
                        fontSize = 12.5.sp,
                        color = tokens.secondaryText
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = onNewCall,
                        shape = ZeroTraceRadius.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primaryAccent,
                            contentColor = Color(0xFF02281F)
                        )
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start a Call", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredCalls, key = { it.id }) { call ->
                    val isMissed = call.direction == CallDirection.MISSED
                    val (dirIcon, dirTint, dirLabel) = when (call.direction) {
                        CallDirection.INCOMING -> Triple(Icons.AutoMirrored.Filled.CallReceived, tokens.primaryAccent, "Incoming")
                        CallDirection.OUTGOING -> Triple(Icons.AutoMirrored.Filled.CallMade, tokens.primaryAccent, "Outgoing")
                        CallDirection.MISSED -> Triple(Icons.AutoMirrored.Filled.CallMissed, tokens.error, "Missed")
                    }
                    val durationText = if (call.durationSeconds > 0) {
                        formatCallDuration(call.durationSeconds)
                    } else if (isMissed) {
                        "Missed"
                    } else {
                        "Unanswered"
                    }

                    GlassCard(
                        shape = ZeroTraceRadius.cardShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ZeroTraceRadius.cardShape)
                            .clickable { onCallBack(call, call.callType) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarView(
                                name = call.contactName,
                                seed = call.contactAvatarSeed,
                                size = 48.dp,
                                showOnlineBadge = false
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = call.contactName,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isMissed) tokens.error else tokens.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = tokens.elevatedSurface
                                    ) {
                                        Text(
                                            text = if (call.callType == CallType.VIDEO) "VIDEO" else "VOICE",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = tokens.primaryAccent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(dirIcon, contentDescription = dirLabel, tint = dirTint, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "${dateFormatter.format(Date(call.timestamp))} • $durationText",
                                        fontSize = 12.sp,
                                        color = tokens.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onCallBack(call, CallType.AUDIO) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    Icons.Default.Call,
                                    contentDescription = "Voice callback ${call.contactName}",
                                    tint = tokens.primaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onCallBack(call, CallType.VIDEO) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    Icons.Default.Videocam,
                                    contentDescription = "Video callback ${call.contactName}",
                                    tint = tokens.primaryAccent,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatCallDuration(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
}
