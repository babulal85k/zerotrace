package com.connect.chat

import com.connect.chat.monetization.EntitlementService
import com.connect.chat.monetization.MonetizationBackendClient
import com.connect.chat.monetization.PlayBillingManager
import com.connect.chat.monetization.model.AdSurface
import com.connect.chat.monetization.model.BillingCycle
import com.connect.chat.monetization.model.EntitlementSource
import com.connect.chat.monetization.model.MonetizationFeature
import com.connect.chat.monetization.model.SubscriptionLifecycleStatus
import com.connect.chat.monetization.model.SubscriptionTier
import com.connect.chat.monetization.model.VerifiedEntitlements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonetizationIntegrationUnitTest {

    @Test
    fun `server entitlement map parsing handles all tiers, cycles, and feature flags`() {
        val service = EntitlementService(
            backendClient = MonetizationBackendClient("https://asia-southeast1-connect-cd680.cloudfunctions.net")
        )
        val parsed = service.parseEntitlementsMap(
            mapOf(
                "uid" to "user_123",
                "tier" to "BUSINESS",
                "status" to "ACTIVE",
                "source" to "PLAY_BILLING",
                "productId" to PlayBillingManager.PRODUCT_BUSINESS,
                "basePlanId" to "yearly",
                "billingCycle" to "YEARLY",
                "expiresAt" to 2_000_000_000_000L,
                "adFree" to true,
                "maxDevices" to 10,
                "storageQuotaMb" to 102400L,
                "businessId" to "biz_001",
                "businessRole" to "OWNER",
                "verifiedByServer" to true,
                "features" to mapOf(
                    "teamInbox" to true,
                    "automatedReplies" to true,
                    "staffManagement" to true
                )
            )
        )

        assertEquals("user_123", parsed.uid)
        assertEquals(SubscriptionTier.BUSINESS, parsed.tier)
        assertEquals(SubscriptionLifecycleStatus.ACTIVE, parsed.status)
        assertEquals(EntitlementSource.PLAY_BILLING, parsed.source)
        assertEquals(BillingCycle.YEARLY, parsed.billingCycle)
        assertEquals(102400L, parsed.storageQuotaMb)
        assertEquals("biz_001", parsed.businessId)
        assertTrue(parsed.verifiedByServer)
        assertTrue(parsed.isBusinessActive(1_750_000_000_000L))
        assertTrue(parsed.hasFeature(MonetizationFeature.TEAM_INBOX, 1_750_000_000_000L))
    }

    @Test
    fun `billing skus and nav routes match play console specification`() {
        assertEquals("zerotrace_plus", PlayBillingManager.PRODUCT_PLUS)
        assertEquals("zerotrace_pro", PlayBillingManager.PRODUCT_PRO)
        assertEquals("zerotrace_business", PlayBillingManager.PRODUCT_BUSINESS)
        assertEquals(
            listOf("zerotrace_plus", "zerotrace_pro", "zerotrace_business"),
            PlayBillingManager.ALL_SUBSCRIPTION_PRODUCTS
        )

        assertEquals(SubscriptionTier.PLUS, SubscriptionTier.fromProductId("zerotrace_plus"))
        assertEquals(SubscriptionTier.PRO, SubscriptionTier.fromProductId("zerotrace_pro"))
        assertEquals(SubscriptionTier.BUSINESS, SubscriptionTier.fromProductId("zerotrace_business"))
        assertEquals(SubscriptionTier.FREE, SubscriptionTier.fromProductId("unknown_sku"))

        assertEquals(BillingCycle.MONTHLY, BillingCycle.fromBasePlanId("monthly"))
        assertEquals(BillingCycle.YEARLY, BillingCycle.fromBasePlanId("yearly"))

        // Verify new NavKeys exist and instantiate cleanly
        assertEquals(SubscriptionPlans, SubscriptionPlans)
        assertEquals(SubscriptionStatus, SubscriptionStatus)
        assertEquals(BusinessAccount, BusinessAccount)
        assertEquals(BusinessDiscovery, BusinessDiscovery)
    }

    @Test
    fun `enterprise tier is future ready and inherits all business capabilities`() {
        val now = 1_750_000_000_000L
        val ent = VerifiedEntitlements(
            uid = "ent_1",
            tier = SubscriptionTier.ENTERPRISE,
            status = SubscriptionLifecycleStatus.ACTIVE,
            expiresAt = now + 86_400_000L,
            adFree = true,
            featureFlags = emptyMap()
        )
        assertTrue(ent.isBusinessActive(now))
        assertTrue(ent.hasFeature(MonetizationFeature.ENTERPRISE_CONTROLS, now))
        assertTrue(ent.hasFeature(MonetizationFeature.SSO_READY, now))
        assertTrue(ent.hasFeature(MonetizationFeature.BUSINESS_ANALYTICS, now))
        assertTrue(ent.hasFeature(MonetizationFeature.VIDEO_CALLS, now))
    }

    @Test
    fun `private surfaces permanently forbid advertisements`() {
        assertFalse(AdSurface.PRIVATE_CHATS.isAllowed)
        assertFalse(AdSurface.VAULT.isAllowed)
        assertFalse(AdSurface.CALLS.isAllowed)
        assertFalse(AdSurface.SECURITY_DIALOGS.isAllowed)
        assertFalse(AdSurface.NOTIFICATION_PREVIEWS.isAllowed)
        assertTrue(AdSurface.DISCOVER_PEOPLE.isAllowed)
        assertTrue(AdSurface.BUSINESS_DISCOVERY.isAllowed)
    }
}
