package com.connect.chat.data.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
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
import com.connect.chat.data.firebase.FirebaseRelayManager
import com.connect.chat.data.local.models.SubscriptionPlan
import com.connect.chat.data.local.models.SubscriptionSource
import com.connect.chat.data.local.models.SubscriptionStatus
import com.connect.chat.data.local.models.UserSubscription
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ProPackUiInfo(
    val plan: SubscriptionPlan,
    val productId: String,
    val title: String,
    val subtitle: String,
    val fallbackPrice: String,
    val formattedPrice: String,
    val offerToken: String?,
    val productDetails: ProductDetails?,
    val badge: String? = null
)

class ProSubscriptionManager(
    private val context: Context,
    private val firebaseRelay: FirebaseRelayManager,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) : PurchasesUpdatedListener {

    companion object {
        private const val TAG = "ProSubscriptionManager"
        const val PRODUCT_MONTHLY = "zerotrace_pro_monthly"
        const val PRODUCT_YEARLY = "zerotrace_pro_yearly"
    }

    private val _billingReady = MutableStateFlow(false)
    val billingReady = _billingReady.asStateFlow()

    private val _billingMessage = MutableStateFlow<String?>(null)
    val billingMessage = _billingMessage.asStateFlow()

    private val _isPurchasing = MutableStateFlow(false)
    val isPurchasing = _isPurchasing.asStateFlow()

    private val _packOptions = MutableStateFlow(defaultPackOptions())
    val packOptions = _packOptions.asStateFlow()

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
            Log.w(TAG, "BillingClient init warning: ${t.message}")
            _billingReady.value = false
        }
    }

    private fun startConnection(client: BillingClient) {
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _billingReady.value = true
                    queryProductDetails()
                    queryActivePurchases()
                } else {
                    _billingReady.value = false
                    Log.w(TAG, "Billing setup error (${billingResult.responseCode}): ${billingResult.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                _billingReady.value = false
            }
        })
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
            queryActivePurchases()
        }
        firebaseRelay.refreshCurrentUserControlState()
    }

    fun clearMessage() {
        _billingMessage.value = null
    }

    fun queryProductDetails() {
        val client = billingClient ?: return
        if (!client.isReady) return

        val products = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_YEARLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(products)
            .build()

        client.queryProductDetailsAsync(params) { result, productDetailsResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.w(TAG, "Product query failed: ${result.debugMessage}")
                return@queryProductDetailsAsync
            }
            val list = productDetailsResult.productDetailsList
            val byId = list.associateBy { it.productId }
            _packOptions.value = listOf(
                buildPackOption(
                    plan = SubscriptionPlan.PRO_MONTHLY,
                    productId = PRODUCT_MONTHLY,
                    title = "ZeroTrace Pro Monthly",
                    subtitle = "Encrypted Vault, HD Video Calls, Live Text & Custom Themes",
                    fallbackPrice = "$4.99 / month",
                    details = byId[PRODUCT_MONTHLY],
                    badge = "MONTHLY"
                ),
                buildPackOption(
                    plan = SubscriptionPlan.PRO_YEARLY,
                    productId = PRODUCT_YEARLY,
                    title = "ZeroTrace Pro Yearly",
                    subtitle = "Full Pro access billed annually — save 33% vs monthly",
                    fallbackPrice = "$39.99 / year",
                    details = byId[PRODUCT_YEARLY],
                    badge = "BEST VALUE • YEARLY"
                )
            )
        }
    }

    fun queryActivePurchases() {
        val client = billingClient ?: return
        if (!client.isReady) return

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        client.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                processPurchases(purchases, fromRestore = true)
            }
        }
    }

    fun launchSubscriptionFlow(activity: Activity, pack: ProPackUiInfo) {
        val client = billingClient
        if (client == null || !client.isReady) {
            _billingMessage.value = "Google Play Billing is unavailable on this device. Ask a Super Admin to grant a Monthly/Yearly pack or sign in with Google Play."
            return
        }
        val details = pack.productDetails
        val offerToken = pack.offerToken
        if (details == null || offerToken.isNullOrBlank()) {
            _billingMessage.value = "Subscription product '${pack.productId}' is not yet configured in Google Play Console. A Super Admin can still grant Pro access directly."
            return
        }

        _isPurchasing.value = true
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()

        val launchResult = client.launchBillingFlow(activity, flowParams)
        if (launchResult.responseCode != BillingClient.BillingResponseCode.OK) {
            _isPurchasing.value = false
            _billingMessage.value = "Unable to open Google Play checkout (${launchResult.debugMessage})."
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        _isPurchasing.value = false
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (!purchases.isNullOrEmpty()) {
                    processPurchases(purchases, fromRestore = false)
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _billingMessage.value = "Subscription checkout canceled."
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                queryActivePurchases()
                _billingMessage.value = "You already own a Pro subscription. Syncing entitlement..."
            }
            else -> {
                _billingMessage.value = "Play Billing error: ${billingResult.debugMessage.ifBlank { "code ${billingResult.responseCode}" }}"
            }
        }
    }

    private fun processPurchases(purchases: List<Purchase>, fromRestore: Boolean) {
        val client = billingClient
        val activePurchase = purchases.firstOrNull { purchase ->
            purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                (PRODUCT_YEARLY in purchase.products || PRODUCT_MONTHLY in purchase.products)
        }

        if (activePurchase == null) {
            if (fromRestore && firebaseRelay.currentUserSubscription.value.source == SubscriptionSource.PLAY_BILLING) {
                firebaseRelay.syncPlaySubscription(
                    UserSubscription(
                        plan = SubscriptionPlan.FREE,
                        status = SubscriptionStatus.EXPIRED,
                        source = SubscriptionSource.PLAY_BILLING,
                        productId = "",
                        expiresAt = 0L,
                        updatedAt = System.currentTimeMillis(),
                        updatedBy = "play_billing"
                    )
                )
            }
            return
        }

        if (!activePurchase.isAcknowledged && client != null && client.isReady) {
            val ackParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(activePurchase.purchaseToken)
                .build()
            client.acknowledgePurchase(ackParams) { result ->
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    Log.w(TAG, "Acknowledge warning: ${result.debugMessage}")
                }
            }
        }

        val isYearly = PRODUCT_YEARLY in activePurchase.products
        val plan = if (isYearly) SubscriptionPlan.PRO_YEARLY else SubscriptionPlan.PRO_MONTHLY
        val productId = if (isYearly) PRODUCT_YEARLY else PRODUCT_MONTHLY
        val durationMs = if (isYearly) 365L * 24 * 60 * 60 * 1000L else 30L * 24 * 60 * 60 * 1000L
        val estimatedExpiry = activePurchase.purchaseTime + durationMs

        scope.launch {
            firebaseRelay.syncPlaySubscription(
                UserSubscription(
                    plan = plan,
                    status = SubscriptionStatus.ACTIVE,
                    source = SubscriptionSource.PLAY_BILLING,
                    productId = productId,
                    expiresAt = estimatedExpiry,
                    updatedAt = System.currentTimeMillis(),
                    updatedBy = "play_billing",
                    note = "Play Store ${plan.label}"
                )
            )
            _billingMessage.value = "Activated ${plan.label}!"
        }
    }

    private fun buildPackOption(
        plan: SubscriptionPlan,
        productId: String,
        title: String,
        subtitle: String,
        fallbackPrice: String,
        details: ProductDetails?,
        badge: String
    ): ProPackUiInfo {
        val offer = details?.subscriptionOfferDetails?.firstOrNull()
        val phase = offer?.pricingPhases?.pricingPhaseList?.lastOrNull()
        val formattedPrice = phase?.formattedPrice?.takeIf { it.isNotBlank() } ?: fallbackPrice
        return ProPackUiInfo(
            plan = plan,
            productId = productId,
            title = details?.name?.takeIf { it.isNotBlank() } ?: title,
            subtitle = details?.description?.takeIf { it.isNotBlank() } ?: subtitle,
            fallbackPrice = fallbackPrice,
            formattedPrice = formattedPrice,
            offerToken = offer?.offerToken,
            productDetails = details,
            badge = badge
        )
    }

    private fun defaultPackOptions(): List<ProPackUiInfo> = listOf(
        ProPackUiInfo(
            plan = SubscriptionPlan.PRO_MONTHLY,
            productId = PRODUCT_MONTHLY,
            title = "ZeroTrace Pro Monthly",
            subtitle = "Encrypted Vault, HD Video Calls, Live Text & Custom Themes",
            fallbackPrice = "$4.99 / month",
            formattedPrice = "$4.99 / month",
            offerToken = null,
            productDetails = null,
            badge = "MONTHLY"
        ),
        ProPackUiInfo(
            plan = SubscriptionPlan.PRO_YEARLY,
            productId = PRODUCT_YEARLY,
            title = "ZeroTrace Pro Yearly",
            subtitle = "Full Pro access billed annually — save 33% vs monthly",
            fallbackPrice = "$39.99 / year",
            formattedPrice = "$39.99 / year",
            offerToken = null,
            productDetails = null,
            badge = "BEST VALUE • YEARLY"
        )
    )
}
