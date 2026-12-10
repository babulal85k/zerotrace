package com.connect.chat.data.ai

import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageType

class SmartReplyDisabledException(message: String) : IllegalStateException(message)
class SmartReplyConsentRequiredException(message: String) : IllegalStateException(message)

class SmartReplyRepository(
    private val provider: SmartReplyProvider,
    private val isAppDisabledProvider: () -> Boolean = { false },
    private val isFeatureEnabledProvider: () -> Boolean = { true },
    private val settingsProvider: () -> SmartReplySettings
) {
    companion object {
        const val MAX_CONTEXT_MESSAGES = 8
        const val MAX_MESSAGE_CHARS = 280
        const val MAX_TOTAL_CONTEXT_CHARS = 1800
        private val SENSITIVE_PATH_REGEX = Regex(
            "(zerotrace_vault_encrypted|vault_preview|\\.ztvault|/data/user/|content://)",
            RegexOption.IGNORE_CASE
        )
        private val BEARER_OR_KEY_REGEX = Regex(
            "(Bearer\\s+[A-Za-z0-9._-]+|AIza[0-9A-Za-z_-]{20,}|ZT-[A-Z0-9-]+)",
            RegexOption.IGNORE_CASE
        )
    }

    fun buildSafeContext(
        messages: List<Message>,
        currentUserId: String,
        maxMessages: Int = MAX_CONTEXT_MESSAGES
    ): List<SmartReplyContextMessage> {
        val eligible = messages
            .asSequence()
            .filter { it.type == MessageType.TEXT }
            .filter { it.content.isNotBlank() }
            .filter { !SENSITIVE_PATH_REGEX.containsMatchIn(it.content) }
            .sortedBy { it.timestamp }
            .toList()
            .takeLast(maxMessages.coerceIn(1, MAX_CONTEXT_MESSAGES))

        val sanitized = mutableListOf<SmartReplyContextMessage>()
        var remainingBudget = MAX_TOTAL_CONTEXT_CHARS
        // Walk newest -> oldest while applying total character budget, then restore chronological order
        for (msg in eligible.asReversed()) {
            if (remainingBudget <= 0) break
            val cleaned = msg.content
                .replace(BEARER_OR_KEY_REGEX, "[redacted]")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(minOf(MAX_MESSAGE_CHARS, remainingBudget))
            if (cleaned.isBlank()) continue
            remainingBudget -= cleaned.length
            sanitized.add(
                SmartReplyContextMessage(
                    role = if (msg.senderId == currentUserId) "self" else "contact",
                    text = cleaned,
                    timestamp = msg.timestamp
                )
            )
        }
        return sanitized.asReversed()
    }

    suspend fun requestSuggestions(
        conversationId: String,
        peerId: String,
        currentUserId: String,
        recentConversationMessages: List<Message>,
        styleOverride: SmartReplyStyle? = null
    ): Result<SmartReplyResponse> {
        if (isAppDisabledProvider()) {
            return Result.failure(SmartReplyDisabledException("ZeroTrace is currently disabled by the administrator."))
        }
        if (!isFeatureEnabledProvider()) {
            return Result.failure(SmartReplyDisabledException("AI Smart Replies are currently disabled by the administrator."))
        }
        val settings = settingsProvider()
        if (!settings.enabled) {
            return Result.failure(SmartReplyDisabledException("Smart Replies are turned off in Settings."))
        }
        if (!settings.consentGranted) {
            return Result.failure(
                SmartReplyConsentRequiredException("Explicit consent is required before sending recent chat context to Cloud AI.")
            )
        }
        val contextMessages = buildSafeContext(
            messages = recentConversationMessages,
            currentUserId = currentUserId
        )
        if (contextMessages.isEmpty()) {
            return Result.failure(
                IllegalStateException("No recent text messages available to suggest replies for.")
            )
        }
        val request = SmartReplyRequest(
            conversationId = conversationId,
            peerId = peerId,
            style = styleOverride ?: settings.preferredStyle,
            recentMessages = contextMessages,
            maxSuggestions = 3
        )
        return provider.generateReplies(request)
    }
}
