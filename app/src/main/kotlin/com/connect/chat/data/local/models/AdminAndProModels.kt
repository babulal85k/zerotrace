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
data class SystemConfig(
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "ZeroTrace is undergoing scheduled maintenance. Please check back shortly.",
    val announcementText: String = "",
    val announcementLevel: AnnouncementLevel = AnnouncementLevel.INFO,
    val requireProForApp: Boolean = false,
    val subscriptionsMenuEnabled: Boolean = true,
    val updatedAt: Long = 0L,
    val updatedBy: String = ""
)

@Serializable
data class UserMetadataStats(
    val messagesSentCount: Long = 0L,
    val callsStartedCount: Long = 0L,
    val statusesPostedCount: Long = 0L,
    val reportsSubmittedCount: Long = 0L,
    val lastActiveAt: Long = 0L
)
