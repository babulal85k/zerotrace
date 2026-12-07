package com.connect.chat.monetization

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.connect.chat.monetization.model.BillingCycle
import com.connect.chat.monetization.model.PlayOfferUiOption
import com.connect.chat.monetization.model.SubscriptionTier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Google Play Billing integration for ZeroTrace Plus, Pro, and Business subscriptions.
 * - Never trusts client purchase state as final entitlement authority.
 * - Always sends purchaseToken to backend verifyPlayPurchase / restorePurchases (subscriptionsv2).
 * - Never hardcodes localized checkout prices; reads formatted prices exclusively from ProductDetails.
 */
class PlayBillingManager(
    private val context: Context,
    private val backendClient: MonetizationBackendClient,
    private val entitlementService: EntitlementService,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) : PurchasesUpdatedListener {

    companion object {
        private const val TAG = "PlayBillingManager"
        const val PRODUCT_PLUS = "zerotrace_plus"
        const val PRODUCT_PRO = "zerotrace_pro"
        const val PRODUCT_BUSINESS = "zerotrace_business"
        val ALL_SUBSCRIPTION_PRODUCTS = listOf(PRODUCT_PLUS, PRODUCT_PRO, PRODUCT_BUSINESS)
    }

    private val _billingReady = MutableStateFlow(false)
    val billingReady = _billingReady.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage = _statusMessage.asStateFlow()

    private val _offers = MutableStateFlow<List<PlayOfferUiOption>>(emptyList())
    val offers = _offers.asStateFlow()

    private var productDetailsMap: Map<String, ProductDetails> = emptyMap()
    private var activePlayPurchase: Purchase? = null
    private var currentUid: String = ""
    private var pendingPurchaseCycleHint: BillingCycle? = null
    private var billingClient: BillingClient? = null

    fun initialize() {
        if (billingClient != null) return
        try {
            val client = BillingClient.newBuilder(context)
                .setListener(this)
                .enablePendingPurchases(
                    PendingPurchasesParams.newBuilder()
                        .enableOneTimeProducts()
                        .enablePrepaidPlans()
                        .build()
                )
                .enableAutoServiceReconnection()
                .build()
            billingClient = client
            startConnection(client)
        } catch (t: Throwable) {
            Log.w(TAG, "BillingClient init failed: ${t.message}")
            _billingReady.value = false
        }
    }

    fun onUserAuthenticated(uid: String) {
        currentUid = uid
        refresh()
    }

    fun onUserSignedOut() {
        currentUid = ""
        activePlayPurchase = null
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    fun refresh() {
        val client = billingClient ?: run {
            initialize()
            return
        }
        if (!client.isReady) {
            startConnection(client)
        } else {
            queryProductDetails()
            queryOwnedPurchases(fromUserRestore = false)
        }
        scope.launch {
            entitlementService.refreshCatalog()
            entitlementService.refreshFromBackend()
        }
    }

    fun restorePurchases() {
        val client = billingClient
        if (client == null || !client.isReady) {
            scope.launch {
                entitlementService.refreshFromBackend()
                _statusMessage.value = "Refreshed server subscription status."
            }
            return
        }
        _isBusy.value = true
        queryOwnedPurchases(fromUserRestore = true)
    }

    fun offerFor(tier: SubscriptionTier, cycle: BillingCycle): PlayOfferUiOption? {
        return _offers.value.firstOrNull { it.tier == tier && it.billingCycle == cycle }
    }

    fun launchSubscriptionFlow(activity: Activity, offer: PlayOfferUiOption) {
        val client = billingClient
        if (client == null || !client.isReady) {
            _statusMessage.value = "Google Play Billing is unavailable on this device."
            return
        }
        val details = productDetailsMap[offer.productId]
        val offerToken = offer.offerToken
        if (details == null || offerToken.isNullOrBlank()) {
            _statusMessage.value =
                "Pricing for ${offer.productId} (${offer.basePlanId}) is unavailable from Google Play Console."
            return
        }

        _isBusy.value = true
        pendingPurchaseCycleHint = offer.billingCycle

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()

        val flowBuilder = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))

        if (currentUid.isNotBlank()) {
            flowBuilder.setObfuscatedAccountId(currentUid)
        }

        val existing = activePlayPurchase
        if (existing != null && existing.purchaseState == Purchase.PurchaseState.PURCHASED && existing.purchaseToken.isNotBlank()) {
            val updateParams = BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                .setOldPurchaseToken(existing.purchaseToken)
                .setSubscriptionReplacementMode(
                    BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.WITH_TIME_PRORATION
                )
                .build()
            flowBuilder.setSubscriptionUpdateParams(updateParams)
        }

        val result = client.launchBillingFlow(activity, flowBuilder.build())
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _isBusy.value = false
            _statusMessage.value = "Unable to open Google Play checkout (${result.debugMessage})."
        }
    }

    fun openPlaySubscriptionManagement(context: Context, productId: String = "") {
        val uri = if (productId.isNotBlank()) {
            Uri.parse("https://play.google.com/store/account/subscriptions?sku=$productId&package=${context.packageName}")
        } else {
            Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun startConnection(client: BillingClient) {
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _billingReady.value = true
                    queryProductDetails()
                    queryOwnedPurchases(fromUserRestore = false)
                } else {
                    _billingReady.value = false
                    Log.w(TAG, "Billing setup failed (${billingResult.responseCode}): ${billingResult.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                _billingReady.value = false
            }
        })
    }

    private fun queryProductDetails() {
        val client = billingClient ?: return
        if (!client.isReady) return

        val products = ALL_SUBSCRIPTION_PRODUCTS.map { productId ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(productId)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(products)
            .build()

        client.queryProductDetailsAsync(params) { result, detailsResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.w(TAG, "queryProductDetails failed: ${result.debugMessage}")
                return@queryProductDetailsAsync
            }
            val list = detailsResult.productDetailsList
            productDetailsMap = list.associateBy { it.productId }
            _offers.value = extractOfferOptions(list)
        }
    }

    private fun extractOfferOptions(detailsList: List<ProductDetails>): List<PlayOfferUiOption> {
        val result = mutableListOf<PlayOfferUiOption>()
        for (details in detailsList) {
            val tier = SubscriptionTier.fromProductId(details.productId)
            if (tier == SubscriptionTier.FREE) continue
            val offerList = details.subscriptionOfferDetails.orEmpty()
            // Group by basePlanId, preferring introductory/promotional offer if present, else base plan offer
            val grouped = offerList.groupBy { it.basePlanId }
            for ((basePlanId, offersForBasePlan) in grouped) {
                val chosenOffer = offersForBasePlan.firstOrNull { !it.offerId.isNullOrBlank() }
                    ?: offersForBasePlan.firstOrNull()
                    ?: continue
                val phases = chosenOffer.pricingPhases.pricingPhaseList
                val recurringPhase = phases.lastOrNull() ?: continue
                val firstPhase = phases.firstOrNull() ?: recurringPhase
                val cycle = BillingCycle.fromBasePlanId(basePlanId)
                result.add(
                    PlayOfferUiOption(
                        tier = tier,
                        productId = details.productId,
                        basePlanId = basePlanId,
                        billingCycle = cycle,
                        offerId = chosenOffer.offerId,
                        offerToken = chosenOffer.offerToken,
                        formattedPrice = recurringPhase.formattedPrice,
                        billingPeriodIso = recurringPhase.billingPeriod,
                        isIntroductoryOffer = phases.size > 1 || firstPhase.priceAmountMicros < recurringPhase.priceAmountMicros,
                        priceAmountMicros = recurringPhase.priceAmountMicros,
                        priceCurrencyCode = recurringPhase.priceCurrencyCode
                    )
                )
            }
        }
        return result.sortedWith(compareBy<PlayOfferUiOption> { it.tier.rank }.thenBy { it.billingCycle.ordinal })
    }

    private fun queryOwnedPurchases(fromUserRestore: Boolean) {
        val client = billingClient ?: return
        if (!client.isReady) {
            _isBusy.value = false
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        client.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                _isBusy.value = false
                if (fromUserRestore) {
                    _statusMessage.value = "Unable to query Google Play purchases (${billingResult.debugMessage})."
                }
                return@queryPurchasesAsync
            }

            val relevant = purchases.filter { p -> p.products.any { it in ALL_SUBSCRIPTION_PRODUCTS } }
            activePlayPurchase = relevant.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED }

            if (fromUserRestore) {
                verifyAndSyncRestoredPurchases(relevant)
            } else {
                _isBusy.value = false
            }
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                if (list.isEmpty()) {
                    _isBusy.value = false
                    return
                }
                handleUpdatedPurchases(list)
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _isBusy.value = false
                _statusMessage.value = "Checkout canceled."
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                _statusMessage.value = "Subscription already owned. Restoring and verifying with server..."
                queryOwnedPurchases(fromUserRestore = true)
            }
            else -> {
                _isBusy.value = false
                _statusMessage.value = "Play Billing error: ${billingResult.debugMessage.ifBlank { "code ${billingResult.responseCode}" }}"
            }
        }
    }

    private fun handleUpdatedPurchases(purchases: List<Purchase>) {
        val pending = purchases.firstOrNull { it.purchaseState == Purchase.PurchaseState.PENDING }
        if (pending != null && purchases.none { it.purchaseState == Purchase.PurchaseState.PURCHASED }) {
            _isBusy.value = false
            _statusMessage.value = "Purchase is pending payment confirmation. Entitlements will unlock automatically once Google Play confirms payment."
            return
        }

        val purchased = purchases.firstOrNull {
            it.purchaseState == Purchase.PurchaseState.PURCHASED &&
                it.products.any { prod -> prod in ALL_SUBSCRIPTION_PRODUCTS }
        }
        if (purchased == null) {
            _isBusy.value = false
            return
        }

        activePlayPurchase = purchased
        val productId = purchased.products.firstOrNull { it in ALL_SUBSCRIPTION_PRODUCTS }.orEmpty()
        val basePlanId = pendingPurchaseCycleHint?.basePlanId ?: ""

        scope.launch {
            val verifyRes = backendClient.verifyPlayPurchase(
                purchaseToken = purchased.purchaseToken,
                productId = productId,
                basePlanId = basePlanId
            )
            _isBusy.value = false
            verifyRes.onSuccess { json ->
                json.optJSONObject("entitlements")?.let { entJson ->
                    entitlementService.applyEntitlementsFromVerifyResponse(entJson)
                }
                val tierLabel = json.optString("tier", "Subscription")
                _statusMessage.value = "Verified and activated $tierLabel!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Backend verification failed. Please retry Restore Purchases."
            }
        }
    }

    private fun verifyAndSyncRestoredPurchases(purchases: List<Purchase>) {
        scope.launch {
            val payload = purchases
                .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                .mapNotNull { purchase ->
                    val prod = purchase.products.firstOrNull { it in ALL_SUBSCRIPTION_PRODUCTS } ?: return@mapNotNull null
                    purchase.purchaseToken to prod
                }

            val res = backendClient.restorePurchases(payload)
            _isBusy.value = false
            res.onSuccess { json ->
                json.optJSONObject("entitlements")?.let { entJson ->
                    entitlementService.applyEntitlementsFromVerifyResponse(entJson)
                }
                val count = json.optInt("restoredCount", 0)
                _statusMessage.value = if (count > 0) {
                    "Restored and verified $count subscription(s)."
                } else {
                    "Subscription status synced with server."
                }
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Unable to verify restored purchases."
            }
        }
    }
}
