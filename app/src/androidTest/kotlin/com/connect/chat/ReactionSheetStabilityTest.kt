package com.connect.chat

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.ui.chat.EmojiPickerSheet
import com.connect.chat.ui.chat.QuickReactionBar
import com.connect.chat.ui.chat.ReactionDetailsSheet
import com.connect.chat.ui.chat.ReactionSummary
import com.connect.chat.ui.components.ZeroTraceModalBottomSheet
import com.connect.chat.ui.theme.ConnectTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class ReactionSheetStabilityTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun emojiPickerSheet_upwardScrollSearchAndOverscroll_keepsHeaderAndSearchStationary() {
        var dismissed = false

        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                EmojiPickerSheet(
                    title = "React to Message",
                    recentEmojis = listOf("👍", "❤️", "😂"),
                    selectedEmoji = "👍",
                    onSelectEmoji = {},
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        val initialTitleBounds = composeTestRule.onNodeWithText("React to Message").getUnclippedBoundsInRoot()
        val initialSearchBounds = composeTestRule.onNodeWithText("Search emojis...").getUnclippedBoundsInRoot()

        // Switch to Smileys so there are plenty of items to scroll upward
        composeTestRule.onNodeWithText("Smileys").performClick()
        composeTestRule.waitForIdle()

        val emojiGrid = composeTestRule.onNode(hasScrollToIndexAction())
        repeat(4) {
            emojiGrid.performTouchInput { swipeUp() }
            composeTestRule.waitForIdle()
        }

        // Upward swipe directly on the title/header area must not bounce the sheet
        composeTestRule.onNodeWithText("React to Message").performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()

        val afterScrollTitle = composeTestRule.onNodeWithText("React to Message").getUnclippedBoundsInRoot()
        val afterScrollSearch = composeTestRule.onNodeWithText("Search emojis...").getUnclippedBoundsInRoot()

        assertTrue(
            "EmojiPicker title jumped on upward scroll: ${initialTitleBounds.top} -> ${afterScrollTitle.top}",
            abs(initialTitleBounds.top.value - afterScrollTitle.top.value) < 0.5f
        )
        assertTrue(
            "EmojiPicker search jumped on upward scroll: ${initialSearchBounds.top} -> ${afterScrollSearch.top}",
            abs(initialSearchBounds.top.value - afterScrollSearch.top.value) < 0.5f
        )

        // Focus search field (opens IME once), then verify filtering & clearing keep sheet stationary
        val searchNode = composeTestRule.onNodeWithText("Search emojis...")
        searchNode.performTextInput("h")
        composeTestRule.waitForIdle()
        val imeOpenTitle = composeTestRule.onNodeWithText("React to Message").getUnclippedBoundsInRoot()

        composeTestRule.onNodeWithText("h").performTextInput("eart")
        composeTestRule.waitForIdle()
        val afterSearchTitle = composeTestRule.onNodeWithText("React to Message").getUnclippedBoundsInRoot()
        assertTrue(
            "EmojiPicker title jumped while filtering: ${imeOpenTitle.top} -> ${afterSearchTitle.top}",
            abs(imeOpenTitle.top.value - afterSearchTitle.top.value) < 0.5f
        )

        composeTestRule.onNodeWithContentDescription("Clear").performClick()
        composeTestRule.waitForIdle()
        val afterClearTitle = composeTestRule.onNodeWithText("React to Message").getUnclippedBoundsInRoot()
        assertTrue(
            "EmojiPicker title jumped on search clear: ${imeOpenTitle.top} -> ${afterClearTitle.top}",
            abs(imeOpenTitle.top.value - afterClearTitle.top.value) < 0.5f
        )
        assertFalse(dismissed)

        composeTestRule.onNodeWithContentDescription("Close").performClick()
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun messageReactionOptionsSheet_upwardScrollAndOverscroll_keepsQuickReactionBarStationary() {
        var dismissed = false

        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                ZeroTraceModalBottomSheet(
                    onDismissRequest = { dismissed = true }
                ) { _ ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 24.dp)
                    ) {
                        QuickReactionBar(
                            activeEmoji = "❤️",
                            onSelectEmoji = {},
                            onOpenMoreEmojis = {}
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Sample encrypted message preview")
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            repeat(14) { idx ->
                                Text(
                                    text = if (idx == 13) "Delete for everyone" else "Message Option ${idx + 1}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val initialBarBounds = composeTestRule.onNodeWithContentDescription("More emojis").getUnclippedBoundsInRoot()

        // Swipe upward on the options list AND on the pinned QuickReactionBar
        repeat(3) {
            composeTestRule.onNodeWithText("Message Option 2").onParent().performTouchInput { swipeUp() }
            composeTestRule.waitForIdle()
        }
        composeTestRule.onNodeWithContentDescription("React with 👍").performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()

        val afterBarBounds = composeTestRule.onNodeWithContentDescription("More emojis").getUnclippedBoundsInRoot()
        assertTrue(
            "QuickReactionBar jumped on upward scroll: ${initialBarBounds.top} -> ${afterBarBounds.top}",
            abs(initialBarBounds.top.value - afterBarBounds.top.value) < 0.5f
        )
        composeTestRule.onNodeWithText("Delete for everyone").assertIsDisplayed()
        assertFalse(dismissed)
    }

    @Test
    fun reactionDetailsSheet_upwardScrollAndOverscroll_keepsHeaderStationary() {
        val reactions = (1..14).map { idx ->
            MessageReaction(
                messageId = "m_1",
                conversationId = "conv_1",
                reactorId = "u_$idx",
                reactorName = "Reactor User ${idx.toString().padStart(2, '0')}",
                emoji = "👍",
                timestamp = 1000L + idx
            )
        }
        val summaries = listOf(
            ReactionSummary(
                emoji = "👍",
                count = reactions.size,
                includesCurrentUser = true,
                reactors = reactions
            )
        )

        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                ReactionDetailsSheet(
                    summaries = summaries,
                    currentUserId = "u_1",
                    contactAvatarPhotos = emptyMap(),
                    onToggleOwnReaction = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        val initialHeaderBounds = composeTestRule.onNodeWithText("Reactions").getUnclippedBoundsInRoot()

        repeat(3) {
            composeTestRule.onNodeWithText("Reactor User 02").onParent().performTouchInput { swipeUp() }
            composeTestRule.waitForIdle()
        }
        composeTestRule.onNodeWithText("Reactions").performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()

        val afterHeaderBounds = composeTestRule.onNodeWithText("Reactions").getUnclippedBoundsInRoot()
        assertTrue(
            "ReactionDetails header jumped: ${initialHeaderBounds.top} -> ${afterHeaderBounds.top}",
            abs(initialHeaderBounds.top.value - afterHeaderBounds.top.value) < 0.5f
        )
        composeTestRule.onNodeWithText("Reactor User 14").assertIsDisplayed()
    }

    @Test
    fun reactionDetailsSheet_filtersQuickReactAndFeatureActions_workWithoutJumping() {
        val thumbs = listOf(
            MessageReaction("m_1", "conv_1", "u_1", "Aditya", "👍", 1000L),
            MessageReaction("m_1", "conv_1", "u_2", "Sarah Jenkins", "👍", 1100L)
        )
        val hearts = listOf(
            MessageReaction("m_1", "conv_1", "u_3", "Alex Rivera", "❤️", 1200L)
        )
        val summaries = listOf(
            ReactionSummary("👍", thumbs.size, true, thumbs),
            ReactionSummary("❤️", hearts.size, false, hearts)
        )
        var switchedEmoji: String? = null
        var replyClicked = false
        var forwardClicked = false
        var copyClicked = false
        var shareClicked = false
        var moreClicked = false

        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                ReactionDetailsSheet(
                    summaries = summaries,
                    currentUserId = "u_1",
                    contactAvatarPhotos = emptyMap(),
                    onToggleOwnReaction = {},
                    onDismiss = {},
                    messagePreview = "Can we test the video call feature now?",
                    messageSenderLabel = "Sarah Jenkins",
                    messageTimestamp = 1700000000000L,
                    onSelectReaction = { switchedEmoji = it },
                    onOpenEmojiPicker = {},
                    onReply = { replyClicked = true },
                    onForward = { forwardClicked = true },
                    onCopy = { copyClicked = true },
                    onShare = { shareClicked = true },
                    onOpenMoreOptions = { moreClicked = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        val initialHeaderTop = composeTestRule.onNodeWithText("Reactions").getUnclippedBoundsInRoot().top

        composeTestRule.onNodeWithText("Can we test the video call feature now?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Aditya (You)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alex Rivera").assertIsDisplayed()

        // Filter to ❤️ only
        composeTestRule.onNodeWithContentDescription("Filter ❤️ reactions (1)").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Alex Rivera").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sarah Jenkins").assertIsDisplayed() // still shown in message preview card

        val afterFilterTop = composeTestRule.onNodeWithText("Reactions").getUnclippedBoundsInRoot().top
        assertTrue(
            "Header shifted after filtering reaction tab: $initialHeaderTop -> $afterFilterTop",
            abs(initialHeaderTop.value - afterFilterTop.value) < 0.5f
        )

        // Switch reaction via QuickReactionBar
        composeTestRule.onNodeWithContentDescription("React with 😂").performClick()
        assertTrue(switchedEmoji == "😂")

        // Verify other message feature actions
        composeTestRule.onNodeWithText("Reply").performClick()
        composeTestRule.onNodeWithText("Forward").performClick()
        composeTestRule.onNodeWithText("Copy").performClick()
        composeTestRule.onNodeWithText("Share").performClick()
        composeTestRule.onNodeWithText("More").performClick()
        assertTrue(replyClicked && forwardClicked && copyClicked && shareClicked && moreClicked)
    }
}
