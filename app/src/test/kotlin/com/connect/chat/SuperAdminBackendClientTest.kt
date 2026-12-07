package com.connect.chat

import com.connect.chat.data.firebase.AdminRegisteredUser
import com.connect.chat.data.local.models.AnnouncementLevel
import com.connect.chat.data.local.models.ReportStatus
import com.connect.chat.data.local.models.SubscriptionPlan
import com.connect.chat.data.local.models.SubscriptionSource
import com.connect.chat.data.local.models.SubscriptionStatus
import com.connect.chat.data.local.models.UserMetadataStats
import com.connect.chat.data.local.models.UserModerationState
import com.connect.chat.data.local.models.UserSubscription
import com.connect.chat.monetization.BackendHttpException
import com.connect.chat.ui.admin.AdminJsonParsers
import com.connect.chat.ui.admin.AdminPlatformUser
import com.connect.chat.ui.admin.isNotFound404
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuperAdminBackendClientTest {

    @Test
    fun `parseRevenueDashboardMap extracts kpis series and ad configuration`() {
        val raw = mapOf(
            "kpis" to mapOf(
                "totalUsers" to 120,
                "freeUsers" to 80,
                "plusSubscribers" to 20,
                "proSubscribers" to 15,
                "businessSubscribers" to 4,
                "enterpriseSubscribers" to 1,
                "activeBusinesses" to 4,
                "activePromoGrants" to 3,
                "estimatedMrrInr" to 6490.5,
                "estimatedArrInr" to 77886.0,
                "dailyRevenueInr" to 398.0,
                "adRevenueTodayInr" to 12.5,
                "adRevenueRangeInr" to 310.25,
                "estimatedRangeGrossInr" to 5990.0,
                "rangeRefundsInr" to 199.0,
                "settlementConfirmedPayoutInr" to 4500.0,
                "settlementStatusNote" to "Play Console payout note"
            ),
            "dailySeries" to listOf(
                mapOf("dayKey" to "2026-12-01", "estimatedGrossInr" to 199.0, "refundsInr" to 0.0, "adRevenueInr" to 10.0, "paidTransactions" to 1)
            ),
            "monthlySeries" to listOf(
                mapOf("monthKey" to "2026-12", "estimatedGrossInr" to 5990.0, "refundsInr" to 199.0, "adRevenueInr" to 310.25, "paidTransactions" to 20)
            ),
            "adConfiguration" to mapOf(
                "enabled" to true,
                "placements" to mapOf("discoverPeople" to true, "businessDiscovery" to false),
                "frequencyCapPerHour" to 8,
                "minIntervalSeconds" to 90,
                "nonPersonalizedFallback" to true,
                "requireUmpConsent" to true,
                "blockedSurfaces" to listOf("privateChats", "vault", "calls")
            )
        )

        val (kpis, series, adCfg) = AdminJsonParsers.parseRevenueDashboardMap(raw)

        assertEquals(120, kpis.totalUsers)
        assertEquals(20, kpis.plusSubscribers)
        assertEquals(15, kpis.proSubscribers)
        assertEquals(4, kpis.businessSubscribers)
        assertEquals(1, kpis.enterpriseSubscribers)
        assertEquals(6490.5, kpis.estimatedMrrInr, 0.01)
        assertEquals(1, series.first.size)
        assertEquals("2026-12-01", series.first.first().label)
        assertEquals(1, series.second.size)
        assertEquals("2026-12", series.second.first().label)

        assertTrue(adCfg.enabled)
        assertTrue(adCfg.discoverPeople)
        assertFalse(adCfg.businessDiscovery)
        assertEquals(8, adCfg.frequencyCapPerHour)
        assertEquals(90, adCfg.minIntervalSeconds)
        assertEquals(listOf("privateChats", "vault", "calls"), adCfg.blockedSurfaces)
    }

    @Test
    fun `parsePlatformControlMap extracts systemConfig users reports invites and activity`() {
        val raw = mapOf(
            "systemConfig" to mapOf(
                "maintenanceMode" to true,
                "maintenanceMessage" to "Upgrading servers",
                "announcementText" to "Release 2.0 live",
                "announcementLevel" to "WARNING",
                "requireProForApp" to false,
                "subscriptionsMenuEnabled" to false,
                "updatedAt" to 1750000000000L
            ),
            "users" to listOf(
                mapOf(
                    "uid" to "u_biz",
                    "name" to "Acme Owner",
                    "tier" to "BUSINESS",
                    "status" to "ACTIVE",
                    "source" to "PLAY_BILLING",
                    "adFree" to true,
                    "isOnline" to true,
                    "messagesSentCount" to 42
                )
            ),
            "reports" to listOf(
                mapOf(
                    "id" to "rep_1",
                    "reporterUid" to "u1",
                    "reporterName" to "Alice",
                    "reportedUid" to "u2",
                    "reportedName" to "Bob",
                    "reason" to "Spam",
                    "status" to "UNDER_REVIEW",
                    "createdAt" to 1750000000000L
                )
            ),
            "invites" to listOf(
                mapOf(
                    "tokenHash" to "th_1",
                    "inviteId" to "inv_1",
                    "inviterUid" to "u1",
                    "inviterName" to "Alice",
                    "method" to "QR",
                    "maxUses" to 5,
                    "usedCount" to 2,
                    "status" to "ACTIVE"
                )
            ),
            "inviteSummary" to mapOf(
                "total" to 1,
                "active" to 1,
                "used" to 0,
                "expired" to 0,
                "revoked" to 0,
                "totalRedemptions" to 2
            ),
            "activity" to listOf(
                mapOf(
                    "id" to "act_1",
                    "uid" to "u1",
                    "userName" to "Alice",
                    "action" to "INVITE_CREATED",
                    "detail" to "Created QR invite",
                    "timestamp" to 1750000000000L
                )
            )
        )

        val parsed = AdminJsonParsers.parsePlatformControlMap(raw)
        assertNotNull(parsed.systemConfig)
        assertTrue(parsed.systemConfig!!.maintenanceMode)
        assertFalse(parsed.systemConfig.subscriptionsMenuEnabled)
        assertEquals(AnnouncementLevel.WARNING, parsed.systemConfig.announcementLevel)
        assertEquals(1, parsed.users.size)
        assertEquals("BUSINESS", parsed.users.first().tier)
        assertTrue(parsed.users.first().isPaidActive)
        assertEquals(1, parsed.reports.size)
        assertEquals(ReportStatus.UNDER_REVIEW, parsed.reports.first().status)
        assertEquals(1, parsed.invites.size)
        assertEquals("QR", parsed.invites.first().method)
        assertEquals(2, parsed.inviteSummary.totalRedemptions)
        assertEquals(1, parsed.activity.size)
        assertEquals("INVITE_CREATED", parsed.activity.first().action)
    }

    @Test
    fun `mergeUsersWithPlatformAndRtdb prefers verified server tier and live rtdb moderation`() {
        val rtdbUsers = listOf(
            AdminRegisteredUser(
                uid = "u1",
                name = "Live Alice",
                email = "a@z.io",
                phoneNumber = "",
                connectId = "alice",
                statusMessage = "Online",
                avatarSeed = "u1",
                isOnline = true,
                lastSeen = 500L
            ),
            AdminRegisteredUser(
                uid = "u2",
                name = "Legacy Pro Bob",
                email = "",
                phoneNumber = "",
                connectId = "bob",
                statusMessage = "",
                avatarSeed = "u2",
                isOnline = false,
                lastSeen = 200L
            )
        )
        val platformUsers = listOf(
            AdminPlatformUser(uid = "u1", name = "Alice", tier = "PLUS", status = "ACTIVE", source = "PROMOTIONAL_GRANT", adFree = true, messagesSentCount = 10)
        )
        val rtdbSubs = mapOf(
            "u2" to UserSubscription(uid = "u2", plan = SubscriptionPlan.PRO_MONTHLY, status = SubscriptionStatus.ACTIVE, source = SubscriptionSource.ADMIN_GRANT)
        )
        val rtdbMods = mapOf(
            "u1" to UserModerationState(uid = "u1", isSuspended = true, canSendMessages = false, reason = "Abuse")
        )
        val rtdbStats = mapOf(
            "u1" to UserMetadataStats(messagesSentCount = 25, callsStartedCount = 3)
        )

        val merged = AdminJsonParsers.mergeUsersWithPlatformAndRtdb(
            rtdbUsers = rtdbUsers,
            platformUsers = platformUsers,
            rtdbSubs = rtdbSubs,
            rtdbMods = rtdbMods,
            rtdbStats = rtdbStats
        )

        assertEquals(2, merged.size)
        val u1 = merged.first { it.uid == "u1" }
        assertEquals("PLUS", u1.tier)
        assertEquals("PROMOTIONAL_GRANT", u1.source)
        assertTrue(u1.isOnline)
        assertTrue(u1.isSuspended)
        assertFalse(u1.canSendMessages)
        assertEquals(25L, u1.messagesSentCount)

        val u2 = merged.first { it.uid == "u2" }
        assertEquals("PRO", u2.tier)
        assertTrue(u2.isPaidActive)
    }

    @Test
    fun `filterAdminUsers and validators enforce bounds`() {
        val users = listOf(
            AdminPlatformUser(uid = "1", name = "Plus User", tier = "PLUS", status = "ACTIVE", isOnline = true),
            AdminPlatformUser(uid = "2", name = "Biz User", tier = "BUSINESS", status = "ACTIVE", isSuspended = true),
            AdminPlatformUser(uid = "3", name = "Free User", tier = "FREE", status = "FREE", canMakeCalls = false)
        )

        assertEquals(1, AdminJsonParsers.filterAdminUsers(users, "", "PLUS").size)
        assertEquals(1, AdminJsonParsers.filterAdminUsers(users, "", "BUSINESS").size)
        assertEquals(1, AdminJsonParsers.filterAdminUsers(users, "", "SUSPENDED").size)
        assertEquals(1, AdminJsonParsers.filterAdminUsers(users, "", "RESTRICTED").size)
        assertEquals(1, AdminJsonParsers.filterAdminUsers(users, "biz", "ALL").size)

        assertNotNull(AdminJsonParsers.validateAdConfigInput(0, 45))
        assertNotNull(AdminJsonParsers.validateAdConfigInput(6, 5))
        assertNull(AdminJsonParsers.validateAdConfigInput(6, 45))

        assertNotNull(AdminJsonParsers.validatePromoInput("", "PRO", 30, "test"))
        assertNotNull(AdminJsonParsers.validatePromoInput("u1", "GOLD", 30, "test"))
        assertNotNull(AdminJsonParsers.validatePromoInput("u1", "PRO", 30, "no"))
        assertNull(AdminJsonParsers.validatePromoInput("u1", "BUSINESS", 30, "Partner grant"))
    }

    @Test
    fun `isNotFound404 detects BackendHttpException 404 and message 404`() {
        assertTrue(BackendHttpException(404, "NOT_FOUND", "Not found").isNotFound404())
        assertTrue(IllegalStateException("Backend error (404)").isNotFound404())
        assertFalse(BackendHttpException(403, "FORBIDDEN", "Forbidden").isNotFound404())
        assertFalse((null as Throwable?).isNotFound404())
    }

    @Test
    fun `buildFallbackSnapshotFromRtdb computes kpis invites and adConfig`() {
        val now = 1_750_000_000_000L
        val users = listOf(
            AdminRegisteredUser("u1", "Alice", "", "", "alice", "", "u1", true, now),
            AdminRegisteredUser("u2", "Bob", "", "", "bob", "", "u2", false, now),
            AdminRegisteredUser("u3", "Cara", "", "", "cara", "", "u3", false, now)
        )
        val subs = mapOf(
            "u1" to UserSubscription(
                uid = "u1",
                plan = SubscriptionPlan.PRO_MONTHLY,
                status = SubscriptionStatus.ACTIVE,
                source = SubscriptionSource.ADMIN_GRANT,
                expiresAt = now + 86_400_000L
            ),
            "u2" to UserSubscription(
                uid = "u2",
                plan = SubscriptionPlan.PRO_YEARLY,
                status = SubscriptionStatus.ACTIVE,
                source = SubscriptionSource.PLAY_BILLING,
                expiresAt = now + 86_400_000L
            )
        )
        val invitesRaw = listOf(
            mapOf(
                "tokenHash" to "th_active",
                "inviteId" to "inv_1",
                "inviterUid" to "u1",
                "inviterName" to "Alice",
                "maxUses" to 5,
                "usedCount" to 2,
                "createdAt" to now - 1000L,
                "expiresAt" to now + 100_000L,
                "status" to "ACTIVE"
            ),
            mapOf(
                "tokenHash" to "th_expired",
                "inviteId" to "inv_2",
                "inviterUid" to "u2",
                "inviterName" to "Bob",
                "maxUses" to 5,
                "usedCount" to 1,
                "createdAt" to now - 2000L,
                "expiresAt" to now - 10L,
                "status" to "ACTIVE"
            ),
            mapOf(
                "tokenHash" to "th_used",
                "inviteId" to "inv_3",
                "inviterUid" to "u2",
                "inviterName" to "Bob",
                "maxUses" to 1,
                "usedCount" to 1,
                "createdAt" to now - 3000L,
                "expiresAt" to now + 100_000L,
                "status" to "ACTIVE"
            ),
            mapOf(
                "tokenHash" to "th_revoked",
                "inviteId" to "inv_4",
                "inviterUid" to "u3",
                "inviterName" to "Cara",
                "maxUses" to 5,
                "usedCount" to 0,
                "createdAt" to now - 4000L,
                "expiresAt" to now + 100_000L,
                "revokedAt" to now - 500L,
                "status" to "ACTIVE"
            )
        )
        val adConfigMap = mapOf(
            "enabled" to true,
            "placements" to mapOf("discoverPeople" to true, "businessDiscovery" to false),
            "frequencyCapPerHour" to 4,
            "minIntervalSeconds" to 60
        )

        val snap = AdminJsonParsers.buildFallbackSnapshotFromRtdb(
            users = users,
            subscriptions = subs,
            invitesRaw = invitesRaw,
            adConfigMap = adConfigMap,
            now = now
        )

        assertFalse(snap.cloudFunctionsAvailable)
        assertEquals(3, snap.kpis.totalUsers)
        assertEquals(1, snap.kpis.freeUsers)
        assertEquals(2, snap.kpis.proSubscribers)
        assertEquals(1, snap.kpis.activePromoGrants)
        assertEquals(199.0 + (1999.0 / 12.0), snap.kpis.estimatedMrrInr, 0.01)

        assertTrue(snap.adConfig.enabled)
        assertEquals(4, snap.adConfig.frequencyCapPerHour)
        assertFalse(snap.adConfig.businessDiscovery)

        assertEquals(4, snap.platformControl.inviteSummary.total)
        assertEquals(1, snap.platformControl.inviteSummary.active)
        assertEquals(1, snap.platformControl.inviteSummary.expired)
        assertEquals(1, snap.platformControl.inviteSummary.used)
        assertEquals(1, snap.platformControl.inviteSummary.revoked)
        assertEquals(4, snap.platformControl.inviteSummary.totalRedemptions)
        assertEquals("th_active", snap.platformControl.invites.first().tokenHash)
    }
}
