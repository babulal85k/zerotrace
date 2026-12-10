package com.connect.chat.monetization

import android.util.Log
import com.connect.chat.monetization.model.AdConfiguration
import com.connect.chat.monetization.model.AdSurface
import com.connect.chat.monetization.model.BillingCycle
import com.connect.chat.monetization.model.BusinessAccount
import com.connect.chat.monetization.model.BusinessMember
import com.connect.chat.monetization.model.BusinessRole
import com.connect.chat.monetization.model.EntitlementSource
import com.connect.chat.monetization.model.MonetizationFeature
import com.connect.chat.monetization.model.PlanCatalogEntry
import com.connect.chat.monetization.model.PublicBusinessListing
import com.connect.chat.monetization.model.SubscriptionLifecycleStatus
import com.connect.chat.monetization.model.SubscriptionRecord
import com.connect.chat.monetization.model.SubscriptionTier
import com.connect.chat.monetization.model.VerifiedEntitlements
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Centralized server-verified entitlement service.
 * Never allows clients to self-write entitlements or purchase verification results.
 */
class EntitlementService(
    private val backendClient: MonetizationBackendClient,
    private val firestoreProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() },
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    companion object {
        private const val TAG = "EntitlementService"
    }

    private val _entitlements = MutableStateFlow(VerifiedEntitlements())
    val entitlements = _entitlements.asStateFlow()

    private val _subscription = MutableStateFlow(SubscriptionRecord())
    val subscription = _subscription.asStateFlow()

    private val _catalog = MutableStateFlow(defaultLocalCatalogMetadata())
    val catalog = _catalog.asStateFlow()

    private val _adConfiguration = MutableStateFlow(AdConfiguration())
    val adConfiguration = _adConfiguration.asStateFlow()

    private val _businessAccount = MutableStateFlow<BusinessAccount?>(null)
    val businessAccount = _businessAccount.asStateFlow()

    private val _businessMembers = MutableStateFlow<List<BusinessMember>>(emptyList())
    val businessMembers = _businessMembers.asStateFlow()

    private var activeUid: String = ""
    private var entitlementsListener: ListenerRegistration? = null
    private var subscriptionListener: ListenerRegistration? = null
    private var adConfigListener: ListenerRegistration? = null
    private var businessListener: ListenerRegistration? = null
    private var businessMembersListener: ListenerRegistration? = null
    private var observedBusinessId: String = ""

    fun onUserAuthenticated(uid: String, isSuperAdmin: Boolean) {
        if (uid.isBlank() || isSuperAdmin) {
            onUserSignedOut()
            return
        }
        if (activeUid == uid && entitlementsListener != null) {
            return
        }
        onUserSignedOut()
        activeUid = uid
        attachFirestoreListeners(uid)
        scope.launch {
            refreshCatalog()
            refreshFromBackend()
        }
    }

    fun onUserSignedOut() {
        activeUid = ""
        observedBusinessId = ""
        entitlementsListener?.remove()
        subscriptionListener?.remove()
        adConfigListener?.remove()
        businessListener?.remove()
        businessMembersListener?.remove()
        entitlementsListener = null
        subscriptionListener = null
        adConfigListener = null
        businessListener = null
        businessMembersListener = null
        _entitlements.value = VerifiedEntitlements()
        _subscription.value = SubscriptionRecord()
        _businessAccount.value = null
        _businessMembers.value = emptyList()
    }

    fun hasFeature(feature: MonetizationFeature): Boolean = _entitlements.value.hasFeature(feature)

    fun isPaidEntitled(): Boolean = _entitlements.value.isPaidEntitled()

    fun isAdFree(): Boolean = _entitlements.value.isAdFree()

    fun currentTier(): SubscriptionTier = _entitlements.value.tier

    fun canShowAdsOn(surface: AdSurface): Boolean {
        if (!surface.isAllowed) return false
        val cfg = _adConfiguration.value
        if (!cfg.enabled) return false
        if (_entitlements.value.isAdFree()) return false
        return when (surface) {
            AdSurface.DISCOVER_PEOPLE -> cfg.discoverPeopleEnabled
            AdSurface.BUSINESS_DISCOVERY -> cfg.businessDiscoveryEnabled
            else -> false
        }
    }

    private fun attachFirestoreListeners(uid: String) {
        runCatching {
            val db = firestoreProvider()
            entitlementsListener = db.document("users/$uid/monetization/entitlements")
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "Entitlements listener warning: ${err.message}")
                        return@addSnapshotListener
                    }
                    if (snap != null && snap.exists()) {
                        val parsed = parseEntitlementsMap(snap.data.orEmpty())
                        _entitlements.value = parsed
                        attachBusinessListenerIfNeeded(parsed.businessId)
                    }
                }

            subscriptionListener = db.document("users/$uid/monetization/subscription")
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "Subscription listener warning: ${err.message}")
                        return@addSnapshotListener
                    }
                    if (snap != null && snap.exists()) {
                        _subscription.value = parseSubscriptionMap(snap.data.orEmpty())
                    }
                }

            adConfigListener = db.document("adConfiguration/global")
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "AdConfig listener warning: ${err.message}")
                        return@addSnapshotListener
                    }
                    if (snap != null && snap.exists()) {
                        _adConfiguration.value = parseAdConfigMap(snap.data.orEmpty())
                    }
                }
        }.onFailure { err ->
            Log.w(TAG, "Unable to attach Firestore listeners: ${err.message}")
        }
    }

    private fun attachBusinessListenerIfNeeded(businessId: String) {
        if (businessId.isBlank()) {
            observedBusinessId = ""
            businessListener?.remove()
            businessMembersListener?.remove()
            businessListener = null
            businessMembersListener = null
            _businessAccount.value = null
            _businessMembers.value = emptyList()
            return
        }
        if (observedBusinessId == businessId && businessListener != null) return
        observedBusinessId = businessId
        businessListener?.remove()
        businessMembersListener?.remove()

        runCatching {
            val db = firestoreProvider()
            businessListener = db.document("businesses/$businessId")
                .addSnapshotListener { snap, _ ->
                    if (snap != null && snap.exists()) {
                        _businessAccount.value = parseBusinessMap(snap.data.orEmpty())
                    }
                }
            businessMembersListener = db.collection("businesses/$businessId/members")
                .addSnapshotListener { snap, _ ->
                    if (snap != null) {
                        _businessMembers.value = snap.documents.mapNotNull { d ->
                            parseBusinessMemberMap(d.data.orEmpty())
                        }
                    }
                }
        }
    }

    suspend fun refreshCatalog(): Result<List<PlanCatalogEntry>> {
        val res = backendClient.getSubscriptionCatalog()
        return res.map { json ->
            val plansArr = json.optJSONArray("plans") ?: JSONArray()
            val parsed = (0 until plansArr.length()).mapNotNull { idx ->
                plansArr.optJSONObject(idx)?.let(::parseCatalogEntryJson)
            }.sortedBy { it.sortOrder }
            if (parsed.isNotEmpty()) {
                _catalog.value = parsed
            }
            json.optJSONObject("adConfiguration")?.let { adObj ->
                _adConfiguration.value = parseAdConfigJson(adObj)
            }
            _catalog.value
        }
    }

    suspend fun refreshFromBackend(): Result<VerifiedEntitlements> {
        val res = backendClient.getSubscriptionStatus()
        return res.map { json ->
            applyServerStatusPayload(json)
            _entitlements.value
        }
    }

    suspend fun createBusinessAccount(
        name: String,
        category: String,
        description: String,
        supportEmail: String,
        isPublic: Boolean
    ): Result<BusinessAccount> {
        return backendClient.createBusinessAccount(name, category, description, supportEmail, isPublic)
            .map { json ->
                val biz = parseBusinessJson(json.optJSONObject("business") ?: JSONObject())
                _businessAccount.value = biz
                refreshFromBackend()
                biz
            }
    }

    suspend fun inviteBusinessMember(
        businessId: String,
        targetUid: String = "",
        targetEmail: String = "",
        role: BusinessRole = BusinessRole.AGENT,
        targetUsername: String = ""
    ): Result<String> {
        return backendClient.inviteBusinessMember(
            businessId = businessId,
            targetUid = targetUid,
            targetEmail = targetEmail,
            role = role.name,
            targetUsername = targetUsername
        ).map { json ->
            json.optJSONObject("invitation")?.optString("inviteId").orEmpty()
        }
    }

    suspend fun acceptBusinessInvitation(inviteId: String): Result<VerifiedEntitlements> {
        return backendClient.acceptBusinessInvitation(inviteId).map { json ->
            json.optJSONObject("entitlements")?.let { entJson ->
                val parsed = parseEntitlementsJson(entJson)
                _entitlements.value = parsed
                attachBusinessListenerIfNeeded(parsed.businessId)
            }
            refreshFromBackend()
            _entitlements.value
        }
    }

    suspend fun removeBusinessMember(businessId: String, memberUid: String): Result<Unit> {
        return backendClient.removeBusinessMember(businessId, memberUid).map {
            refreshFromBackend()
        }
    }

    suspend fun updateBusinessSettings(
        businessId: String,
        name: String? = null,
        category: String? = null,
        description: String? = null,
        supportEmail: String? = null,
        isPublic: Boolean? = null,
        autoReplyEnabled: Boolean? = null,
        autoReplyMessage: String? = null
    ): Result<BusinessAccount> {
        return backendClient.updateBusinessSettings(
            businessId = businessId,
            name = name,
            category = category,
            description = description,
            supportEmail = supportEmail,
            isPublic = isPublic,
            autoReplyEnabled = autoReplyEnabled,
            autoReplyMessage = autoReplyMessage
        ).map { json ->
            val biz = parseBusinessJson(json.optJSONObject("business") ?: JSONObject())
            _businessAccount.value = biz
            biz
        }
    }

    suspend fun listPublicBusinesses(query: String = ""): Result<List<PublicBusinessListing>> {
        return backendClient.listPublicBusinesses(query).map { json ->
            val arr = json.optJSONArray("businesses") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                PublicBusinessListing(
                    businessId = obj.optString("businessId"),
                    name = obj.optString("name"),
                    category = obj.optString("category", "General"),
                    description = obj.optString("description"),
                    verified = obj.optBoolean("verified", true),
                    autoReplyEnabled = obj.optBoolean("autoReplyEnabled", false)
                )
            }
        }
    }

    internal fun applyServerStatusPayload(json: JSONObject) {
        json.optJSONObject("entitlements")?.let { entJson ->
            val parsed = parseEntitlementsJson(entJson)
            _entitlements.value = parsed
            attachBusinessListenerIfNeeded(parsed.businessId)
        }
        json.optJSONObject("subscription")?.let { subJson ->
            _subscription.value = parseSubscriptionJson(subJson)
        }
        json.optJSONObject("adConfiguration")?.let { adJson ->
            _adConfiguration.value = parseAdConfigJson(adJson)
        }
        json.optJSONObject("business")?.let { bizJson ->
            _businessAccount.value = parseBusinessJson(bizJson)
            val membersArr = bizJson.optJSONArray("members") ?: JSONArray()
            _businessMembers.value = (0 until membersArr.length()).mapNotNull { i ->
                membersArr.optJSONObject(i)?.let(::parseBusinessMemberJson)
            }
        }
    }

    internal fun applyEntitlementsFromVerifyResponse(entJson: JSONObject) {
        val parsed = parseEntitlementsJson(entJson)
        _entitlements.value = parsed
        attachBusinessListenerIfNeeded(parsed.businessId)
    }

    fun parseEntitlementsMap(data: Map<String, Any?>): VerifiedEntitlements {
        val rawFeatures = (data["features"] as? Map<*, *>)?.entries
            ?.mapNotNull { (k, v) -> (k as? String)?.let { key -> key to (v as? Boolean ?: false) } }
            ?.toMap()
            ?: VerifiedEntitlements.defaultFreeFeatures()

        val basePlan = data["basePlanId"] as? String ?: ""
        val cycleRaw = data["billingCycle"] as? String ?: ""
        return VerifiedEntitlements(
            uid = data["uid"] as? String ?: "",
            tier = SubscriptionTier.fromString(data["tier"] as? String),
            status = SubscriptionLifecycleStatus.fromString(data["status"] as? String),
            source = EntitlementSource.fromString(data["source"] as? String),
            productId = data["productId"] as? String ?: "",
            basePlanId = basePlan,
            billingCycle = if (cycleRaw.isNotBlank() || basePlan.isNotBlank()) {
                BillingCycle.fromBasePlanId(cycleRaw.ifBlank { basePlan })
            } else null,
            expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: 0L,
            adFree = data["adFree"] as? Boolean ?: false,
            maxDevices = (data["maxDevices"] as? Number)?.toInt() ?: 1,
            storageQuotaMb = (data["storageQuotaMb"] as? Number)?.toLong() ?: 512L,
            businessId = data["businessId"] as? String ?: "",
            businessRole = data["businessRole"] as? String ?: "",
            activePromoGrantId = data["activePromoGrantId"] as? String ?: "",
            featureFlags = rawFeatures,
            verifiedByServer = data["verifiedByServer"] as? Boolean ?: false,
            computedAt = (data["computedAt"] as? Number)?.toLong() ?: 0L,
            schemaVersion = (data["schemaVersion"] as? Number)?.toInt() ?: 1
        )
    }

    private fun parseEntitlementsJson(obj: JSONObject): VerifiedEntitlements {
        val featuresObj = obj.optJSONObject("features")
        val flags = mutableMapOf<String, Boolean>()
        if (featuresObj != null) {
            val keys = featuresObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                flags[k] = featuresObj.optBoolean(k, false)
            }
        }
        val basePlan = obj.optString("basePlanId")
        val cycleRaw = obj.optString("billingCycle")
        return VerifiedEntitlements(
            uid = obj.optString("uid"),
            tier = SubscriptionTier.fromString(obj.optString("tier")),
            status = SubscriptionLifecycleStatus.fromString(obj.optString("status")),
            source = EntitlementSource.fromString(obj.optString("source")),
            productId = obj.optString("productId"),
            basePlanId = basePlan,
            billingCycle = if (cycleRaw.isNotBlank() || basePlan.isNotBlank()) {
                BillingCycle.fromBasePlanId(cycleRaw.ifBlank { basePlan })
            } else null,
            expiresAt = obj.optLong("expiresAt", 0L),
            adFree = obj.optBoolean("adFree", false),
            maxDevices = obj.optInt("maxDevices", 1),
            storageQuotaMb = obj.optLong("storageQuotaMb", 512L),
            businessId = obj.optString("businessId"),
            businessRole = obj.optString("businessRole"),
            activePromoGrantId = obj.optString("activePromoGrantId"),
            featureFlags = if (flags.isEmpty()) VerifiedEntitlements.defaultFreeFeatures() else flags,
            verifiedByServer = obj.optBoolean("verifiedByServer", false),
            computedAt = obj.optLong("computedAt", 0L),
            schemaVersion = obj.optInt("schemaVersion", 1)
        )
    }

    private fun parseSubscriptionMap(data: Map<String, Any?>): SubscriptionRecord {
        val basePlan = data["basePlanId"] as? String ?: ""
        val cycleRaw = data["billingCycle"] as? String ?: ""
        return SubscriptionRecord(
            uid = data["uid"] as? String ?: "",
            tier = SubscriptionTier.fromString(data["tier"] as? String),
            subscribedTier = SubscriptionTier.fromString(data["subscribedTier"] as? String),
            status = SubscriptionLifecycleStatus.fromString(data["status"] as? String),
            source = EntitlementSource.fromString(data["source"] as? String),
            productId = data["productId"] as? String ?: "",
            basePlanId = basePlan,
            billingCycle = if (cycleRaw.isNotBlank() || basePlan.isNotBlank()) {
                BillingCycle.fromBasePlanId(cycleRaw.ifBlank { basePlan })
            } else null,
            autoRenewEnabled = data["autoRenewEnabled"] as? Boolean ?: false,
            expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: 0L,
            latestOrderId = data["latestOrderId"] as? String ?: "",
            isTestPurchase = data["isTestPurchase"] as? Boolean ?: false,
            updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun parseSubscriptionJson(obj: JSONObject): SubscriptionRecord {
        val basePlan = obj.optString("basePlanId")
        val cycleRaw = obj.optString("billingCycle")
        return SubscriptionRecord(
            uid = obj.optString("uid"),
            tier = SubscriptionTier.fromString(obj.optString("tier")),
            subscribedTier = SubscriptionTier.fromString(obj.optString("subscribedTier")),
            status = SubscriptionLifecycleStatus.fromString(obj.optString("status")),
            source = EntitlementSource.fromString(obj.optString("source")),
            productId = obj.optString("productId"),
            basePlanId = basePlan,
            billingCycle = if (cycleRaw.isNotBlank() || basePlan.isNotBlank()) {
                BillingCycle.fromBasePlanId(cycleRaw.ifBlank { basePlan })
            } else null,
            autoRenewEnabled = obj.optBoolean("autoRenewEnabled", false),
            expiresAt = obj.optLong("expiresAt", 0L),
            latestOrderId = obj.optString("latestOrderId"),
            isTestPurchase = obj.optBoolean("isTestPurchase", false),
            updatedAt = obj.optLong("updatedAt", 0L)
        )
    }

    private fun parseAdConfigMap(data: Map<String, Any?>): AdConfiguration {
        val placements = data["placements"] as? Map<*, *>
        return AdConfiguration(
            enabled = data["enabled"] as? Boolean ?: false,
            discoverPeopleEnabled = placements?.get("discoverPeople") as? Boolean ?: true,
            businessDiscoveryEnabled = placements?.get("businessDiscovery") as? Boolean ?: true,
            frequencyCapPerHour = (data["frequencyCapPerHour"] as? Number)?.toInt() ?: 6,
            minIntervalSeconds = (data["minIntervalSeconds"] as? Number)?.toInt() ?: 45,
            nonPersonalizedFallback = data["nonPersonalizedFallback"] as? Boolean ?: true,
            requireUmpConsent = data["requireUmpConsent"] as? Boolean ?: true,
            updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun parseAdConfigJson(obj: JSONObject): AdConfiguration {
        val placements = obj.optJSONObject("placements")
        return AdConfiguration(
            enabled = obj.optBoolean("enabled", false),
            discoverPeopleEnabled = placements?.optBoolean("discoverPeople", true) ?: true,
            businessDiscoveryEnabled = placements?.optBoolean("businessDiscovery", true) ?: true,
            frequencyCapPerHour = obj.optInt("frequencyCapPerHour", 6),
            minIntervalSeconds = obj.optInt("minIntervalSeconds", 45),
            nonPersonalizedFallback = obj.optBoolean("nonPersonalizedFallback", true),
            requireUmpConsent = obj.optBoolean("requireUmpConsent", true),
            updatedAt = obj.optLong("updatedAt", 0L)
        )
    }

    private fun parseCatalogEntryJson(obj: JSONObject): PlanCatalogEntry {
        val basePlans = obj.optJSONArray("basePlans")?.let { arr ->
            (0 until arr.length()).map { arr.optString(it) }
        }.orEmpty()
        val features = obj.optJSONArray("features")?.let { arr ->
            (0 until arr.length()).map { arr.optString(it) }
        }.orEmpty()
        return PlanCatalogEntry(
            planId = obj.optString("planId"),
            tier = SubscriptionTier.fromString(obj.optString("tier")),
            productId = obj.optString("productId"),
            displayName = obj.optString("displayName"),
            tagline = obj.optString("tagline"),
            sortOrder = obj.optInt("sortOrder", 99),
            active = obj.optBoolean("active", true),
            isEnterpriseReady = obj.optBoolean("isEnterpriseReady", false),
            basePlans = basePlans,
            maxDevices = obj.optInt("maxDevices", 1),
            storageQuotaMb = obj.optLong("storageQuotaMb", 512L),
            seatLimit = obj.optInt("seatLimit", 1),
            adFree = obj.optBoolean("adFree", false),
            features = features
        )
    }

    private fun parseBusinessMap(data: Map<String, Any?>): BusinessAccount {
        val metrics = data["metrics"] as? Map<*, *>
        val members = (data["memberUids"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        return BusinessAccount(
            businessId = data["businessId"] as? String ?: "",
            ownerUid = data["ownerUid"] as? String ?: "",
            memberUids = members,
            name = data["name"] as? String ?: "",
            category = data["category"] as? String ?: "General",
            description = data["description"] as? String ?: "",
            supportEmail = data["supportEmail"] as? String ?: "",
            isPublic = data["isPublic"] as? Boolean ?: true,
            tier = SubscriptionTier.fromString(data["tier"] as? String),
            status = SubscriptionLifecycleStatus.fromString(data["status"] as? String),
            expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: 0L,
            seatLimit = (data["seatLimit"] as? Number)?.toInt() ?: 10,
            autoReplyEnabled = data["autoReplyEnabled"] as? Boolean ?: false,
            autoReplyMessage = data["autoReplyMessage"] as? String ?: "",
            customerCount = (metrics?.get("customerCount") as? Number)?.toInt() ?: 0,
            inboundConversations = (metrics?.get("inboundConversations") as? Number)?.toInt() ?: 0,
            autoRepliesSent = (metrics?.get("autoRepliesSent") as? Number)?.toInt() ?: 0,
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L,
            updatedAt = (data["updatedAt"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun parseBusinessJson(obj: JSONObject): BusinessAccount {
        val metrics = obj.optJSONObject("metrics")
        val arr = obj.optJSONArray("memberUids") ?: JSONArray()
        val members = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
        return BusinessAccount(
            businessId = obj.optString("businessId"),
            ownerUid = obj.optString("ownerUid"),
            memberUids = members,
            name = obj.optString("name"),
            category = obj.optString("category", "General"),
            description = obj.optString("description"),
            supportEmail = obj.optString("supportEmail"),
            isPublic = obj.optBoolean("isPublic", true),
            tier = SubscriptionTier.fromString(obj.optString("tier")),
            status = SubscriptionLifecycleStatus.fromString(obj.optString("status")),
            expiresAt = obj.optLong("expiresAt", 0L),
            seatLimit = obj.optInt("seatLimit", 10),
            autoReplyEnabled = obj.optBoolean("autoReplyEnabled", false),
            autoReplyMessage = obj.optString("autoReplyMessage"),
            customerCount = metrics?.optInt("customerCount", 0) ?: 0,
            inboundConversations = metrics?.optInt("inboundConversations", 0) ?: 0,
            autoRepliesSent = metrics?.optInt("autoRepliesSent", 0) ?: 0,
            createdAt = obj.optLong("createdAt", 0L),
            updatedAt = obj.optLong("updatedAt", 0L)
        )
    }

    private fun parseBusinessMemberMap(data: Map<String, Any?>): BusinessMember? {
        val uid = data["uid"] as? String ?: return null
        return BusinessMember(
            uid = uid,
            businessId = data["businessId"] as? String ?: "",
            role = BusinessRole.fromString(data["role"] as? String),
            status = data["status"] as? String ?: "ACTIVE",
            permissions = (data["permissions"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            joinedAt = (data["joinedAt"] as? Number)?.toLong() ?: 0L,
            displayName = data["displayName"] as? String ?: "",
            publicHandle = data["publicHandle"] as? String ?: ""
        )
    }

    private fun parseBusinessMemberJson(obj: JSONObject): BusinessMember? {
        val uid = obj.optString("uid").takeIf { it.isNotBlank() } ?: return null
        val permArr = obj.optJSONArray("permissions") ?: JSONArray()
        return BusinessMember(
            uid = uid,
            businessId = obj.optString("businessId"),
            role = BusinessRole.fromString(obj.optString("role")),
            status = obj.optString("status", "ACTIVE"),
            permissions = (0 until permArr.length()).map { permArr.optString(it) },
            joinedAt = obj.optLong("joinedAt", 0L),
            displayName = obj.optString("displayName"),
            publicHandle = obj.optString("publicHandle")
        )
    }

    private fun defaultLocalCatalogMetadata(): List<PlanCatalogEntry> = listOf(
        PlanCatalogEntry(
            planId = "free",
            tier = SubscriptionTier.FREE,
            productId = "",
            displayName = "ZeroTrace Free",
            tagline = "Basic messaging, voice/video calls, basic Vault & privacy.",
            sortOrder = 0,
            active = true,
            isEnterpriseReady = false,
            basePlans = emptyList(),
            maxDevices = 1,
            storageQuotaMb = 512L,
            seatLimit = 1,
            adFree = false,
            features = listOf(
                "Basic messaging",
                "Voice and video calls",
                "Basic Vault",
                "Essential privacy controls",
                "Invite friends",
                "Basic profile and status"
            )
        ),
        PlanCatalogEntry(
            planId = "plus",
            tier = SubscriptionTier.PLUS,
            productId = "zerotrace_plus",
            displayName = "ZeroTrace Plus",
            tagline = "Ad-free experience, premium themes, backup & extra devices.",
            sortOrder = 1,
            active = true,
            isEnterpriseReady = false,
            basePlans = listOf("monthly", "yearly"),
            maxDevices = 3,
            storageQuotaMb = 5120L,
            seatLimit = 1,
            adFree = true,
            features = listOf(
                "Ad-free experience",
                "Premium themes & customization",
                "Optional encrypted backup",
                "Additional device allowance (up to 3)",
                "Advanced file management"
            )
        ),
        PlanCatalogEntry(
            planId = "pro",
            tier = SubscriptionTier.PRO,
            productId = "zerotrace_pro",
            displayName = "ZeroTrace Pro",
            tagline = "Everything in Plus, higher storage, advanced backup & priority support.",
            sortOrder = 2,
            active = true,
            isEnterpriseReady = false,
            basePlans = listOf("monthly", "yearly"),
            maxDevices = 5,
            storageQuotaMb = 25600L,
            seatLimit = 1,
            adFree = true,
            features = listOf(
                "Everything in Plus (ad-free)",
                "Higher storage (25 GB)",
                "Advanced encrypted backup",
                "Premium profile options",
                "Priority support"
            )
        ),
        PlanCatalogEntry(
            planId = "business",
            tier = SubscriptionTier.BUSINESS,
            productId = "zerotrace_business",
            displayName = "ZeroTrace Business",
            tagline = "Business profile, team inbox, auto-replies, analytics & staff seats.",
            sortOrder = 3,
            active = true,
            isEnterpriseReady = false,
            basePlans = listOf("monthly", "yearly"),
            maxDevices = 10,
            storageQuotaMb = 102400L,
            seatLimit = 10,
            adFree = true,
            features = listOf(
                "Everything in Pro (ad-free)",
                "Verified Business profile",
                "Team inbox & customer management",
                "Automated replies",
                "Business analytics",
                "Staff management (up to 10 seats)"
            )
        )
    )
}
