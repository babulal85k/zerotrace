package com.connect.chat

import com.connect.chat.data.ai.SmartReplyConsentRequiredException
import com.connect.chat.data.ai.SmartReplyDisabledException
import com.connect.chat.data.ai.SmartReplyProvider
import com.connect.chat.data.ai.SmartReplyRepository
import com.connect.chat.data.ai.SmartReplyRequest
import com.connect.chat.data.ai.SmartReplyResponse
import com.connect.chat.data.ai.SmartReplySettings
import com.connect.chat.data.ai.SmartReplyStyle
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartReplyRepositoryTest {

    private class FakeProvider(
        private val response: Result<SmartReplyResponse> = Result.success(
            SmartReplyResponse(
                suggestions = listOf("Sounds good!", "Let's do it.", "On my way"),
                model = "gemini-2.5-flash-lite",
                provider = "firebase-gemini"
            )
        )
    ) : SmartReplyProvider {
        override val providerId: String = "fake"
        var callCount: Int = 0
        var lastRequest: SmartReplyRequest? = null

        override suspend fun generateReplies(request: SmartReplyRequest): Result<SmartReplyResponse> {
            callCount++
            lastRequest = request
            return response
        }
    }

    private fun textMsg(id: String, senderId: String, text: String, ts: Long): Message =
        Message(
            id = id,
            conversationId = "conv_peer",
            senderId = senderId,
            receiverId = if (senderId == "me") "peer" else "me",
            content = text,
            timestamp = ts,
            type = MessageType.TEXT,
            status = MessageStatus.DELIVERED
        )

    @Test
    fun disabledSettingBlocksNetworkCall() = runTest {
        val provider = FakeProvider()
        val repo = SmartReplyRepository(provider) {
            SmartReplySettings(enabled = false, consentGranted = true)
        }

        val result = repo.requestSuggestions(
            conversationId = "conv_peer",
            peerId = "peer",
            currentUserId = "me",
            recentConversationMessages = listOf(textMsg("1", "peer", "Hi there", 1000L))
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SmartReplyDisabledException)
        assertEquals(0, provider.callCount)
    }

    @Test
    fun missingConsentBlocksNetworkCall() = runTest {
        val provider = FakeProvider()
        val repo = SmartReplyRepository(provider) {
            SmartReplySettings(enabled = true, consentGranted = false)
        }

        val result = repo.requestSuggestions(
            conversationId = "conv_peer",
            peerId = "peer",
            currentUserId = "me",
            recentConversationMessages = listOf(textMsg("1", "peer", "Hi there", 1000L))
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SmartReplyConsentRequiredException)
        assertEquals(0, provider.callCount)
    }

    @Test
    fun buildSafeContextFiltersSensitiveAndNonTextAndCapsAtEightMessages() {
        val repo = SmartReplyRepository(FakeProvider()) {
            SmartReplySettings(enabled = true, consentGranted = true)
        }
        val messages = mutableListOf(
            Message(id = "img", conversationId = "conv_peer", senderId = "peer", receiverId = "me", content = "Image", timestamp = 100L, type = MessageType.IMAGE, mediaLocalPath = "/data/user/0/photo.jpg"),
            Message(id = "vault", conversationId = "conv_peer", senderId = "peer", receiverId = "me", content = "Check /zerotrace_vault_encrypted/secret.ztvault", timestamp = 200L, type = MessageType.TEXT),
            Message(id = "preview", conversationId = "conv_peer", senderId = "peer", receiverId = "me", content = "file in vault_preview/a.png", timestamp = 300L, type = MessageType.TEXT),
            Message(id = "sys", conversationId = "conv_peer", senderId = "peer", receiverId = "me", content = "Encrypted", timestamp = 400L, type = MessageType.SYSTEM),
            Message(id = "tok", conversationId = "conv_peer", senderId = "peer", receiverId = "me", content = "Use Bearer abc.def.ghi or ZT-INVITE123", timestamp = 500L, type = MessageType.TEXT)
        )
        for (i in 1..10) {
            messages.add(
                textMsg(
                    id = "m_$i",
                    senderId = if (i % 2 == 0) "me" else "peer",
                    text = "Safe message #$i",
                    ts = 1000L + i * 100L
                )
            )
        }

        val safe = repo.buildSafeContext(messages, currentUserId = "me")

        assertEquals(8, safe.size)
        assertEquals("Safe message #3", safe.first().text)
        assertEquals("Safe message #10", safe.last().text)
        assertTrue(safe.none { it.text.contains("vault", ignoreCase = true) })
        assertTrue(safe.none { it.text.contains("Image") })

        // Verify redaction works when token message is within newest 8
        val redacted = repo.buildSafeContext(
            listOf(textMsg("tok2", "peer", "Token is Bearer secret_jwt_token and ZT-ABCD99", 999L)),
            currentUserId = "me"
        )
        assertEquals(1, redacted.size)
        assertFalse(redacted.first().text.contains("secret_jwt_token"))
        assertFalse(redacted.first().text.contains("ZT-ABCD99"))
        assertTrue(redacted.first().text.contains("[redacted]"))
    }

    @Test
    fun requestSuggestionsUsesRequestedStyleAndReturnsEditableSuggestions() = runTest {
        val provider = FakeProvider()
        val repo = SmartReplyRepository(provider) {
            SmartReplySettings(
                enabled = true,
                consentGranted = true,
                preferredStyle = SmartReplyStyle.SHORT_NATURAL
            )
        }

        val result = repo.requestSuggestions(
            conversationId = "conv_peer",
            peerId = "peer",
            currentUserId = "me",
            recentConversationMessages = listOf(
                textMsg("1", "peer", "Can you review the doc today?", 1000L),
                textMsg("2", "me", "Sure, sending notes shortly", 2000L)
            ),
            styleOverride = SmartReplyStyle.PROFESSIONAL
        )

        assertTrue(result.isSuccess)
        assertEquals(1, provider.callCount)
        assertEquals(SmartReplyStyle.PROFESSIONAL, provider.lastRequest?.style)
        assertEquals(listOf("Sounds good!", "Let's do it.", "On my way"), result.getOrNull()?.suggestions)
    }

    @Test
    fun requestSuggestionsPropagatesProviderFailureWithoutCrash() = runTest {
        val provider = FakeProvider(Result.failure(IllegalStateException("Rate limit reached")))
        val repo = SmartReplyRepository(provider) {
            SmartReplySettings(enabled = true, consentGranted = true)
        }

        val result = repo.requestSuggestions(
            conversationId = "conv_peer",
            peerId = "peer",
            currentUserId = "me",
            recentConversationMessages = listOf(textMsg("1", "peer", "Hello?", 1000L))
        )

        assertTrue(result.isFailure)
        assertEquals("Rate limit reached", result.exceptionOrNull()?.message)
    }

    @Test
    fun globalAppDisableBlocksSmartReplyBeforeNetworkCall() = runTest {
        val provider = FakeProvider()
        val repo = SmartReplyRepository(
            provider = provider,
            settingsProvider = { SmartReplySettings(enabled = true, consentGranted = true) },
            isAppDisabledProvider = { true }
        )

        val result = repo.requestSuggestions(
            conversationId = "conv_peer",
            peerId = "peer",
            currentUserId = "me",
            recentConversationMessages = listOf(textMsg("1", "peer", "Hello?", 1000L))
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SmartReplyDisabledException)
        assertEquals(0, provider.callCount)
    }

    @Test
    fun featureSwitchDisabledBlocksSmartReplyBeforeNetworkCall() = runTest {
        val provider = FakeProvider()
        val repo = SmartReplyRepository(
            provider = provider,
            isFeatureEnabledProvider = { false },
            settingsProvider = { SmartReplySettings(enabled = true, consentGranted = true) }
        )

        val result = repo.requestSuggestions(
            conversationId = "conv_peer",
            peerId = "peer",
            currentUserId = "me",
            recentConversationMessages = listOf(textMsg("1", "peer", "Hello?", 1000L))
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SmartReplyDisabledException)
        assertEquals(0, provider.callCount)
    }
}
