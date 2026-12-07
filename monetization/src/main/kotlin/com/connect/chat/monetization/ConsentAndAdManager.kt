package com.connect.chat.monetization

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.monetization.model.AdConfiguration
import com.connect.chat.monetization.model.AdConsentPreferences
import com.connect.chat.monetization.model.AdEligibilityResult
import com.connect.chat.monetization.model.AdSurface
import com.connect.chat.monetization.model.UmpConsentStatus
import com.connect.chat.monetization.model.VerifiedEntitlements
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages Google User Messaging Platform (UMP) consent and Google AdMob eligibility.
 *
 * Strict architectural guarantees:
 * 1. Ads are NEVER shown inside private conversations, Vault, calls, security dialogs, or notification previews.
 * 2. Paid subscribers (Plus, Pro, Business, Enterprise) are 100% ad-free and never initialize AdMob.
 * 3. Ads only render when Super Admin enables adConfiguration AND UMP consent allows requesting ads.
 */
class ConsentAndAdManager(
    private val context: Context,
    private val entitlementService: EntitlementService,
    private val backendClient: MonetizationBackendClient,
    private val firestoreProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() },
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    companion object {
        private const val TAG = "ConsentAndAdManager"

        // Official Google AdMob Sample Banner Ad Unit ID for testing.
        // Replace with your production Ad Unit ID from AdMob Console before release.
        const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    }

    private val _consentPreferences = MutableStateFlow(AdConsentPreferences())
    val consentPreferences = _consentPreferences.asStateFlow()

    private val mobileAdsInitialized = AtomicBoolean(false)
    private val recentImpressionTimestamps = ArrayDeque<Long>()

    @Volatile
    private var activeUid: String = ""

    fun onUserAuthenticated(uid: String, isSuperAdmin: Boolean) {
        if (uid.isBlank() || isSuperAdmin) {
            activeUid = ""
            _consentPreferences.value = AdConsentPreferences()
            return
        }
        activeUid = uid
        loadLocalConsentSnapshot()
    }

    fun onUserSignedOut() {
        activeUid = ""
        _consentPreferences.value = AdConsentPreferences()
    }

    fun requestUmpConsentIfNeeded(activity: Activity) {
        if (entitlementService.isAdFree()) {
            // Ad-free users don't need ad consent prompts or AdMob SDK init
            return
        }
        runCatching {
            val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
            val params = ConsentRequestParameters.Builder().build()
            consentInfo.requestConsentInfoUpdate(
                activity,
                params,
                {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                        if (formError != null) {
                            Log.w(TAG, "UMP form error: ${formError.message}")
                        }
                        syncConsentState(consentInfo)
                    }
                    syncConsentState(consentInfo)
                },
                { requestError ->
                    Log.w(TAG, "UMP consent update failed: ${requestError.message}")
                    syncConsentState(consentInfo)
                }
            )
        }.onFailure { err ->
            Log.w(TAG, "UMP unavailable: ${err.message}")
        }
    }

    fun showPrivacyOptionsForm(activity: Activity, onComplete: (String?) -> Unit = {}) {
        runCatching {
            val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                syncConsentState(consentInfo)
                onComplete(formError?.message)
            }
        }.onFailure { err ->
            onComplete(err.message ?: "Privacy options unavailable.")
        }
    }

    private fun loadLocalConsentSnapshot() {
        runCatching {
            val consentInfo = UserMessagingPlatform.getConsentInformation(context)
            syncConsentState(consentInfo)
        }
    }

    private fun syncConsentState(consentInfo: ConsentInformation) {
        val status = when (consentInfo.consentStatus) {
            ConsentInformation.ConsentStatus.REQUIRED -> UmpConsentStatus.REQUIRED
            ConsentInformation.ConsentStatus.NOT_REQUIRED -> UmpConsentStatus.NOT_REQUIRED
            ConsentInformation.ConsentStatus.OBTAINED -> UmpConsentStatus.OBTAINED
            else -> UmpConsentStatus.UNKNOWN
        }
        val canRequest = consentInfo.canRequestAds()
        val privacyOptionsAvail =
            consentInfo.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        val personalized = status == UmpConsentStatus.OBTAINED && canRequest
        val nonPersonalizedOnly = !personalized

        val prefs = AdConsentPreferences(
            uid = activeUid,
            personalizedAdsConsent = personalized,
            umpConsentStatus = status,
            canRequestAds = canRequest,
            nonPersonalizedOnly = nonPersonalizedOnly,
            privacyOptionsAvailable = privacyOptionsAvail,
            updatedAt = System.currentTimeMillis()
        )
        _consentPreferences.value = prefs

        if (activeUid.isNotBlank()) {
            persistAdPreferencesToFirestore(activeUid, prefs)
        }
    }

    private fun persistAdPreferencesToFirestore(uid: String, prefs: AdConsentPreferences) {
        scope.launch {
            runCatching {
                val payload = mapOf(
                    "uid" to uid,
                    "personalizedAdsConsent" to prefs.personalizedAdsConsent,
                    "umpConsentStatus" to prefs.umpConsentStatus.name,
                    "nonPersonalizedOnly" to prefs.nonPersonalizedOnly,
                    "privacyOptionsAvailable" to prefs.privacyOptionsAvailable,
                    "updatedAt" to prefs.updatedAt,
                    "schemaVersion" to 1
                )
                firestoreProvider()
                    .document("users/$uid/monetization/adPreferences")
                    .set(payload)
            }.onFailure { err ->
                Log.w(TAG, "adPreferences sync warning: ${err.message}")
            }
        }
    }

    fun evaluateEligibility(
        surface: AdSurface,
        entitlements: VerifiedEntitlements = entitlementService.entitlements.value,
        adConfig: AdConfiguration = entitlementService.adConfiguration.value,
        consent: AdConsentPreferences = _consentPreferences.value,
        nowMillis: Long = System.currentTimeMillis()
    ): AdEligibilityResult {
        if (!surface.isAllowed) {
            return AdEligibilityResult(false, "Surface ${surface.placementKey} prohibits ads.", true)
        }
        if (!adConfig.enabled) {
            return AdEligibilityResult(false, "Ads disabled by Super Admin.", consent.nonPersonalizedOnly)
        }
        if (entitlements.isAdFree(nowMillis)) {
            return AdEligibilityResult(false, "Subscriber tier ${entitlements.tier.name} is ad-free.", true)
        }
        val placementAllowed = when (surface) {
            AdSurface.DISCOVER_PEOPLE -> adConfig.discoverPeopleEnabled
            AdSurface.BUSINESS_DISCOVERY -> adConfig.businessDiscoveryEnabled
            else -> false
        }
        if (!placementAllowed) {
            return AdEligibilityResult(false, "Placement disabled by Super Admin.", consent.nonPersonalizedOnly)
        }
        if (adConfig.requireUmpConsent && !consent.canRequestAds) {
            return AdEligibilityResult(false, "UMP consent pending or unavailable.", true)
        }

        // Frequency cap & cooldown checks
        synchronized(recentImpressionTimestamps) {
            val oneHourAgo = nowMillis - 3_600_000L
            while (recentImpressionTimestamps.isNotEmpty() && recentImpressionTimestamps.first() < oneHourAgo) {
                recentImpressionTimestamps.removeFirst()
            }
            if (recentImpressionTimestamps.size >= adConfig.frequencyCapPerHour) {
                return AdEligibilityResult(false, "Hourly frequency cap reached.", consent.nonPersonalizedOnly)
            }
            val last = recentImpressionTimestamps.lastOrNull()
            if (last != null && (nowMillis - last) < adConfig.minIntervalSeconds * 1000L) {
                return AdEligibilityResult(false, "Minimum ad interval cooldown active.", consent.nonPersonalizedOnly)
            }
        }

        return AdEligibilityResult(
            eligible = true,
            reason = "Eligible",
            nonPersonalizedOnly = consent.nonPersonalizedOnly || adConfig.nonPersonalizedFallback
        )
    }

    fun ensureMobileAdsInitializedIfEligible(surface: AdSurface): Boolean {
        val decision = evaluateEligibility(surface)
        if (!decision.eligible) return false
        if (mobileAdsInitialized.compareAndSet(false, true)) {
            runCatching { MobileAds.initialize(context.applicationContext) }
        }
        return true
    }

    fun buildAdRequest(nonPersonalizedOnly: Boolean): AdRequest {
        val builder = AdRequest.Builder()
        if (nonPersonalizedOnly) {
            val extras = Bundle().apply { putString("npa", "1") }
            builder.addNetworkExtrasBundle(AdMobAdapter::class.java, extras)
        }
        return builder.build()
    }

    fun recordAdImpression(surface: AdSurface) {
        if (!surface.isAllowed) return
        val now = System.currentTimeMillis()
        synchronized(recentImpressionTimestamps) {
            recentImpressionTimestamps.addLast(now)
        }
        scope.launch {
            backendClient.recordAdEvent(
                placement = surface.placementKey,
                eventType = "IMPRESSION"
            )
        }
    }

    fun recordAdClick(surface: AdSurface) {
        if (!surface.isAllowed) return
        scope.launch {
            backendClient.recordAdEvent(
                placement = surface.placementKey,
                eventType = "CLICK"
            )
        }
    }
}

@Composable
fun ZeroTraceSponsoredAdCard(
    surface: AdSurface,
    entitlementService: EntitlementService,
    adManager: ConsentAndAdManager,
    modifier: Modifier = Modifier,
    adUnitId: String = ConsentAndAdManager.TEST_BANNER_AD_UNIT_ID,
    cardColor: Color = Color(0xFF0E1D33),
    borderColor: Color = Color(0xFF23395D),
    primaryTextColor: Color = Color(0xFFEAF2FF),
    secondaryTextColor: Color = Color(0xFF8FA8C8),
    accentColor: Color = Color(0xFF0878F9)
) {
    // Hard architectural guard: never render on blocked surfaces
    if (!surface.isAllowed) return

    val entitlements by entitlementService.entitlements.collectAsStateWithLifecycle()
    val adConfig by entitlementService.adConfiguration.collectAsStateWithLifecycle()
    val consent by adManager.consentPreferences.collectAsStateWithLifecycle()

    val decision = remember(surface, entitlements, adConfig, consent) {
        adManager.evaluateEligibility(
            surface = surface,
            entitlements = entitlements,
            adConfig = adConfig,
            consent = consent
        )
    }

    if (!decision.eligible) return

    val context = LocalContext.current
    val initialized = remember(surface, decision.eligible) {
        adManager.ensureMobileAdsInitializedIfEligible(surface)
    }
    if (!initialized) return

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardColor,
        border = BorderStroke(0.8.dp, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "Sponsored • Ad",
                        color = accentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = if (decision.nonPersonalizedOnly) "Non-personalized" else "AdMob",
                    color = secondaryTextColor,
                    fontSize = 10.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            val adView = remember(adUnitId, decision.nonPersonalizedOnly) {
                AdView(context).apply {
                    setAdSize(AdSize.BANNER)
                    this.adUnitId = adUnitId
                    adListener = object : AdListener() {
                        override fun onAdImpression() {
                            adManager.recordAdImpression(surface)
                        }

                        override fun onAdClicked() {
                            adManager.recordAdClick(surface)
                        }
                    }
                    loadAd(adManager.buildAdRequest(decision.nonPersonalizedOnly))
                }
            }

            DisposableEffect(adView) {
                onDispose { adView.destroy() }
            }

            AndroidView(
                factory = { adView },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            )

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Upgrade to Plus or Pro for an ad-free ZeroTrace experience.",
                color = primaryTextColor.copy(alpha = 0.72f),
                fontSize = 10.5.sp
            )
        }
    }
}
