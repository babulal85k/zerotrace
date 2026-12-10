package com.connect.chat.ui.calls

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Videocam
import com.connect.chat.ui.common.FeatureDisabledPlaceholder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.ZeroTraceRadius
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class CallFilter(val label: String) {
    ALL("All"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MISSED("Missed"),
    VIDEO("Video")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CallsTabContent(
    calls: List<CallRecord>,
    contactAvatarPhotos: Map<String, String> = emptyMap(),
    isFeatureEnabled: Boolean = true,
    isVideoCallsEnabled: Boolean = true,
    onCallBack: (CallRecord, CallType) -> Unit,
    onGroupCallBack: (CallRecord, CallType) -> Unit = { _, _ -> },
    onNewCall: () -> Unit,
    onDeleteCall: (CallRecord) -> Unit = {},
    onDeleteSelectedCalls: (Set<String>) -> Unit = {},
    onClearAllCalls: () -> Unit = {}
) {
    if (!isFeatureEnabled) {
        FeatureDisabledPlaceholder(
            title = "Calling Disabled",
            message = "Voice and video calling has been temporarily disabled by the administrator.",
            icon = Icons.Default.Call
        )
        return
    }
    val themeConfig = LocalThemeConfig.current
    val dims = themeConfig.dimensions
    val shapes = themeConfig.shapes
    val effects = themeConfig.effects
    val tokens = LocalZeroTraceTokens.current
    var activeFilter by remember { mutableStateOf(CallFilter.ALL) }
    var selectedCallIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val dateTimeFormatter = remember { SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault()) }

    val missedCount = remember(calls) { calls.count { it.direction == CallDirection.MISSED } }
    val videoCount = remember(calls) { calls.count { it.callType == CallType.VIDEO } }

    LaunchedEffect(calls) {
        if (selectedCallIds.isNotEmpty()) {
            val validIds = calls.asSequence().map { it.id }.toSet()
            val intersected = selectedCallIds.intersect(validIds)
            if (intersected != selectedCallIds) {
                selectedCallIds = intersected
            }
        }
    }

    val isSelectionMode = selectedCallIds.isNotEmpty()

    val filteredCalls = remember(calls, activeFilter) {
        when (activeFilter) {
            CallFilter.ALL -> calls
            CallFilter.INCOMING -> calls.filter { it.direction == CallDirection.INCOMING }
            CallFilter.OUTGOING -> calls.filter { it.direction == CallDirection.OUTGOING }
            CallFilter.MISSED -> calls.filter { it.direction == CallDirection.MISSED }
            CallFilter.VIDEO -> calls.filter { it.callType == CallType.VIDEO }
        }
    }

    val groupedCalls = remember(filteredCalls) {
        val nowCal = Calendar.getInstance()
        val todayDay = nowCal.get(Calendar.DAY_OF_YEAR)
        val todayYear = nowCal.get(Calendar.YEAR)

        filteredCalls.groupBy { call ->
            val cal = Calendar.getInstance().apply { timeInMillis = call.timestamp }
            val day = cal.get(Calendar.DAY_OF_YEAR)
            val year = cal.get(Calendar.YEAR)
            when {
                year == todayYear && day == todayDay -> "Today"
                year == todayYear && day == todayDay - 1 -> "Yesterday"
                else -> "Earlier"
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear Call History?") },
            text = { Text("Delete all ${calls.size} call log entries from this device? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        selectedCallIds = emptySet()
                        onClearAllCalls()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.error)
                ) {
                    Text("Clear All", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = dims.listBottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(dims.cardVerticalSpacing + 4.dp)
    ) {
        if (isSelectionMode) {
            item(key = "calls_selection_bar", contentType = "calls_selection_bar") {
                Surface(
                    shape = shapes.cardShape,
                    color = tokens.primaryAccent.copy(alpha = 0.14f),
                    border = BorderStroke(effects.selectedCardBorderWidth, tokens.primaryAccent.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dims.cardHorizontalMargin)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { selectedCallIds = emptySet() },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Cancel selection",
                                tint = tokens.primaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${selectedCallIds.size} selected",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText,
                            modifier = Modifier.weight(1f)
                        )
                        val visibleIds = filteredCalls.map { it.id }.toSet()
                        val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedCallIds }
                        TextButton(
                            onClick = {
                                selectedCallIds = if (allVisibleSelected) {
                                    selectedCallIds - visibleIds
                                } else {
                                    selectedCallIds + visibleIds
                                }
                            }
                        ) {
                            Text(
                                text = if (allVisibleSelected) "Deselect All" else "Select All",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.primaryAccent
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tokens.error,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val toDelete = selectedCallIds
                                    selectedCallIds = emptySet()
                                    onDeleteSelectedCalls(toDelete)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete selected calls",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Delete",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Call Summary Telemetry Strip
        item(key = "calls_telemetry_strip", contentType = "calls_telemetry_strip") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dims.cardHorizontalMargin),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CallTelemetryTile(
                    label = "Total Calls",
                    value = "${calls.size}",
                    accent = tokens.primaryAccent,
                    modifier = Modifier.weight(1f)
                )
                CallTelemetryTile(
                    label = "Missed",
                    value = "$missedCount",
                    accent = if (missedCount > 0) tokens.error else tokens.secondaryText,
                    modifier = Modifier.weight(1f)
                )
                CallTelemetryTile(
                    label = "Video",
                    value = "$videoCount",
                    accent = tokens.secondaryAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Custom Segmented Filter Rail + Clear All Action
        item(key = "calls_filter_rail", contentType = "calls_filter_rail") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = dims.cardHorizontalMargin, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        CallFilter.ALL -> calls.size
                        CallFilter.INCOMING -> calls.count { it.direction == CallDirection.INCOMING }
                        CallFilter.OUTGOING -> calls.count { it.direction == CallDirection.OUTGOING }
                        CallFilter.MISSED -> missedCount
                        CallFilter.VIDEO -> videoCount
                    }
                    val selected = activeFilter == filter
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = if (selected) tokens.primaryAccent.copy(alpha = 0.16f) else tokens.surface.copy(alpha = 0.72f),
                        border = BorderStroke(
                            0.8.dp,
                            if (selected) tokens.primaryAccent.copy(alpha = 0.6f) else tokens.divider.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(13.dp))
                            .clickable { activeFilter = filter }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = filter.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) tokens.primaryAccent else tokens.secondaryText
                            )
                            if (count > 0 && filter != CallFilter.ALL) {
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

                if (calls.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = tokens.error.copy(alpha = 0.12f),
                        border = BorderStroke(0.8.dp, tokens.error.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(13.dp))
                            .clickable { showClearConfirmDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = "Clear call history",
                                tint = tokens.error,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Clear",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.error
                            )
                        }
                    }
                }
            }
        }

        if (filteredCalls.isEmpty()) {
            item(key = "calls_empty", contentType = "calls_empty") {
                GlassCard(
                    shape = ZeroTraceRadius.elevatedCardShape,
                    elevated = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(tokens.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Call,
                                contentDescription = null,
                                tint = tokens.primaryAccent,
                                modifier = Modifier.size(30.dp)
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
                            text = "Start WebRTC encrypted voice or video calls directly with saved contacts.",
                            fontSize = 12.5.sp,
                            color = tokens.secondaryText
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = onNewCall,
                            shape = ZeroTraceRadius.buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primaryAccent,
                                contentColor = tokens.onAccent
                            )
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Start a Call", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            groupedCalls.forEach { (sectionTitle, sectionItems) ->
                item(key = "hdr_$sectionTitle", contentType = "call_section_header") {
                    ZeroTraceSectionTag(
                        label = sectionTitle,
                        trailing = "${sectionItems.size}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                    )
                }

                items(sectionItems, key = { it.id }, contentType = { "call_row" }) { call ->
                    val isMissed = call.direction == CallDirection.MISSED
                    val isSelected = call.id in selectedCallIds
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
                    val formattedTime = if (sectionTitle == "Today" || sectionTitle == "Yesterday") {
                        timeFormatter.format(Date(call.timestamp))
                    } else {
                        dateTimeFormatter.format(Date(call.timestamp))
                    }

                    val dismissState = rememberSwipeToDismissBoxState()
                    LaunchedEffect(dismissState.currentValue) {
                        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
                            onDeleteCall(call)
                            dismissState.reset()
                        } else if (dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd) {
                            dismissState.reset()
                        }
                    }

                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = !isSelectionMode,
                        backgroundContent = {
                            val isDeleting = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp)
                                    .clip(ZeroTraceRadius.cardShape)
                                    .background(if (isDeleting) tokens.error.copy(alpha = 0.22f) else Color.Transparent)
                                    .padding(horizontal = 20.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                if (isDeleting) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Delete",
                                            color = tokens.error,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Delete call record",
                                            tint = tokens.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    ) {
                        GlassCard(
                            shape = shapes.cardShape,
                            selected = isSelected || isMissed,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = dims.cardHorizontalMargin)
                                .clip(shapes.cardShape)
                                .combinedClickable(
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedCallIds = if (isSelected) {
                                                selectedCallIds - call.id
                                            } else {
                                                selectedCallIds + call.id
                                            }
                                        } else {
                                            if (call.isGroup && !call.groupId.isNullOrBlank()) {
                                                onGroupCallBack(call, call.callType)
                                            } else {
                                                onCallBack(call, call.callType)
                                            }
                                        }
                                    },
                                    onLongClick = {
                                        selectedCallIds = if (isSelected) {
                                            selectedCallIds - call.id
                                        } else {
                                            selectedCallIds + call.id
                                        }
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = dims.cardInnerPaddingHorizontal,
                                        vertical = dims.cardInnerPaddingVertical
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isSelectionMode) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = if (isSelected) "Selected" else "Not selected",
                                        tint = if (isSelected) tokens.primaryAccent else tokens.secondaryText,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                }

                                AvatarView(
                                    name = call.contactName,
                                    seed = if (call.isGroup && !call.groupId.isNullOrBlank()) {
                                        "group_${call.groupId}"
                                    } else {
                                        call.contactAvatarSeed
                                    },
                                    size = dims.chatAvatarSize,
                                    showOnlineBadge = false,
                                    photoPath = if (call.isGroup) null else contactAvatarPhotos[call.contactId],
                                    accentRing = call.callType == CallType.VIDEO || call.isGroup
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (call.isGroup) {
                                            Icon(
                                                imageVector = Icons.Default.Group,
                                                contentDescription = "Group call",
                                                tint = tokens.primaryAccent,
                                                modifier = Modifier
                                                    .size(15.dp)
                                                    .padding(end = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = call.contactName,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isMissed) tokens.error else tokens.primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        ZeroTraceStatusChip(
                                            text = if (call.isGroup) {
                                                val pCount = call.participantCount.coerceAtLeast(1)
                                                if (call.callType == CallType.VIDEO) "GROUP VIDEO ($pCount)" else "GROUP ($pCount)"
                                            } else {
                                                if (call.callType == CallType.VIDEO) "VIDEO" else "VOICE"
                                            },
                                            accent = if (call.callType == CallType.VIDEO) tokens.secondaryAccent else tokens.primaryAccent
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(dirIcon, contentDescription = dirLabel, tint = dirTint, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "$formattedTime • $durationText",
                                            style = ZeroTraceNumericStyle,
                                            fontSize = 12.sp,
                                            color = if (isMissed) tokens.error.copy(alpha = 0.9f) else tokens.secondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (!isSelectionMode) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        CallActionIconButton(
                                            icon = Icons.Default.Call,
                                            contentDescription = "Voice callback ${call.contactName}",
                                            accent = tokens.primaryAccent,
                                            onClick = {
                                                if (call.isGroup && !call.groupId.isNullOrBlank()) {
                                                    onGroupCallBack(call, CallType.AUDIO)
                                                } else {
                                                    onCallBack(call, CallType.AUDIO)
                                                }
                                            }
                                        )
                                        if (isVideoCallsEnabled) {
                                            CallActionIconButton(
                                                icon = Icons.Default.Videocam,
                                                contentDescription = "Video callback ${call.contactName}",
                                                accent = tokens.secondaryAccent,
                                                onClick = {
                                                    if (call.isGroup && !call.groupId.isNullOrBlank()) {
                                                        onGroupCallBack(call, CallType.VIDEO)
                                                    } else {
                                                        onCallBack(call, CallType.VIDEO)
                                                    }
                                                }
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
    }
}

@Composable
private fun CallTelemetryTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surface.copy(alpha = 0.88f),
        border = BorderStroke(0.75.dp, tokens.divider),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = value,
                style = ZeroTraceNumericStyle,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = tokens.secondaryText
            )
        }
    }
}

@Composable
private fun CallActionIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(0.6.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun formatCallDuration(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
}
