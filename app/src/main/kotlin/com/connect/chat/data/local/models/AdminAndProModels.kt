package com.connect.chat.data.local.models

import kotlinx.serialization.Serializable

@Serializable
enum class SubscriptionPlan(val label: String, val badge: String) {
    FREE("Free Tier", "FREE"),
    PRO_MONTHLY("Pro Monthly Pack", "PRO MONTHLY"),
    PRO_YEARLY("Pro Yearly Pack", "PRO YEARLY")
}

@Serializable
enum class SubscriptionStatus(val label: String) {
    ACTIVE("Active"),
    EXPIRED("Expired"),
    REVOKED("Revoked")
}

@Serializable
enum class SubscriptionSource(val label: String) {
    NONE("None"),
    PLAY_BILLING("Google Play"),
    ADMIN_GRANT("Super Admin")
}

@Serializable
data class UserSubscription(
    val uid: String = "",
    val plan: SubscriptionPlan = SubscriptionPlan.FREE,
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    val source: SubscriptionSource = SubscriptionSource.NONE,
    val productId: String = "",
    val expiresAt: Long = 0L,
    val updatedAt: Long = 0L,
    val updatedBy: String = "",
    val note: String = ""
) {
    fun isProActive(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (plan == SubscriptionPlan.FREE) return false
        if (status != SubscriptionStatus.ACTIVE) return false
        if (expiresAt > 0L && expiresAt < nowMillis) return false
        return true
    }
}

@Serializable
data class UserModerationState(
    val uid: String = "",
    val isSuspended: Boolean = false,
    val canSendMessages: Boolean = true,
    val canMakeCalls: Boolean = true,
    val canPostStatus: Boolean = true,
    val forceDisconnectAt: Long = 0L,
    val reason: String = "",
    val updatedAt: Long = 0L,
    val updatedBy: String = ""
)

@Serializable
enum class ReportStatus(val label: String) {
    OPEN("Open"),
    UNDER_REVIEW("Under Review"),
    RESOLVED("Resolved"),
    DISMISSED("Dismissed")
}

@Serializable
data class AbuseReport(
    val id: String = "",
    val reporterUid: String = "",
    val reporterName: String = "",
    val reportedUid: String = "",
    val reportedName: String = "",
    val reason: String = "",
    val details: String = "",
    val messageId: String = "",
    val messagePreview: String = "",
    val status: ReportStatus = ReportStatus.OPEN,
    val adminNotes: String = "",
    val createdAt: Long = 0L,
    val resolvedAt: Long = 0L,
    val resolvedBy: String = ""
)

@Serializable
enum class AnnouncementLevel(val label: String) {
    INFO("Info"),
    WARNING("Warning"),
    CRITICAL("Critical")
}

@Serializable
enum class SystemFeatureCategory(val label: String) {
    CORE_MESSAGING("Core Messaging"),
    MEDIA_AND_CALLS("Media, Voice & Calls"),
    AI_AND_PRIVACY("AI & Privacy"),
    SOCIAL_AND_MONETIZATION("Discovery, Invites & Business")
}

@Serializable
enum class SystemFeature(
    val key: String,
    val title: String,
    val description: String,
    val category: SystemFeatureCategory
) {
    MESSAGING(
        key = "messagingEnabled",
        title = "Chat Messaging",
        description = "Send and relay encrypted messages in chats",
        category = SystemFeatureCategory.CORE_MESSAGING
    ),
    LIVE_TYPING(
        key = "liveTypingEnabled",
        title = "Live Send Typing",
        description = "Stream real-time typing drafts before sending",
        category = SystemFeatureCategory.CORE_MESSAGING
    ),
    MESSAGE_EDITING(
        key = "messageEditingEnabled",
        title = "Message Editing",
        description = "Edit previously sent messages in place",
        category = SystemFeatureCategory.CORE_MESSAGING
    ),
    REACTIONS(
        key = "reactionsEnabled",
        title = "Emoji Reactions",
        description = "React to messages with quick or full emojis",
        category = SystemFeatureCategory.CORE_MESSAGING
    ),
    MESSAGE_FORWARDING(
        key = "messageForwardingEnabled",
        title = "Forward & Share",
        description = "Forward messages in-app or share externally",
        category = SystemFeatureCategory.CORE_MESSAGING
    ),
    MEDIA_SHARING(
        key = "mediaSharingEnabled",
        title = "Media & File Attachments",
        description = "Send photos, videos, documents, and audio files",
        category = SystemFeatureCategory.MEDIA_AND_CALLS
    ),
    VOICE_MESSAGES(
        key = "voiceMessagesEnabled",
        title = "Voice Messages",
        description = "Record and send voice notes in chat",
        category = SystemFeatureCategory.MEDIA_AND_CALLS
    ),
    CALLS(
        key = "callsEnabled",
        title = "Voice & Video Calling",
        description = "Initiate and receive encrypted WebRTC calls",
        category = SystemFeatureCategory.MEDIA_AND_CALLS
    ),
    VIDEO_CALLS(
        key = "videoCallsEnabled",
        title = "Video Calling",
        description = "Allow camera video during WebRTC calls",
        category = SystemFeatureCategory.MEDIA_AND_CALLS
    ),
    STATUS_STORIES(
        key = "statusStoriesEnabled",
        title = "Status Stories",
        description = "Publish and view 24-hour status updates",
        category = SystemFeatureCategory.MEDIA_AND_CALLS
    ),
    VAULT(
        key = "vaultEnabled",
        title = "Encrypted Vault",
        description = "Access local encrypted Vault media and notes",
        category = SystemFeatureCategory.AI_AND_PRIVACY
    ),
    SMART_REPLIES(
        key = "smartRepliesEnabled",
        title = "AI Smart Replies",
        description = "Cloud AI reply suggestions powered by Gemini",
        category = SystemFeatureCategory.AI_AND_PRIVACY
    ),
    DISAPPEARING_MESSAGES(
        key = "disappearingMessagesEnabled",
        title = "Disappearing Timers",
        description = "Configure auto-destruct timers on chats",
        category = SystemFeatureCategory.AI_AND_PRIVACY
    ),
    PEOPLE_SEARCH(
        key = "peopleSearchEnabled",
        title = "People Search & Discovery",
        description = "Search users globally and match phonebook contacts",
        category = SystemFeatureCategory.SOCIAL_AND_MONETIZATION
    ),
    INVITES(
        key = "invitesEnabled",
        title = "Invites & Referrals",
        description = "Create, scan, and redeem invite links & QR passes",
        category = SystemFeatureCategory.SOCIAL_AND_MONETIZATION
    ),
    BUSINESS_FEATURES(
        key = "businessFeaturesEnabled",
        title = "Business Accounts",
        description = "Business directory, workspaces & staff invites",
        category = SystemFeatureCategory.SOCIAL_AND_MONETIZATION
    ),
    SUBSCRIPTIONS_MENU(
        key = "subscriptionsMenuEnabled",
        title = "Subscriptions & Upgrades",
        description = "Show subscription plans, billing & upgrade menus",
        category = SystemFeatureCategory.SOCIAL_AND_MONETIZATION
    );

    companion object {
        fun fromKey(key: String): SystemFeature? = entries.firstOrNull { it.key == key }
    }
}

@Serializable
data class SystemConfig(
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = DEFAULT_MAINTENANCE_MESSAGE,
    val announcementText: String = "",
    val announcementLevel: AnnouncementLevel = AnnouncementLevel.INFO,
    val requireProForApp: Boolean = false,
    val subscriptionsMenuEnabled: Boolean = true,
    val messagingEnabled: Boolean = true,
    val mediaSharingEnabled: Boolean = true,
    val voiceMessagesEnabled: Boolean = true,
    val callsEnabled: Boolean = true,
    val videoCallsEnabled: Boolean = true,
    val statusStoriesEnabled: Boolean = true,
    val vaultEnabled: Boolean = true,
    val smartRepliesEnabled: Boolean = true,
    val liveTypingEnabled: Boolean = true,
    val messageEditingEnabled: Boolean = true,
    val reactionsEnabled: Boolean = true,
    val messageForwardingEnabled: Boolean = true,
    val disappearingMessagesEnabled: Boolean = true,
    val invitesEnabled: Boolean = true,
    val peopleSearchEnabled: Boolean = true,
    val businessFeaturesEnabled: Boolean = true,
    val updatedAt: Long = 0L,
    val updatedBy: String = ""
) {
    fun isFeatureEnabled(feature: SystemFeature): Boolean = when (feature) {
        SystemFeature.MESSAGING -> messagingEnabled
        SystemFeature.MEDIA_SHARING -> mediaSharingEnabled
        SystemFeature.VOICE_MESSAGES -> voiceMessagesEnabled
        SystemFeature.CALLS -> callsEnabled
        SystemFeature.VIDEO_CALLS -> callsEnabled && videoCallsEnabled
        SystemFeature.STATUS_STORIES -> statusStoriesEnabled
        SystemFeature.VAULT -> vaultEnabled
        SystemFeature.SMART_REPLIES -> smartRepliesEnabled
        SystemFeature.LIVE_TYPING -> liveTypingEnabled
        SystemFeature.MESSAGE_EDITING -> messageEditingEnabled
        SystemFeature.REACTIONS -> reactionsEnabled
        SystemFeature.MESSAGE_FORWARDING -> messageForwardingEnabled
        SystemFeature.DISAPPEARING_MESSAGES -> disappearingMessagesEnabled
        SystemFeature.INVITES -> invitesEnabled
        SystemFeature.PEOPLE_SEARCH -> peopleSearchEnabled
        SystemFeature.BUSINESS_FEATURES -> businessFeaturesEnabled
        SystemFeature.SUBSCRIPTIONS_MENU -> subscriptionsMenuEnabled
    }

    fun isFeatureToggleOn(feature: SystemFeature): Boolean = when (feature) {
        SystemFeature.MESSAGING -> messagingEnabled
        SystemFeature.MEDIA_SHARING -> mediaSharingEnabled
        SystemFeature.VOICE_MESSAGES -> voiceMessagesEnabled
        SystemFeature.CALLS -> callsEnabled
        SystemFeature.VIDEO_CALLS -> videoCallsEnabled
        SystemFeature.STATUS_STORIES -> statusStoriesEnabled
        SystemFeature.VAULT -> vaultEnabled
        SystemFeature.SMART_REPLIES -> smartRepliesEnabled
        SystemFeature.LIVE_TYPING -> liveTypingEnabled
        SystemFeature.MESSAGE_EDITING -> messageEditingEnabled
        SystemFeature.REACTIONS -> reactionsEnabled
        SystemFeature.MESSAGE_FORWARDING -> messageForwardingEnabled
        SystemFeature.DISAPPEARING_MESSAGES -> disappearingMessagesEnabled
        SystemFeature.INVITES -> invitesEnabled
        SystemFeature.PEOPLE_SEARCH -> peopleSearchEnabled
        SystemFeature.BUSINESS_FEATURES -> businessFeaturesEnabled
        SystemFeature.SUBSCRIPTIONS_MENU -> subscriptionsMenuEnabled
    }

    fun withFeatureEnabled(feature: SystemFeature, enabled: Boolean): SystemConfig = when (feature) {
        SystemFeature.MESSAGING -> copy(messagingEnabled = enabled)
        SystemFeature.MEDIA_SHARING -> copy(mediaSharingEnabled = enabled)
        SystemFeature.VOICE_MESSAGES -> copy(voiceMessagesEnabled = enabled)
        SystemFeature.CALLS -> copy(callsEnabled = enabled)
        SystemFeature.VIDEO_CALLS -> copy(videoCallsEnabled = enabled)
        SystemFeature.STATUS_STORIES -> copy(statusStoriesEnabled = enabled)
        SystemFeature.VAULT -> copy(vaultEnabled = enabled)
        SystemFeature.SMART_REPLIES -> copy(smartRepliesEnabled = enabled)
        SystemFeature.LIVE_TYPING -> copy(liveTypingEnabled = enabled)
        SystemFeature.MESSAGE_EDITING -> copy(messageEditingEnabled = enabled)
        SystemFeature.REACTIONS -> copy(reactionsEnabled = enabled)
        SystemFeature.MESSAGE_FORWARDING -> copy(messageForwardingEnabled = enabled)
        SystemFeature.DISAPPEARING_MESSAGES -> copy(disappearingMessagesEnabled = enabled)
        SystemFeature.INVITES -> copy(invitesEnabled = enabled)
        SystemFeature.PEOPLE_SEARCH -> copy(peopleSearchEnabled = enabled)
        SystemFeature.BUSINESS_FEATURES -> copy(businessFeaturesEnabled = enabled)
        SystemFeature.SUBSCRIPTIONS_MENU -> copy(subscriptionsMenuEnabled = enabled)
    }

    fun withAllFeaturesEnabled(): SystemConfig = copy(
        subscriptionsMenuEnabled = true,
        messagingEnabled = true,
        mediaSharingEnabled = true,
        voiceMessagesEnabled = true,
        callsEnabled = true,
        videoCallsEnabled = true,
        statusStoriesEnabled = true,
        vaultEnabled = true,
        smartRepliesEnabled = true,
        liveTypingEnabled = true,
        messageEditingEnabled = true,
        reactionsEnabled = true,
        messageForwardingEnabled = true,
        disappearingMessagesEnabled = true,
        invitesEnabled = true,
        peopleSearchEnabled = true,
        businessFeaturesEnabled = true
    )

    fun enabledFeatureCount(): Int = SystemFeature.entries.count { isFeatureToggleOn(it) }

    fun totalFeatureCount(): Int = SystemFeature.entries.size

    fun toFeatureFlagsMap(): Map<String, Boolean> =
        SystemFeature.entries.associate { it.key to isFeatureToggleOn(it) }

    fun withGlobalAppDisabled(disable: Boolean, customMessage: String? = null): SystemConfig {
        val nextMessage = when {
            !customMessage.isNullOrBlank() -> customMessage.trim().take(400)
            disable && (maintenanceMessage.isBlank() || maintenanceMessage == DEFAULT_MAINTENANCE_MESSAGE) ->
                DEFAULT_APP_DISABLED_MESSAGE
            !disable && maintenanceMessage == DEFAULT_APP_DISABLED_MESSAGE ->
                DEFAULT_MAINTENANCE_MESSAGE
            else -> maintenanceMessage
        }
        return copy(
            maintenanceMode = disable,
            maintenanceMessage = nextMessage
        )
    }

    companion object {
        const val DEFAULT_MAINTENANCE_MESSAGE =
            "ZeroTrace is undergoing scheduled maintenance. Please check back shortly."
        const val DEFAULT_APP_DISABLED_MESSAGE =
            "ZeroTrace is temporarily disabled by the administrator. Please check back later."
    }
}

@Serializable
data class UserMetadataStats(
    val messagesSentCount: Long = 0L,
    val callsStartedCount: Long = 0L,
    val statusesPostedCount: Long = 0L,
    val reportsSubmittedCount: Long = 0L,
    val lastActiveAt: Long = 0L
)
