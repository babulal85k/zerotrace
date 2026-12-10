package com.connect.chat.ui.chat

import android.content.Context
import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.TextureView
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.connect.chat.R
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.theme.ConnectCheckmarkGray
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ThemeColorUtils
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.ZeroTraceThemeTokens
import com.connect.chat.ui.theme.isConnectDarkTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val bubbleTimeFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("hh:mm a", Locale.getDefault())
}

private val audioWaveformHeights = intArrayOf(
    8, 14, 18, 12, 6, 16, 10, 18, 14, 8, 12, 16, 10, 14, 6, 15, 11, 9
)

private class BoundsCaptureHolder {
    var boundsProvider: (() -> Rect)? = null
    fun currentBounds(): Rect = boundsProvider?.invoke() ?: Rect.Zero
}

private data class BoundsCaptureElement(
    val holder: BoundsCaptureHolder
) : ModifierNodeElement<BoundsCaptureNode>() {
    override fun create() = BoundsCaptureNode(holder)
    override fun update(node: BoundsCaptureNode) {
        node.holder = holder
        node.bind()
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "captureBoundsOnDemand"
    }
}

private class BoundsCaptureNode(
    var holder: BoundsCaptureHolder
) : Modifier.Node() {
    private val provider: () -> Rect = {
        if (isAttached) requireLayoutCoordinates().boundsInRoot() else Rect.Zero
    }

    fun bind() {
        holder.boundsProvider = provider
    }

    override fun onAttach() {
        bind()
    }

    override fun onDetach() {
        if (holder.boundsProvider === provider) {
            holder.boundsProvider = null
        }
    }
}

private fun Modifier.captureBoundsOnDemand(holder: BoundsCaptureHolder): Modifier =
    this then BoundsCaptureElement(holder)

@Composable
fun DateSeparatorChip(label: String) {
    val tokens = LocalZeroTraceTokens.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = tokens.surface.copy(alpha = 0.88f),
            border = BorderStroke(0.6.dp, tokens.divider.copy(alpha = 0.8f))
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.secondaryText,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun UnreadDividerBanner(unreadCount: Int) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(tokens.secondaryAccent.copy(alpha = 0.45f))
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = tokens.secondaryAccent.copy(alpha = 0.16f),
            border = BorderStroke(0.7.dp, tokens.secondaryAccent.copy(alpha = 0.5f)),
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Text(
                text = if (unreadCount == 1) "1 unread message" else "$unreadCount unread messages",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.secondaryAccent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(tokens.secondaryAccent.copy(alpha = 0.45f))
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MessageBubbleItem(
    message: Message,
    isOutgoing: Boolean,
    outgoingBg: Color,
    incomingBg: Color,
    isFirstInGroup: Boolean = true,
    isLastInGroup: Boolean = true,
    reactions: List<ReactionSummary> = emptyList(),
    isHighlighted: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    swipeToReplyEnabled: Boolean = true,
    isAudioPlaying: Boolean = false,
    audioProgress: Float = 0f,
    isVideoPlaying: Boolean = false,
    onPlayPauseAudio: () -> Unit = {},
    onToggleInlineVideo: () -> Unit = {},
    onStopInlineVideo: () -> Unit = {},
    onOpenMediaViewer: () -> Unit = {},
    onOpenFileExternally: () -> Unit = {},
    onShowOptions: () -> Unit = {},
    onShowOptionsWithBounds: (Rect) -> Unit = { onShowOptions() },
    onToggleSelect: () -> Unit = {},
    onSwipeReply: () -> Unit = {},
    onJumpToReply: (String) -> Unit = {},
    onToggleReaction: (String) -> Unit = {},
    onShowReactionDetails: () -> Unit = {},
    showSenderHeader: Boolean = false,
    onAcknowledgeAnnouncement: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val themeConfig = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val isDark = themeConfig.colors.isDark
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val formattedTime = remember(message.timestamp) {
        (bubbleTimeFormatter.get() ?: SimpleDateFormat("hh:mm a", Locale.getDefault()))
            .format(Date(message.timestamp))
    }
    val boundsHolder = remember(message.id) { BoundsCaptureHolder() }

    if (message.type == MessageType.SYSTEM || message.type == MessageType.CALL_LOG) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .captureBoundsOnDemand(boundsHolder)
                .combinedClickable(
                    onClick = { if (isSelectionMode) onToggleSelect() },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onShowOptionsWithBounds(boundsHolder.currentBounds())
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) tokens.primaryAccent.copy(alpha = 0.2f) else tokens.surface.copy(alpha = 0.78f),
                border = BorderStroke(
                    0.7.dp,
                    if (isSelected) tokens.primaryAccent else tokens.divider.copy(alpha = 0.65f)
                )
            ) {
                Text(
                    text = message.content,
                    fontSize = 12.sp,
                    color = tokens.secondaryText,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
        return
    }

    val topStart = when {
        !isOutgoing && !isFirstInGroup -> 6.dp
        !isOutgoing && isFirstInGroup -> 6.dp
        else -> 20.dp
    }
    val topEnd = when {
        isOutgoing && !isFirstInGroup -> 6.dp
        isOutgoing && isFirstInGroup -> 6.dp
        else -> 20.dp
    }
    val bottomStart = if (!isOutgoing && !isLastInGroup) 8.dp else 20.dp
    val bottomEnd = if (isOutgoing && !isLastInGroup) 8.dp else 20.dp

    val bubbleShape = RoundedCornerShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomStart = bottomStart,
        bottomEnd = bottomEnd
    )

    val bubbleBrush = if (isOutgoing) {
        themeConfig.gradients.outgoingBubbleBrush
    } else {
        themeConfig.gradients.incomingBubbleBrush
    }
    val bubbleTextColor = if (isOutgoing) {
        themeConfig.colors.onOutgoingBubble
    } else {
        themeConfig.colors.onIncomingBubble
    }
    val bubbleSecondaryTextColor = if (isOutgoing) {
        themeConfig.colors.onOutgoingBubbleSecondary
    } else {
        themeConfig.colors.onIncomingBubbleSecondary
    }
    val bubbleRefBg = if (isOutgoing) {
        themeConfig.colors.outgoingBubbleStart
    } else {
        themeConfig.colors.incomingBubble
    }
    val bubbleAccentTint = remember(tokens.secondaryAccent, bubbleRefBg, bubbleTextColor) {
        if (ThemeColorUtils.contrastRatio(tokens.secondaryAccent, bubbleRefBg) >= 2.2f) {
            tokens.secondaryAccent
        } else {
            bubbleTextColor
        }
    }

    val highlightColorState = animateColorAsState(
        targetValue = when {
            isSelected -> tokens.primaryAccent.copy(alpha = 0.22f)
            isHighlighted -> tokens.secondaryAccent.copy(alpha = 0.24f)
            else -> Color.Transparent
        },
        animationSpec = tween(if (themeConfig.animations.isReducedOrOff) 0 else 250),
        label = "bubbleHighlight"
    )

    val maxDragPx = with(density) { 68.dp.toPx() }
    val triggerThresholdPx = with(density) { 46.dp.toPx() }
    var dragOffsetPx by remember(message.id) { mutableFloatStateOf(0f) }
    var hapticTriggered by remember(message.id) { mutableStateOf(false) }

    val draggableState = rememberDraggableState { delta ->
        if (!swipeToReplyEnabled || isSelectionMode) return@rememberDraggableState
        val next = (dragOffsetPx + delta).coerceIn(0f, maxDragPx)
        dragOffsetPx = next
        if (next >= triggerThresholdPx && !hapticTriggered) {
            hapticTriggered = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (next < triggerThresholdPx) {
            hapticTriggered = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val c = highlightColorState.value
                if (c.alpha > 0.001f) {
                    val radius = 16.dp.toPx()
                    drawRoundRect(
                        color = c,
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }
            }
            .padding(
                top = if (isFirstInGroup) 4.dp else 1.dp,
                bottom = if (isLastInGroup) 3.dp else 1.dp
            )
    ) {
        if (dragOffsetPx > 6f) {
            val fraction = (abs(dragOffsetPx) / triggerThresholdPx).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .size(34.dp)
                    .graphicsLayer { alpha = fraction }
                    .clip(CircleShape)
                    .background(tokens.primaryAccent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Reply,
                    contentDescription = "Reply",
                    tint = tokens.secondaryAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal,
                    enabled = swipeToReplyEnabled && !isSelectionMode,
                    onDragStopped = {
                        if (dragOffsetPx >= triggerThresholdPx) {
                            onSwipeReply()
                        }
                        dragOffsetPx = 0f
                        hapticTriggered = false
                    }
                ),
            horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelectionMode && !isOutgoing) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (isSelected) "Selected" else "Select message",
                        tint = if (isSelected) tokens.primaryAccent else tokens.secondaryText,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(20.dp)
                            .clickable(onClick = onToggleSelect)
                    )
                }

                Surface(
                    color = Color.Transparent,
                    shape = bubbleShape,
                    border = BorderStroke(
                        width = if (isSelected || isHighlighted) themeConfig.effects.selectedCardBorderWidth else themeConfig.effects.cardBorderWidth,
                        color = when {
                            isSelected -> tokens.primaryAccent
                            isHighlighted -> tokens.secondaryAccent
                            isOutgoing -> tokens.primaryAccent.copy(alpha = if (isDark) 0.40f else 0.38f)
                            else -> if (isDark) tokens.divider else Color.White.copy(alpha = 0.7f)
                        }
                    ),
                    shadowElevation = if (isDark) themeConfig.effects.cardElevation else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .captureBoundsOnDemand(boundsHolder)
                        .clip(bubbleShape)
                        .background(bubbleBrush)
                        .combinedClickable(
                            onClick = { if (isSelectionMode) onToggleSelect() },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onShowOptionsWithBounds(boundsHolder.currentBounds())
                            }
                        )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        val isBotSender = message.senderType == "BOT"
                        val isAnn = message.isAnnouncement || message.type == MessageType.ANNOUNCEMENT
                        if ((showSenderHeader && !isOutgoing) || isBotSender || isAnn) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(bottom = 4.dp)
                            ) {
                                if ((showSenderHeader && !isOutgoing) || isBotSender) {
                                    Text(
                                        text = message.senderDisplayName?.takeIf { it.isNotBlank() }
                                            ?: message.senderId.take(12),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isBotSender) tokens.secondaryAccent else tokens.primaryAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isBotSender) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = tokens.secondaryAccent.copy(alpha = 0.18f),
                                        border = BorderStroke(0.6.dp, tokens.secondaryAccent.copy(alpha = 0.55f))
                                    ) {
                                        Text(
                                            text = "BOT",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = tokens.secondaryAccent,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (isAnn) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = tokens.warning.copy(alpha = 0.18f),
                                        border = BorderStroke(0.6.dp, tokens.warning.copy(alpha = 0.55f))
                                    ) {
                                        Text(
                                            text = "ANNOUNCEMENT",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = tokens.warning,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (message.isForwarded) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Forward,
                                    contentDescription = null,
                                    tint = tokens.secondaryAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (!message.forwardedFromName.isNullOrBlank()) {
                                        "Forwarded from ${message.forwardedFromName}"
                                    } else {
                                        "Forwarded"
                                    },
                                    fontSize = 11.sp,
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.secondaryAccent
                                )
                            }
                        }

                        if (!message.replyToMessageId.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = bubbleTextColor.copy(alpha = 0.09f),
                                border = BorderStroke(0.6.dp, bubbleAccentTint.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (isSelectionMode) onToggleSelect()
                                        else onJumpToReply(message.replyToMessageId)
                                    }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .drawBehind {
                                            drawRect(
                                                color = bubbleAccentTint,
                                                size = Size(3.dp.toPx(), size.height)
                                            )
                                        }
                                        .padding(start = 11.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                                ) {
                                    Text(
                                        text = message.replySenderName?.takeIf { it.isNotBlank() } ?: "Reply",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = bubbleAccentTint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = message.replyPreview?.takeIf { it.isNotBlank() } ?: "Message",
                                        fontSize = 12.sp,
                                        color = bubbleSecondaryTextColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        when (message.type) {
                            MessageType.IMAGE -> {
                                val cachedBitmap = remember(message.mediaLocalPath) {
                                    LocalMediaManager.getCachedPreviewBitmap(message.mediaLocalPath, isVideo = false)
                                }
                                val previewBitmap by produceState<Bitmap?>(initialValue = cachedBitmap, key1 = message.mediaLocalPath) {
                                    value = LocalMediaManager.getCachedPreviewBitmap(message.mediaLocalPath, isVideo = false)
                                        ?: LocalMediaManager.loadPreviewBitmap(context, message.mediaLocalPath, isVideo = false)
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 140.dp, max = 230.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .combinedClickable(
                                            onClick = {
                                                if (isSelectionMode) onToggleSelect() else onOpenMediaViewer()
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onShowOptionsWithBounds(boundsHolder.currentBounds())
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (previewBitmap != null) {
                                        Image(
                                            bitmap = previewBitmap!!.asImageBitmap(),
                                            contentDescription = message.mediaFileName ?: "Photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                Icons.Default.Image,
                                                contentDescription = null,
                                                tint = tokens.primaryAccent,
                                                modifier = Modifier.size(36.dp)
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Tap to view photo",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = message.mediaFileName ?: message.content,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = bubbleTextColor
                                )
                                if (message.mediaSizeBytes != null) {
                                    Text(
                                        text = "Photo • ${LocalMediaManager.formatFileSize(message.mediaSizeBytes)}",
                                        fontSize = 11.sp,
                                        color = bubbleSecondaryTextColor
                                    )
                                }
                            }

                            MessageType.VIDEO -> {
                                val videoPath = message.mediaLocalPath
                                if (videoPath.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(tokens.mainBg)
                                            .combinedClickable(
                                                onClick = { if (isSelectionMode) onToggleSelect() },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onShowOptionsWithBounds(boundsHolder.currentBounds())
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(16.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Videocam,
                                                contentDescription = null,
                                                tint = tokens.primaryAccent,
                                                modifier = Modifier.size(34.dp)
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "Video unavailable on this device",
                                                fontSize = 12.sp,
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                } else if (isVideoPlaying) {
                                    InlineExoVideoPlayer(
                                        path = videoPath,
                                        mimeType = message.mediaMimeType,
                                        context = context,
                                        onPlaybackFinished = onStopInlineVideo,
                                        onOpenFullscreen = {
                                            onStopInlineVideo()
                                            onOpenMediaViewer()
                                        }
                                    )
                                } else {
                                    val cachedThumb = remember(videoPath) {
                                        LocalMediaManager.getCachedPreviewBitmap(videoPath, isVideo = true)
                                    }
                                    val thumbBitmap by produceState<Bitmap?>(initialValue = cachedThumb, key1 = videoPath) {
                                        value = LocalMediaManager.getCachedPreviewBitmap(videoPath, isVideo = true)
                                            ?: LocalMediaManager.loadPreviewBitmap(context, videoPath, isVideo = true)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(190.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(tokens.mainBg)
                                            .combinedClickable(
                                                onClick = {
                                                    if (isSelectionMode) onToggleSelect() else onToggleInlineVideo()
                                                },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onShowOptionsWithBounds(boundsHolder.currentBounds())
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (thumbBitmap != null) {
                                            Image(
                                                bitmap = thumbBitmap!!.asImageBitmap(),
                                                contentDescription = message.mediaFileName ?: "Video",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.62f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.PlayArrow,
                                                contentDescription = "Play Video",
                                                tint = Color.White,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = onOpenMediaViewer,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.55f))
                                        ) {
                                            Icon(
                                                Icons.Default.Fullscreen,
                                                contentDescription = "Fullscreen",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        if (message.mediaDurationSeconds != null) {
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.65f),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(8.dp)
                                            ) {
                                                Text(
                                                    text = "🎬 ${LocalMediaManager.formatDuration(message.mediaDurationSeconds)}",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = message.mediaFileName ?: message.content,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = bubbleTextColor
                                )
                                if (message.mediaSizeBytes != null) {
                                    Text(
                                        text = "Video • ${LocalMediaManager.formatFileSize(message.mediaSizeBytes)}",
                                        fontSize = 11.sp,
                                        color = bubbleSecondaryTextColor
                                    )
                                }
                            }

                            MessageType.AUDIO -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    IconButton(
                                        onClick = { if (isSelectionMode) onToggleSelect() else onPlayPauseAudio() },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(tokens.primaryAccent)
                                    ) {
                                        Icon(
                                            imageVector = if (isAudioPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isAudioPlaying) "Pause" else "Play",
                                            tint = tokens.onAccent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        val activeBarColor = bubbleAccentTint
                                        val inactiveBarColor = remember(bubbleSecondaryTextColor) {
                                            bubbleSecondaryTextColor.copy(alpha = 0.42f)
                                        }
                                        Spacer(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(20.dp)
                                                .drawBehind {
                                                    val barWidth = 3.dp.toPx()
                                                    val gap = 3.dp.toPx()
                                                    val step = barWidth + gap
                                                    val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                                    val count = audioWaveformHeights.size
                                                    val centerY = size.height * 0.5f
                                                    for (idx in 0 until count) {
                                                        val barX = idx * step
                                                        if (barX + barWidth > size.width) break
                                                        val barH = audioWaveformHeights[idx].dp.toPx()
                                                        val barFraction = idx.toFloat() / count.toFloat()
                                                        val isActiveBar = isAudioPlaying && audioProgress >= barFraction
                                                        drawRoundRect(
                                                            color = if (isActiveBar) activeBarColor else inactiveBarColor,
                                                            topLeft = Offset(barX, centerY - barH * 0.5f),
                                                            size = Size(barWidth, barH),
                                                            cornerRadius = corner
                                                        )
                                                    }
                                                }
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        val durationLabel = message.mediaDurationSeconds?.let {
                                            LocalMediaManager.formatDuration(it)
                                        } ?: "Audio"
                                        val sizeLabel = message.mediaSizeBytes?.let {
                                            " • ${LocalMediaManager.formatFileSize(it)}"
                                        }.orEmpty()
                                        val titleLabel = message.mediaFileName?.takeIf { !it.startsWith("voice_") } ?: "Voice note"
                                        Text(
                                            text = "$durationLabel • $titleLabel$sizeLabel",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = bubbleSecondaryTextColor
                                        )
                                    }
                                    if (!message.mediaLocalPath.isNullOrBlank()) {
                                        IconButton(
                                            onClick = onOpenFileExternally,
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = "Open externally",
                                                tint = bubbleSecondaryTextColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            MessageType.FILE -> {
                                val fileName = message.mediaFileName ?: message.content.removePrefix("📎 File: ").substringBefore(" (")
                                val ext = fileName.substringAfterLast('.', "FILE").uppercase().take(5)
                                val badgeColor = fileBadgeColor(ext, tokens)
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (isSelectionMode) onToggleSelect() else onOpenFileExternally()
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onShowOptionsWithBounds(boundsHolder.currentBounds())
                                            }
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = badgeColor,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = ext,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fileName,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            val sizeLabel = LocalMediaManager.formatFileSize(message.mediaSizeBytes)
                                            val mimeShort = message.mediaMimeType?.substringAfter('/')?.uppercase() ?: ext
                                            Text(
                                                text = "$sizeLabel • $mimeShort • Tap to open",
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = "Open File",
                                            tint = tokens.primaryAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            else -> {
                                Text(
                                    text = message.content,
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp,
                                    color = bubbleTextColor,
                                    modifier = if (!message.mediaLocalPath.isNullOrBlank()) {
                                        Modifier.combinedClickable(
                                            onClick = {
                                                if (isSelectionMode) onToggleSelect() else onOpenFileExternally()
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onShowOptionsWithBounds(boundsHolder.currentBounds())
                                            }
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        if ((message.isAnnouncement || message.type == MessageType.ANNOUNCEMENT) && onAcknowledgeAnnouncement != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp),
                                horizontalArrangement = Arrangement.Start
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (message.hasAcknowledged) {
                                        tokens.success.copy(alpha = 0.18f)
                                    } else {
                                        tokens.primaryAccent.copy(alpha = 0.16f)
                                    },
                                    border = BorderStroke(
                                        0.7.dp,
                                        if (message.hasAcknowledged) tokens.success.copy(alpha = 0.5f) else tokens.primaryAccent.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = !message.hasAcknowledged, onClick = onAcknowledgeAnnouncement)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (message.hasAcknowledged) Icons.Default.DoneAll else Icons.Default.Done,
                                            contentDescription = null,
                                            tint = if (message.hasAcknowledged) tokens.success else tokens.primaryAccent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = if (message.hasAcknowledged) {
                                                "Acknowledged (${message.acknowledgedByCount})"
                                            } else if (message.acknowledgedByCount > 0) {
                                                "Acknowledge (${message.acknowledgedByCount})"
                                            } else {
                                                "Acknowledge"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (message.hasAcknowledged) tokens.success else tokens.primaryAccent
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreHoriz,
                                contentDescription = "Message Options",
                                tint = bubbleSecondaryTextColor.copy(alpha = 0.78f),
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .clickable { onShowOptionsWithBounds(boundsHolder.currentBounds()) }
                            )
                            if (message.isPinned) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = "Pinned message",
                                    tint = bubbleAccentTint,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            if (message.editedAt != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Edited",
                                    fontSize = 10.5.sp,
                                    fontStyle = FontStyle.Italic,
                                    color = bubbleSecondaryTextColor
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = formattedTime,
                                style = ZeroTraceNumericStyle,
                                fontSize = 11.sp,
                                color = bubbleSecondaryTextColor
                            )
                            if (isOutgoing) {
                                Spacer(modifier = Modifier.width(4.dp))
                                when (message.status) {
                                    MessageStatus.SENDING -> {
                                        Icon(
                                            Icons.Default.Schedule,
                                            contentDescription = "Sending",
                                            tint = bubbleSecondaryTextColor.copy(alpha = 0.78f),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    MessageStatus.SENT -> {
                                        Icon(
                                            Icons.Default.Done,
                                            contentDescription = "Sent",
                                            tint = bubbleSecondaryTextColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    MessageStatus.DELIVERED -> {
                                        Icon(
                                            Icons.Default.DoneAll,
                                            contentDescription = "Delivered",
                                            tint = bubbleSecondaryTextColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    MessageStatus.READ -> {
                                        Icon(
                                            Icons.Default.DoneAll,
                                            contentDescription = "Read",
                                            tint = bubbleAccentTint,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isSelectionMode && isOutgoing) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (isSelected) "Selected" else "Select message",
                        tint = if (isSelected) tokens.primaryAccent else tokens.secondaryText,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(20.dp)
                            .clickable(onClick = onToggleSelect)
                    )
                }
            }

            if (reactions.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .padding(top = 3.dp, start = if (isOutgoing) 28.dp else 4.dp, end = if (isOutgoing) 4.dp else 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    reactions.forEach { summary ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (summary.includesCurrentUser) {
                                tokens.primaryAccent.copy(alpha = 0.22f)
                            } else {
                                tokens.surface.copy(alpha = 0.92f)
                            },
                            border = BorderStroke(
                                0.85.dp,
                                if (summary.includesCurrentUser) tokens.secondaryAccent else tokens.divider
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = { onToggleReaction(summary.emoji) },
                                    onLongClick = onShowReactionDetails
                                )
                                .semantics {
                                    contentDescription = "Reaction ${summary.emoji} count ${summary.count}"
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = summary.emoji, fontSize = 13.sp)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = summary.count.toString(),
                                    style = ZeroTraceNumericStyle,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (summary.includesCurrentUser) tokens.primaryText else tokens.secondaryText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InlineExoVideoPlayer(
    path: String,
    mimeType: String?,
    context: Context,
    onPlaybackFinished: () -> Unit,
    onOpenFullscreen: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val videoUri = remember(path) {
        LocalMediaManager.resolvePlayableUri(context, path)
    }

    if (videoUri == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.mainBg),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Video file not found locally.", color = Color.White, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(onClick = onPlaybackFinished) {
                    Text("Close", color = tokens.primaryAccent)
                }
            }
        }
        return
    }

    var isPlaying by remember(videoUri) { mutableStateOf(true) }
    var isMuted by remember(videoUri) { mutableStateOf(false) }
    var progress by remember(videoUri) { mutableFloatStateOf(0f) }
    var positionMs by remember(videoUri) { mutableLongStateOf(0L) }
    var durationMs by remember(videoUri) { mutableLongStateOf(0L) }
    var errorMessage by remember(videoUri) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onPlaybackFinished()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMessage = error.localizedMessage ?: "Unable to play video."
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.setVideoTextureView(null)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, errorMessage) {
        while (errorMessage == null) {
            val dur = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = dur
            positionMs = pos
            progress = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            delay(250)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .clickable {
                if (errorMessage == null) {
                    val nextPlay = !exoPlayer.playWhenReady
                    exoPlayer.playWhenReady = nextPlay
                    isPlaying = nextPlay
                }
            }
    ) {
        if (errorMessage != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = errorMessage ?: "Unable to play video.",
                    color = Color.White,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            LocalMediaManager.openWithSystemViewer(
                                context = context,
                                pathOrUri = path,
                                mimeType = mimeType
                            )
                        }
                    ) {
                        Text("Open", color = tokens.secondaryAccent)
                    }
                    TextButton(onClick = onPlaybackFinished) {
                        Text("Close", color = Color.White.copy(alpha = 0.8f))
                    }
                }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).also { tv ->
                        exoPlayer.setVideoTextureView(tv)
                    }
                },
                update = { tv ->
                    exoPlayer.setVideoTextureView(tv)
                },
                onRelease = {
                    exoPlayer.setVideoTextureView(null)
                },
                modifier = Modifier.fillMaxSize()
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        isMuted = !isMuted
                        exoPlayer.volume = if (isMuted) 0f else 1f
                    },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Unmute" else "Mute",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onOpenFullscreen,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        Icons.Default.Fullscreen,
                        contentDescription = "Fullscreen",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onPlaybackFinished,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Stop Video",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (!isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Resume Video",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = LocalMediaManager.formatDuration((positionMs / 1000L).toInt()),
                        color = Color.White,
                        fontSize = 10.sp
                    )
                    Text(
                        text = LocalMediaManager.formatDuration((durationMs / 1000L).toInt()),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 10.sp
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = tokens.primaryAccent,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

@Composable
fun MediaViewerDialog(
    message: Message,
    context: Context,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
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
                        Text(
                            text = message.mediaFileName ?: "Media",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = LocalMediaManager.formatFileSize(message.mediaSizeBytes),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }
                    TextButton(
                        onClick = {
                            val opened = LocalMediaManager.openWithSystemViewer(
                                context = context,
                                pathOrUri = message.mediaLocalPath,
                                mimeType = message.mediaMimeType
                            )
                            if (!opened) {
                                Toast.makeText(context, "Unable to open externally.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = tokens.secondaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open", color = tokens.secondaryAccent)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val path = message.mediaLocalPath
                    if (path.isNullOrBlank()) {
                        Text("Media file is not available locally.", color = Color.White)
                    } else if (message.type == MessageType.VIDEO) {
                        val videoUri = remember(path) {
                            LocalMediaManager.resolvePlayableUri(context, path)
                        }
                        if (videoUri != null) {
                            var playbackError by remember(videoUri) { mutableStateOf<String?>(null) }
                            val exoPlayer = remember(videoUri) {
                                ExoPlayer.Builder(context).build().apply {
                                    setMediaItem(MediaItem.fromUri(videoUri))
                                    prepare()
                                    playWhenReady = true
                                }
                            }
                            DisposableEffect(exoPlayer) {
                                val listener = object : Player.Listener {
                                    override fun onPlayerError(error: PlaybackException) {
                                        playbackError = error.localizedMessage ?: "Unable to play video."
                                    }
                                }
                                exoPlayer.addListener(listener)
                                onDispose {
                                    exoPlayer.removeListener(listener)
                                    exoPlayer.release()
                                }
                            }
                            if (playbackError != null) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Text(playbackError!!, color = Color.White)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(
                                        onClick = {
                                            LocalMediaManager.openWithSystemViewer(
                                                context = context,
                                                pathOrUri = path,
                                                mimeType = message.mediaMimeType
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.primaryAccent,
                                            contentColor = tokens.onAccent
                                        )
                                    ) {
                                        Text("Open in External Player")
                                    }
                                }
                            } else {
                                AndroidView(
                                    factory = { ctx ->
                                        (LayoutInflater.from(ctx).inflate(R.layout.view_exo_texture_player, null) as PlayerView).apply {
                                            player = exoPlayer
                                            keepScreenOn = true
                                        }
                                    },
                                    update = { playerView ->
                                        if (playerView.player !== exoPlayer) {
                                            playerView.player = exoPlayer
                                        }
                                    },
                                    onRelease = { playerView ->
                                        playerView.player = null
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Text("Unable to play video.", color = Color.White)
                        }
                    } else {
                        val cachedFull = remember(path) {
                            LocalMediaManager.getCachedPreviewBitmap(path, isVideo = false)
                        }
                        val fullBitmap by produceState<Bitmap?>(initialValue = cachedFull, key1 = path) {
                            value = LocalMediaManager.getCachedPreviewBitmap(path, isVideo = false)
                                ?: LocalMediaManager.loadPreviewBitmap(context, path, isVideo = false)
                        }
                        if (fullBitmap != null) {
                            Image(
                                bitmap = fullBitmap!!.asImageBitmap(),
                                contentDescription = message.mediaFileName ?: "Photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text("Unable to render image.", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AttachmentActionItem(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(color)
        ) {
            Icon(icon, contentDescription = label, tint = Color.White)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun LiveStreamingBubbleItem(
    text: String,
    isOutgoing: Boolean,
    label: String,
    outgoingBg: Color,
    incomingBg: Color
) {
    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    }

    val tokens = LocalZeroTraceTokens.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = (if (isOutgoing) outgoingBg else incomingBg).copy(alpha = 0.85f),
            shape = bubbleShape,
            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.7f)),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(0.84f)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.primaryAccent
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = text,
                    fontSize = 15.sp,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private fun fileBadgeColor(ext: String, tokens: ZeroTraceThemeTokens): Color = when (ext.uppercase()) {
    "PDF" -> tokens.error
    "DOC", "DOCX", "TXT", "RTF" -> tokens.primaryAccent
    "XLS", "XLSX", "CSV" -> tokens.success
    "PPT", "PPTX" -> tokens.tertiaryAccent
    "ZIP", "RAR", "7Z", "TAR" -> tokens.secondaryAccent
    "APK" -> tokens.elevatedSurface
    else -> tokens.divider
}
