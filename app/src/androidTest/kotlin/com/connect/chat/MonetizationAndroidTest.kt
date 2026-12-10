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

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import com.connect.chat.monetization.AdBannerSlotState
import com.connect.chat.monetization.ZeroTraceSponsoredAdCardShell
import org.junit.Assert.assertEquals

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

        // Debug builds use official Google test ad unit; release builds use production "search" unit
        assertEquals(
            ConsentAndAdManager.TEST_BANNER_AD_UNIT_ID,
            adManager.resolveBannerAdUnitId(
                productionAdUnitId = ConsentAndAdManager.SEARCH_BANNER_AD_UNIT_ID,
                isDebuggable = true
            )
        )
        assertEquals(
            "ca-app-pub-6830479124011405/9201484319",
            adManager.resolveBannerAdUnitId(
                productionAdUnitId = ConsentAndAdManager.SEARCH_BANNER_AD_UNIT_ID,
                isDebuggable = false
            )
        )
    }

    @Test
    fun structuralEligibility_staysTrueDuringImpressionCooldown_whileHardGuardsBlock() {
        val now = System.currentTimeMillis()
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
        val configEnabled = AdConfiguration(
            enabled = true,
            discoverPeopleEnabled = true,
            businessDiscoveryEnabled = true,
            requireUmpConsent = true,
            nonPersonalizedFallback = true,
            minIntervalSeconds = 120
        )

        // Recording an impression triggers cooldown for *new* mounts,
        // while structural eligibility stays true so active slots never collapse mid-session.
        adManager.recordAdImpression(AdSurface.DISCOVER_PEOPLE)
        assertFalse(
            adManager.evaluateEligibility(
                AdSurface.DISCOVER_PEOPLE,
                freeEnt,
                configEnabled,
                consentGranted,
                now
            ).eligible
        )
        assertTrue(
            adManager.isPlacementStructurallyEligible(
                AdSurface.DISCOVER_PEOPLE,
                freeEnt,
                configEnabled,
                consentGranted,
                now
            )
        )

        // Paid or disabled still fail closed structurally
        assertFalse(
            adManager.isPlacementStructurallyEligible(
                AdSurface.DISCOVER_PEOPLE,
                plusEnt,
                configEnabled,
                consentGranted,
                now
            )
        )
        assertFalse(
            adManager.isPlacementStructurallyEligible(
                AdSurface.DISCOVER_PEOPLE,
                freeEnt,
                configEnabled.copy(enabled = false),
                consentGranted,
                now
            )
        )
    }

    @Test
    fun adBannerCard_maintainsStableHeightAcrossLoadingLoadedUnavailableAndRefresh() {
        var slotState by mutableStateOf(AdBannerSlotState.LOADING)

        composeTestRule.setContent {
            ConnectTheme {
                Column {
                    Text(
                        text = "Anchor Above Ad",
                        modifier = Modifier.testTag("anchor_above")
                    )
                    ZeroTraceSponsoredAdCardShell(
                        slotState = slotState,
                        nonPersonalizedOnly = true,
                        modifier = Modifier.testTag("ad_shell")
                    )
                    Text(
                        text = "Anchor Below Ad",
                        modifier = Modifier.testTag("anchor_below")
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        val loadingAdBounds = composeTestRule.onNodeWithTag("ad_shell").getUnclippedBoundsInRoot()
        val loadingBelowBounds = composeTestRule.onNodeWithTag("anchor_below").getUnclippedBoundsInRoot()

        composeTestRule.runOnIdle { slotState = AdBannerSlotState.LOADED }
        composeTestRule.waitForIdle()
        val loadedAdBounds = composeTestRule.onNodeWithTag("ad_shell").getUnclippedBoundsInRoot()
        val loadedBelowBounds = composeTestRule.onNodeWithTag("anchor_below").getUnclippedBoundsInRoot()

        composeTestRule.runOnIdle { slotState = AdBannerSlotState.UNAVAILABLE }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Sponsored slot unavailable right now").assertIsDisplayed()
        val unavailableAdBounds = composeTestRule.onNodeWithTag("ad_shell").getUnclippedBoundsInRoot()
        val unavailableBelowBounds = composeTestRule.onNodeWithTag("anchor_below").getUnclippedBoundsInRoot()

        // Simulate AdMob auto-refresh cycle back to LOADED
        composeTestRule.runOnIdle { slotState = AdBannerSlotState.LOADING }
        composeTestRule.waitForIdle()
        val refreshAdBounds = composeTestRule.onNodeWithTag("ad_shell").getUnclippedBoundsInRoot()
        val refreshBelowBounds = composeTestRule.onNodeWithTag("anchor_below").getUnclippedBoundsInRoot()

        assertEquals(loadingAdBounds.top, loadedAdBounds.top)
        assertEquals(loadingAdBounds.bottom, loadedAdBounds.bottom)
        assertEquals(loadingAdBounds.top, unavailableAdBounds.top)
        assertEquals(loadingAdBounds.bottom, unavailableAdBounds.bottom)
        assertEquals(loadingAdBounds.top, refreshAdBounds.top)
        assertEquals(loadingAdBounds.bottom, refreshAdBounds.bottom)

        assertEquals(loadingBelowBounds.top, loadedBelowBounds.top)
        assertEquals(loadingBelowBounds.top, unavailableBelowBounds.top)
        assertEquals(loadingBelowBounds.top, refreshBelowBounds.top)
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
