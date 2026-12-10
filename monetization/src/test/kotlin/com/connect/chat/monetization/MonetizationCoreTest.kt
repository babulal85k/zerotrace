package com.connect.chat.monetization

import com.connect.chat.monetization.model.AdConfiguration
import com.connect.chat.monetization.model.AdConsentPreferences
import com.connect.chat.monetization.model.AdSurface
import com.connect.chat.monetization.model.BusinessMember
import com.connect.chat.monetization.model.BusinessRole
import com.connect.chat.monetization.model.MonetizationFeature
import com.connect.chat.monetization.model.SubscriptionLifecycleStatus
import com.connect.chat.monetization.model.SubscriptionTier
import com.connect.chat.monetization.model.UmpConsentStatus
import com.connect.chat.monetization.model.VerifiedEntitlements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonetizationCoreTest {

    @Test
    fun `free tier allows basic messaging, calls, basic vault, and invite friends`() {
        val free = VerifiedEntitlements(
            uid = "u1",
            tier = SubscriptionTier.FREE,
            status = SubscriptionLifecycleStatus.FREE
        )
        assertTrue(free.hasFeature(MonetizationFeature.BASIC_MESSAGING))
        assertTrue(free.hasFeature(MonetizationFeature.VOICE_CALLS))
        assertTrue(free.hasFeature(MonetizationFeature.VIDEO_CALLS))
        assertTrue(free.hasFeature(MonetizationFeature.BASIC_VAULT))
        assertTrue(free.hasFeature(MonetizationFeature.INVITE_FRIENDS))

        assertFalse(free.hasFeature(MonetizationFeature.PREMIUM_THEMES))
        assertFalse(free.hasFeature(MonetizationFeature.HIGHER_STORAGE))
        assertFalse(free.hasFeature(MonetizationFeature.TEAM_INBOX))
        assertFalse(free.isAdFree())
    }

    @Test
    fun `plus pro business hierarchy unlocks expected entitlements`() {
        val now = 1_750_000_000_000L
        val future = now + 86_400_000L

        val plus = VerifiedEntitlements(
            uid = "u_plus",
            tier = SubscriptionTier.PLUS,
            status = SubscriptionLifecycleStatus.ACTIVE,
            expiresAt = future,
            adFree = true
        )
        assertTrue(plus.isAdFree(now))
        assertTrue(plus.hasFeature(MonetizationFeature.PREMIUM_THEMES, now))
        assertTrue(plus.hasFeature(MonetizationFeature.ENCRYPTED_BACKUP, now))
        assertFalse(plus.hasFeature(MonetizationFeature.PRIORITY_SUPPORT, now))
        assertFalse(plus.hasFeature(MonetizationFeature.BUSINESS_PROFILE, now))

        val pro = VerifiedEntitlements(
            uid = "u_pro",
            tier = SubscriptionTier.PRO,
            status = SubscriptionLifecycleStatus.GRACE_PERIOD,
            expiresAt = future,
            adFree = true
        )
        assertTrue(pro.isAdFree(now))
        assertTrue(pro.hasFeature(MonetizationFeature.PREMIUM_THEMES, now))
        assertTrue(pro.hasFeature(MonetizationFeature.HIGHER_STORAGE, now))
        assertTrue(pro.hasFeature(MonetizationFeature.PRIORITY_SUPPORT, now))
        assertFalse(pro.hasFeature(MonetizationFeature.STAFF_MANAGEMENT, now))

        val business = VerifiedEntitlements(
            uid = "u_biz",
            tier = SubscriptionTier.BUSINESS,
            status = SubscriptionLifecycleStatus.CANCELED_ACTIVE,
            expiresAt = future,
            adFree = true
        )
        assertTrue(business.isBusinessActive(now))
        assertTrue(business.hasFeature(MonetizationFeature.TEAM_INBOX, now))
        assertTrue(business.hasFeature(MonetizationFeature.AUTOMATED_REPLIES, now))
        assertTrue(business.hasFeature(MonetizationFeature.STAFF_MANAGEMENT, now))
    }

    @Test
    fun `on hold, expired, and revoked entitlements fail closed`() {
        val now = 1_750_000_000_000L
        val future = now + 86_400_000L

        val onHold = VerifiedEntitlements(
            uid = "u_hold",
            tier = SubscriptionTier.PRO,
            status = SubscriptionLifecycleStatus.ON_HOLD,
            expiresAt = future,
            adFree = true
        )
        assertFalse(onHold.isPaidEntitled(now))
        assertFalse(onHold.isAdFree(now))
        assertFalse(onHold.hasFeature(MonetizationFeature.HIGHER_STORAGE))

        val expired = VerifiedEntitlements(
            uid = "u_exp",
            tier = SubscriptionTier.PLUS,
            status = SubscriptionLifecycleStatus.ACTIVE,
            expiresAt = now - 1000L,
            adFree = true
        )
        assertFalse(expired.isPaidEntitled(now))

        val revoked = VerifiedEntitlements(
            uid = "u_rev",
            tier = SubscriptionTier.BUSINESS,
            status = SubscriptionLifecycleStatus.REVOKED,
            expiresAt = future,
            adFree = true
        )
        assertFalse(revoked.isBusinessActive(now))
    }

    @Test
    fun `ads are strictly blocked on private surfaces and for paid subscribers`() {
        val now = 1_750_000_000_000L
        val adConfig = AdConfiguration(
            enabled = true,
            discoverPeopleEnabled = true,
            businessDiscoveryEnabled = true,
            requireUmpConsent = true,
            nonPersonalizedFallback = true
        )
        val consentOk = AdConsentPreferences(
            uid = "u_free",
            personalizedAdsConsent = false,
            umpConsentStatus = UmpConsentStatus.OBTAINED,
            canRequestAds = true,
            nonPersonalizedOnly = true
        )
        val freeUser = VerifiedEntitlements(
            uid = "u_free",
            tier = SubscriptionTier.FREE,
            status = SubscriptionLifecycleStatus.FREE,
            adFree = false
        )
        val plusUser = VerifiedEntitlements(
            uid = "u_plus",
            tier = SubscriptionTier.PLUS,
            status = SubscriptionLifecycleStatus.ACTIVE,
            expiresAt = now + 100000L,
            adFree = true
        )

        // Helper evaluation without Android Context side-effects
        assertFalse(AdSurface.PRIVATE_CHATS.isAllowed)
        assertFalse(AdSurface.VAULT.isAllowed)
        assertFalse(AdSurface.CALLS.isAllowed)
        assertFalse(AdSurface.SECURITY_DIALOGS.isAllowed)
        assertFalse(AdSurface.NOTIFICATION_PREVIEWS.isAllowed)
        assertTrue(AdSurface.DISCOVER_PEOPLE.isAllowed)
        assertTrue(AdSurface.BUSINESS_DISCOVERY.isAllowed)

        assertTrue(adConfig.enabled)
        assertTrue(consentOk.canRequestAds)
        assertFalse(freeUser.isAdFree(now))
        assertTrue(plusUser.isAdFree(now))
        assertEquals("zerotrace_plus", SubscriptionTier.PLUS.productId)
        assertEquals("zerotrace_pro", SubscriptionTier.PRO.productId)
        assertEquals("zerotrace_business", SubscriptionTier.BUSINESS.productId)

        val member = BusinessMember(
            uid = "uid_member_internal",
            businessId = "biz_1",
            role = BusinessRole.AGENT,
            status = "ACTIVE",
            displayName = "Sarah Agent",
            publicHandle = "@sarah.agent"
        )
        assertEquals("Sarah Agent", member.displayName)
        assertEquals("@sarah.agent", member.publicHandle)
    }
}
