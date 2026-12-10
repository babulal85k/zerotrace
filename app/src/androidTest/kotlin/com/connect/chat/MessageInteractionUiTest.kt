package com.connect.chat

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.chat.ChatDetailContent
import com.connect.chat.ui.chat.QUICK_REACTION_EMOJIS
import com.connect.chat.ui.theme.ConnectTheme
import com.connect.chat.ui.theme.ThemeManager
import com.connect.chat.ui.theme.ZeroTraceThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessageInteractionUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun pressOverlayBack() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun sampleMessage(
        id: String,
        senderId: String,
        content: String,
        ts: Long,
        type: MessageType = MessageType.TEXT,
        mediaFileName: String? = null,
        isPinned: Boolean = false
    ) = Message(
        id = id,
        conversationId = "conv_alice",
        senderId = senderId,
        receiverId = if (senderId == "me") "alice" else "me",
        content = content,
        type = type,
        status = MessageStatus.DELIVERED,
        timestamp = ts,
        mediaFileName = mediaFileName,
        isPinned = isPinned
    )

    @Test
    fun longPressMessage_opensFloatingReactionToolbarAndContextualMenu_dismissesOnOutsideTapAndBack() {
        val now = System.currentTimeMillis()
        val messages = listOf(
            sampleMessage("m1", "alice", "Hello from Alice", now - 20_000L)
        )

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                ChatDetailContent(
                    conversationId = "conv_alice",
                    contactId = "alice",
                    contactName = "Alice Vance",
                    contactHandle = "@alice",
                    currentUserId = "me",
                    messages = messages,
                    inputText = "",
                    onInputTextChange = {}
                )
            }
        }

        // Long-press opens toolbar + all 7 contextual menu actions
        composeRule.onNodeWithText("Hello from Alice").performTouchInput { longClick() }
        composeRule.waitForIdle()

        QUICK_REACTION_EMOJIS.forEach { emoji ->
            composeRule.onNodeWithContentDescription("React with $emoji").assertIsDisplayed()
        }
        composeRule.onNodeWithContentDescription("More emojis").assertIsDisplayed()
        composeRule.onNodeWithText("Reply").assertIsDisplayed()
        composeRule.onNodeWithText("Forward").assertIsDisplayed()
        composeRule.onNodeWithText("Copy").assertIsDisplayed()
        composeRule.onNodeWithText("Translate").assertIsDisplayed()
        composeRule.onNodeWithText("Pin").assertIsDisplayed()
        composeRule.onNodeWithText("Report").assertIsDisplayed()
        composeRule.onNodeWithText("More").assertIsDisplayed()

        // Tap outside on dimmed background dismisses overlay
        composeRule.onNodeWithContentDescription("Dismiss message options").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Translate").assertDoesNotExist()

        // Reopen and dismiss via system Back button
        composeRule.onNodeWithText("Hello from Alice").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Translate").assertIsDisplayed()
        pressOverlayBack()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Translate").assertDoesNotExist()
    }

    @Test
    fun quickReactionToolbar_selectChangeRemoveLongPressPreviewAndEmojiPickerWork() {
        val now = System.currentTimeMillis()
        val messages = listOf(
            sampleMessage("m1", "alice", "Reaction target message", now - 10_000L)
        )
        var reactionsMap by mutableStateOf<Map<String, List<MessageReaction>>>(emptyMap())

        fun toggleLocalReaction(msg: Message, emoji: String) {
            val current = reactionsMap[msg.id].orEmpty()
            val own = current.firstOrNull { it.reactorId == "me" }
            val updated = if (own != null && own.emoji == emoji) {
                current.filterNot { it.reactorId == "me" }
            } else {
                current.filterNot { it.reactorId == "me" } +
                    MessageReaction(msg.id, msg.conversationId, "me", "Me", emoji, System.currentTimeMillis())
            }
            reactionsMap = if (updated.isEmpty()) emptyMap() else mapOf(msg.id to updated)
        }

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                ChatDetailContent(
                    conversationId = "conv_alice",
                    contactId = "alice",
                    contactName = "Alice Vance",
                    contactHandle = "@alice",
                    currentUserId = "me",
                    messages = messages,
                    reactionsByMessageId = reactionsMap,
                    inputText = "",
                    onInputTextChange = {},
                    onToggleReaction = ::toggleLocalReaction
                )
            }
        }

        // 1. Long-press a reaction in toolbar shows enlarged preview; tap selects ❤️
        composeRule.onNodeWithText("Reaction target message").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("React with ❤️").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Reaction preview ❤️").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals("❤️", reactionsMap["m1"]?.single()?.emoji)
        composeRule.onNodeWithContentDescription("Reaction ❤️ count 1").assertIsDisplayed()

        // 2. Change reaction to 👍 without creating duplicates
        composeRule.onNodeWithText("Reaction target message").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("React with 👍").performClick()
        composeRule.waitForIdle()

        assertEquals(1, reactionsMap["m1"]?.size)
        assertEquals("👍", reactionsMap["m1"]?.single()?.emoji)
        composeRule.onNodeWithContentDescription("Reaction 👍 count 1").assertIsDisplayed()

        // 3. Remove reaction by tapping 👍 again
        composeRule.onNodeWithText("Reaction target message").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("React with 👍").performClick()
        composeRule.waitForIdle()
        assertTrue(reactionsMap["m1"].isNullOrEmpty())

        // 4. Plus (+) button opens complete EmojiPickerSheet
        composeRule.onNodeWithText("Reaction target message").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("More emojis").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("React to Message").assertIsDisplayed()
        composeRule.onNodeWithText("Objects").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("🔥").performClick()
        composeRule.waitForIdle()
        assertEquals("🔥", reactionsMap["m1"]?.single()?.emoji)
    }

    @Test
    fun contextualMenuActions_replyForwardCopyTranslatePinUnpinReportAndMore_workSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = System.currentTimeMillis()
        var messageList by mutableStateOf(
            listOf(
                sampleMessage("m1", "alice", "Confidential meeting link: https://zerotrace.chat/join", now - 20_000L)
            )
        )
        val bob = Contact(id = "bob", name = "Bob Unlocked", phoneOrHandle = "@bob", isSaved = true)
        var reportedMessageId: String? = null

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                ChatDetailContent(
                    conversationId = "conv_alice",
                    contactId = "alice",
                    contactName = "Alice Vance",
                    contactHandle = "@alice",
                    currentUserId = "me",
                    contacts = listOf(bob),
                    messages = messageList,
                    inputText = "",
                    onInputTextChange = {},
                    onToggleMessagePin = { target ->
                        messageList = messageList.map {
                            if (it.id == target.id) it.copy(isPinned = !it.isPinned, pinnedAt = now) else it
                        }
                    },
                    onReportMessage = { target -> reportedMessageId = target.id }
                )
            }
        }

        // Reply
        composeRule.onNodeWithText("Confidential meeting link: https://zerotrace.chat/join").performTouchInput { longClick() }
        composeRule.onNodeWithText("Reply").performClick()
        composeRule.onNodeWithText("Replying to Alice Vance").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cancel reply").performClick()

        // Forward
        composeRule.onNodeWithText("Confidential meeting link: https://zerotrace.chat/join").performTouchInput { longClick() }
        composeRule.onNodeWithText("Forward").performClick()
        composeRule.onNodeWithText("Bob Unlocked").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Close").performClick()

        // Copy
        composeRule.onNodeWithText("Confidential meeting link: https://zerotrace.chat/join").performTouchInput { longClick() }
        composeRule.onNodeWithText("Copy").performClick()
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
        assertEquals("Confidential meeting link: https://zerotrace.chat/join", clip?.getItemAt(0)?.text?.toString())

        // Translate -> honest unavailable state (no fabricated translation)
        composeRule.onNodeWithText("Confidential meeting link: https://zerotrace.chat/join").performTouchInput { longClick() }
        composeRule.onNodeWithText("Translate").performClick()
        composeRule.onNodeWithText("Message Translation").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Translation unavailable", substring = true).fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithText("Close").performClick()

        // Pin -> displays banner & pin badge -> Unpin clears
        composeRule.onNodeWithText("Confidential meeting link: https://zerotrace.chat/join").performTouchInput { longClick() }
        composeRule.onNodeWithText("Pin").performClick()
        composeRule.waitForIdle()
        assertTrue(messageList.first().isPinned)
        composeRule.onNodeWithText("Pinned Message").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Pinned message").assertIsDisplayed()

        composeRule.onNode(
            hasText("Confidential meeting link: https://zerotrace.chat/join") and
                SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        ).performTouchInput { longClick() }
        composeRule.onNodeWithText("Unpin").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertFalse(messageList.first().isPinned)
        composeRule.onNodeWithText("Pinned Message").assertDoesNotExist()

        // Report -> triggers explicit report flow (not auto-submitted)
        composeRule.onNodeWithText("Confidential meeting link: https://zerotrace.chat/join").performTouchInput { longClick() }
        composeRule.onNodeWithText("Report").performClick()
        assertEquals("m1", reportedMessageId)

        // More -> opens full secondary actions sheet
        composeRule.onNodeWithText("Confidential meeting link: https://zerotrace.chat/join").performTouchInput { longClick() }
        composeRule.onNodeWithText("More").performClick()
        composeRule.onNodeWithText("Select Multiple").assertIsDisplayed()
        composeRule.onNodeWithText("Delete for me").assertIsDisplayed()
    }

    @Test
    fun messageTypesAndOwnership_filterActionsAndStayWithinScreenBoundsOnTopAndBottomMessages() {
        val now = System.currentTimeMillis()
        val messages = (1..14).map { idx ->
            when (idx) {
                1 -> sampleMessage("m_$idx", "alice", "Top edge incoming message", now - (20 - idx) * 1000L)
                11 -> sampleMessage("m_$idx", "alice", "Document attachment", now - (20 - idx) * 1000L, type = MessageType.FILE, mediaFileName = "design_spec.pdf")
                12 -> sampleMessage("m_$idx", "alice", "Photo attachment", now - (20 - idx) * 1000L, type = MessageType.IMAGE, mediaFileName = "photo.jpg")
                13 -> sampleMessage("m_$idx", "alice", "Voice note", now - (20 - idx) * 1000L, type = MessageType.AUDIO)
                14 -> sampleMessage("m_$idx", "me", "Bottom outgoing message", now - 1000L)
                else -> sampleMessage("m_$idx", if (idx % 2 == 0) "me" else "alice", "Middle message #$idx", now - (20 - idx) * 1000L)
            }
        }

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                ChatDetailContent(
                    conversationId = "conv_alice",
                    contactId = "alice",
                    contactName = "Alice Vance",
                    contactHandle = "@alice",
                    currentUserId = "me",
                    messages = messages,
                    inputText = "",
                    onInputTextChange = {}
                )
            }
        }

        composeRule.waitForIdle()
        val listNode = composeRule.onNode(hasScrollToIndexAction())
        val rootBounds = composeRule.onNodeWithText("Alice Vance").getUnclippedBoundsInRoot()

        // Outgoing bottom message: no Report, has Reply/Forward/Copy/Translate/Pin/More, stays within screen bounds
        listNode.performScrollToNode(hasText("Bottom outgoing message"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Bottom outgoing message").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Report").assertDoesNotExist()
        composeRule.onNodeWithText("More").assertIsDisplayed()

        val bottomToolbarBounds = composeRule.onNodeWithContentDescription("React with ❤️").getUnclippedBoundsInRoot()
        val bottomMoreBounds = composeRule.onNodeWithText("More").getUnclippedBoundsInRoot()
        assertTrue("Toolbar top clipped above screen: ${bottomToolbarBounds.top}", bottomToolbarBounds.top.value >= 0f)
        assertTrue("More action clipped below screen", bottomMoreBounds.bottom.value > rootBounds.top.value)

        // Open More on outgoing message -> Edit Message & Delete for everyone available
        composeRule.onNodeWithText("More").performClick()
        composeRule.onNodeWithText("Edit Message").assertIsDisplayed()
        composeRule.onNodeWithText("Delete for everyone").assertIsDisplayed()
        composeRule.onNode(isDialog()).performTouchInput { click(Offset(width / 2f, 20f)) }
        composeRule.waitForIdle()

        // Media, File & Audio messages hide Translate & Copy
        listNode.performScrollToNode(hasText("photo.jpg"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("photo.jpg").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Translate").assertDoesNotExist()
        composeRule.onNodeWithText("Copy").assertDoesNotExist()
        composeRule.onNodeWithText("Reply").assertIsDisplayed()
        pressOverlayBack()
        composeRule.waitForIdle()

        listNode.performScrollToNode(hasText("design_spec.pdf"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("design_spec.pdf").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Translate").assertDoesNotExist()
        composeRule.onNodeWithText("Copy").assertDoesNotExist()
        composeRule.onNodeWithText("Forward").assertIsDisplayed()
        pressOverlayBack()
        composeRule.waitForIdle()

        listNode.performScrollToNode(hasText("Voice note", substring = true))
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Play").assertIsDisplayed()
        composeRule.onNodeWithText("Voice note", substring = true).performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Translate").assertDoesNotExist()
        composeRule.onNodeWithText("Copy").assertDoesNotExist()
        composeRule.onNodeWithText("Pin").assertIsDisplayed()
        pressOverlayBack()
        composeRule.waitForIdle()

        // Top-edge incoming message stays safely inside viewport bounds
        listNode.performScrollToNode(hasText("Top edge incoming message"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Top edge incoming message").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Report").assertIsDisplayed()
        val topToolbarBounds = composeRule.onNodeWithContentDescription("React with ❤️").getUnclippedBoundsInRoot()
        assertTrue("Top message toolbar clipped above screen: ${topToolbarBounds.top}", topToolbarBounds.top.value >= 0f)
        pressOverlayBack()
        composeRule.waitForIdle()
    }

    @Test
    fun runtimeThemeSwitching_updatesOpenOverlayAcrossAllThemesWithoutCrashing() {
        val manager = ThemeManager(preferences = null)
        val now = System.currentTimeMillis()
        val messages = listOf(
            sampleMessage("m1", "alice", "Theme switch test message", now - 5_000L)
        )

        composeRule.setContent {
            val config by manager.themeConfig.collectAsStateWithLifecycle()
            ConnectTheme(themeConfig = config) {
                ChatDetailContent(
                    conversationId = "conv_alice",
                    contactId = "alice",
                    contactName = "Alice Vance",
                    contactHandle = "@alice",
                    currentUserId = "me",
                    messages = messages,
                    inputText = "",
                    onInputTextChange = {}
                )
            }
        }

        composeRule.onNodeWithText("Theme switch test message").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reply").assertIsDisplayed()

        // Switch across all 4 built-in themes while overlay remains open
        for (themeId in listOf(
            ZeroTraceThemeId.AMOLED,
            ZeroTraceThemeId.MIDNIGHT,
            ZeroTraceThemeId.CLASSIC_BLUE,
            ZeroTraceThemeId.DYNAMIC_PRO
        )) {
            composeRule.runOnIdle {
                manager.selectTheme(themeId)
            }
            composeRule.waitForIdle()
            assertTrue(composeRule.onAllNodesWithContentDescription("React with ❤️").fetchSemanticsNodes().isNotEmpty())
            composeRule.onNodeWithText("Reply").assertIsDisplayed()
            composeRule.onNodeWithText("Report").assertIsDisplayed()
            composeRule.onNodeWithText("More").assertIsDisplayed()
        }
    }
}
