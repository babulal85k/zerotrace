package com.connect.chat.data.ai

import kotlinx.serialization.Serializable

@Serializable
enum class SmartReplyStyle(
    val apiValue: String,
    val label: String,
    val description: String
) {
    SHORT_NATURAL(
        apiValue = "SHORT_NATURAL",
        label = "Short and natural",
        description = "Concise, conversational replies"
    ),
    FRIENDLY(
        apiValue = "FRIENDLY",
        label = "Friendly",
        description = "Warm and approachable tone"
    ),
    PROFESSIONAL(
        apiValue = "PROFESSIONAL",
        label = "Professional",
        description = "Polite, clear, and workplace-ready"
    ),
    DETAILED(
        apiValue = "DETAILED",
        label = "Detailed",
        description = "Thoughtful, complete responses"
    )
}

@Serializable
data class SmartReplySettings(
    val enabled: Boolean = false,
    val consentGranted: Boolean = false,
    val consentTimestamp: Long = 0L,
    val preferredStyle: SmartReplyStyle = SmartReplyStyle.SHORT_NATURAL
)

@Serializable
data class SmartReplyContextMessage(
    val role: String, // "self" or "contact"
    val text: String,
    val timestamp: Long
)

@Serializable
data class SmartReplyRequest(
    val conversationId: String,
    val peerId: String,
    val style: SmartReplyStyle,
    val recentMessages: List<SmartReplyContextMessage>,
    val maxSuggestions: Int = 3
)

@Serializable
data class SmartReplyResponse(
    val suggestions: List<String>,
    val model: String = "",
    val provider: String = "",
    val generatedAt: Long = System.currentTimeMillis()
)

interface SmartReplyProvider {
    val providerId: String
    suspend fun generateReplies(request: SmartReplyRequest): Result<SmartReplyResponse>
}
