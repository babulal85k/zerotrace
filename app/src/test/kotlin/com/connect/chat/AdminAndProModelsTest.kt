package com.connect.chat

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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminAndProModelsTest {

    @Test
    fun freePlanIsNeverProActiveEvenIfStatusIsActive() {
        val sub = UserSubscription(
            uid = "u1",
            plan = SubscriptionPlan.FREE,
            status = SubscriptionStatus.ACTIVE,
            expiresAt = 9_999_999_999_999L
        )
        assertFalse(sub.isProActive(nowMillis = 1_000L))
    }

    @Test
    fun monthlyAndYearlyPlansAreActiveWhenNotExpiredAndNotRevoked() {
        val now = 1_700_000_000_000L
        val future = now + 86_400_000L

        val monthly = UserSubscription(
            uid = "u1",
            plan = SubscriptionPlan.PRO_MONTHLY,
            status = SubscriptionStatus.ACTIVE,
            source = SubscriptionSource.PLAY_BILLING,
            expiresAt = future
        )
        val yearly = UserSubscription(
            uid = "u2",
            plan = SubscriptionPlan.PRO_YEARLY,
            status = SubscriptionStatus.ACTIVE,
            source = SubscriptionSource.ADMIN_GRANT,
            expiresAt = 0L
        )

        assertTrue(monthly.isProActive(nowMillis = now))
        assertTrue(yearly.isProActive(nowMillis = now))
    }

    @Test
    fun expiredOrRevokedProSubscriptionIsNotActive() {
        val now = 1_700_000_000_000L
        val expiredMonthly = UserSubscription(
            uid = "u1",
            plan = SubscriptionPlan.PRO_MONTHLY,
            status = SubscriptionStatus.ACTIVE,
            expiresAt = now - 1L
        )
        val statusExpired = UserSubscription(
            uid = "u2",
            plan = SubscriptionPlan.PRO_YEARLY,
            status = SubscriptionStatus.EXPIRED,
            expiresAt = now + 86_400_000L
        )
        val revoked = UserSubscription(
            uid = "u3",
            plan = SubscriptionPlan.PRO_YEARLY,
            status = SubscriptionStatus.REVOKED,
            expiresAt = now + 86_400_000L
        )

        assertFalse(expiredMonthly.isProActive(nowMillis = now))
        assertFalse(statusExpired.isProActive(nowMillis = now))
        assertFalse(revoked.isProActive(nowMillis = now))
    }

    @Test
    fun moderationReportAndSystemConfigDefaultsAreSafe() {
        val mod = UserModerationState(uid = "u1")
        assertFalse(mod.isSuspended)
        assertTrue(mod.canSendMessages)
        assertTrue(mod.canMakeCalls)
        assertTrue(mod.canPostStatus)
        assertEquals(0L, mod.forceDisconnectAt)

        val report = AbuseReport(id = "r1")
        assertEquals(ReportStatus.OPEN, report.status)

        val config = SystemConfig()
        assertFalse(config.maintenanceMode)
        assertFalse(config.requireProForApp)
        assertTrue(config.subscriptionsMenuEnabled)
        assertEquals(AnnouncementLevel.INFO, config.announcementLevel)

        val stats = UserMetadataStats()
        assertEquals(0L, stats.messagesSentCount)
        assertEquals(0L, stats.callsStartedCount)
        assertEquals(0L, stats.statusesPostedCount)
        assertEquals(0L, stats.reportsSubmittedCount)
    }
}
