package com.connect.chat.ui.admin

import com.connect.chat.data.firebase.AdminActivityEvent
import com.connect.chat.data.firebase.AdminRegisteredUser
import com.connect.chat.data.firebase.FirebaseRelayManager
import com.connect.chat.data.local.models.AbuseReport
import com.connect.chat.data.local.models.AnnouncementLevel
import com.connect.chat.data.local.models.ReportStatus
import com.connect.chat.data.local.models.SubscriptionPlan
import com.connect.chat.data.local.models.SubscriptionSource
import com.connect.chat.data.local.models.SubscriptionStatus
import com.connect.chat.data.local.models.SystemConfig
import com.connect.chat.data.local.models.UserMetadataStats
import com.connect.chat.data.local.models.UserModerationState
import com.connect.chat.data.local.models.UserSubscription
import com.connect.chat.monetization.BackendHttpException
import com.connect.chat.monetization.MonetizationBackendClient
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

data class AdminRevenueKpis(
    val totalUsers: Int = 0,
    val freeUsers: Int = 0,
    val plusSubscribers: Int = 0,
    val proSubscribers: Int = 0,
    val businessSubscribers: Int = 0,
    val enterpriseSubscribers: Int = 0,
    val activeBusinesses: Int = 0,
    val activePromoGrants: Int = 0,
    val estimatedMrrInr: Double = 0.0,
    val estimatedArrInr: Double = 0.0,
    val dailyRevenueInr: Double = 0.0,
    val adRevenueTodayInr: Double = 0.0,
    val adRevenueRangeInr: Double = 0.0,
    val estimatedRangeGrossInr: Double = 0.0,
    val rangeRefundsInr: Double = 0.0,
    val settlementConfirmedPayoutInr: Double = 0.0,
    val settlementStatusNote: String = "",
    val updatedAt: Long = 0L
)

data class AdminRevenuePoint(
    val label: String = "",
    val estimatedGrossInr: Double = 0.0,
    val refundsInr: Double = 0.0,
    val adRevenueInr: Double = 0.0,
    val paidTransactions: Int = 0
)

data class AdminAdConfig(
    val enabled: Boolean = false,
    val discoverPeople: Boolean = true,
    val businessDiscovery: Boolean = true,
    val frequencyCapPerHour: Int = 6,
    val minIntervalSeconds: Int = 45,
    val nonPersonalizedFallback: Boolean = true,
    val requireUmpConsent: Boolean = true,
    val blockedSurfaces: List<String> = listOf(
        "privateChats",
        "vault",
        "calls",
        "securityDialogs",
        "notificationPreviews"
    ),
    val updatedAt: Long = 0L
)

data class AdminPlatformUser(
    val uid: String = "",
    val name: String = "ZeroTrace User",
    val username: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val connectId: String = "",
    val statusMessage: String = "",
    val avatarSeed: String = "",
    val isOnline: Boolean = false,
    val lastSeen: Long = 0L,
    val tier: String = "FREE",
    val status: String = "FREE",
    val source: String = "NONE",
    val adFree: Boolean = false,
    val expiresAt: Long = 0L,
    val businessId: String = "",
    val businessRole: String = "",
    val isSuspended: Boolean = false,
    val canSendMessages: Boolean = true,
    val canMakeCalls: Boolean = true,
    val canPostStatus: Boolean = true,
    val forceDisconnectAt: Long = 0L,
    val moderationReason: String = "",
    val messagesSentCount: Long = 0L,
    val callsStartedCount: Long = 0L,
    val statusesPostedCount: Long = 0L,
    val reportsSubmittedCount: Long = 0L,
    val lastActiveAt: Long = 0L
) {
    val isPaidActive: Boolean
        get() = tier != "FREE" && status in setOf("ACTIVE", "GRACE_PERIOD", "CANCELED_ACTIVE")

    val isRestricted: Boolean
        get() = !canSendMessages || !canMakeCalls || !canPostStatus
}

data class AdminInviteSummary(
    val total: Int = 0,
    val active: Int = 0,
    val used: Int = 0,
    val expired: Int = 0,
    val revoked: Int = 0,
    val totalRedemptions: Int = 0
)

data class AdminInviteItem(
    val tokenHash: String = "",
    val inviteId: String = "",
    val inviterUid: String = "",
    val inviterName: String = "",
    val inviterUsername: String = "",
    val method: String = "LINK",
    val maxUses: Int = 1,
    val usedCount: Int = 0,
    val createdAt: Long = 0L,
    val expiresAt: Long = 0L,
    val revokedAt: Long = 0L,
    val status: String = "ACTIVE"
)

data class AdminBusinessItem(
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val category: String = "General",
    val description: String = "",
    val supportEmail: String = "",
    val isPublic: Boolean = true,
    val tier: String = "BUSINESS",
    val status: String = "ACTIVE",
    val expiresAt: Long = 0L,
    val seatLimit: Int = 10,
    val autoReplyEnabled: Boolean = false,
    val updatedAt: Long = 0L
)

data class AdminPromoItem(
    val grantId: String = "",
    val targetUid: String = "",
    val tier: String = "PRO",
    val durationDays: Int = 30,
    val expiresAt: Long = 0L,
    val reason: String = "",
    val status: String = "ACTIVE",
    val grantedByUid: String = "",
    val createdAt: Long = 0L
)

data class AdminPlayPurchaseItem(
    val tokenHash: String = "",
    val uid: String = "",
    val productId: String = "",
    val tier: String = "FREE",
    val basePlanId: String = "",
    val billingCycle: String = "",
    val status: String = "ACTIVE",
    val latestOrderId: String = "",
    val autoRenewEnabled: Boolean = false,
    val isTestPurchase: Boolean = false,
    val expiryTimeMillis: Long = 0L,
    val estimatedGrossInr: Double = 0.0,
    val updatedAt: Long = 0L
)

data class AdminPaymentEventItem(
    val eventId: String = "",
    val uid: String = "",
    val productId: String = "",
    val tier: String = "",
    val source: String = "",
    val eventType: String = "",
    val status: String = "",
    val estimatedGrossInr: Double = 0.0,
    val refundInr: Double = 0.0,
    val isTestPurchase: Boolean = false,
    val createdAt: Long = 0L
)

data class AdminServerAuditItem(
    val logId: String = "",
    val actorUid: String = "",
    val actorRole: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val detailsSummary: String = "",
    val createdAt: Long = 0L
)

data class AdminPlatformControlData(
    val systemConfig: SystemConfig? = null,
    val users: List<AdminPlatformUser> = emptyList(),
    val reports: List<AbuseReport> = emptyList(),
    val invites: List<AdminInviteItem> = emptyList(),
    val inviteSummary: AdminInviteSummary = AdminInviteSummary(),
    val activity: List<AdminActivityEvent> = emptyList()
)

data class SuperAdminBackendSnapshot(
    val kpis: AdminRevenueKpis = AdminRevenueKpis(),
    val dailySeries: List<AdminRevenuePoint> = emptyList(),
    val monthlySeries: List<AdminRevenuePoint> = emptyList(),
    val adConfig: AdminAdConfig = AdminAdConfig(),
    val platformControl: AdminPlatformControlData = AdminPlatformControlData(),
    val subscriptions: List<AdminPlayPurchaseItem> = emptyList(),
    val businesses: List<AdminBusinessItem> = emptyList(),
    val promotions: List<AdminPromoItem> = emptyList(),
    val events: List<AdminPaymentEventItem> = emptyList(),
    val refunds: List<AdminPaymentEventItem> = emptyList(),
    val auditLogs: List<AdminServerAuditItem> = emptyList(),
    val syncedAt: Long = 0L,
    val cloudFunctionsAvailable: Boolean = true
)

fun Throwable?.isNotFound404(): Boolean {
    if (this == null) return false
    if (this is BackendHttpException && statusCode == 404) return true
    val msg = message.orEmpty()
    return msg.contains("Backend error (404)", ignoreCase = true) ||
        msg.contains("HTTP 404", ignoreCase = true)
}

object AdminJsonParsers {

    fun jsonToMap(obj: JSONObject): Map<String, Any?> {
        val out = linkedMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            out[key] = jsonValue(obj.opt(key))
        }
        return out
    }

    fun jsonToList(arr: JSONArray): List<Any?> {
        val out = ArrayList<Any?>(arr.length())
        for (i in 0 until arr.length()) {
            out.add(jsonValue(arr.opt(i)))
        }
        return out
    }

    private fun jsonValue(raw: Any?): Any? = when (raw) {
        null, JSONObject.NULL -> null
        is JSONObject -> jsonToMap(raw)
        is JSONArray -> jsonToList(raw)
        else -> raw
    }

    @Suppress("UNCHECKED_CAST")
    private fun asMap(v: Any?): Map<String, Any?> = (v as? Map<String, Any?>) ?: emptyMap()

    private fun asMapList(v: Any?): List<Map<String, Any?>> =
        (v as? List<*>)?.mapNotNull { @Suppress("UNCHECKED_CAST") (it as? Map<String, Any?>) } ?: emptyList()

    private fun asStringList(v: Any?): List<String> =
        (v as? List<*>)?.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) } ?: emptyList()

    private fun str(map: Map<String, Any?>, key: String, default: String = ""): String =
        map[key]?.toString() ?: default

    private fun bool(map: Map<String, Any?>, key: String, default: Boolean = false): Boolean =
        when (val v = map[key]) {
            is Boolean -> v
            is String -> v.equals("true", ignoreCase = true)
            is Number -> v.toInt() != 0
            else -> default
        }

    private fun intVal(map: Map<String, Any?>, key: String, default: Int = 0): Int =
        (map[key] as? Number)?.toInt() ?: map[key]?.toString()?.toIntOrNull() ?: default

    private fun longVal(map: Map<String, Any?>, key: String, default: Long = 0L): Long =
        (map[key] as? Number)?.toLong() ?: map[key]?.toString()?.toLongOrNull() ?: default

    private fun doubleVal(map: Map<String, Any?>, key: String, default: Double = 0.0): Double =
        (map[key] as? Number)?.toDouble() ?: map[key]?.toString()?.toDoubleOrNull() ?: default

    fun parseRevenueDashboardMap(
        root: Map<String, Any?>
    ): Triple<AdminRevenueKpis, Pair<List<AdminRevenuePoint>, List<AdminRevenuePoint>>, AdminAdConfig> {
        val k = asMap(root["kpis"])
        val kpis = AdminRevenueKpis(
            totalUsers = intVal(k, "totalUsers"),
            freeUsers = intVal(k, "freeUsers"),
            plusSubscribers = intVal(k, "plusSubscribers"),
            proSubscribers = intVal(k, "proSubscribers"),
            businessSubscribers = intVal(k, "businessSubscribers"),
            enterpriseSubscribers = intVal(k, "enterpriseSubscribers"),
            activeBusinesses = intVal(k, "activeBusinesses"),
            activePromoGrants = intVal(k, "activePromoGrants"),
            estimatedMrrInr = doubleVal(k, "estimatedMrrInr"),
            estimatedArrInr = doubleVal(k, "estimatedArrInr"),
            dailyRevenueInr = doubleVal(k, "dailyRevenueInr"),
            adRevenueTodayInr = doubleVal(k, "adRevenueTodayInr"),
            adRevenueRangeInr = doubleVal(k, "adRevenueRangeInr"),
            estimatedRangeGrossInr = doubleVal(k, "estimatedRangeGrossInr"),
            rangeRefundsInr = doubleVal(k, "rangeRefundsInr"),
            settlementConfirmedPayoutInr = doubleVal(k, "settlementConfirmedPayoutInr"),
            settlementStatusNote = str(k, "settlementStatusNote"),
            updatedAt = longVal(k, "updatedAt")
        )

        val daily = asMapList(root["dailySeries"]).map { d ->
            AdminRevenuePoint(
                label = str(d, "dayKey"),
                estimatedGrossInr = doubleVal(d, "estimatedGrossInr"),
                refundsInr = doubleVal(d, "refundsInr"),
                adRevenueInr = doubleVal(d, "adRevenueInr"),
                paidTransactions = intVal(d, "paidTransactions")
            )
        }
        val monthly = asMapList(root["monthlySeries"]).map { m ->
            AdminRevenuePoint(
                label = str(m, "monthKey"),
                estimatedGrossInr = doubleVal(m, "estimatedGrossInr"),
                refundsInr = doubleVal(m, "refundsInr"),
                adRevenueInr = doubleVal(m, "adRevenueInr"),
                paidTransactions = intVal(m, "paidTransactions")
            )
        }
        val adConfig = parseAdConfigMap(asMap(root["adConfiguration"]))
        return Triple(kpis, daily to monthly, adConfig)
    }

    fun parseAdConfigMap(a: Map<String, Any?>): AdminAdConfig {
        val placements = asMap(a["placements"])
        val blocked = asStringList(a["blockedSurfaces"]).ifEmpty {
            listOf("privateChats", "vault", "calls", "securityDialogs", "notificationPreviews")
        }
        return AdminAdConfig(
            enabled = bool(a, "enabled", false),
            discoverPeople = bool(placements, "discoverPeople", true),
            businessDiscovery = bool(placements, "businessDiscovery", true),
            frequencyCapPerHour = intVal(a, "frequencyCapPerHour", 6).coerceIn(1, 30),
            minIntervalSeconds = intVal(a, "minIntervalSeconds", 45).coerceIn(10, 3600),
            nonPersonalizedFallback = bool(a, "nonPersonalizedFallback", true),
            requireUmpConsent = bool(a, "requireUmpConsent", true),
            blockedSurfaces = blocked,
            updatedAt = longVal(a, "updatedAt")
        )
    }

    fun parsePlatformControlMap(root: Map<String, Any?>): AdminPlatformControlData {
        val sc = asMap(root["systemConfig"])
        val sysConfig = if (sc.isEmpty()) null else SystemConfig(
            maintenanceMode = bool(sc, "maintenanceMode"),
            maintenanceMessage = str(
                sc,
                "maintenanceMessage",
                "ZeroTrace is undergoing scheduled maintenance. Please check back shortly."
            ),
            announcementText = str(sc, "announcementText"),
            announcementLevel = runCatching {
                AnnouncementLevel.valueOf(str(sc, "announcementLevel", "INFO"))
            }.getOrDefault(AnnouncementLevel.INFO),
            requireProForApp = bool(sc, "requireProForApp"),
            subscriptionsMenuEnabled = bool(sc, "subscriptionsMenuEnabled", true),
            messagingEnabled = bool(sc, "messagingEnabled", true),
            mediaSharingEnabled = bool(sc, "mediaSharingEnabled", true),
            voiceMessagesEnabled = bool(sc, "voiceMessagesEnabled", true),
            callsEnabled = bool(sc, "callsEnabled", true),
            videoCallsEnabled = bool(sc, "videoCallsEnabled", true),
            statusStoriesEnabled = bool(sc, "statusStoriesEnabled", true),
            vaultEnabled = bool(sc, "vaultEnabled", true),
            smartRepliesEnabled = bool(sc, "smartRepliesEnabled", true),
            liveTypingEnabled = bool(sc, "liveTypingEnabled", true),
            messageEditingEnabled = bool(sc, "messageEditingEnabled", true),
            reactionsEnabled = bool(sc, "reactionsEnabled", true),
            messageForwardingEnabled = bool(sc, "messageForwardingEnabled", true),
            disappearingMessagesEnabled = bool(sc, "disappearingMessagesEnabled", true),
            invitesEnabled = bool(sc, "invitesEnabled", true),
            peopleSearchEnabled = bool(sc, "peopleSearchEnabled", true),
            businessFeaturesEnabled = bool(sc, "businessFeaturesEnabled", true),
            updatedAt = longVal(sc, "updatedAt"),
            updatedBy = str(sc, "updatedBy")
        )

        val users = asMapList(root["users"]).map { u ->
            AdminPlatformUser(
                uid = str(u, "uid"),
                name = str(u, "name", "ZeroTrace User"),
                username = str(u, "username"),
                email = str(u, "email"),
                phoneNumber = str(u, "phoneNumber"),
                connectId = str(u, "connectId"),
                statusMessage = str(u, "statusMessage"),
                avatarSeed = str(u, "uid"),
                isOnline = bool(u, "isOnline"),
                lastSeen = longVal(u, "lastSeen"),
                tier = str(u, "tier", "FREE"),
                status = str(u, "status", "FREE"),
                source = str(u, "source", "NONE"),
                adFree = bool(u, "adFree"),
                expiresAt = longVal(u, "expiresAt"),
                businessId = str(u, "businessId"),
                businessRole = str(u, "businessRole"),
                isSuspended = bool(u, "isSuspended"),
                canSendMessages = bool(u, "canSendMessages", true),
                canMakeCalls = bool(u, "canMakeCalls", true),
                canPostStatus = bool(u, "canPostStatus", true),
                forceDisconnectAt = longVal(u, "forceDisconnectAt"),
                moderationReason = str(u, "moderationReason"),
                messagesSentCount = longVal(u, "messagesSentCount"),
                callsStartedCount = longVal(u, "callsStartedCount"),
                statusesPostedCount = longVal(u, "statusesPostedCount"),
                reportsSubmittedCount = longVal(u, "reportsSubmittedCount"),
                lastActiveAt = longVal(u, "lastActiveAt")
            )
        }

        val reports = asMapList(root["reports"]).map { r ->
            AbuseReport(
                id = str(r, "id"),
                reporterUid = str(r, "reporterUid"),
                reporterName = str(r, "reporterName", "ZeroTrace User"),
                reportedUid = str(r, "reportedUid"),
                reportedName = str(r, "reportedName", "ZeroTrace User"),
                reason = str(r, "reason"),
                details = str(r, "details"),
                messageId = str(r, "messageId"),
                messagePreview = str(r, "messagePreview"),
                status = runCatching {
                    ReportStatus.valueOf(str(r, "status", "OPEN"))
                }.getOrDefault(ReportStatus.OPEN),
                adminNotes = str(r, "adminNotes"),
                createdAt = longVal(r, "createdAt"),
                resolvedAt = longVal(r, "resolvedAt"),
                resolvedBy = str(r, "resolvedBy")
            )
        }

        val invites = asMapList(root["invites"]).map { inv ->
            AdminInviteItem(
                tokenHash = str(inv, "tokenHash"),
                inviteId = str(inv, "inviteId"),
                inviterUid = str(inv, "inviterUid"),
                inviterName = str(inv, "inviterName", "ZeroTrace User"),
                inviterUsername = str(inv, "inviterUsername"),
                method = str(inv, "method", "LINK"),
                maxUses = intVal(inv, "maxUses", 1),
                usedCount = intVal(inv, "usedCount"),
                createdAt = longVal(inv, "createdAt"),
                expiresAt = longVal(inv, "expiresAt"),
                revokedAt = longVal(inv, "revokedAt"),
                status = str(inv, "status", "ACTIVE")
            )
        }

        val invSumMap = asMap(root["inviteSummary"])
        val inviteSummary = AdminInviteSummary(
            total = intVal(invSumMap, "total", invites.size),
            active = intVal(invSumMap, "active"),
            used = intVal(invSumMap, "used"),
            expired = intVal(invSumMap, "expired"),
            revoked = intVal(invSumMap, "revoked"),
            totalRedemptions = intVal(invSumMap, "totalRedemptions")
        )

        val activity = asMapList(root["activity"]).map { ev ->
            AdminActivityEvent(
                id = str(ev, "id"),
                uid = str(ev, "uid"),
                userName = str(ev, "userName", "ZeroTrace User"),
                userHandle = str(ev, "userHandle"),
                action = str(ev, "action", "EVENT"),
                detail = str(ev, "detail"),
                timestamp = longVal(ev, "timestamp")
            )
        }

        return AdminPlatformControlData(
            systemConfig = sysConfig,
            users = users,
            reports = reports,
            invites = invites,
            inviteSummary = inviteSummary,
            activity = activity
        )
    }

    fun parsePlayPurchasesList(items: List<Map<String, Any?>>): List<AdminPlayPurchaseItem> =
        items.map { p ->
            AdminPlayPurchaseItem(
                tokenHash = str(p, "tokenHash"),
                uid = str(p, "uid"),
                productId = str(p, "productId"),
                tier = str(p, "tier", "FREE"),
                basePlanId = str(p, "basePlanId"),
                billingCycle = str(p, "billingCycle"),
                status = str(p, "status", "ACTIVE"),
                latestOrderId = str(p, "latestOrderId"),
                autoRenewEnabled = bool(p, "autoRenewEnabled"),
                isTestPurchase = bool(p, "isTestPurchase"),
                expiryTimeMillis = longVal(p, "expiryTimeMillis"),
                estimatedGrossInr = doubleVal(p, "estimatedGrossInr"),
                updatedAt = longVal(p, "updatedAt")
            )
        }

    fun parseBusinessesList(items: List<Map<String, Any?>>): List<AdminBusinessItem> =
        items.map { b ->
            AdminBusinessItem(
                businessId = str(b, "businessId"),
                ownerUid = str(b, "ownerUid"),
                memberUids = asStringList(b["memberUids"]),
                name = str(b, "name"),
                category = str(b, "category", "General"),
                description = str(b, "description"),
                supportEmail = str(b, "supportEmail"),
                isPublic = bool(b, "isPublic", true),
                tier = str(b, "tier", "BUSINESS"),
                status = str(b, "status", "ACTIVE"),
                expiresAt = longVal(b, "expiresAt"),
                seatLimit = intVal(b, "seatLimit", 10),
                autoReplyEnabled = bool(b, "autoReplyEnabled"),
                updatedAt = longVal(b, "updatedAt")
            )
        }

    fun parsePromotionsList(items: List<Map<String, Any?>>): List<AdminPromoItem> =
        items.map { g ->
            AdminPromoItem(
                grantId = str(g, "grantId"),
                targetUid = str(g, "targetUid"),
                tier = str(g, "tier", "PRO"),
                durationDays = intVal(g, "durationDays", 0),
                expiresAt = longVal(g, "expiresAt"),
                reason = str(g, "reason"),
                status = str(g, "status", "ACTIVE"),
                grantedByUid = str(g, "grantedByUid"),
                createdAt = longVal(g, "createdAt")
            )
        }

    fun parsePaymentEventsList(items: List<Map<String, Any?>>): List<AdminPaymentEventItem> =
        items.map { ev ->
            AdminPaymentEventItem(
                eventId = str(ev, "eventId"),
                uid = str(ev, "uid"),
                productId = str(ev, "productId"),
                tier = str(ev, "tier"),
                source = str(ev, "source"),
                eventType = str(ev, "eventType"),
                status = str(ev, "status"),
                estimatedGrossInr = doubleVal(ev, "estimatedGrossInr"),
                refundInr = doubleVal(ev, "refundInr"),
                isTestPurchase = bool(ev, "isTestPurchase"),
                createdAt = longVal(ev, "createdAt")
            )
        }

    fun parseServerAuditLogsList(items: List<Map<String, Any?>>): List<AdminServerAuditItem> =
        items.map { log ->
            val details = asMap(log["details"])
            val summary = if (details.isEmpty()) {
                ""
            } else {
                details.entries.joinToString(", ") { "${it.key}=${it.value}" }
            }
            AdminServerAuditItem(
                logId = str(log, "logId"),
                actorUid = str(log, "actorUid"),
                actorRole = str(log, "actorRole", "super_admin"),
                action = str(log, "action"),
                targetType = str(log, "targetType"),
                targetId = str(log, "targetId"),
                detailsSummary = summary,
                createdAt = longVal(log, "createdAt")
            )
        }

    fun mergeUsersWithPlatformAndRtdb(
        rtdbUsers: List<AdminRegisteredUser>,
        platformUsers: List<AdminPlatformUser>,
        rtdbSubs: Map<String, UserSubscription>,
        rtdbMods: Map<String, UserModerationState>,
        rtdbStats: Map<String, UserMetadataStats>
    ): List<AdminPlatformUser> {
        val platformByUid = platformUsers.associateBy { it.uid }
        val rtdbByUid = rtdbUsers.associateBy { it.uid }
        val allUids = (platformByUid.keys + rtdbByUid.keys).toList()

        return allUids.map { uid ->
            val p = platformByUid[uid]
            val r = rtdbByUid[uid]
            val sub = rtdbSubs[uid]
            val mod = rtdbMods[uid]
            val st = rtdbStats[uid]

            val legacyTier = when {
                sub == null -> "FREE"
                sub.plan == SubscriptionPlan.PRO_MONTHLY || sub.plan == SubscriptionPlan.PRO_YEARLY -> "PRO"
                else -> "FREE"
            }
            val legacyStatus = when {
                sub == null -> "FREE"
                sub.plan == SubscriptionPlan.FREE && sub.status == SubscriptionStatus.ACTIVE -> "FREE"
                else -> sub.status.name
            }

            val resolvedTier = p?.tier?.takeIf { it.isNotBlank() && (it != "FREE" || legacyTier == "FREE") }
                ?: legacyTier
            val resolvedStatus = p?.status?.takeIf { it.isNotBlank() && (it != "FREE" || legacyStatus == "FREE") }
                ?: legacyStatus

            AdminPlatformUser(
                uid = uid,
                name = r?.name?.takeIf { it.isNotBlank() } ?: p?.name ?: "ZeroTrace User",
                username = p?.username.orEmpty(),
                email = r?.email?.takeIf { it.isNotBlank() } ?: p?.email.orEmpty(),
                phoneNumber = r?.phoneNumber?.takeIf { it.isNotBlank() } ?: p?.phoneNumber.orEmpty(),
                connectId = r?.connectId?.takeIf { it.isNotBlank() } ?: p?.connectId.orEmpty(),
                statusMessage = r?.statusMessage?.takeIf { it.isNotBlank() } ?: p?.statusMessage.orEmpty(),
                avatarSeed = r?.avatarSeed?.takeIf { it.isNotBlank() } ?: uid,
                isOnline = r?.isOnline ?: p?.isOnline ?: false,
                lastSeen = maxOf(r?.lastSeen ?: 0L, p?.lastSeen ?: 0L),
                tier = resolvedTier,
                status = resolvedStatus,
                source = p?.source?.takeIf { it.isNotBlank() && it != "NONE" } ?: sub?.source?.name ?: "NONE",
                adFree = p?.adFree ?: (resolvedTier != "FREE" && resolvedStatus in setOf("ACTIVE", "GRACE_PERIOD", "CANCELED_ACTIVE")),
                expiresAt = p?.expiresAt?.takeIf { it > 0L } ?: sub?.expiresAt ?: 0L,
                businessId = p?.businessId.orEmpty(),
                businessRole = p?.businessRole.orEmpty(),
                isSuspended = mod?.isSuspended ?: p?.isSuspended ?: false,
                canSendMessages = mod?.canSendMessages ?: p?.canSendMessages ?: true,
                canMakeCalls = mod?.canMakeCalls ?: p?.canMakeCalls ?: true,
                canPostStatus = mod?.canPostStatus ?: p?.canPostStatus ?: true,
                forceDisconnectAt = maxOf(mod?.forceDisconnectAt ?: 0L, p?.forceDisconnectAt ?: 0L),
                moderationReason = mod?.reason?.takeIf { it.isNotBlank() } ?: p?.moderationReason.orEmpty(),
                messagesSentCount = maxOf(st?.messagesSentCount ?: 0L, p?.messagesSentCount ?: 0L),
                callsStartedCount = maxOf(st?.callsStartedCount ?: 0L, p?.callsStartedCount ?: 0L),
                statusesPostedCount = maxOf(st?.statusesPostedCount ?: 0L, p?.statusesPostedCount ?: 0L),
                reportsSubmittedCount = maxOf(st?.reportsSubmittedCount ?: 0L, p?.reportsSubmittedCount ?: 0L),
                lastActiveAt = maxOf(st?.lastActiveAt ?: 0L, p?.lastActiveAt ?: 0L)
            )
        }.sortedWith(
            compareByDescending<AdminPlatformUser> { it.isOnline }
                .thenByDescending { it.lastSeen }
                .thenBy { it.name.lowercase() }
        )
    }

    fun filterAdminUsers(
        users: List<AdminPlatformUser>,
        query: String,
        filter: String
    ): List<AdminPlatformUser> {
        val q = query.trim().lowercase()
        return users.filter { user ->
            val matchesFilter = when (filter) {
                "ONLINE" -> user.isOnline
                "FREE" -> user.tier == "FREE"
                "PLUS" -> user.tier == "PLUS"
                "PRO" -> user.tier == "PRO"
                "BUSINESS" -> user.tier == "BUSINESS" || user.tier == "ENTERPRISE"
                "PAID" -> user.isPaidActive
                "SUSPENDED" -> user.isSuspended
                "RESTRICTED" -> user.isRestricted
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                user.name.lowercase().contains(q) ||
                user.username.lowercase().contains(q) ||
                user.email.lowercase().contains(q) ||
                user.phoneNumber.lowercase().contains(q) ||
                user.connectId.lowercase().contains(q) ||
                user.uid.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    fun validateAdConfigInput(frequencyCapPerHour: Int, minIntervalSeconds: Int): String? {
        if (frequencyCapPerHour !in 1..30) {
            return "Frequency cap per hour must be between 1 and 30."
        }
        if (minIntervalSeconds !in 10..3600) {
            return "Minimum interval must be between 10 and 3600 seconds."
        }
        return null
    }

    fun validatePromoInput(
        targetUid: String,
        tier: String,
        durationDays: Int,
        reason: String
    ): String? {
        if (targetUid.trim().isBlank()) return "Target user UID is required."
        if (tier !in setOf("PLUS", "PRO", "BUSINESS", "ENTERPRISE")) {
            return "Tier must be PLUS, PRO, BUSINESS, or ENTERPRISE."
        }
        if (durationDays !in 0..3650) {
            return "Duration days must be between 0 (unlimited) and 3650."
        }
        if (reason.trim().length < 3) {
            return "Provide a short audit reason (at least 3 characters)."
        }
        return null
    }

    fun resolveInviteEffectiveStatus(
        status: String,
        revokedAt: Long,
        expiresAt: Long,
        usedCount: Int,
        maxUses: Int,
        now: Long = System.currentTimeMillis()
    ): String {
        if (status == "REVOKED" || revokedAt > 0L) return "REVOKED"
        if (maxUses > 0 && usedCount >= maxUses) return "USED"
        if (expiresAt in 1..now) return "EXPIRED"
        return if (status in setOf("ACTIVE", "USED", "EXPIRED", "REVOKED")) status else "ACTIVE"
    }

    fun parseInviteTokensList(
        items: List<Map<String, Any?>>,
        now: Long = System.currentTimeMillis()
    ): Pair<List<AdminInviteItem>, AdminInviteSummary> {
        var active = 0
        var used = 0
        var expired = 0
        var revoked = 0
        var totalRedemptions = 0

        val parsed = items.map { inv ->
            val maxUses = intVal(inv, "maxUses", 1).coerceAtLeast(1)
            val usedCount = intVal(inv, "usedCount", 0).coerceAtLeast(0)
            val expiresAt = longVal(inv, "expiresAt")
            val revokedAt = longVal(inv, "revokedAt")
            val effectiveStatus = resolveInviteEffectiveStatus(
                status = str(inv, "status", "ACTIVE"),
                revokedAt = revokedAt,
                expiresAt = expiresAt,
                usedCount = usedCount,
                maxUses = maxUses,
                now = now
            )
            when (effectiveStatus) {
                "ACTIVE" -> active++
                "USED" -> used++
                "EXPIRED" -> expired++
                "REVOKED" -> revoked++
            }
            totalRedemptions += usedCount
            AdminInviteItem(
                tokenHash = str(inv, "tokenHash"),
                inviteId = str(inv, "inviteId"),
                inviterUid = str(inv, "inviterUid"),
                inviterName = str(inv, "inviterName", "ZeroTrace User"),
                inviterUsername = str(inv, "inviterUsername"),
                method = str(inv, "method", "LINK"),
                maxUses = maxUses,
                usedCount = usedCount,
                createdAt = longVal(inv, "createdAt"),
                expiresAt = expiresAt,
                revokedAt = revokedAt,
                status = effectiveStatus
            )
        }.sortedByDescending { it.createdAt }

        val summary = AdminInviteSummary(
            total = parsed.size,
            active = active,
            used = used,
            expired = expired,
            revoked = revoked,
            totalRedemptions = totalRedemptions
        )
        return parsed to summary
    }

    fun buildFallbackSnapshotFromRtdb(
        users: List<AdminRegisteredUser>,
        subscriptions: Map<String, UserSubscription>,
        invitesRaw: List<Map<String, Any?>>,
        adConfigMap: Map<String, Any?> = emptyMap(),
        now: Long = System.currentTimeMillis()
    ): SuperAdminBackendSnapshot {
        val allUids = (users.map { it.uid } + subscriptions.keys).toSet()
        var freeUsers = 0
        var proSubscribers = 0
        var activePromoGrants = 0
        var estimatedMrr = 0.0

        allUids.forEach { uid ->
            val sub = subscriptions[uid]
            val isActivePro = sub != null &&
                (sub.plan == SubscriptionPlan.PRO_MONTHLY || sub.plan == SubscriptionPlan.PRO_YEARLY) &&
                sub.status == SubscriptionStatus.ACTIVE &&
                (sub.expiresAt == 0L || sub.expiresAt > now)
            if (isActivePro) {
                proSubscribers++
                if (sub.source == SubscriptionSource.ADMIN_GRANT) {
                    activePromoGrants++
                }
                estimatedMrr += if (sub.plan == SubscriptionPlan.PRO_YEARLY) {
                    1999.0 / 12.0
                } else {
                    199.0
                }
            } else {
                freeUsers++
            }
        }

        val (invites, inviteSummary) = parseInviteTokensList(invitesRaw, now)
        val adConfig = if (adConfigMap.isNotEmpty()) parseAdConfigMap(adConfigMap) else AdminAdConfig()

        return SuperAdminBackendSnapshot(
            kpis = AdminRevenueKpis(
                totalUsers = allUids.size,
                freeUsers = freeUsers,
                proSubscribers = proSubscribers,
                activePromoGrants = activePromoGrants,
                estimatedMrrInr = estimatedMrr,
                estimatedArrInr = estimatedMrr * 12.0,
                settlementStatusNote = "RTDB Live Mode: showing live RTDB grants & invites. Deploy Firebase Cloud Functions for Play Billing, Business & AdMob analytics.",
                updatedAt = now
            ),
            adConfig = adConfig,
            platformControl = AdminPlatformControlData(
                invites = invites,
                inviteSummary = inviteSummary
            ),
            syncedAt = now,
            cloudFunctionsAvailable = false
        )
    }
}

class SuperAdminBackendClient(
    private val backendClient: MonetizationBackendClient,
    private val authProvider: () -> FirebaseAuth = { FirebaseAuth.getInstance() }
) {
    @Volatile
    private var claimsBootstrapped = false

    private suspend fun ensureAdminClaimsAndRetry(
        functionName: String,
        payload: JSONObject = JSONObject()
    ): Result<JSONObject> {
        val initial = backendClient.post(functionName, payload)
        if (initial.isSuccess) return initial

        val err = initial.exceptionOrNull()
        if (err.isNotFound404()) return initial

        val msg = err?.message.orEmpty().lowercase()
        val needsClaims = !claimsBootstrapped ||
            msg.contains("forbidden") ||
            msg.contains("admin") ||
            msg.contains("403") ||
            msg.contains("insufficient")
        if (!needsClaims) return initial

        val bootstrap = backendClient.post("bootstrapAdminClaims", JSONObject())
        if (bootstrap.isFailure) {
            return initial
        }
        claimsBootstrapped = true
        runCatching { authProvider().currentUser?.getIdToken(true)?.await() }
        return backendClient.post(functionName, payload)
    }

    suspend fun fetchAllSnapshot(
        range: String = "30d",
        relay: FirebaseRelayManager? = null
    ): Result<SuperAdminBackendSnapshot> = runCatching {
        coroutineScope {
            val dashDef = async {
                ensureAdminClaimsAndRetry("getRevenueDashboard", JSONObject().apply { put("range", range) })
            }
            val platformDef = async {
                ensureAdminClaimsAndRetry("adminGetPlatformControlData")
            }

            val dashRes = dashDef.await()
            val platformRes = platformDef.await()
            if (dashRes.isFailure && platformRes.isFailure) {
                val dashErr = dashRes.exceptionOrNull()
                val platformErr = platformRes.exceptionOrNull()
                if (dashErr.isNotFound404() && platformErr.isNotFound404()) {
                    val adConfigMap = runCatching {
                        FirebaseFirestore.getInstance()
                            .collection("adConfiguration")
                            .document("global")
                            .get()
                            .await()
                            .data
                            .orEmpty()
                    }.getOrDefault(emptyMap())
                    val invitesRaw = relay?.adminFetchInviteTokensRaw().orEmpty()
                    return@coroutineScope AdminJsonParsers.buildFallbackSnapshotFromRtdb(
                        users = relay?.adminUsers?.value.orEmpty(),
                        subscriptions = relay?.adminSubscriptions?.value.orEmpty(),
                        invitesRaw = invitesRaw,
                        adConfigMap = adConfigMap
                    )
                }
                throw dashErr
                    ?: platformErr
                    ?: IllegalStateException("Failed to sync Super Admin backend")
            }

            val subsDef = async { listSection("subscriptions", 100) }
            val bizDef = async { listSection("businesses", 100) }
            val promoDef = async { listSection("promotions", 100) }
            val eventsDef = async { listSection("events", 100) }
            val refundsDef = async { listSection("refunds", 100) }
            val auditDef = async { listSection("auditLogs", 100) }

            val (kpis, seriesPair, adConfig) = dashRes.getOrNull()?.let {
                AdminJsonParsers.parseRevenueDashboardMap(AdminJsonParsers.jsonToMap(it))
            } ?: Triple(AdminRevenueKpis(), emptyList<AdminRevenuePoint>() to emptyList(), AdminAdConfig())

            val platformControl = platformRes.getOrNull()?.let {
                AdminJsonParsers.parsePlatformControlMap(AdminJsonParsers.jsonToMap(it))
            } ?: AdminPlatformControlData()

            SuperAdminBackendSnapshot(
                kpis = kpis,
                dailySeries = seriesPair.first,
                monthlySeries = seriesPair.second,
                adConfig = adConfig,
                platformControl = platformControl,
                subscriptions = AdminJsonParsers.parsePlayPurchasesList(subsDef.await()),
                businesses = AdminJsonParsers.parseBusinessesList(bizDef.await()),
                promotions = AdminJsonParsers.parsePromotionsList(promoDef.await()),
                events = AdminJsonParsers.parsePaymentEventsList(eventsDef.await()),
                refunds = AdminJsonParsers.parsePaymentEventsList(refundsDef.await()),
                auditLogs = AdminJsonParsers.parseServerAuditLogsList(auditDef.await()),
                syncedAt = System.currentTimeMillis(),
                cloudFunctionsAvailable = true
            )
        }
    }

    private suspend fun listSection(section: String, limit: Int): List<Map<String, Any?>> {
        val res = ensureAdminClaimsAndRetry(
            "adminListMonetizationData",
            JSONObject().apply {
                put("section", section)
                put("limit", limit)
            }
        )
        val obj = res.getOrNull() ?: return emptyList()
        val arr = obj.optJSONArray("items") ?: return emptyList()
        return AdminJsonParsers.jsonToList(arr).mapNotNull {
            @Suppress("UNCHECKED_CAST")
            it as? Map<String, Any?>
        }
    }

    suspend fun grantPromotionalAccess(
        targetUid: String,
        tier: String,
        durationDays: Int,
        reason: String
    ): Result<JSONObject> = ensureAdminClaimsAndRetry(
        "grantPromotionalAccess",
        JSONObject().apply {
            put("targetUid", targetUid.trim())
            put("tier", tier)
            put("durationDays", durationDays)
            put("reason", reason.trim())
        }
    )

    suspend fun revokePromotionalAccess(
        grantId: String = "",
        targetUid: String = "",
        reason: String = "Revoked by Super Admin"
    ): Result<JSONObject> = ensureAdminClaimsAndRetry(
        "revokePromotionalAccess",
        JSONObject().apply {
            if (grantId.isNotBlank()) put("grantId", grantId)
            if (targetUid.isNotBlank()) put("targetUid", targetUid)
            put("reason", reason)
        }
    )

    suspend fun updateAdConfiguration(config: AdminAdConfig): Result<JSONObject> =
        ensureAdminClaimsAndRetry(
            "updateAdConfiguration",
            JSONObject().apply {
                put(
                    "configUpdates",
                    JSONObject().apply {
                        put("enabled", config.enabled)
                        put(
                            "placements",
                            JSONObject().apply {
                                put("discoverPeople", config.discoverPeople)
                                put("businessDiscovery", config.businessDiscovery)
                            }
                        )
                        put("frequencyCapPerHour", config.frequencyCapPerHour)
                        put("minIntervalSeconds", config.minIntervalSeconds)
                        put("nonPersonalizedFallback", config.nonPersonalizedFallback)
                        put("requireUmpConsent", config.requireUmpConsent)
                    }
                )
            }
        )

    suspend fun createBusinessAccount(
        ownerUid: String,
        name: String,
        category: String,
        description: String,
        supportEmail: String,
        isPublic: Boolean,
        seatLimit: Int
    ): Result<JSONObject> = ensureAdminClaimsAndRetry(
        "createBusinessAccount",
        JSONObject().apply {
            put("ownerUid", ownerUid.trim())
            put("name", name.trim())
            put("category", category.trim().ifBlank { "General" })
            put("description", description.trim())
            put("supportEmail", supportEmail.trim())
            put("isPublic", isPublic)
            put("seatLimit", seatLimit.coerceIn(1, 100))
        }
    )

    suspend fun removeBusinessMember(businessId: String, memberUid: String): Result<JSONObject> =
        ensureAdminClaimsAndRetry(
            "removeBusinessMember",
            JSONObject().apply {
                put("businessId", businessId)
                put("memberUid", memberUid)
            }
        )

    suspend fun revokeInviteToken(
        tokenHash: String,
        reason: String = "Revoked by Super Admin"
    ): Result<JSONObject> = ensureAdminClaimsAndRetry(
        "adminRevokeInviteToken",
        JSONObject().apply {
            put("tokenHash", tokenHash)
            put("reason", reason)
        }
    )

    suspend fun setAdminRole(targetUid: String, role: String): Result<JSONObject> =
        ensureAdminClaimsAndRetry(
            "setAdminRole",
            JSONObject().apply {
                put("targetUid", targetUid.trim())
                put("role", role)
            }
        )

    suspend fun updateUserModeration(
        targetUid: String,
        targetName: String,
        isSuspended: Boolean,
        canSendMessages: Boolean,
        canMakeCalls: Boolean,
        canPostStatus: Boolean,
        forceDisconnect: Boolean,
        reason: String
    ): Result<JSONObject> = ensureAdminClaimsAndRetry(
        "adminUpdateUserModeration",
        JSONObject().apply {
            put("targetUid", targetUid)
            put("targetName", targetName)
            put("isSuspended", isSuspended)
            put("canSendMessages", canSendMessages)
            put("canMakeCalls", canMakeCalls)
            put("canPostStatus", canPostStatus)
            put("forceDisconnect", forceDisconnect)
            put("reason", reason)
        }
    )

    suspend fun updateAbuseReport(
        reportId: String,
        status: String,
        adminNotes: String
    ): Result<JSONObject> = ensureAdminClaimsAndRetry(
        "adminUpdateAbuseReport",
        JSONObject().apply {
            put("reportId", reportId)
            put("status", status)
            put("adminNotes", adminNotes)
        }
    )

    suspend fun updateSystemConfig(config: SystemConfig): Result<JSONObject> =
        ensureAdminClaimsAndRetry(
            "adminUpdateSystemConfig",
            JSONObject().apply {
                put(
                    "config",
                    JSONObject().apply {
                        put("maintenanceMode", config.maintenanceMode)
                        put("maintenanceMessage", config.maintenanceMessage)
                        put("announcementText", config.announcementText)
                        put("announcementLevel", config.announcementLevel.name)
                        put("requireProForApp", config.requireProForApp)
                        put("subscriptionsMenuEnabled", config.subscriptionsMenuEnabled)
                        put("messagingEnabled", config.messagingEnabled)
                        put("mediaSharingEnabled", config.mediaSharingEnabled)
                        put("voiceMessagesEnabled", config.voiceMessagesEnabled)
                        put("callsEnabled", config.callsEnabled)
                        put("videoCallsEnabled", config.videoCallsEnabled)
                        put("statusStoriesEnabled", config.statusStoriesEnabled)
                        put("vaultEnabled", config.vaultEnabled)
                        put("smartRepliesEnabled", config.smartRepliesEnabled)
                        put("liveTypingEnabled", config.liveTypingEnabled)
                        put("messageEditingEnabled", config.messageEditingEnabled)
                        put("reactionsEnabled", config.reactionsEnabled)
                        put("messageForwardingEnabled", config.messageForwardingEnabled)
                        put("disappearingMessagesEnabled", config.disappearingMessagesEnabled)
                        put("invitesEnabled", config.invitesEnabled)
                        put("peopleSearchEnabled", config.peopleSearchEnabled)
                        put("businessFeaturesEnabled", config.businessFeaturesEnabled)
                    }
                )
            }
        )
}
