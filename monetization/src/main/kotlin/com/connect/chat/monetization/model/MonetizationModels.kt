package com.connect.chat.monetization.model

enum class SubscriptionTier(
    val rank: Int,
    val displayName: String,
    val badge: String,
    val productId: String
) {
    FREE(0, "Free", "FREE", ""),
    PLUS(1, "Plus", "PLUS", "zerotrace_plus"),
    PRO(2, "Pro", "PRO", "zerotrace_pro"),
    BUSINESS(3, "Business", "BUSINESS", "zerotrace_business"),
    ENTERPRISE(4, "Enterprise", "ENTERPRISE", "");

    companion object {
        fun fromString(raw: String?): SubscriptionTier {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FREE
        }

        fun fromProductId(productId: String?): SubscriptionTier {
            return entries.firstOrNull { it.productId.isNotBlank() && it.productId == productId } ?: FREE
        }
    }
}

enum class BillingCycle(val basePlanId: String, val label: String) {
    MONTHLY("monthly", "Monthly"),
    YEARLY("yearly", "Yearly");

    companion object {
        fun fromBasePlanId(raw: String?): BillingCycle {
            return if (raw?.contains("year", ignoreCase = true) == true) YEARLY else MONTHLY
        }
    }
}

enum class SubscriptionLifecycleStatus(val label: String, val isEntitled: Boolean) {
    FREE("Free Tier", false),
    ACTIVE("Active", true),
    GRACE_PERIOD("Grace Period", true),
    ON_HOLD("On Hold", false),
    PAUSED("Paused", false),
    CANCELED_ACTIVE("Canceled (Active Until Expiry)", true),
    EXPIRED("Expired", false),
    REVOKED("Revoked", false),
    PENDING("Pending Payment", false);

    companion object {
        fun fromString(raw: String?): SubscriptionLifecycleStatus {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FREE
        }
    }
}

enum class EntitlementSource(val label: String) {
    NONE("Free"),
    PLAY_BILLING("Google Play"),
    PROMOTIONAL_GRANT("Promotional Grant"),
    BUSINESS_SEAT("Business Team Seat");

    companion object {
        fun fromString(raw: String?): EntitlementSource {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NONE
        }
    }
}

enum class MonetizationFeature(
    val key: String,
    val label: String,
    val minimumTier: SubscriptionTier
) {
    // FREE
    BASIC_MESSAGING("basicMessaging", "Basic Messaging", SubscriptionTier.FREE),
    VOICE_CALLS("voiceCalls", "Voice Calls", SubscriptionTier.FREE),
    VIDEO_CALLS("videoCalls", "Video Calls", SubscriptionTier.FREE),
    BASIC_VAULT("basicVault", "Basic Encrypted Vault", SubscriptionTier.FREE),
    ESSENTIAL_PRIVACY("essentialPrivacy", "Essential Privacy Controls", SubscriptionTier.FREE),
    INVITE_FRIENDS("inviteFriends", "Invite Friends", SubscriptionTier.FREE),
    BASIC_PROFILE("basicProfile", "Basic Profile & Status", SubscriptionTier.FREE),

    // PLUS
    AD_FREE("adFree", "Ad-Free Experience", SubscriptionTier.PLUS),
    PREMIUM_THEMES("premiumThemes", "Premium Themes", SubscriptionTier.PLUS),
    ADVANCED_CUSTOMIZATION("advancedCustomization", "Advanced Customization", SubscriptionTier.PLUS),
    ENCRYPTED_BACKUP("encryptedBackup", "Optional Encrypted Backup", SubscriptionTier.PLUS),
    ADDITIONAL_DEVICES("additionalDevices", "Additional Device Allowance", SubscriptionTier.PLUS),
    ADVANCED_FILE_MANAGEMENT("advancedFileManagement", "Advanced File Management", SubscriptionTier.PLUS),
    DISAPPEARING_TIMERS("disappearingTimers", "Disappearing Message Timers", SubscriptionTier.PLUS),
    LIVE_TEXT("liveText", "Real-Time Live Text", SubscriptionTier.PLUS),

    // PRO
    HIGHER_STORAGE("higherStorage", "Higher Storage Quota", SubscriptionTier.PRO),
    ADVANCED_BACKUP("advancedBackup", "Advanced Encrypted Backup", SubscriptionTier.PRO),
    PREMIUM_PROFILE("premiumProfile", "Premium Profile Options", SubscriptionTier.PRO),
    PRIORITY_SUPPORT("prioritySupport", "Priority Support", SubscriptionTier.PRO),
    HD_VIDEO_CALLS("hdVideoCalls", "HD Video Calls", SubscriptionTier.PRO),

    // BUSINESS
    BUSINESS_PROFILE("businessProfile", "Business Profile", SubscriptionTier.BUSINESS),
    TEAM_INBOX("teamInbox", "Team Inbox", SubscriptionTier.BUSINESS),
    AUTOMATED_REPLIES("automatedReplies", "Automated Replies", SubscriptionTier.BUSINESS),
    CUSTOMER_MANAGEMENT("customerManagement", "Customer Management", SubscriptionTier.BUSINESS),
    BUSINESS_ANALYTICS("businessAnalytics", "Business Analytics", SubscriptionTier.BUSINESS),
    STAFF_MANAGEMENT("staffManagement", "Staff Management", SubscriptionTier.BUSINESS),

    // ENTERPRISE (Future-ready)
    ENTERPRISE_CONTROLS("enterpriseControls", "Enterprise Controls", SubscriptionTier.ENTERPRISE),
    SSO_READY("ssoReady", "Enterprise SSO Ready", SubscriptionTier.ENTERPRISE),
    CUSTOM_RETENTION_POLICIES("customRetentionPolicies", "Custom Retention Policies", SubscriptionTier.ENTERPRISE)
}

data class VerifiedEntitlements(
    val uid: String = "",
    val tier: SubscriptionTier = SubscriptionTier.FREE,
    val status: SubscriptionLifecycleStatus = SubscriptionLifecycleStatus.FREE,
    val source: EntitlementSource = EntitlementSource.NONE,
    val productId: String = "",
    val basePlanId: String = "",
    val billingCycle: BillingCycle? = null,
    val expiresAt: Long = 0L,
    val adFree: Boolean = false,
    val maxDevices: Int = 1,
    val storageQuotaMb: Long = 512L,
    val businessId: String = "",
    val businessRole: String = "",
    val activePromoGrantId: String = "",
    val featureFlags: Map<String, Boolean> = defaultFreeFeatures(),
    val verifiedByServer: Boolean = false,
    val computedAt: Long = 0L,
    val schemaVersion: Int = 1
) {
    fun hasFeature(
        feature: MonetizationFeature,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val explicit = featureFlags[feature.key]
        if (explicit != null) return explicit && (feature.minimumTier == SubscriptionTier.FREE || isPaidEntitled(nowMillis))
        if (feature.minimumTier == SubscriptionTier.FREE) return true
        return tier.rank >= feature.minimumTier.rank && isPaidEntitled(nowMillis)
    }

    fun isPaidEntitled(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (tier == SubscriptionTier.FREE) return false
        if (!status.isEntitled) return false
        if (expiresAt > 0L && expiresAt <= nowMillis) return false
        return true
    }

    fun isAdFree(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return adFree && isPaidEntitled(nowMillis)
    }

    fun isBusinessActive(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return tier.rank >= SubscriptionTier.BUSINESS.rank && isPaidEntitled(nowMillis)
    }

    companion object {
        fun defaultFreeFeatures(): Map<String, Boolean> = mapOf(
            MonetizationFeature.BASIC_MESSAGING.key to true,
            MonetizationFeature.VOICE_CALLS.key to true,
            MonetizationFeature.VIDEO_CALLS.key to true,
            MonetizationFeature.BASIC_VAULT.key to true,
            MonetizationFeature.ESSENTIAL_PRIVACY.key to true,
            MonetizationFeature.INVITE_FRIENDS.key to true,
            MonetizationFeature.BASIC_PROFILE.key to true
        )
    }
}

data class SubscriptionRecord(
    val uid: String = "",
    val tier: SubscriptionTier = SubscriptionTier.FREE,
    val subscribedTier: SubscriptionTier = SubscriptionTier.FREE,
    val status: SubscriptionLifecycleStatus = SubscriptionLifecycleStatus.FREE,
    val source: EntitlementSource = EntitlementSource.NONE,
    val productId: String = "",
    val basePlanId: String = "",
    val billingCycle: BillingCycle? = null,
    val autoRenewEnabled: Boolean = false,
    val expiresAt: Long = 0L,
    val latestOrderId: String = "",
    val isTestPurchase: Boolean = false,
    val updatedAt: Long = 0L
)

data class PlanCatalogEntry(
    val planId: String,
    val tier: SubscriptionTier,
    val productId: String,
    val displayName: String,
    val tagline: String,
    val sortOrder: Int,
    val active: Boolean,
    val isEnterpriseReady: Boolean,
    val basePlans: List<String>,
    val maxDevices: Int,
    val storageQuotaMb: Long,
    val seatLimit: Int,
    val adFree: Boolean,
    val features: List<String>
)

data class PlayOfferUiOption(
    val tier: SubscriptionTier,
    val productId: String,
    val basePlanId: String,
    val billingCycle: BillingCycle,
    val offerId: String?,
    val offerToken: String?,
    val formattedPrice: String?,
    val billingPeriodIso: String,
    val isIntroductoryOffer: Boolean,
    val priceAmountMicros: Long,
    val priceCurrencyCode: String
)

enum class AdSurface(val placementKey: String, val isAllowed: Boolean) {
    DISCOVER_PEOPLE("discoverPeople", true),
    BUSINESS_DISCOVERY("businessDiscovery", true),

    // Strictly prohibited surfaces — architecturally blocked at SDK boundary
    PRIVATE_CHATS("privateChats", false),
    VAULT("vault", false),
    CALLS("calls", false),
    SECURITY_DIALOGS("securityDialogs", false),
    NOTIFICATION_PREVIEWS("notificationPreviews", false)
}

enum class UmpConsentStatus {
    UNKNOWN,
    REQUIRED,
    NOT_REQUIRED,
    OBTAINED
}

data class AdConfiguration(
    val enabled: Boolean = false,
    val discoverPeopleEnabled: Boolean = true,
    val businessDiscoveryEnabled: Boolean = true,
    val frequencyCapPerHour: Int = 6,
    val minIntervalSeconds: Int = 45,
    val nonPersonalizedFallback: Boolean = true,
    val requireUmpConsent: Boolean = true,
    val updatedAt: Long = 0L
)

data class AdConsentPreferences(
    val uid: String = "",
    val personalizedAdsConsent: Boolean = false,
    val umpConsentStatus: UmpConsentStatus = UmpConsentStatus.UNKNOWN,
    val canRequestAds: Boolean = false,
    val nonPersonalizedOnly: Boolean = true,
    val privacyOptionsAvailable: Boolean = false,
    val updatedAt: Long = 0L
)

data class AdEligibilityResult(
    val eligible: Boolean,
    val reason: String,
    val nonPersonalizedOnly: Boolean
)

enum class BusinessRole(val label: String) {
    OWNER("Owner"),
    ADMIN("Admin"),
    AGENT("Agent"),
    ANALYST("Analyst");

    companion object {
        fun fromString(raw: String?): BusinessRole {
            return entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: AGENT
        }
    }
}

data class BusinessMember(
    val uid: String,
    val businessId: String,
    val role: BusinessRole,
    val status: String,
    val permissions: List<String> = emptyList(),
    val joinedAt: Long = 0L,
    val displayName: String = "",
    val publicHandle: String = ""
)

data class BusinessAccount(
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val category: String = "General",
    val description: String = "",
    val supportEmail: String = "",
    val isPublic: Boolean = true,
    val tier: SubscriptionTier = SubscriptionTier.BUSINESS,
    val status: SubscriptionLifecycleStatus = SubscriptionLifecycleStatus.FREE,
    val expiresAt: Long = 0L,
    val seatLimit: Int = 10,
    val autoReplyEnabled: Boolean = false,
    val autoReplyMessage: String = "",
    val customerCount: Int = 0,
    val inboundConversations: Int = 0,
    val autoRepliesSent: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class PublicBusinessListing(
    val businessId: String,
    val name: String,
    val category: String,
    val description: String,
    val verified: Boolean,
    val autoReplyEnabled: Boolean
)
