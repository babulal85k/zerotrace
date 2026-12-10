package com.connect.chat.ui.chat

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.theme.ConnectCheckmarkGray
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ThemeColorUtils
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.themeGlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class MessageMenuActionId {
    REPLY,
    FORWARD,
    COPY,
    TRANSLATE,
    PIN,
    REPORT,
    MORE
}

data class MessageMenuActionSpec(
    val id: MessageMenuActionId,
    val label: String,
    val isDestructive: Boolean = false,
)

data class MessageSelectionAnchor(
    val message: Message,
    val boundsInRoot: Rect = Rect.Zero
)

data class MessageOverlayPlacement(
    val toolbarX: Int,
    val toolbarY: Int,
    val previewX: Int,
    val previewY: Int,
    val previewMaxHeightPx: Int,
    val menuX: Int,
    val menuY: Int,
    val menuMaxHeightPx: Int,
    val menuPlacedAboveMessage: Boolean
)

private val LINK_URL_REGEX = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

fun isSharedLinkMessage(message: Message): Boolean =
    (message.type == MessageType.TEXT) && LINK_URL_REGEX.containsMatchIn(message.content)

fun extractCopyableMessageText(message: Message): String {
    return if (message.type == MessageType.TEXT && message.content.isNotBlank()) {
        message.content.trim()
    } else {
        ""
    }
}

fun resolveContextualMenuActions(
    message: Message,
    isOutgoing: Boolean,
    isContactSaved: Boolean,
    messageForwardingEnabled: Boolean
): List<MessageMenuActionSpec> {
    val actions = mutableListOf<MessageMenuActionSpec>()
    if (message.type != MessageType.SYSTEM && isContactSaved) {
        actions.add(MessageMenuActionSpec(MessageMenuActionId.REPLY, "Reply"))
        if (messageForwardingEnabled) {
            actions.add(MessageMenuActionSpec(MessageMenuActionId.FORWARD, "Forward"))
        }
    }
    if (extractCopyableMessageText(message).isNotBlank()) {
        actions.add(MessageMenuActionSpec(MessageMenuActionId.COPY, "Copy"))
        actions.add(MessageMenuActionSpec(MessageMenuActionId.TRANSLATE, "Translate"))
    }
    if (message.type != MessageType.SYSTEM) {
        actions.add(
            MessageMenuActionSpec(
                id = MessageMenuActionId.PIN,
                label = if (message.isPinned) "Unpin" else "Pin"
            )
        )
    }
    if (!isOutgoing && message.type != MessageType.SYSTEM) {
        actions.add(
            MessageMenuActionSpec(
                id = MessageMenuActionId.REPORT,
                label = "Report",
                isDestructive = true
            )
        )
    }
    actions.add(MessageMenuActionSpec(MessageMenuActionId.MORE, "More"))
    return actions
}

fun calculateMessageOverlayPlacement(
    containerWidthPx: Int,
    containerHeightPx: Int,
    safeTopPx: Int,
    safeBottomPx: Int,
    anchorTopPx: Int,
    anchorBottomPx: Int,
    toolbarWidthPx: Int,
    toolbarHeightPx: Int,
    previewWidthPx: Int,
    naturalPreviewHeightPx: Int,
    menuWidthPx: Int,
    menuHeightPx: Int,
    gapPx: Int,
    sideMarginPx: Int,
    isOutgoing: Boolean
): MessageOverlayPlacement {
    val clampedSafeTop = safeTopPx.coerceIn(0, (containerHeightPx - 1).coerceAtLeast(0))
    val clampedSafeBottom = safeBottomPx.coerceIn(clampedSafeTop + 1, containerHeightPx.coerceAtLeast(clampedSafeTop + 1))
    val availableH = (clampedSafeBottom - clampedSafeTop).coerceAtLeast(1)

    fun alignedX(widthPx: Int): Int {
        val maxX = (containerWidthPx - sideMarginPx - widthPx).coerceAtLeast(sideMarginPx)
        return if (isOutgoing) {
            maxX
        } else {
            sideMarginPx.coerceAtMost(maxX)
        }
    }

    val toolbarX = alignedX(toolbarWidthPx)
    val previewX = alignedX(previewWidthPx)
    val menuX = alignedX(menuWidthPx)

    val safeNaturalPreviewH = naturalPreviewHeightPx.coerceAtLeast(1)
    val minMenuBudget = menuHeightPx.coerceAtMost(max(120, availableH / 3))
    val maxPreviewBudget = (availableH - toolbarHeightPx - minMenuBudget - 2 * gapPx)
        .coerceAtLeast(max(64, availableH / 5))
    val previewH = safeNaturalPreviewH.coerceAtMost(maxPreviewBudget)
    val maxMenuForPreview = (availableH - toolbarHeightPx - previewH - 2 * gapPx).coerceAtLeast(96)
    val effectiveMenuH = menuHeightPx.coerceAtMost(maxMenuForPreview)

    val hasValidAnchor = anchorBottomPx > anchorTopPx
    val preferredAnchorTop = if (hasValidAnchor) {
        anchorTopPx
    } else {
        clampedSafeTop + ((availableH - (toolbarHeightPx + gapPx + previewH + gapPx + effectiveMenuH)) / 2).coerceAtLeast(0)
    }

    val fitsStandardAroundAnchor =
        (preferredAnchorTop - gapPx - toolbarHeightPx >= clampedSafeTop) &&
            (preferredAnchorTop + previewH + gapPx + effectiveMenuH <= clampedSafeBottom)

    val fitsFlippedAboveAnchor =
        (preferredAnchorTop - gapPx - effectiveMenuH - gapPx - toolbarHeightPx >= clampedSafeTop) &&
            (preferredAnchorTop + previewH <= clampedSafeBottom)

    return when {
        fitsStandardAroundAnchor -> {
            val previewY = preferredAnchorTop
            val toolbarY = previewY - gapPx - toolbarHeightPx
            val menuY = previewY + previewH + gapPx
            MessageOverlayPlacement(
                toolbarX = toolbarX,
                toolbarY = toolbarY,
                previewX = previewX,
                previewY = previewY,
                previewMaxHeightPx = previewH,
                menuX = menuX,
                menuY = menuY,
                menuMaxHeightPx = effectiveMenuH,
                menuPlacedAboveMessage = false
            )
        }
        fitsFlippedAboveAnchor -> {
            val previewY = preferredAnchorTop
            val menuY = previewY - gapPx - effectiveMenuH
            val toolbarY = menuY - gapPx - toolbarHeightPx
            MessageOverlayPlacement(
                toolbarX = toolbarX,
                toolbarY = toolbarY,
                previewX = previewX,
                previewY = previewY,
                previewMaxHeightPx = previewH,
                menuX = menuX,
                menuY = menuY,
                menuMaxHeightPx = effectiveMenuH,
                menuPlacedAboveMessage = true
            )
        }
        else -> {
            val minPreviewY = clampedSafeTop + toolbarHeightPx + gapPx
            val maxPreviewY = (clampedSafeBottom - effectiveMenuH - gapPx - previewH).coerceAtLeast(minPreviewY)
            val previewY = preferredAnchorTop.coerceIn(minPreviewY, maxPreviewY)
            val toolbarY = (previewY - gapPx - toolbarHeightPx).coerceAtLeast(clampedSafeTop)
            val menuY = (previewY + previewH + gapPx).coerceAtMost((clampedSafeBottom - effectiveMenuH).coerceAtLeast(clampedSafeTop))
            MessageOverlayPlacement(
                toolbarX = toolbarX,
                toolbarY = toolbarY,
                previewX = previewX,
                previewY = previewY,
                previewMaxHeightPx = previewH,
                menuX = menuX,
                menuY = menuY,
                menuMaxHeightPx = effectiveMenuH,
                menuPlacedAboveMessage = false
            )
        }
    }
}

@Composable
fun MessageInteractionOverlay(
    anchor: MessageSelectionAnchor?,
    currentUserId: String,
    contactId: String,
    isContactSaved: Boolean,
    reactionsEnabled: Boolean,
    messageForwardingEnabled: Boolean,
    reactionsByMessageId: Map<String, List<MessageReaction>>,
    onDismiss: () -> Unit,
    onSelectReaction: (Message, String) -> Unit,
    onOpenFullEmojiPicker: (Message) -> Unit,
    onReply: (Message) -> Unit,
    onForward: (Message) -> Unit,
    onCopy: (Message) -> Unit,
    onTranslate: (Message) -> Unit,
    onTogglePin: (Message) -> Unit,
    onReport: (Message) -> Unit,
    onOpenMore: (Message) -> Unit,
    isOutgoingOverride: Boolean? = null
) {
    val selected = anchor?.message ?: return
    val themeConfig = LocalThemeConfig.current
    val isDark = themeConfig.colors.isDark
    val density = LocalDensity.current
    val reduceMotion = themeConfig.animations.isReducedOrOff

    BackHandler(onBack = onDismiss)

    var visible by remember(selected.id) { mutableStateOf(reduceMotion) }
    LaunchedEffect(selected.id, reduceMotion) {
        visible = true
    }

    val isOutgoing = isOutgoingOverride ?: (selected.senderId != contactId)
    val ownEmoji = reactionsByMessageId[selected.id]?.find { it.reactorId == currentUserId }?.emoji
    val menuActions = remember(selected.id, selected.isPinned, selected.type, selected.content, isOutgoing, isContactSaved, messageForwardingEnabled) {
        resolveContextualMenuActions(
            message = selected,
            isOutgoing = isOutgoing,
            isContactSaved = isContactSaved,
            messageForwardingEnabled = messageForwardingEnabled
        )
    }

    val statusTopPx = WindowInsets.statusBars.getTop(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val bottomInsetPx = max(navBottomPx, imeBottomPx)

    val marginPx = with(density) { 14.dp.roundToPx() }
    val gapPx = with(density) { 10.dp.roundToPx() }
    val topSafePaddingPx = statusTopPx + with(density) { 12.dp.roundToPx() }
    val bottomSafePaddingPx = bottomInsetPx + with(density) { 14.dp.roundToPx() }

    val showReactionToolbar = reactionsEnabled && selected.type != MessageType.SYSTEM
    var toolbarSizePx by remember(selected.id) { mutableStateOf(androidx.compose.ui.unit.IntSize(0, 0)) }
    var previewSizePx by remember(selected.id) { mutableStateOf(androidx.compose.ui.unit.IntSize(0, 0)) }
    var menuSizePx by remember(selected.id) { mutableStateOf(androidx.compose.ui.unit.IntSize(0, 0)) }

    val fallbackToolbarW = with(density) { 316.dp.roundToPx() }
    val fallbackToolbarH = if (showReactionToolbar) with(density) { 54.dp.roundToPx() } else 0
    val fallbackPreviewW = with(density) { 260.dp.roundToPx() }
    val fallbackPreviewH = with(density) { 88.dp.roundToPx() }
    val fallbackMenuW = with(density) { 236.dp.roundToPx() }
    val fallbackMenuH = with(density) { (menuActions.size * 48 + 16).dp.roundToPx() }

    val animDuration = if (reduceMotion) 0 else themeConfig.animations.filterTransitionMs.coerceIn(140, 240)
    val scrimColor = if (isDark) Color.Black.copy(alpha = 0.64f) else Color.Black.copy(alpha = 0.44f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .semantics { contentDescription = "Message interaction overlay" }
    ) {
        val containerW = constraints.maxWidth
        val containerH = constraints.maxHeight
        val safeBottomPx = (containerH - bottomSafePaddingPx).coerceAtLeast(topSafePaddingPx + 120)

        val effectiveToolbarW = if (toolbarSizePx.width > 0) toolbarSizePx.width else fallbackToolbarW.coerceAtMost((containerW - 2 * marginPx).coerceAtLeast(1))
        val effectiveToolbarH = if (!showReactionToolbar) 0 else if (toolbarSizePx.height > 0) toolbarSizePx.height else fallbackToolbarH
        val effectivePreviewW = if (previewSizePx.width > 0) previewSizePx.width else fallbackPreviewW.coerceAtMost((containerW - 2 * marginPx).coerceAtLeast(1))
        val effectivePreviewH = if (previewSizePx.height > 0) previewSizePx.height else fallbackPreviewH
        val effectiveMenuW = if (menuSizePx.width > 0) menuSizePx.width else fallbackMenuW.coerceAtMost((containerW - 2 * marginPx).coerceAtLeast(1))
        val effectiveMenuH = if (menuSizePx.height > 0) menuSizePx.height else fallbackMenuH

        val placement = calculateMessageOverlayPlacement(
            containerWidthPx = containerW,
            containerHeightPx = containerH,
            safeTopPx = topSafePaddingPx,
            safeBottomPx = safeBottomPx,
            anchorTopPx = anchor.boundsInRoot.top.roundToInt(),
            anchorBottomPx = anchor.boundsInRoot.bottom.roundToInt(),
            toolbarWidthPx = effectiveToolbarW,
            toolbarHeightPx = effectiveToolbarH,
            previewWidthPx = effectivePreviewW,
            naturalPreviewHeightPx = effectivePreviewH,
            menuWidthPx = effectiveMenuW,
            menuHeightPx = effectiveMenuH,
            gapPx = gapPx,
            sideMarginPx = marginPx,
            isOutgoing = isOutgoing
        )

        // Dimmed backdrop scrim dismissing on outside tap
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(animDuration)),
            exit = fadeOut(tween(animDuration)),
            modifier = Modifier.matchParentSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .semantics { contentDescription = "Dismiss message options" }
            )
        }

        // 1. Floating Quick-Reaction Toolbar above the selected message
        if (showReactionToolbar) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(animDuration)) + scaleIn(
                    initialScale = if (reduceMotion) 1f else 0.88f,
                    transformOrigin = TransformOrigin(if (isOutgoing) 0.85f else 0.15f, 1f),
                    animationSpec = tween(animDuration)
                ),
                exit = fadeOut(tween(animDuration)) + scaleOut(
                    targetScale = if (reduceMotion) 1f else 0.92f,
                    animationSpec = tween(animDuration)
                ),
                modifier = Modifier
                    .offset { IntOffset(placement.toolbarX, placement.toolbarY) }
                    .onSizeChanged { toolbarSizePx = it }
            ) {
                FloatingQuickReactionToolbar(
                    activeEmoji = ownEmoji,
                    maxWidthDp = with(density) { (containerW - 2 * marginPx).coerceAtLeast(200).toDp() },
                    onSelectEmoji = { emoji -> onSelectReaction(selected, emoji) },
                    onOpenMoreEmojis = { onOpenFullEmojiPicker(selected) }
                )
            }
        }

        // 2. Highlighted Selected Message Preview
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(animDuration)) + scaleIn(
                initialScale = if (reduceMotion) 1f else 0.96f,
                animationSpec = tween(animDuration)
            ),
            exit = fadeOut(tween(animDuration)),
            modifier = Modifier
                .offset { IntOffset(placement.previewX, placement.previewY) }
                .onSizeChanged { previewSizePx = it }
        ) {
            SelectedMessageHighlightPreview(
                message = selected,
                isOutgoing = isOutgoing,
                maxWidthDp = with(density) { ((containerW - 2 * marginPx) * 0.84f).roundToInt().coerceAtLeast(180).toDp() },
                maxHeightDp = with(density) { placement.previewMaxHeightPx.toDp() }
            )
        }

        // 3. Floating Contextual Message Menu
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(animDuration)) + scaleIn(
                initialScale = if (reduceMotion) 1f else 0.90f,
                transformOrigin = TransformOrigin(
                    if (isOutgoing) 0.85f else 0.15f,
                    if (placement.menuPlacedAboveMessage) 1f else 0f
                ),
                animationSpec = tween(animDuration)
            ),
            exit = fadeOut(tween(animDuration)) + scaleOut(
                targetScale = if (reduceMotion) 1f else 0.94f,
                animationSpec = tween(animDuration)
            ),
            modifier = Modifier
                .offset { IntOffset(placement.menuX, placement.menuY) }
                .onSizeChanged { menuSizePx = it }
        ) {
            FloatingContextualMessageMenu(
                actions = menuActions,
                maxHeightDp = with(density) { placement.menuMaxHeightPx.toDp() },
                maxWidthDp = with(density) { (containerW - 2 * marginPx).coerceAtLeast(180).toDp() },
                onActionClick = { actionId ->
                    when (actionId) {
                        MessageMenuActionId.REPLY -> onReply(selected)
                        MessageMenuActionId.FORWARD -> onForward(selected)
                        MessageMenuActionId.COPY -> onCopy(selected)
                        MessageMenuActionId.TRANSLATE -> onTranslate(selected)
                        MessageMenuActionId.PIN -> onTogglePin(selected)
                        MessageMenuActionId.REPORT -> onReport(selected)
                        MessageMenuActionId.MORE -> onOpenMore(selected)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingQuickReactionToolbar(
    activeEmoji: String?,
    maxWidthDp: androidx.compose.ui.unit.Dp,
    onSelectEmoji: (String) -> Unit,
    onOpenMoreEmojis: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeConfig = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val isDark = themeConfig.colors.isDark
    val haptic = LocalHapticFeedback.current
    var previewedEmoji by remember { mutableStateOf<String?>(null) }

    val surfaceColor = if (isDark) {
        themeConfig.colors.elevatedSurface.copy(alpha = 0.96f)
    } else {
        themeConfig.colors.surface.copy(alpha = 0.98f)
    }
    val glowModifier = if (themeConfig.effects.isGlowEnabled) {
        Modifier.themeGlow(
            color = themeConfig.colors.glowColor,
            alpha = themeConfig.effects.componentGlowAlpha * 0.55f,
            radiusScale = 0.85f
        )
    } else {
        Modifier
    }

    Box(modifier = modifier.widthIn(max = maxWidthDp)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = surfaceColor,
            border = BorderStroke(
                width = themeConfig.effects.cardBorderWidth,
                color = if (isDark) tokens.primaryAccent.copy(alpha = 0.32f) else tokens.divider
            ),
            shadowElevation = themeConfig.effects.elevatedCardElevation,
            modifier = glowModifier
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QUICK_REACTION_EMOJIS.forEach { emoji ->
                    val isSelected = activeEmoji == emoji
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) tokens.primaryAccent.copy(alpha = 0.24f)
                                else Color.Transparent
                            )
                            .combinedClickable(
                                onClick = {
                                    previewedEmoji = null
                                    onSelectEmoji(emoji)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    previewedEmoji = if (previewedEmoji == emoji) null else emoji
                                }
                            )
                            .semantics { contentDescription = "React with $emoji" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = emoji, fontSize = 21.sp)
                    }
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDark) tokens.surface.copy(alpha = 0.85f)
                            else tokens.elevatedSurface.copy(alpha = 0.85f)
                        )
                        .clickable(role = Role.Button) {
                            previewedEmoji = null
                            onOpenMoreEmojis()
                        }
                        .semantics { contentDescription = "More emojis" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "More emojis",
                        tint = tokens.secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        previewedEmoji?.let { previewEmoji ->
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, -140),
                onDismissRequest = { previewedEmoji = null },
                properties = PopupProperties(focusable = false)
            ) {
                Surface(
                    shape = CircleShape,
                    color = surfaceColor,
                    border = BorderStroke(1.2.dp, tokens.primaryAccent),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .size(64.dp)
                        .clickable {
                            previewedEmoji = null
                            onSelectEmoji(previewEmoji)
                        }
                        .semantics { contentDescription = "Reaction preview $previewEmoji" }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = previewEmoji, fontSize = 36.sp)
                    }
                }
            }
        }
    }
}

private val overlayTimeFormatLocal = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
}

@Composable
private fun SelectedMessageHighlightPreview(
    message: Message,
    isOutgoing: Boolean,
    maxWidthDp: androidx.compose.ui.unit.Dp,
    maxHeightDp: androidx.compose.ui.unit.Dp
) {
    val context = LocalContext.current
    val themeConfig = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val formattedTime = remember(message.timestamp) {
        overlayTimeFormatLocal.get()!!.format(Date(message.timestamp))
    }

    val bubbleShape = RoundedCornerShape(
        topStart = if (!isOutgoing) 8.dp else 20.dp,
        topEnd = if (isOutgoing) 8.dp else 20.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp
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
    val glowModifier = if (themeConfig.effects.isGlowEnabled) {
        Modifier.themeGlow(
            color = tokens.primaryAccent,
            alpha = themeConfig.effects.componentGlowAlpha * 0.6f,
            radiusScale = 0.9f
        )
    } else {
        Modifier
    }

    Surface(
        color = Color.Transparent,
        shape = bubbleShape,
        border = BorderStroke(
            width = themeConfig.effects.selectedCardBorderWidth,
            color = tokens.primaryAccent
        ),
        shadowElevation = 10.dp,
        modifier = glowModifier
            .widthIn(min = 120.dp, max = maxWidthDp)
            .heightIn(max = maxHeightDp)
            .clip(bubbleShape)
            .background(bubbleBrush)
            .clearAndSetSemantics { contentDescription = "Selected message preview" }
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            if (!message.replyToMessageId.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = bubbleTextColor.copy(alpha = 0.09f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(bubbleAccentTint)
                        )
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Text(
                                text = message.replySenderName?.takeIf { it.isNotBlank() } ?: "Reply",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = bubbleAccentTint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = message.replyPreview?.takeIf { it.isNotBlank() } ?: "Message",
                                fontSize = 11.5.sp,
                                color = bubbleSecondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            when (message.type) {
                MessageType.IMAGE -> {
                    val cachedBitmap = remember(message.mediaLocalPath) {
                        LocalMediaManager.getCachedPreviewBitmap(message.mediaLocalPath, isVideo = false)
                    }
                    val bitmap by produceState<Bitmap?>(initialValue = cachedBitmap, key1 = message.mediaLocalPath) {
                        value = LocalMediaManager.getCachedPreviewBitmap(message.mediaLocalPath, isVideo = false)
                            ?: LocalMediaManager.loadPreviewBitmap(context, message.mediaLocalPath, isVideo = false)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap!!.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.primaryAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, tint = tokens.primaryAccent)
                            }
                        }
                        Column {
                            Text(
                                text = message.mediaFileName ?: "Photo",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = bubbleTextColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            message.mediaSizeBytes?.let {
                                Text(
                                    text = "Photo • ${LocalMediaManager.formatFileSize(it)}",
                                    fontSize = 11.sp,
                                    color = bubbleSecondaryTextColor
                                )
                            }
                        }
                    }
                }
                MessageType.VIDEO -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bubbleAccentTint.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = null, tint = bubbleAccentTint)
                        }
                        Column {
                            Text(
                                text = message.mediaFileName ?: "Video",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = bubbleTextColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val dur = message.mediaDurationSeconds?.let { LocalMediaManager.formatDuration(it) } ?: "Video"
                            Text(text = dur, fontSize = 11.sp, color = bubbleSecondaryTextColor)
                        }
                    }
                }
                MessageType.AUDIO -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(bubbleAccentTint.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, tint = bubbleAccentTint)
                        }
                        Column {
                            Text(
                                text = message.mediaFileName?.takeIf { !it.startsWith("voice_") } ?: "Voice note",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = bubbleTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val dur = message.mediaDurationSeconds?.let { LocalMediaManager.formatDuration(it) } ?: "Audio"
                            Text(text = dur, fontSize = 11.sp, color = bubbleSecondaryTextColor)
                        }
                    }
                }
                MessageType.FILE -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bubbleAccentTint.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null, tint = bubbleAccentTint)
                        }
                        Column {
                            Text(
                                text = message.mediaFileName ?: message.content.removePrefix("📎 File: ").substringBefore(" ("),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = bubbleTextColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = LocalMediaManager.formatFileSize(message.mediaSizeBytes),
                                fontSize = 11.sp,
                                color = bubbleSecondaryTextColor
                            )
                        }
                    }
                }
                else -> {
                    if (isSharedLinkMessage(message)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                tint = bubbleAccentTint,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Shared Link",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = bubbleAccentTint
                            )
                        }
                    }
                    Text(
                        text = message.content,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = bubbleTextColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.align(Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (message.isPinned) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = null,
                        tint = bubbleAccentTint,
                        modifier = Modifier.size(12.dp)
                    )
                }
                if (message.editedAt != null) {
                    Text(
                        text = "Edited",
                        fontSize = 10.5.sp,
                        fontStyle = FontStyle.Italic,
                        color = bubbleSecondaryTextColor
                    )
                }
                Text(
                    text = formattedTime,
                    style = ZeroTraceNumericStyle,
                    fontSize = 11.sp,
                    color = bubbleSecondaryTextColor
                )
                if (isOutgoing) {
                    val (icon, tint) = when (message.status) {
                        MessageStatus.SENDING -> Icons.Default.Schedule to bubbleSecondaryTextColor.copy(alpha = 0.78f)
                        MessageStatus.SENT -> Icons.Default.Done to bubbleSecondaryTextColor
                        MessageStatus.DELIVERED -> Icons.Default.DoneAll to bubbleSecondaryTextColor
                        MessageStatus.READ -> Icons.Default.DoneAll to bubbleAccentTint
                    }
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}

@Composable
fun FloatingContextualMessageMenu(
    actions: List<MessageMenuActionSpec>,
    maxHeightDp: androidx.compose.ui.unit.Dp,
    maxWidthDp: androidx.compose.ui.unit.Dp,
    onActionClick: (MessageMenuActionId) -> Unit,
    modifier: Modifier = Modifier
) {
    val themeConfig = LocalThemeConfig.current
    val tokens = LocalZeroTraceTokens.current
    val isDark = themeConfig.colors.isDark

    val menuWidth = 236.dp.coerceAtMost(maxWidthDp)
    val menuColor = if (isDark) {
        themeConfig.colors.surfaceContainer.copy(alpha = 0.96f)
    } else {
        themeConfig.colors.surface.copy(alpha = 0.98f)
    }
    val glowModifier = if (themeConfig.effects.isGlowEnabled) {
        Modifier.themeGlow(
            color = themeConfig.colors.glowColor,
            alpha = themeConfig.effects.componentGlowAlpha * 0.45f,
            radiusScale = 0.9f
        )
    } else {
        Modifier
    }

    Surface(
        shape = RoundedCornerShape(themeConfig.shapes.elevatedCardCorner.coerceAtLeast(18.dp)),
        color = menuColor,
        border = BorderStroke(
            width = themeConfig.effects.cardBorderWidth,
            color = if (isDark) tokens.divider.copy(alpha = 0.95f) else tokens.divider
        ),
        shadowElevation = themeConfig.effects.elevatedCardElevation,
        modifier = modifier
            .then(glowModifier)
            .width(menuWidth)
            .heightIn(max = maxHeightDp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 6.dp)
        ) {
            actions.forEachIndexed { index, spec ->
                if (spec.id == MessageMenuActionId.REPORT && index > 0) {
                    HorizontalDivider(
                        color = tokens.divider.copy(alpha = 0.5f),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }
                val icon = when (spec.id) {
                    MessageMenuActionId.REPLY -> Icons.AutoMirrored.Outlined.Reply
                    MessageMenuActionId.FORWARD -> Icons.AutoMirrored.Outlined.Forward
                    MessageMenuActionId.COPY -> Icons.Outlined.ContentCopy
                    MessageMenuActionId.TRANSLATE -> Icons.Outlined.Translate
                    MessageMenuActionId.PIN -> Icons.Outlined.PushPin
                    MessageMenuActionId.REPORT -> Icons.Outlined.Report
                    MessageMenuActionId.MORE -> Icons.Outlined.MoreHoriz
                }
                val itemColor = if (spec.isDestructive) tokens.error else tokens.primaryText
                val iconTint = if (spec.isDestructive) tokens.error else tokens.primaryText.copy(alpha = 0.88f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clickable(role = Role.Button) { onActionClick(spec.id) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = spec.label,
                        fontSize = 15.sp,
                        fontWeight = if (spec.isDestructive) FontWeight.SemiBold else FontWeight.Medium,
                        color = itemColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun MessageTranslationDialog(
    message: Message,
    onCopyOriginal: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val deviceLocaleName = remember {
        Locale.getDefault().displayLanguage.takeIf { it.isNotBlank() } ?: "Device Language"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Translate,
                contentDescription = null,
                tint = tokens.primaryAccent
            )
        },
        title = {
            Text(
                text = "Message Translation",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.surface,
                    border = BorderStroke(0.8.dp, tokens.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "ORIGINAL MESSAGE",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            color = tokens.secondaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = message.content,
                            fontSize = 13.5.sp,
                            color = tokens.primaryText,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.warning.copy(alpha = 0.12f),
                    border = BorderStroke(0.8.dp, tokens.warning.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Translation unavailable ($deviceLocaleName)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.primaryText
                        )
                        Text(
                            text = "No offline or configured translation provider is active. ZeroTrace keeps private messages on your device and does not send message text to external AI or translation services without a configured provider.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = tokens.secondaryText
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
        dismissButton = {
            if (message.content.isNotBlank()) {
                TextButton(onClick = { onCopyOriginal(message.content) }) {
                    Text("Copy Original")
                }
            }
        }
    )
}

@Composable
fun PinnedMessageBanner(
    pinnedMessages: List<Message>,
    activeIndex: Int,
    onJumpToPinned: (Message) -> Unit,
    onUnpin: (Message) -> Unit,
    modifier: Modifier = Modifier
) {
    if (pinnedMessages.isEmpty()) return
    val tokens = LocalZeroTraceTokens.current
    val safeIndex = activeIndex.coerceIn(0, pinnedMessages.lastIndex)
    val current = pinnedMessages[safeIndex]

    Surface(
        color = tokens.surface.copy(alpha = 0.94f),
        border = BorderStroke(0.7.dp, tokens.primaryAccent.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onJumpToPinned(current) }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(tokens.primaryAccent)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = null,
                tint = tokens.primaryAccent,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (pinnedMessages.size > 1) {
                        "Pinned Message ${safeIndex + 1}/${pinnedMessages.size}"
                    } else {
                        "Pinned Message"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryAccent
                )
                Text(
                    text = buildReplyPreview(current),
                    fontSize = 12.sp,
                    color = tokens.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { onUnpin(current) },
                modifier = Modifier
                    .size(28.dp)
                    .semantics { contentDescription = "Unpin message" }
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Unpin message",
                    tint = tokens.secondaryText,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun MessageMoreOptionsSheet(
    targetMsg: Message,
    contactName: String,
    currentUserId: String,
    isOutgoingTarget: Boolean,
    reactionsEnabled: Boolean,
    messageEditingEnabled: Boolean,
    messageForwardingEnabled: Boolean,
    reactionsForMessage: List<MessageReaction>,
    onDismiss: () -> Unit,
    onOpenEmojiPicker: () -> Unit,
    onOpenReactionDetails: (List<ReactionSummary>) -> Unit,
    onEditMessage: () -> Unit,
    onSelectMultiple: () -> Unit,
    onCopyText: () -> Unit,
    onTogglePin: () -> Unit,
    onShareExternally: () -> Unit,
    onSaveMediaToDevice: () -> Unit,
    onOpenExternally: () -> Unit,
    onSaveTextToDevice: () -> Unit,
    onDeleteForMe: () -> Unit,
    onReportMessage: () -> Unit,
    onDeleteForEveryone: () -> Unit,
    onShowMessageInfo: (() -> Unit)? = null,
    canDeleteForEveryoneOverride: Boolean? = null
) {
    val tokens = LocalZeroTraceTokens.current
    val isDarkSheet = LocalThemeConfig.current.colors.isDark
    val ownEmoji = reactionsForMessage.find { it.reactorId == currentUserId }?.emoji

    ZeroTraceModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glassSurfaceColor(isDarkSheet, elevated = true)
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = when (targetMsg.type) {
                    MessageType.IMAGE -> targetMsg.mediaFileName ?: "Photo"
                    MessageType.VIDEO -> targetMsg.mediaFileName ?: "Video"
                    MessageType.AUDIO -> targetMsg.mediaFileName ?: "Voice Note"
                    MessageType.FILE -> targetMsg.mediaFileName ?: "File"
                    else -> targetMsg.content.take(80)
                },
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (isOutgoingTarget && targetMsg.type != MessageType.SYSTEM) {
                val (statusIcon, statusTint, statusLabel) = when (targetMsg.status) {
                    MessageStatus.SENDING -> Triple(Icons.Default.Schedule, ConnectCheckmarkGray, "Sending...")
                    MessageStatus.SENT -> Triple(Icons.Default.Done, ConnectCheckmarkGray, "Sent")
                    MessageStatus.DELIVERED -> Triple(Icons.Default.DoneAll, ConnectCheckmarkGray, "Delivered")
                    MessageStatus.READ -> Triple(Icons.Default.DoneAll, tokens.secondaryAccent, "Read")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(statusIcon, contentDescription = statusLabel, tint = statusTint, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Status: $statusLabel",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (targetMsg.status == MessageStatus.READ) tokens.secondaryAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (reactionsEnabled && targetMsg.type != MessageType.SYSTEM) {
                    MessageOptionRow(
                        icon = Icons.Default.AddReaction,
                        label = if (ownEmoji != null) "Change Reaction ($ownEmoji)" else "React with Emoji",
                        subtitle = "Choose from full emoji library",
                        tint = tokens.secondaryAccent,
                        onClick = onOpenEmojiPicker
                    )
                    if (reactionsForMessage.isNotEmpty()) {
                        MessageOptionRow(
                            icon = Icons.Default.EmojiEmotions,
                            label = "View Reactions (${reactionsForMessage.size})",
                            subtitle = "See who reacted, filter, or switch reaction",
                            tint = tokens.primaryAccent,
                            onClick = {
                                val summaries = aggregateReactions(reactionsForMessage, currentUserId)
                                onOpenReactionDetails(summaries)
                            }
                        )
                    }
                }

                if (messageEditingEnabled && isOutgoingTarget && targetMsg.type == MessageType.TEXT) {
                    MessageOptionRow(
                        icon = Icons.Default.Edit,
                        label = "Edit Message",
                        subtitle = "Update message text and notify $contactName",
                        tint = tokens.primaryAccent,
                        onClick = onEditMessage
                    )
                }

                MessageOptionRow(
                    icon = Icons.Default.CheckBox,
                    label = "Select Multiple",
                    subtitle = "Select messages to forward, share, or delete",
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onSelectMultiple
                )

                if (targetMsg.type != MessageType.SYSTEM) {
                    MessageOptionRow(
                        icon = Icons.Default.PushPin,
                        label = if (targetMsg.isPinned) "Unpin Message" else "Pin Message",
                        subtitle = if (targetMsg.isPinned) "Remove from pinned messages" else "Keep pinned at top of this chat",
                        tint = tokens.secondaryAccent,
                        onClick = onTogglePin
                    )
                }

                if (targetMsg.content.isNotBlank()) {
                    MessageOptionRow(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy Text",
                        subtitle = "Copy message content to clipboard",
                        tint = tokens.primaryAccent,
                        onClick = onCopyText
                    )
                }

                if (messageForwardingEnabled && targetMsg.type != MessageType.SYSTEM) {
                    MessageOptionRow(
                        icon = Icons.Default.Share,
                        label = "Share Externally",
                        subtitle = "Share with another Android app (after confirmation)",
                        tint = tokens.warning,
                        onClick = onShareExternally
                    )
                }

                if (!targetMsg.mediaLocalPath.isNullOrBlank()) {
                    MessageOptionRow(
                        icon = Icons.Default.Download,
                        label = "Save to Device",
                        subtitle = when (targetMsg.type) {
                            MessageType.IMAGE -> "Export photo to Pictures/ZeroTrace"
                            MessageType.VIDEO -> "Export video to Movies/ZeroTrace"
                            MessageType.AUDIO -> "Export audio to Music/ZeroTrace"
                            else -> "Save file to Downloads/ZeroTrace"
                        },
                        tint = tokens.primaryAccent,
                        onClick = onSaveMediaToDevice
                    )
                    MessageOptionRow(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        label = "Open Externally",
                        subtitle = "Open with another app on your device",
                        tint = MaterialTheme.colorScheme.onSurface,
                        onClick = onOpenExternally
                    )
                } else if (targetMsg.type == MessageType.TEXT && targetMsg.content.isNotBlank()) {
                    MessageOptionRow(
                        icon = Icons.Default.Download,
                        label = "Save Text (.txt)",
                        subtitle = "Save message note to Downloads/ZeroTrace",
                        tint = tokens.primaryAccent,
                        onClick = onSaveTextToDevice
                    )
                }

                MessageOptionRow(
                    icon = Icons.Default.DeleteOutline,
                    label = "Delete for me",
                    subtitle = "Remove this message from your device only",
                    tint = tokens.error,
                    onClick = onDeleteForMe
                )

                if (onShowMessageInfo != null && targetMsg.type != MessageType.SYSTEM) {
                    MessageOptionRow(
                        icon = Icons.Default.EmojiEmotions,
                        label = "Message Info",
                        subtitle = "Sender, delivery metadata, and status",
                        tint = tokens.secondaryAccent,
                        onClick = onShowMessageInfo
                    )
                }

                if (!isOutgoingTarget && targetMsg.type != MessageType.SYSTEM) {
                    MessageOptionRow(
                        icon = Icons.Default.Flag,
                        label = "Report Message",
                        subtitle = "Send only this selected message to moderators",
                        tint = tokens.error,
                        onClick = onReportMessage
                    )
                }

                if ((canDeleteForEveryoneOverride ?: isOutgoingTarget) && targetMsg.type != MessageType.SYSTEM) {
                    MessageOptionRow(
                        icon = Icons.Default.DeleteForever,
                        label = "Delete for everyone",
                        subtitle = "Delete from your device and remove from $contactName",
                        tint = tokens.error,
                        onClick = onDeleteForEveryone
                    )
                }
            }
        }
    }
}

@Composable
fun MessageOptionRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.08f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tint)
                Text(text = subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

