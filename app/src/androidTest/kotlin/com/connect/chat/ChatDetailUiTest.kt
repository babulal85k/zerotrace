package com.connect.chat

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.ai.FirebaseSmartReplyProvider
import com.connect.chat.data.ai.SmartReplyContextMessage
import com.connect.chat.data.ai.SmartReplyHttpResponse
import com.connect.chat.data.ai.SmartReplyHttpTransport
import com.connect.chat.data.ai.SmartReplyRequest
import com.connect.chat.data.ai.SmartReplyStyle
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.chat.ChatDetailContent
import com.connect.chat.ui.chat.SmartReplyConsentDialog
import com.connect.chat.ui.chat.SmartReplySheet
import com.connect.chat.ui.theme.ConnectTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ChatDetailUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleMessage(
        id: String,
        senderId: String,
        content: String,
        ts: Long,
        status: MessageStatus = MessageStatus.DELIVERED
    ) = Message(
        id = id,
        conversationId = "conv_alice",
        senderId = senderId,
        receiverId = if (senderId == "me") "alice" else "me",
        content = content,
        type = MessageType.TEXT,
        status = status,
        timestamp = ts
    )

    @Test
    fun chatDetailContent_emptyState_rendersProperly() {
        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                ChatDetailContent(
                    conversationId = "conv_alice",
                    contactId = "alice",
                    contactName = "Alice Vance",
                    contactHandle = "@alice",
                    currentUserId = "me",
                    messages = emptyList(),
                    inputText = "",
                    onInputTextChange = {}
                )
            }
        }

        composeRule.onNodeWithText("Alice Vance").assertIsDisplayed()
        composeRule.onNodeWithText("No messages yet").assertIsDisplayed()
    }

    @Test
    fun chatDetailContent_displaysDateSeparatorsUnreadDividerPaginationAndLongText() {
        val now = System.currentTimeMillis()
        val yesterday = now - 24L * 60L * 60L * 1000L
        val longBody = "ZeroTrace local encrypted message test ".repeat(8).trim()
        val messages = listOf(
            sampleMessage("m1", "me", "Yesterday note", yesterday, MessageStatus.READ),
            sampleMessage("m2", "alice", longBody, now - 120_000L, MessageStatus.DELIVERED)
        )
        var loadMoreClicks = 0

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                ChatDetailContent(
                    conversationId = "conv_alice",
                    contactId = "alice",
                    contactName = "Alice Vance",
                    contactHandle = "@alice",
                    currentUserId = "me",
                    messages = messages,
                    totalMessageCount = 7,
                    inputText = "",
                    onInputTextChange = {},
                    onLoadMoreMessages = { loadMoreClicks++ }
                )
            }
        }

        composeRule.onNodeWithText("Yesterday").assertIsDisplayed()
        composeRule.onNodeWithText("Today").assertIsDisplayed()
        composeRule.onNodeWithText("1 unread message").assertIsDisplayed()
        composeRule.onNodeWithText(longBody).assertIsDisplayed()
        composeRule.onNodeWithText("Load older messages (5 more)").performClick()
        assertEquals(1, loadMoreClicks)
    }

    @Test
    fun chatDetailContent_replyOptionShowsBannerAndCancelClears() {
        val now = System.currentTimeMillis()
        val messages = listOf(
            sampleMessage("m1", "alice", "Meet at 5pm?", now - 30_000L)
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

        composeRule.onNodeWithText("Meet at 5pm?").performTouchInput { longClick() }
        composeRule.onNodeWithText("Reply").performClick()
        composeRule.onNodeWithText("Replying to Alice Vance").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cancel reply").performClick()
        composeRule.onNodeWithText("Replying to Alice Vance").assertDoesNotExist()
    }

    @Test
    fun chatDetailContent_multiSelectAndForwardSheetRespectsLockedChat() {
        val now = System.currentTimeMillis()
        val messages = listOf(
            sampleMessage("m1", "alice", "Forwardable note", now - 20_000L)
        )
        val bob = Contact(id = "bob", name = "Bob Unlocked", phoneOrHandle = "@bob", isSaved = true)
        val carol = Contact(id = "carol", name = "Carol Locked", phoneOrHandle = "@carol", isSaved = true)
        val lockedConv = Conversation(
            id = "conv_carol",
            contactId = "carol",
            contactName = "Carol Locked",
            contactPhoneOrHandle = "@carol",
            contactAvatarSeed = "carol",
            lastMessage = "",
            lastMessageTimestamp = now,
            isLocked = true
        )
        var forwardedRecipientId: String? = null
        var forwardedAttribution: Boolean? = null

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                ChatDetailContent(
                    conversationId = "conv_alice",
                    contactId = "alice",
                    contactName = "Alice Vance",
                    contactHandle = "@alice",
                    currentUserId = "me",
                    contacts = listOf(bob, carol),
                    conversations = listOf(lockedConv),
                    messages = messages,
                    inputText = "",
                    onInputTextChange = {},
                    onForwardMessages = { _, recipient, includeAttribution, onDone ->
                        forwardedRecipientId = recipient.id
                        forwardedAttribution = includeAttribution
                        onDone()
                    }
                )
            }
        }

        composeRule.onNodeWithText("Forwardable note").performTouchInput { longClick() }
        composeRule.onNodeWithText("More").performClick()
        composeRule.onNodeWithText("Select Multiple").performClick()
        composeRule.onNodeWithText("1 selected").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Forward selected messages").performClick()

        // Locked chat prevents confirming forward
        composeRule.onNodeWithText("Carol Locked").performClick()
        composeRule.onNodeWithText("Locked chat • Unlock to forward here").assertIsDisplayed()
        composeRule.onNodeWithText("Select a recipient").assertIsNotEnabled()

        // Selecting unlocked contact enables confirmation
        composeRule.onNodeWithText("Bob Unlocked").performClick()
        composeRule.onNodeWithText("Confirm Forward to Bob Unlocked").assertIsEnabled().performClick()

        assertEquals("bob", forwardedRecipientId)
        assertEquals(true, forwardedAttribution)
    }

    @Test
    fun chatDetailContent_reactionPillsAndEmojiPickerWork() {
        val now = System.currentTimeMillis()
        val messages = listOf(
            sampleMessage("m1", "alice", "Great update!", now - 10_000L)
        )
        val reactions = mapOf(
            "m1" to listOf(
                MessageReaction("m1", "conv_alice", "alice", "Alice", "👍", now - 5_000L)
            )
        )
        var toggledEmoji: String? = null
        var draft by mutableStateOf("")

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                ChatDetailContent(
                    conversationId = "conv_alice",
                    contactId = "alice",
                    contactName = "Alice Vance",
                    contactHandle = "@alice",
                    currentUserId = "me",
                    messages = messages,
                    reactionsByMessageId = reactions,
                    inputText = draft,
                    onInputTextChange = { draft = it },
                    onToggleReaction = { _, emoji -> toggledEmoji = emoji }
                )
            }
        }

        composeRule.onNodeWithContentDescription("Reaction 👍 count 1").performClick()
        assertEquals("👍", toggledEmoji)

        composeRule.onNodeWithContentDescription("Open emoji picker").performClick()
        composeRule.onNodeWithText("Insert Emoji").assertIsDisplayed()
        composeRule.onNodeWithText("😀").performClick()
        assertTrue(draft.contains("😀"))
    }

    @Test
    fun smartReplyConsentAndSheet_insertSuggestionWithoutAutoSend() {
        var consentGranted by mutableStateOf(false)
        var insertedText: String? = null
        var currentStyle by mutableStateOf(SmartReplyStyle.SHORT_NATURAL)

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                if (!consentGranted) {
                    SmartReplyConsentDialog(
                        onGrantConsentAndContinue = { consentGranted = true },
                        onDecline = {}
                    )
                } else {
                    SmartReplySheet(
                        selectedStyle = currentStyle,
                        suggestions = listOf("Sounds great!", "See you at 5!", "Let me check."),
                        isLoading = false,
                        errorMessage = null,
                        onSelectStyle = { currentStyle = it },
                        onRetry = {},
                        onInsertSuggestion = { insertedText = it },
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("Cloud AI Smart Replies").assertIsDisplayed()
        composeRule.onNodeWithText("Enable & Generate").performClick()
        assertTrue(consentGranted)

        composeRule.onNodeWithText("Friendly").performClick()
        assertEquals(SmartReplyStyle.FRIENDLY, currentStyle)
        composeRule.onNodeWithText("Sounds great!").performClick()
        assertEquals("Sounds great!", insertedText)
    }

    @Test
    fun firebaseSmartReplyProvider_sendsAuthHeadersAndParsesSuggestions() = runBlocking {
        var capturedAuth: String? = null
        var capturedAppCheck: String? = null
        var capturedUrl: String? = null
        val transport = object : SmartReplyHttpTransport {
            override suspend fun postJson(
                url: String,
                bodyJson: String,
                bearerToken: String,
                appCheckToken: String?
            ): SmartReplyHttpResponse {
                capturedUrl = url
                capturedAuth = bearerToken
                capturedAppCheck = appCheckToken
                return SmartReplyHttpResponse(
                    statusCode = 200,
                    body = """{"suggestions":["Sure thing!","I can do 5pm","Works for me"],"model":"gemini-2.5-flash-lite","provider":"firebase-gemini"}"""
                )
            }
        }
        val provider = FirebaseSmartReplyProvider(
            functionsBaseUrl = "https://asia-southeast1-connect-cd680.cloudfunctions.net",
            idTokenProvider = { "firebase-id-token-123" },
            appCheckTokenProvider = { "app-check-token-456" },
            transport = transport
        )

        val result = provider.generateReplies(
            SmartReplyRequest(
                conversationId = "conv_alice",
                peerId = "alice",
                style = SmartReplyStyle.SHORT_NATURAL,
                recentMessages = listOf(
                    SmartReplyContextMessage("contact", "Ready for the call?", 1000L)
                )
            )
        )

        assertTrue(result.isSuccess)
        assertEquals("https://asia-southeast1-connect-cd680.cloudfunctions.net/generateSmartReplies", capturedUrl)
        assertEquals("firebase-id-token-123", capturedAuth)
        assertEquals("app-check-token-456", capturedAppCheck)
        assertEquals(listOf("Sure thing!", "I can do 5pm", "Works for me"), result.getOrNull()?.suggestions)
    }

    @Test
    fun localMediaManager_blocksVaultPathsFromExternalShare() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultDir = File(context.filesDir, "zerotrace_vault_encrypted").apply { mkdirs() }
        val vaultFile = File(vaultDir, "secret.ztvault").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val previewDir = File(context.cacheDir, "vault_preview").apply { mkdirs() }
        val previewFile = File(previewDir, "preview.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val mediaDir = File(context.filesDir, "connect_media/images").apply { mkdirs() }
        val chatFile = File(mediaDir, "photo.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        try {
            assertFalse(LocalMediaManager.isShareableChatMediaPath(context, vaultFile.absolutePath))
            assertFalse(LocalMediaManager.isShareableChatMediaPath(context, previewFile.absolutePath))
            assertTrue(LocalMediaManager.isShareableChatMediaPath(context, chatFile.absolutePath))
        } finally {
            vaultFile.delete()
            previewFile.delete()
            chatFile.delete()
        }
    }
}
