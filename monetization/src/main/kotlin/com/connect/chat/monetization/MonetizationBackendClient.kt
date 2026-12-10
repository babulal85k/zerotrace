package com.connect.chat.monetization

import android.util.Log
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class HttpBackendResponse(
    val statusCode: Int,
    val body: String
)

interface BackendHttpTransport {
    suspend fun postJson(
        url: String,
        bodyJson: String,
        bearerToken: String,
        appCheckToken: String?
    ): HttpBackendResponse
}

class UrlConnectionBackendTransport : BackendHttpTransport {
    override suspend fun postJson(
        url: String,
        bodyJson: String,
        bearerToken: String,
        appCheckToken: String?
    ): HttpBackendResponse = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Authorization", "Bearer $bearerToken")
            if (!appCheckToken.isNullOrBlank()) {
                setRequestProperty("X-Firebase-AppCheck", appCheckToken)
            }
        }
        try {
            conn.outputStream.use { os ->
                os.write(bodyJson.toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader -> reader.readText() }
            }.orEmpty()
            HttpBackendResponse(code, body)
        } finally {
            conn.disconnect()
        }
    }
}

class BackendHttpException(
    val statusCode: Int,
    val errorCode: String,
    message: String
) : IllegalStateException(message)

class MonetizationBackendClient(
    private val functionsBaseUrl: String = DEFAULT_FUNCTIONS_BASE_URL,
    private val authProvider: () -> FirebaseAuth = { FirebaseAuth.getInstance() },
    private val appCheckTokenProvider: suspend () -> String? = {
        runCatching {
            FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
        }.getOrNull()
    },
    private val transport: BackendHttpTransport = UrlConnectionBackendTransport(),
    private val idTokenProvider: (suspend () -> String?)? = null
) {
    companion object {
        private const val TAG = "MonetizationBackend"
        const val DEFAULT_FUNCTIONS_BASE_URL = "https://asia-southeast1-connect-cd680.cloudfunctions.net"
    }

    suspend fun post(functionName: String, payload: JSONObject = JSONObject()): Result<JSONObject> {
        return runCatching {
            val idToken = if (idTokenProvider != null) {
                idTokenProvider.invoke()
                    ?: throw IllegalStateException("Sign in required for $functionName")
            } else {
                val user = authProvider().currentUser
                    ?: throw IllegalStateException("Sign in required for $functionName")
                user.getIdToken(false).await().token
                    ?: throw IllegalStateException("Missing Firebase ID token")
            }
            val appCheckToken = appCheckTokenProvider()
            val url = "${functionsBaseUrl.trimEnd('/')}/$functionName"

            val response = transport.postJson(
                url = url,
                bodyJson = payload.toString(),
                bearerToken = idToken,
                appCheckToken = appCheckToken
            )
            val json = runCatching { JSONObject(response.body.ifBlank { "{}" }) }.getOrDefault(JSONObject())
            if (response.statusCode !in 200..299) {
                val message = json.optString("error").ifBlank { "Backend error (${response.statusCode})" }
                val code = json.optString("code")
                runCatching { Log.w(TAG, "$functionName failed ($code / ${response.statusCode}): $message") }
                throw BackendHttpException(response.statusCode, code, message)
            }
            json
        }
    }

    suspend fun getSubscriptionCatalog(): Result<JSONObject> = post("getSubscriptionCatalog")

    suspend fun verifyPlayPurchase(
        purchaseToken: String,
        productId: String,
        basePlanId: String
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("purchaseToken", purchaseToken)
            put("productId", productId)
            put("basePlanId", basePlanId)
        }
        return post("verifyPlayPurchase", body)
    }

    suspend fun refreshEntitlements(): Result<JSONObject> = post("refreshEntitlements")

    suspend fun restorePurchases(purchases: List<Pair<String, String>>): Result<JSONObject> {
        val arr = JSONArray()
        purchases.forEach { (token, productId) ->
            arr.put(
                JSONObject().apply {
                    put("purchaseToken", token)
                    put("productId", productId)
                }
            )
        }
        val body = JSONObject().apply { put("purchases", arr) }
        return post("restorePurchases", body)
    }

    suspend fun getSubscriptionStatus(): Result<JSONObject> = post("getSubscriptionStatus")

    suspend fun createBusinessAccount(
        name: String,
        category: String,
        description: String,
        supportEmail: String,
        isPublic: Boolean
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("name", name)
            put("category", category)
            put("description", description)
            put("supportEmail", supportEmail)
            put("isPublic", isPublic)
        }
        return post("createBusinessAccount", body)
    }

    suspend fun inviteBusinessMember(
        businessId: String,
        targetUid: String = "",
        targetEmail: String = "",
        role: String = "AGENT",
        targetUsername: String = ""
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("businessId", businessId)
            if (targetUid.isNotBlank()) put("targetUid", targetUid)
            if (targetEmail.isNotBlank()) put("targetEmail", targetEmail)
            if (targetUsername.isNotBlank()) put("targetUsername", targetUsername)
            put("role", role)
        }
        return post("inviteBusinessMember", body)
    }

    suspend fun acceptBusinessInvitation(inviteId: String): Result<JSONObject> {
        val body = JSONObject().apply { put("inviteId", inviteId) }
        return post("acceptBusinessInvitation", body)
    }

    suspend fun removeBusinessMember(businessId: String, memberUid: String): Result<JSONObject> {
        val body = JSONObject().apply {
            put("businessId", businessId)
            put("memberUid", memberUid)
        }
        return post("removeBusinessMember", body)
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
    ): Result<JSONObject> {
        val updates = JSONObject().apply {
            name?.let { put("name", it) }
            category?.let { put("category", it) }
            description?.let { put("description", it) }
            supportEmail?.let { put("supportEmail", it) }
            isPublic?.let { put("isPublic", it) }
            autoReplyEnabled?.let { put("autoReplyEnabled", it) }
            autoReplyMessage?.let { put("autoReplyMessage", it) }
        }
        val body = JSONObject().apply {
            put("businessId", businessId)
            put("updates", updates)
        }
        return post("updateBusinessSettings", body)
    }

    suspend fun listPublicBusinesses(query: String = "", limit: Int = 25): Result<JSONObject> {
        val body = JSONObject().apply {
            put("query", query)
            put("limit", limit)
        }
        return post("listPublicBusinesses", body)
    }

    suspend fun recordAdEvent(
        placement: String,
        eventType: String,
        estimatedRevenueMicros: Long = 0L,
        currencyCode: String = "INR"
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("placement", placement)
            put("eventType", eventType)
            put("estimatedRevenueMicros", estimatedRevenueMicros)
            put("currencyCode", currencyCode)
        }
        return post("recordAdEvent", body)
    }

    suspend fun deleteUserAccount(): Result<JSONObject> = post("deleteUserAccount")
}
