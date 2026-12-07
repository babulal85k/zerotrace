package com.connect.chat

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.monetization.ConsentAndAdManager
import com.connect.chat.monetization.EntitlementService
import com.connect.chat.monetization.MonetizationBackendClient
import com.connect.chat.monetization.model.AdConfiguration
import com.connect.chat.monetization.model.AdConsentPreferences
import com.connect.chat.monetization.model.AdSurface
import com.connect.chat.monetization.model.SubscriptionLifecycleStatus
import com.connect.chat.monetization.model.SubscriptionTier
import com.connect.chat.monetization.model.UmpConsentStatus
import com.connect.chat.monetization.model.VerifiedEntitlements
import com.connect.chat.ui.theme.ConnectTheme
import com.connect.chat.ui.vault.VaultTabContent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonetizationAndroidTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var backendClient: MonetizationBackendClient
    private lateinit var entitlementService: EntitlementService
    private lateinit var adManager: ConsentAndAdManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        backendClient = MonetizationBackendClient("https://asia-southeast1-connect-cd680.cloudfunctions.net")
        entitlementService = EntitlementService(backendClient)
        adManager = ConsentAndAdManager(context, entitlementService, backendClient)
    }

    @Test
    fun adEligibility_enforcesSuperAdminToggle_adFreeSubscriptions_andBlockedSurfaces() {
        val now = 1_750_000_000_000L
        val future = now + 86_400_000L
        val freeEnt = VerifiedEntitlements(
            uid = "u_free",
            tier = SubscriptionTier.FREE,
            status = SubscriptionLifecycleStatus.FREE,
            adFree = false
        )
        val plusEnt = VerifiedEntitlements(
            uid = "u_plus",
            tier = SubscriptionTier.PLUS,
            status = SubscriptionLifecycleStatus.ACTIVE,
            expiresAt = future,
            adFree = true
        )
        val consentGranted = AdConsentPreferences(
            uid = "u_free",
            personalizedAdsConsent = false,
            umpConsentStatus = UmpConsentStatus.OBTAINED,
            canRequestAds = true,
            nonPersonalizedOnly = true
        )
        val configDisabled = AdConfiguration(enabled = false)
        val configEnabled = AdConfiguration(
            enabled = true,
            discoverPeopleEnabled = true,
            businessDiscoveryEnabled = true,
            requireUmpConsent = true,
            nonPersonalizedFallback = true
        )

        // Disabled by Super Admin -> blocked even on discovery
        assertFalse(
            adManager.evaluateEligibility(
                AdSurface.DISCOVER_PEOPLE,
                freeEnt,
                configDisabled,
                consentGranted,
                now
            ).eligible
        )

        // Paid subscriber -> 100% ad-free even when ads are enabled
        assertFalse(
            adManager.evaluateEligibility(
                AdSurface.DISCOVER_PEOPLE,
                plusEnt,
                configEnabled,
                consentGranted,
                now
            ).eligible
        )

        // Private surfaces -> strictly blocked even for Free users when ads are enabled
        listOf(
            AdSurface.PRIVATE_CHATS,
            AdSurface.VAULT,
            AdSurface.CALLS,
            AdSurface.SECURITY_DIALOGS,
            AdSurface.NOTIFICATION_PREVIEWS
        ).forEach { blocked ->
            assertFalse(
                adManager.evaluateEligibility(
                    blocked,
                    freeEnt,
                    configEnabled,
                    consentGranted,
                    now
                ).eligible
            )
        }

        // Allowed surface + Free user + Super Admin enabled + UMP ready -> eligible with NPA fallback
        val decision = adManager.evaluateEligibility(
            AdSurface.DISCOVER_PEOPLE,
            freeEnt,
            configEnabled,
            consentGranted,
            now
        )
        assertTrue(decision.eligible)
        assertTrue(decision.nonPersonalizedOnly)
    }

    @Test
    fun basicVault_rendersForFreeTierWithoutPaywallBlock() {
        val freeEntitlements = VerifiedEntitlements(
            uid = "u_free",
            tier = SubscriptionTier.FREE,
            status = SubscriptionLifecycleStatus.FREE,
            storageQuotaMb = 512L
        )

        composeTestRule.setContent {
            ConnectTheme {
                VaultTabContent(
                    storageStats = StorageStats(0, 0, 0, 0L, 0L),
                    entitlements = freeEntitlements,
                    onUpgradeToPro = {},
                    onClearCache = {},
                    onReseedSampleData = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Encrypted Local Vault").assertIsDisplayed()
        composeTestRule.onNodeWithText("Free • 512 MB quota").assertIsDisplayed()
    }
}
