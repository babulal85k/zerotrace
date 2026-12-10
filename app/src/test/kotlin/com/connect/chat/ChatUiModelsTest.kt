package com.connect.chat

import com.connect.chat.data.firebase.ContactPresence
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.chat.ChatTimelineItem
import com.connect.chat.ui.chat.aggregateReactions
import com.connect.chat.ui.chat.buildChatTimeline
import com.connect.chat.ui.chat.buildReplyPreview
import com.connect.chat.ui.chat.formatChatDateLabel
import com.connect.chat.ui.chat.formatPresenceSubtitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ChatUiModelsTest {

    private fun msg(
        id: String,
        senderId: String,
        content: String,
        ts: Long,
        type: MessageType = MessageType.TEXT
    ) = Message(
        id = id,
        conversationId = "conv_peer",
        senderId = senderId,
        receiverId = if (senderId == "me") "peer" else "me",
        content = content,
        timestamp = ts,
        type = type,
        status = MessageStatus.DELIVERED
    )

    @Test
    fun buildChatTimelineInsertsDateSeparatorsUnreadDividerAndGrouping() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val day1Start = cal.timeInMillis
        val day2Start = day1Start + 24L * 60L * 60L * 1000L

        val m1 = msg("m1", "me", "First", day1Start)
        val m2 = msg("m2", "me", "Second", day1Start + 60_000L) // grouped with m1
        val m3 = msg("m3", "peer", "Reply on next day", day2Start)
        val m4 = msg("m4", "peer", "Unread 1", day2Start + 30_000L)
        val m5 = msg("m5", "peer", "Unread 2", day2Start + 60_000L)

        val timeline = buildChatTimeline(
            messages = listOf(m1, m2, m3, m4, m5),
            contactId = "peer",
            currentUserId = "me",
            reactionsByMessageId = emptyMap(),
            unreadAnchorMessageId = "m4",
            unreadCountAtEntry = 2,
            nowMillis = day2Start + 120_000L
        )

        val dateSeparators = timeline.filterIsInstance<ChatTimelineItem.DateSeparator>()
        assertEquals(2, dateSeparators.size)
        assertEquals("Yesterday", dateSeparators[0].label)
        assertEquals("Today", dateSeparators[1].label)

        val unreadDividers = timeline.filterIsInstance<ChatTimelineItem.UnreadDivider>()
        assertEquals(1, unreadDividers.size)
        assertEquals(2, unreadDividers.first().unreadCount)

        val messageItems = timeline.filterIsInstance<ChatTimelineItem.MessageItem>()
        assertEquals(5, messageItems.size)
        // m1 + m2 grouped
        assertTrue(messageItems[0].isFirstInGroup)
        assertFalse(messageItems[0].isLastInGroup)
        assertFalse(messageItems[1].isFirstInGroup)
        assertTrue(messageItems[1].isLastInGroup)
        // m3 separated from m4 because UnreadDivider sits before m4
        assertTrue(messageItems[2].isFirstInGroup)
        assertTrue(messageItems[2].isLastInGroup)
        // m4 + m5 grouped
        assertTrue(messageItems[3].isFirstInGroup)
        assertFalse(messageItems[3].isLastInGroup)
        assertFalse(messageItems[4].isFirstInGroup)
        assertTrue(messageItems[4].isLastInGroup)
    }

    @Test
    fun aggregateReactionsCountsMultipleUsersAndCurrentUserFlag() {
        val reactions = listOf(
            MessageReaction("m1", "conv_peer", "u1", reactorName = "Alice", emoji = "👍", timestamp = 100L),
            MessageReaction("m1", "conv_peer", "me", reactorName = "Me", emoji = "👍", timestamp = 200L),
            MessageReaction("m1", "conv_peer", "u2", reactorName = "Bob", emoji = "❤️", timestamp = 150L)
        )

        val summaries = aggregateReactions(reactions, currentUserId = "me")

        assertEquals(2, summaries.size)
        assertEquals("👍", summaries[0].emoji)
        assertEquals(2, summaries[0].count)
        assertTrue(summaries[0].includesCurrentUser)
        assertEquals("❤️", summaries[1].emoji)
        assertEquals(1, summaries[1].count)
        assertFalse(summaries[1].includesCurrentUser)
    }

    @Test
    fun formatPresenceSubtitleUsesRealPresenceOrHandleFallback() {
        val now = 1_780_000_000_000L
        assertEquals(
            "@alice • Blocked",
            formatPresenceSubtitle(ContactPresence(isOnline = true), isBlocked = true, isSaved = true, handle = "@alice", nowMillis = now)
        )
        assertEquals(
            "@alice • Save contact to reply & call",
            formatPresenceSubtitle(ContactPresence(isOnline = true), isBlocked = false, isSaved = false, handle = "@alice", nowMillis = now)
        )
        assertEquals(
            "Online",
            formatPresenceSubtitle(ContactPresence(isOnline = true), isBlocked = false, isSaved = true, handle = "@alice", nowMillis = now)
        )
        assertEquals(
            "@alice",
            formatPresenceSubtitle(null, isBlocked = false, isSaved = true, handle = "@alice", nowMillis = now)
        )
        val todayLastSeen = formatPresenceSubtitle(
            ContactPresence(isOnline = false, lastSeen = now - 60_000L),
            isBlocked = false,
            isSaved = true,
            handle = "@alice",
            nowMillis = now
        )
        assertTrue(todayLastSeen.startsWith("Last seen today at "))
    }

    @Test
    fun buildReplyPreviewFormatsTypesProperly() {
        val textMsg = msg("1", "me", "Hello\nWorld", 100L, MessageType.TEXT)
        val imgMsg = msg("2", "me", "", 100L, MessageType.IMAGE).copy(mediaFileName = "pic.jpg")
        val audioMsg = msg("3", "me", "", 100L, MessageType.AUDIO).copy(mediaDurationSeconds = 65)

        assertEquals("Hello World", buildReplyPreview(textMsg))
        assertEquals("Photo: pic.jpg", buildReplyPreview(imgMsg))
        assertTrue(buildReplyPreview(audioMsg).startsWith("Voice note"))
        assertEquals("Today", formatChatDateLabel(1000L, nowMillis = 2000L))
    }
}
