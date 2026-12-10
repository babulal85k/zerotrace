package com.connect.chat.ui.chat

import com.connect.chat.data.firebase.ContactPresence
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val chatDateSameYearFormat = ThreadLocal.withInitial {
    SimpleDateFormat("EEE, MMM d", Locale.getDefault())
}
private val chatDateOtherYearFormat = ThreadLocal.withInitial {
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
}
private val presenceTimeFormat = ThreadLocal.withInitial {
    SimpleDateFormat("hh:mm a", Locale.getDefault())
}
private val presenceDateFormat = ThreadLocal.withInitial {
    SimpleDateFormat("MMM d", Locale.getDefault())
}

data class ReplyDraft(
    val messageId: String,
    val senderName: String,
    val preview: String,
    val type: MessageType
)

data class ReactionSummary(
    val emoji: String,
    val count: Int,
    val includesCurrentUser: Boolean,
    val reactors: List<MessageReaction>
)

sealed interface ChatTimelineItem {
    val key: String

    data class DateSeparator(
        override val key: String,
        val label: String,
        val timestamp: Long
    ) : ChatTimelineItem

    data class UnreadDivider(
        override val key: String,
        val unreadCount: Int
    ) : ChatTimelineItem

    data class MessageItem(
        override val key: String,
        val message: Message,
        val isOutgoing: Boolean,
        val isFirstInGroup: Boolean,
        val isLastInGroup: Boolean,
        val reactions: List<ReactionSummary>
    ) : ChatTimelineItem
}

fun buildReplyPreview(message: Message): String {
    val clean = message.content.trim().replace("\n", " ")
    return when (message.type) {
        MessageType.IMAGE -> "Photo" + (message.mediaFileName?.let { ": $it" } ?: "")
        MessageType.VIDEO -> "Video" + (message.mediaFileName?.let { ": $it" } ?: "")
        MessageType.AUDIO -> "Voice note" + (message.mediaDurationSeconds?.let {
            " (${LocalMediaManager.formatDuration(it)})"
        } ?: "")
        MessageType.FILE -> "File" + (message.mediaFileName?.let { ": $it" } ?: "")
        else -> clean.ifBlank { message.type.name }.take(120)
    }
}

fun formatChatDateLabel(timestamp: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val msgCal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }

    if (isSameCalendarDay(msgCal, nowCal)) {
        return "Today"
    }
    val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    if (isSameCalendarDay(msgCal, yesterdayCal)) {
        return "Yesterday"
    }
    val formatter = if (msgCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)) {
        chatDateSameYearFormat.get()
    } else {
        chatDateOtherYearFormat.get()
    }
    return (formatter ?: SimpleDateFormat("MMM d, yyyy", Locale.getDefault())).format(Date(timestamp))
}

fun formatPresenceSubtitle(
    presence: ContactPresence?,
    isBlocked: Boolean,
    isSaved: Boolean,
    handle: String,
    nowMillis: Long = System.currentTimeMillis()
): String {
    val safeHandle = PublicIdentityUtils.resolvePublicHandle(handle)
    if (isBlocked) return if (safeHandle.isNotBlank()) "$safeHandle • Blocked" else "Blocked"
    if (!isSaved) return if (safeHandle.isNotBlank()) "$safeHandle • Save contact to reply & call" else "Save contact to reply & call"
    if (presence?.isOnline == true) return "Online"
    val lastSeen = presence?.lastSeen ?: 0L
    if (lastSeen > 0L) {
        val seenCal = Calendar.getInstance().apply { timeInMillis = lastSeen }
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val timeFmt = (presenceTimeFormat.get() ?: SimpleDateFormat("hh:mm a", Locale.getDefault())).format(Date(lastSeen))
        if (isSameCalendarDay(seenCal, nowCal)) {
            return "Last seen today at $timeFmt"
        }
        val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        if (isSameCalendarDay(seenCal, yesterdayCal)) {
            return "Last seen yesterday at $timeFmt"
        }
        val dateFmt = (presenceDateFormat.get() ?: SimpleDateFormat("MMM d", Locale.getDefault())).format(Date(lastSeen))
        return "Last seen $dateFmt"
    }
    return safeHandle.ifBlank { "ZeroTrace User" }
}

fun aggregateReactions(
    reactions: List<MessageReaction>,
    currentUserId: String
): List<ReactionSummary> {
    if (reactions.isEmpty()) return emptyList()
    return reactions
        .groupBy { it.emoji }
        .entries
        .map { (emoji, list) ->
            ReactionSummary(
                emoji = emoji,
                count = list.size,
                includesCurrentUser = list.any { it.reactorId == currentUserId },
                reactors = list.sortedBy { it.timestamp }
            )
        }
        .sortedWith(compareByDescending<ReactionSummary> { it.count }.thenBy { it.reactors.firstOrNull()?.timestamp ?: 0L })
}

fun buildChatTimeline(
    messages: List<Message>,
    contactId: String,
    currentUserId: String,
    reactionsByMessageId: Map<String, List<MessageReaction>>,
    unreadAnchorMessageId: String? = null,
    unreadCountAtEntry: Int = 0,
    nowMillis: Long = System.currentTimeMillis(),
    isGroupMode: Boolean = false
): List<ChatTimelineItem> {
    if (messages.isEmpty()) return emptyList()
    val result = ArrayList<ChatTimelineItem>(messages.size + 8)
    var prevDayKey: String? = null
    val groupWindowMs = 3L * 60L * 1000L

    fun dayKeyOf(ts: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    }

    fun isGroupable(msg: Message): Boolean =
        msg.type != MessageType.SYSTEM && msg.type != MessageType.CALL_LOG

    fun senderKey(msg: Message): String =
        if (msg.senderType == "BOT" && !msg.botId.isNullOrBlank()) "bot:${msg.botId}" else msg.senderId

    messages.forEachIndexed { index, msg ->
        val dayKey = dayKeyOf(msg.timestamp)
        if (dayKey != prevDayKey) {
            result.add(
                ChatTimelineItem.DateSeparator(
                    key = "date_${dayKey}_${msg.id}",
                    label = formatChatDateLabel(msg.timestamp, nowMillis),
                    timestamp = msg.timestamp
                )
            )
            prevDayKey = dayKey
        }

        val showUnreadHere = unreadAnchorMessageId != null &&
            unreadCountAtEntry > 0 &&
            msg.id == unreadAnchorMessageId
        if (showUnreadHere) {
            result.add(
                ChatTimelineItem.UnreadDivider(
                    key = "unread_divider_$unreadAnchorMessageId",
                    unreadCount = unreadCountAtEntry
                )
            )
        }

        val prevMsg = messages.getOrNull(index - 1)
        val nextMsg = messages.getOrNull(index + 1)

        val samePrevSender = prevMsg != null &&
            !showUnreadHere &&
            isGroupable(msg) &&
            isGroupable(prevMsg) &&
            senderKey(prevMsg) == senderKey(msg) &&
            dayKeyOf(prevMsg.timestamp) == dayKey &&
            (msg.timestamp - prevMsg.timestamp) in 0L..groupWindowMs

        val nextHasUnread = nextMsg != null &&
            unreadAnchorMessageId != null &&
            unreadCountAtEntry > 0 &&
            nextMsg.id == unreadAnchorMessageId

        val sameNextSender = nextMsg != null &&
            !nextHasUnread &&
            isGroupable(msg) &&
            isGroupable(nextMsg) &&
            senderKey(nextMsg) == senderKey(msg) &&
            dayKeyOf(nextMsg.timestamp) == dayKey &&
            (nextMsg.timestamp - msg.timestamp) in 0L..groupWindowMs

        val isOutgoing = if (isGroupMode) {
            msg.senderId == currentUserId && msg.senderType != "BOT"
        } else {
            msg.senderId != contactId
        }
        val summaries = aggregateReactions(
            reactions = reactionsByMessageId[msg.id].orEmpty(),
            currentUserId = currentUserId
        )

        result.add(
            ChatTimelineItem.MessageItem(
                key = msg.id,
                message = msg,
                isOutgoing = isOutgoing,
                isFirstInGroup = !samePrevSender,
                isLastInGroup = !sameNextSender,
                reactions = summaries
            )
        )
    }
    return result
}

private fun isSameCalendarDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
