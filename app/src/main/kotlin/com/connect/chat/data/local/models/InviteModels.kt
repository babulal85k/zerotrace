package com.connect.chat.data.local.models

import kotlinx.serialization.Serializable

@Serializable
enum class InviteMethod(val label: String) {
    LINK("Share Link"),
    QR("QR Code"),
    REFERRAL_CODE("Referral Code"),
    CONTACT_SMS("Contact SMS"),
    CONTACT_SHARE("Contact Share")
}

@Serializable
enum class InviteStatus(val label: String) {
    ACTIVE("Active"),
    USED("Used"),
    EXPIRED("Expired"),
    REVOKED("Revoked")
}

@Serializable
enum class InviteExpiryOption(val label: String, val durationMs: Long) {
    HOURS_24("24 Hours", 24L * 60L * 60L * 1000L),
    DAYS_7("7 Days", 7L * 24L * 60L * 60L * 1000L),
    DAYS_30("30 Days", 30L * 24L * 60L * 60L * 1000L)
}

@Serializable
enum class InviteErrorCode {
    INVALID_TOKEN,
    EXPIRED,
    REVOKED,
    USAGE_LIMIT_REACHED,
    SELF_INVITE,
    ALREADY_ACCEPTED,
    DUPLICATE_INVITE,
    BLOCKED,
    RATE_LIMITED,
    UNAUTHENTICATED,
    FEATURE_DISABLED,
    NETWORK_ERROR
}

@Serializable
data class InvitationRecord(
    val id: String,
    val token: String,
    val tokenHash: String,
    val referralCode: String,
    val referralCodeHash: String,
    val inviteUrl: String,
    val inviterUid: String,
    val inviterName: String,
    val inviterAvatarSeed: String,
    val method: InviteMethod = InviteMethod.LINK,
    val recipientHint: String = "",
    val recipientKeyHash: String = "",
    val maxUses: Int = 5,
    val usedCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = createdAt + InviteExpiryOption.DAYS_7.durationMs,
    val revokedAt: Long? = null,
    val lastUsedAt: Long? = null,
    val status: InviteStatus = InviteStatus.ACTIVE
) {
    fun effectiveStatus(now: Long = System.currentTimeMillis()): InviteStatus {
        return when {
            status == InviteStatus.REVOKED || (revokedAt != null && revokedAt > 0L) -> InviteStatus.REVOKED
            expiresAt <= now -> InviteStatus.EXPIRED
            usedCount >= maxUses -> InviteStatus.USED
            else -> InviteStatus.ACTIVE
        }
    }

    fun remainingUses(): Int = (maxUses - usedCount).coerceAtLeast(0)
}

@Serializable
data class InviteRedemptionEvent(
    val id: String,
    val inviteId: String,
    val accepterUid: String,
    val accepterName: String,
    val acceptedAt: Long = System.currentTimeMillis()
)

@Serializable
data class InvitationPreview(
    val inviteId: String,
    val token: String = "",
    val referralCode: String = "",
    val inviterUid: String,
    val inviterName: String,
    val inviterUsername: String = "",
    val inviterAvatarSeed: String = inviterUid,
    val inviterAvatarPhotoBase64: String? = null,
    val status: InviteStatus = InviteStatus.ACTIVE,
    val expiresAt: Long = 0L,
    val remainingUses: Int = 1,
    val maxUses: Int = 1,
    val alreadyConnected: Boolean = false,
    val alreadyAcceptedByMe: Boolean = false,
    val isSelfInvite: Boolean = false
)

sealed interface InvitePreviewResult {
    data class Ready(val preview: InvitationPreview) : InvitePreviewResult
    data class Error(val code: InviteErrorCode, val message: String) : InvitePreviewResult
}

sealed interface InviteAcceptResult {
    data class Connected(
        val inviteId: String,
        val contact: Contact,
        val inviterPhotoPath: String? = null
    ) : InviteAcceptResult

    data class Error(val code: InviteErrorCode, val message: String) : InviteAcceptResult
}

data class InviteCreationOutcome(
    val record: InvitationRecord,
    val reusedDuplicate: Boolean = false
)
