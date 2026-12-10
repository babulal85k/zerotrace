package com.connect.chat

import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.chat.MessageMenuActionId
import com.connect.chat.ui.chat.QUICK_REACTION_EMOJIS
import com.connect.chat.ui.chat.aggregateReactions
import com.connect.chat.ui.chat.calculateMessageOverlayPlacement
import com.connect.chat.ui.chat.extractCopyableMessageText
import com.connect.chat.ui.chat.isSharedLinkMessage
import com.connect.chat.ui.chat.resolveContextualMenuActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageInteractionUnitTest {

    private fun sampleMessage(
        type: MessageType = MessageType.TEXT,
        content: String = "Hello ZeroTrace",
        senderId: String = "peer_1",
        isPinned: Boolean = false
    ) = Message(
        id = "msg_1",
        conversationId = "conv_peer_1",
        senderId = senderId,
        receiverId = if (senderId == "me") "peer_1" else "me",
        content = content,
        type = type,
        status = MessageStatus.DELIVERED,
        timestamp = 1_780_000_000_000L,
        isPinned = isPinned
    )

    @Test
    fun quickReactionEmojisMatchExpectedOrder() {
        assertEquals(
            listOf("❤️", "😂", "😮", "😢", "😡", "👍"),
            QUICK_REACTION_EMOJIS
        )
    }

    @Test
    fun resolveContextualMenuActions_incomingText_showsAllSevenActionsWithDestructiveReport() {
        val actions = resolveContextualMenuActions(
            message = sampleMessage(type = MessageType.TEXT, content = "Hey there"),
            isOutgoing = false,
            isContactSaved = true,
            messageForwardingEnabled = true
        )

        assertEquals(
            listOf(
                MessageMenuActionId.REPLY,
                MessageMenuActionId.FORWARD,
                MessageMenuActionId.COPY,
                MessageMenuActionId.TRANSLATE,
                MessageMenuActionId.PIN,
                MessageMenuActionId.REPORT,
                MessageMenuActionId.MORE
            ),
            actions.map { it.id }
        )
        assertEquals("Pin", actions.first { it.id == MessageMenuActionId.PIN }.label)
        assertTrue(actions.first { it.id == MessageMenuActionId.REPORT }.isDestructive)
    }

    @Test
    fun resolveContextualMenuActions_outgoingPinnedText_hidesReportAndShowsUnpin() {
        val actions = resolveContextualMenuActions(
            message = sampleMessage(type = MessageType.TEXT, senderId = "me", isPinned = true),
            isOutgoing = true,
            isContactSaved = true,
            messageForwardingEnabled = true
        )

        assertFalse(actions.any { it.id == MessageMenuActionId.REPORT })
        assertEquals("Unpin", actions.first { it.id == MessageMenuActionId.PIN }.label)
    }

    @Test
    fun resolveContextualMenuActions_mediaAndAudio_hidesTranslateAndCopy() {
        val types = listOf(MessageType.IMAGE, MessageType.VIDEO, MessageType.AUDIO, MessageType.FILE)
        types.forEach { mediaType ->
            val actions = resolveContextualMenuActions(
                message = sampleMessage(type = mediaType, content = "Attachment"),
                isOutgoing = false,
                isContactSaved = true,
                messageForwardingEnabled = true
            )
            assertFalse("Translate should not appear for $mediaType", actions.any { it.id == MessageMenuActionId.TRANSLATE })
            assertFalse("Copy should not appear for $mediaType", actions.any { it.id == MessageMenuActionId.COPY })
            assertTrue("Reply should appear for $mediaType", actions.any { it.id == MessageMenuActionId.REPLY })
            assertTrue("Pin should appear for $mediaType", actions.any { it.id == MessageMenuActionId.PIN })
        }
    }

    @Test
    fun resolveContextualMenuActions_unsavedOrDisabledForward_filtersAppropriately() {
        val unsavedActions = resolveContextualMenuActions(
            message = sampleMessage(),
            isOutgoing = false,
            isContactSaved = false,
            messageForwardingEnabled = true
        )
        assertFalse(unsavedActions.any { it.id == MessageMenuActionId.REPLY })
        assertFalse(unsavedActions.any { it.id == MessageMenuActionId.FORWARD })

        val noForwardActions = resolveContextualMenuActions(
            message = sampleMessage(),
            isOutgoing = false,
            isContactSaved = true,
            messageForwardingEnabled = false
        )
        assertTrue(noForwardActions.any { it.id == MessageMenuActionId.REPLY })
        assertFalse(noForwardActions.any { it.id == MessageMenuActionId.FORWARD })
    }

    @Test
    fun resolveContextualMenuActions_systemMessage_onlyShowsMore() {
        val actions = resolveContextualMenuActions(
            message = sampleMessage(type = MessageType.SYSTEM, content = "Device-only encryption active"),
            isOutgoing = false,
            isContactSaved = true,
            messageForwardingEnabled = true
        )
        assertEquals(listOf(MessageMenuActionId.MORE), actions.map { it.id })
    }

    @Test
    fun sharedLinkAndCopyableHelpersDetectUrlsAndTextProperly() {
        val linkMsg = sampleMessage(content = "Check this out: https://zerotrace.chat/invite")
        val mediaMsg = sampleMessage(type = MessageType.IMAGE, content = "📷 Photo")

        assertTrue(isSharedLinkMessage(linkMsg))
        assertEquals("Check this out: https://zerotrace.chat/invite", extractCopyableMessageText(linkMsg))
        assertFalse(isSharedLinkMessage(mediaMsg))
        assertEquals("", extractCopyableMessageText(mediaMsg))
    }

    @Test
    fun calculateMessageOverlayPlacement_middleAnchor_placesToolbarAboveAndMenuBelowWithinBounds() {
        val p = calculateMessageOverlayPlacement(
            containerWidthPx = 1080,
            containerHeightPx = 2200,
            safeTopPx = 100,
            safeBottomPx = 2050,
            anchorTopPx = 800,
            anchorBottomPx = 950,
            toolbarWidthPx = 800,
            toolbarHeightPx = 120,
            previewWidthPx = 760,
            naturalPreviewHeightPx = 150,
            menuWidthPx = 620,
            menuHeightPx = 760,
            gapPx = 24,
            sideMarginPx = 36,
            isOutgoing = true
        )

        assertEquals(800, p.previewY)
        assertEquals(800 - 24 - 120, p.toolbarY)
        assertEquals(800 + 150 + 24, p.menuY)
        assertFalse(p.menuPlacedAboveMessage)
        assertEquals(1080 - 36 - 620, p.menuX)
        assertTrue(p.toolbarY >= 100)
        assertTrue(p.menuY + p.menuMaxHeightPx <= 2050)
    }

    @Test
    fun calculateMessageOverlayPlacement_nearTopAndNearBottom_neverClipsOffScreen() {
        val nearTop = calculateMessageOverlayPlacement(
            containerWidthPx = 1080,
            containerHeightPx = 2200,
            safeTopPx = 120,
            safeBottomPx = 2040,
            anchorTopPx = 60,
            anchorBottomPx = 200,
            toolbarWidthPx = 800,
            toolbarHeightPx = 120,
            previewWidthPx = 760,
            naturalPreviewHeightPx = 140,
            menuWidthPx = 620,
            menuHeightPx = 760,
            gapPx = 24,
            sideMarginPx = 36,
            isOutgoing = false
        )
        assertTrue("Toolbar clipped top: ${nearTop.toolbarY}", nearTop.toolbarY >= 120)
        assertTrue(nearTop.previewY >= nearTop.toolbarY + 120)
        assertEquals(36, nearTop.menuX)

        val nearBottom = calculateMessageOverlayPlacement(
            containerWidthPx = 1080,
            containerHeightPx = 2200,
            safeTopPx = 120,
            safeBottomPx = 2040,
            anchorTopPx = 1820,
            anchorBottomPx = 1980,
            toolbarWidthPx = 800,
            toolbarHeightPx = 120,
            previewWidthPx = 760,
            naturalPreviewHeightPx = 160,
            menuWidthPx = 620,
            menuHeightPx = 760,
            gapPx = 24,
            sideMarginPx = 36,
            isOutgoing = false
        )
        assertTrue("Flipped placement expected near bottom", nearBottom.menuPlacedAboveMessage)
        assertTrue("Toolbar clipped top: ${nearBottom.toolbarY}", nearBottom.toolbarY >= 120)
        assertTrue("Menu overlaps preview", nearBottom.menuY + nearBottom.menuMaxHeightPx <= nearBottom.previewY)
        assertTrue("Preview clipped bottom", nearBottom.previewY + nearBottom.previewMaxHeightPx <= 2040)
    }

    @Test
    fun aggregateReactions_preservesSingleReactionPerUserCount() {
        val reactions = listOf(
            MessageReaction("m1", "conv_1", "u1", "Alice", "❤️", 10L),
            MessageReaction("m1", "conv_1", "me", "Me", "👍", 20L)
        )
        val summaries = aggregateReactions(reactions, "me")
        assertEquals(2, summaries.size)
        assertTrue(summaries.first { it.emoji == "👍" }.includesCurrentUser)
        assertFalse(summaries.first { it.emoji == "❤️" }.includesCurrentUser)
    }
}
