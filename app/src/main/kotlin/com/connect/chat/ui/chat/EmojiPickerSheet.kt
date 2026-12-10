package com.connect.chat.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceNumericStyle
import com.connect.chat.ui.theme.glassSurfaceColor
import com.connect.chat.ui.theme.isConnectDarkTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val QUICK_REACTION_EMOJIS = listOf("❤️", "😂", "😮", "😢", "😡", "👍")

enum class EmojiCategory(val label: String) {
    RECENT("Recent"),
    SMILEYS("Smileys"),
    GESTURES("Gestures"),
    HEARTS("Hearts"),
    OBJECTS("Objects"),
    SYMBOLS("Symbols")
}

data class EmojiEntry(
    val emoji: String,
    val name: String,
    val category: EmojiCategory
)

private val EMOJI_CATALOG = listOf(
    // Smileys
    EmojiEntry("😀", "grinning happy smile", EmojiCategory.SMILEYS),
    EmojiEntry("😄", "laugh smile joy", EmojiCategory.SMILEYS),
    EmojiEntry("😂", "tears of joy laugh lol", EmojiCategory.SMILEYS),
    EmojiEntry("🤣", "rofl laugh funny", EmojiCategory.SMILEYS),
    EmojiEntry("😊", "blush warm smile", EmojiCategory.SMILEYS),
    EmojiEntry("😉", "wink flirt", EmojiCategory.SMILEYS),
    EmojiEntry("😍", "heart eyes love", EmojiCategory.SMILEYS),
    EmojiEntry("🥰", "smiling hearts adore", EmojiCategory.SMILEYS),
    EmojiEntry("😘", "kiss love", EmojiCategory.SMILEYS),
    EmojiEntry("🤔", "thinking hmm consider", EmojiCategory.SMILEYS),
    EmojiEntry("🤨", "raised eyebrow skeptic", EmojiCategory.SMILEYS),
    EmojiEntry("😐", "neutral straight face", EmojiCategory.SMILEYS),
    EmojiEntry("😮", "open mouth surprised wow", EmojiCategory.SMILEYS),
    EmojiEntry("😲", "astonished shocked", EmojiCategory.SMILEYS),
    EmojiEntry("😢", "crying sad tear", EmojiCategory.SMILEYS),
    EmojiEntry("😭", "sob loud cry", EmojiCategory.SMILEYS),
    EmojiEntry("😤", "steam triumph frustrated", EmojiCategory.SMILEYS),
    EmojiEntry("😡", "angry mad", EmojiCategory.SMILEYS),
    EmojiEntry("🤯", "mind blown shocked", EmojiCategory.SMILEYS),
    EmojiEntry("😎", "sunglasses cool", EmojiCategory.SMILEYS),
    EmojiEntry("🥳", "party celebrate", EmojiCategory.SMILEYS),
    EmojiEntry("😴", "sleeping tired", EmojiCategory.SMILEYS),
    EmojiEntry("🤗", "hug warm", EmojiCategory.SMILEYS),
    EmojiEntry("😅", "nervous relief sweat", EmojiCategory.SMILEYS),
    // Gestures
    EmojiEntry("👍", "thumbs up like yes approve", EmojiCategory.GESTURES),
    EmojiEntry("👎", "thumbs down dislike no", EmojiCategory.GESTURES),
    EmojiEntry("👏", "clap applause congrats", EmojiCategory.GESTURES),
    EmojiEntry("🙏", "pray please thank you", EmojiCategory.GESTURES),
    EmojiEntry("🤝", "handshake deal agree", EmojiCategory.GESTURES),
    EmojiEntry("👌", "ok perfect", EmojiCategory.GESTURES),
    EmojiEntry("✌️", "peace victory", EmojiCategory.GESTURES),
    EmojiEntry("🤞", "crossed fingers luck", EmojiCategory.GESTURES),
    EmojiEntry("💪", "muscle strong flex", EmojiCategory.GESTURES),
    EmojiEntry("👋", "wave hello bye", EmojiCategory.GESTURES),
    EmojiEntry("🙌", "celebrate hands up", EmojiCategory.GESTURES),
    EmojiEntry("🫡", "salute respect yes sir", EmojiCategory.GESTURES),
    EmojiEntry("🫶", "heart hands love", EmojiCategory.GESTURES),
    EmojiEntry("👀", "eyes looking watch", EmojiCategory.GESTURES),
    // Hearts
    EmojiEntry("❤️", "red heart love", EmojiCategory.HEARTS),
    EmojiEntry("🩵", "light blue heart cyan", EmojiCategory.HEARTS),
    EmojiEntry("💙", "blue heart trust", EmojiCategory.HEARTS),
    EmojiEntry("💚", "green heart", EmojiCategory.HEARTS),
    EmojiEntry("💜", "purple heart", EmojiCategory.HEARTS),
    EmojiEntry("🖤", "black heart", EmojiCategory.HEARTS),
    EmojiEntry("🤍", "white heart", EmojiCategory.HEARTS),
    EmojiEntry("💔", "broken heart", EmojiCategory.HEARTS),
    EmojiEntry("💖", "sparkling heart", EmojiCategory.HEARTS),
    EmojiEntry("💯", "hundred 100 perfect", EmojiCategory.HEARTS),
    // Objects
    EmojiEntry("🔥", "fire hot lit", EmojiCategory.OBJECTS),
    EmojiEntry("🎉", "party confetti celebrate", EmojiCategory.OBJECTS),
    EmojiEntry("✨", "sparkles magic", EmojiCategory.OBJECTS),
    EmojiEntry("🔒", "lock secure encrypted", EmojiCategory.OBJECTS),
    EmojiEntry("🔑", "key secret", EmojiCategory.OBJECTS),
    EmojiEntry("🛡️", "shield protect privacy", EmojiCategory.OBJECTS),
    EmojiEntry("📱", "phone mobile", EmojiCategory.OBJECTS),
    EmojiEntry("💻", "laptop computer", EmojiCategory.OBJECTS),
    EmojiEntry("📸", "camera photo", EmojiCategory.OBJECTS),
    EmojiEntry("🎬", "video movie", EmojiCategory.OBJECTS),
    EmojiEntry("📎", "paperclip file attach", EmojiCategory.OBJECTS),
    EmojiEntry("☕", "coffee break", EmojiCategory.OBJECTS),
    EmojiEntry("🚀", "rocket launch fast", EmojiCategory.OBJECTS),
    EmojiEntry("⭐", "star favorite", EmojiCategory.OBJECTS),
    // Symbols
    EmojiEntry("✅", "check done verified yes", EmojiCategory.SYMBOLS),
    EmojiEntry("❌", "cross cancel no", EmojiCategory.SYMBOLS),
    EmojiEntry("⚠️", "warning alert", EmojiCategory.SYMBOLS),
    EmojiEntry("❓", "question what", EmojiCategory.SYMBOLS),
    EmojiEntry("❗", "exclamation important", EmojiCategory.SYMBOLS),
    EmojiEntry("⚡", "lightning bolt live fast", EmojiCategory.SYMBOLS),
    EmojiEntry("💬", "speech chat message", EmojiCategory.SYMBOLS),
    EmojiEntry("🔔", "bell notification", EmojiCategory.SYMBOLS)
)

@Composable
fun QuickReactionBar(
    activeEmoji: String?,
    onSelectEmoji: (String) -> Unit,
    onOpenMoreEmojis: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalZeroTraceTokens.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = tokens.surface,
        border = BorderStroke(0.8.dp, tokens.divider),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            QUICK_REACTION_EMOJIS.forEach { emoji ->
                val isSelected = activeEmoji == emoji
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) tokens.primaryAccent.copy(alpha = 0.24f)
                            else tokens.elevatedSurface.copy(alpha = 0.45f)
                        )
                        .clickable(role = Role.Button) { onSelectEmoji(emoji) }
                        .semantics { contentDescription = "React with $emoji" },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = 20.sp)
                }
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tokens.elevatedSurface)
                    .clickable(role = Role.Button, onClick = onOpenMoreEmojis)
                    .semantics { contentDescription = "More emojis" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AddReaction,
                    contentDescription = "More emojis",
                    tint = tokens.secondaryAccent,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
fun EmojiPickerSheet(
    title: String,
    recentEmojis: List<String>,
    selectedEmoji: String? = null,
    onSelectEmoji: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val isDark = isConnectDarkTheme()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeCategory by rememberSaveable {
        mutableStateOf(
            if (recentEmojis.isNotEmpty()) EmojiCategory.RECENT else EmojiCategory.SMILEYS
        )
    }

    val filteredEntries = remember(searchQuery, activeCategory, recentEmojis) {
        val cleanQuery = searchQuery.trim().lowercase()
        if (cleanQuery.isNotBlank()) {
            EMOJI_CATALOG.filter {
                it.name.contains(cleanQuery) || it.emoji.contains(cleanQuery)
            }
        } else if (activeCategory == EmojiCategory.RECENT) {
            recentEmojis.map { emoji ->
                EMOJI_CATALOG.find { it.emoji == emoji }
                    ?: EmojiEntry(emoji, "recent emoji", EmojiCategory.RECENT)
            }
        } else {
            EMOJI_CATALOG.filter { it.category == activeCategory }
        }
    }

    ZeroTraceModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glassSurfaceColor(isDark, elevated = true)
    ) { dismissSheet ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.primaryText
                )
                IconButton(onClick = dismissSheet) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = tokens.secondaryText)
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search emojis...", color = tokens.secondaryText, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = tokens.secondaryText)
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.primaryAccent,
                    unfocusedBorderColor = tokens.divider,
                    focusedContainerColor = tokens.surface,
                    unfocusedContainerColor = tokens.surface,
                    focusedTextColor = tokens.primaryText,
                    unfocusedTextColor = tokens.primaryText
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Fixed-height category / search status bar so searching never shifts the emoji grid.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (searchQuery.isBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EmojiCategory.entries.forEach { category ->
                            if (category == EmojiCategory.RECENT && recentEmojis.isEmpty()) return@forEach
                            val selected = activeCategory == category
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) tokens.primaryAccent.copy(alpha = 0.18f) else tokens.surface,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (selected) tokens.primaryAccent else tokens.divider
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { activeCategory = category }
                            ) {
                                Text(
                                    text = category.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) tokens.primaryAccent else tokens.secondaryText,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "${filteredEntries.size} matching emoji${if (filteredEntries.size == 1) "" else "s"}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.secondaryText
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching emojis found",
                        fontSize = 13.5.sp,
                        color = tokens.secondaryText
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 48.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredEntries, key = { "${it.category}_${it.emoji}" }, contentType = { "emoji_cell" }) { entry ->
                        val isCurrent = selectedEmoji == entry.emoji
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isCurrent) tokens.primaryAccent.copy(alpha = 0.22f)
                                    else tokens.surface.copy(alpha = 0.7f)
                                )
                                .clickable(role = Role.Button) { onSelectEmoji(entry.emoji) }
                                .semantics { contentDescription = "${entry.emoji} ${entry.name}" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = entry.emoji, fontSize = 24.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReactionDetailsSheet(
    summaries: List<ReactionSummary>,
    currentUserId: String,
    contactAvatarPhotos: Map<String, String>,
    onToggleOwnReaction: (String) -> Unit,
    onDismiss: () -> Unit,
    messagePreview: String? = null,
    messageSenderLabel: String? = null,
    messageTimestamp: Long? = null,
    onSelectReaction: ((String) -> Unit)? = null,
    onOpenEmojiPicker: (() -> Unit)? = null,
    onReply: (() -> Unit)? = null,
    onForward: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onOpenMoreOptions: (() -> Unit)? = null
) {
    val tokens = LocalZeroTraceTokens.current
    val isDark = isConnectDarkTheme()
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    val allReactors = remember(summaries) {
        summaries.flatMap { it.reactors }
            .sortedWith(
                compareByDescending<MessageReaction> { it.reactorId == currentUserId }
                    .thenBy { it.timestamp }
            )
    }
    val ownReactionEmoji = remember(allReactors, currentUserId) {
        allReactors.firstOrNull { it.reactorId == currentUserId }?.emoji
    }

    var selectedFilterEmoji by rememberSaveable { mutableStateOf<String?>(null) }
    val activeFilterEmoji = remember(selectedFilterEmoji, summaries) {
        if (selectedFilterEmoji != null && summaries.any { it.emoji == selectedFilterEmoji }) {
            selectedFilterEmoji
        } else {
            null
        }
    }
    val visibleReactors = remember(allReactors, activeFilterEmoji) {
        if (activeFilterEmoji == null) allReactors
        else allReactors.filter { it.emoji == activeFilterEmoji }
    }
    val density = LocalDensity.current
    var lockedListHeightPx by remember(allReactors.size) { mutableIntStateOf(0) }
    val lockedListMinHeightDp = with(density) { lockedListHeightPx.toDp() }

    val hasFeatureActions = onReply != null ||
        onForward != null ||
        onCopy != null ||
        onShare != null ||
        onOpenMoreOptions != null

    ZeroTraceModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glassSurfaceColor(isDark, elevated = true)
    ) { dismissSheet ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Attractive Header with Glowing Badge, Total Count & Close Action
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    tokens.primaryAccent.copy(alpha = 0.28f),
                                    tokens.secondaryAccent.copy(alpha = 0.18f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEmotions,
                        contentDescription = null,
                        tint = tokens.secondaryAccent,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Reactions",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.primaryText
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.primaryAccent.copy(alpha = 0.18f),
                            border = BorderStroke(0.7.dp, tokens.primaryAccent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = allReactors.size.toString(),
                                style = ZeroTraceNumericStyle,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.secondaryAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (summaries.isEmpty()) {
                            "No reactions on this message yet"
                        } else {
                            "${summaries.size} emoji type${if (summaries.size == 1) "" else "s"} • Tap a tab to filter"
                        },
                        fontSize = 12.sp,
                        color = tokens.secondaryText
                    )
                }
                IconButton(onClick = dismissSheet, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close reactions",
                        tint = tokens.secondaryText,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Message Context Preview Card
            if (!messagePreview.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.surface.copy(alpha = 0.82f),
                    border = BorderStroke(0.8.dp, tokens.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(tokens.secondaryAccent)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = messageSenderLabel ?: "Message",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.secondaryAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (messageTimestamp != null) {
                                    Text(
                                        text = timeFormatter.format(Date(messageTimestamp)),
                                        style = ZeroTraceNumericStyle,
                                        fontSize = 10.5.sp,
                                        color = tokens.secondaryText
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = messagePreview,
                                fontSize = 13.sp,
                                color = tokens.primaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Emoji Filter Tabs Row (Fixed height prevents layout shifts when switching filters)
            if (summaries.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val allSelected = activeFilterEmoji == null
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (allSelected) tokens.primaryAccent.copy(alpha = 0.22f) else tokens.surface.copy(alpha = 0.78f),
                        border = BorderStroke(
                            if (allSelected) 1.dp else 0.8.dp,
                            if (allSelected) tokens.secondaryAccent else tokens.divider
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Tab) { selectedFilterEmoji = null }
                            .semantics { contentDescription = "Filter All reactions (${allReactors.size})" }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "All",
                                fontSize = 12.5.sp,
                                fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (allSelected) tokens.primaryText else tokens.secondaryText
                            )
                            Text(
                                text = allReactors.size.toString(),
                                style = ZeroTraceNumericStyle,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (allSelected) tokens.secondaryAccent else tokens.secondaryText
                            )
                        }
                    }

                    summaries.forEach { summary ->
                        val isSelected = activeFilterEmoji == summary.emoji
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) tokens.primaryAccent.copy(alpha = 0.22f) else tokens.surface.copy(alpha = 0.78f),
                            border = BorderStroke(
                                if (isSelected) 1.dp else 0.8.dp,
                                if (isSelected) tokens.secondaryAccent else tokens.divider
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Tab) {
                                    selectedFilterEmoji = if (isSelected) null else summary.emoji
                                }
                                .semantics {
                                    contentDescription = "Filter ${summary.emoji} reactions (${summary.count})"
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(text = summary.emoji, fontSize = 14.sp)
                                Text(
                                    text = summary.count.toString(),
                                    style = ZeroTraceNumericStyle,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) tokens.primaryText else tokens.secondaryText
                                )
                            }
                        }
                    }
                }
            }

            // Reactors List (Scrollable & Bounded)
            if (visibleReactors.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.surface.copy(alpha = 0.65f),
                    border = BorderStroke(0.8.dp, tokens.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No reactions yet.",
                        fontSize = 13.5.sp,
                        color = tokens.secondaryText,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .then(
                            if (lockedListHeightPx > 0) Modifier.heightIn(min = lockedListMinHeightDp)
                            else Modifier
                        )
                        .onSizeChanged { size ->
                            if (activeFilterEmoji == null && size.height > lockedListHeightPx) {
                                lockedListHeightPx = size.height
                            }
                        }
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibleReactors.forEach { reaction ->
                        val isMe = reaction.reactorId == currentUserId
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isMe) tokens.primaryAccent.copy(alpha = 0.13f) else tokens.surface.copy(alpha = 0.78f),
                            border = BorderStroke(
                                0.85.dp,
                                if (isMe) tokens.primaryAccent.copy(alpha = 0.45f) else tokens.divider
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = isMe) { onToggleOwnReaction(reaction.emoji) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarView(
                                    name = reaction.reactorName,
                                    seed = reaction.reactorId,
                                    size = 38.dp,
                                    isOnline = isMe,
                                    photoPath = contactAvatarPhotos[reaction.reactorId]
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isMe) "${reaction.reactorName} (You)" else reaction.reactorName,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isMe) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = tokens.secondaryAccent.copy(alpha = 0.18f)
                                            ) {
                                                Text(
                                                    text = "YOU",
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tokens.secondaryAccent,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    val timeLabel = timeFormatter.format(Date(reaction.timestamp))
                                    Text(
                                        text = if (isMe) "$timeLabel • Tap to remove" else "Reacted at $timeLabel",
                                        fontSize = 11.5.sp,
                                        color = if (isMe) tokens.secondaryAccent else tokens.secondaryText
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isMe) tokens.primaryAccent.copy(alpha = 0.2f) else tokens.elevatedSurface.copy(alpha = 0.78f),
                                    border = BorderStroke(
                                        0.7.dp,
                                        if (isMe) tokens.secondaryAccent.copy(alpha = 0.55f) else tokens.divider
                                    ),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(text = reaction.emoji, fontSize = 21.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick React / Switch Bar inside ReactionDetailsSheet
            if (onSelectReaction != null || onOpenEmojiPicker != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (ownReactionEmoji != null) "SWITCH YOUR REACTION" else "QUICK REACT",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = tokens.secondaryText
                    )
                    QuickReactionBar(
                        activeEmoji = ownReactionEmoji,
                        onSelectEmoji = { emoji -> onSelectReaction?.invoke(emoji) },
                        onOpenMoreEmojis = { onOpenEmojiPicker?.invoke() }
                    )
                }
            }

            // Other Message Features Bar (Reply, Forward, Copy, Share, All Options)
            if (hasFeatureActions) {
                HorizontalDivider(color = tokens.divider)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "MESSAGE FEATURES",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = tokens.secondaryText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        onReply?.let {
                            ReactionFeatureChip(
                                icon = Icons.AutoMirrored.Filled.Reply,
                                label = "Reply",
                                tint = tokens.secondaryAccent,
                                modifier = Modifier.weight(1f),
                                onClick = it
                            )
                        }
                        onForward?.let {
                            ReactionFeatureChip(
                                icon = Icons.AutoMirrored.Filled.Forward,
                                label = "Forward",
                                tint = tokens.primaryAccent,
                                modifier = Modifier.weight(1f),
                                onClick = it
                            )
                        }
                        onCopy?.let {
                            ReactionFeatureChip(
                                icon = Icons.Default.ContentCopy,
                                label = "Copy",
                                tint = tokens.primaryAccent,
                                modifier = Modifier.weight(1f),
                                onClick = it
                            )
                        }
                        onShare?.let {
                            ReactionFeatureChip(
                                icon = Icons.Default.Share,
                                label = "Share",
                                tint = tokens.warning,
                                modifier = Modifier.weight(1f),
                                onClick = it
                            )
                        }
                        onOpenMoreOptions?.let {
                            ReactionFeatureChip(
                                icon = Icons.Default.MoreHoriz,
                                label = "More",
                                tint = tokens.primaryText,
                                modifier = Modifier.weight(1f),
                                onClick = it
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReactionFeatureChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.surface.copy(alpha = 0.88f),
        border = BorderStroke(0.85.dp, tokens.divider),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
