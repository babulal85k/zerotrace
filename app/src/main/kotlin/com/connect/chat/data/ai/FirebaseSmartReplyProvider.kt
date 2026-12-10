package com.connect.chat.data.ai

import android.util.Log
import com.connect.chat.data.firebase.FirebaseTransitConfig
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

data class SmartReplyHttpResponse(
    val statusCode: Int,
    val body: String
)

interface SmartReplyHttpTransport {
    suspend fun postJson(
        url: String,
        bodyJson: String,
        bearerToken: String,
        appCheckToken: String?
    ): SmartReplyHttpResponse
}

class UrlConnectionSmartReplyTransport : SmartReplyHttpTransport {
    override suspend fun postJson(
        url: String,
        bodyJson: String,
        bearerToken: String,
        appCheckToken: String?
    ): SmartReplyHttpResponse = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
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
            SmartReplyHttpResponse(code, body)
        } finally {
            conn.disconnect()
        }
    }
}

class FirebaseSmartReplyProvider(
    private val functionsBaseUrl: String = FirebaseTransitConfig().functionsBaseUrl,
    private val idTokenProvider: suspend () -> String? = {
        val user = FirebaseAuth.getInstance().currentUser
        user?.getIdToken(false)?.await()?.token
    },
    private val appCheckTokenProvider: suspend () -> String? = {
        runCatching {
            FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
        }.getOrNull()
    },
    private val transport: SmartReplyHttpTransport = UrlConnectionSmartReplyTransport()
) : SmartReplyProvider {

    companion object {
        private const val TAG = "SmartReplyProvider"
        private const val FUNCTION_NAME = "generateSmartReplies"
        private const val MAX_SUGGESTION_CHARS = 240
    }

    override val providerId: String = "firebase-gemini"

    override suspend fun generateReplies(request: SmartReplyRequest): Result<SmartReplyResponse> = runCatching {
        val idToken = idTokenProvider()?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in to use Cloud Smart Replies.")
        val appCheckToken = appCheckTokenProvider()

        val recentJson = JSONArray()
        request.recentMessages.forEach { ctx ->
            recentJson.put(
                JSONObject().apply {
                    put("role", ctx.role)
                    put("text", ctx.text)
                    put("timestamp", ctx.timestamp)
                }
            )
        }

        val payload = JSONObject().apply {
            put("conversationId", request.conversationId)
            put("peerId", request.peerId)
            put("style", request.style.apiValue)
            put("maxSuggestions", request.maxSuggestions.coerceIn(1, 3))
            put("recentMessages", recentJson)
        }

        val endpoint = "${functionsBaseUrl.trimEnd('/')}/$FUNCTION_NAME"
        val httpResponse = transport.postJson(
            url = endpoint,
            bodyJson = payload.toString(),
            bearerToken = idToken,
            appCheckToken = appCheckToken
        )

        val json = runCatching { JSONObject(httpResponse.body.ifBlank { "{}" }) }
            .getOrElse { throw IllegalStateException("Invalid response from Smart Reply service.") }

        if (httpResponse.statusCode !in 200..299) {
            val code = json.optString("code")
            val message = json.optString("error").ifBlank {
                when (httpResponse.statusCode) {
                    401 -> "Authentication required for Smart Replies."
                    403 -> "Access denied for this conversation."
                    429 -> "Smart Reply rate limit reached. Please try again shortly."
                    404 -> "Smart Reply Cloud Function is not deployed on this environment."
                    else -> "Smart Reply service unavailable (${httpResponse.statusCode})."
                }
            }
            // Never log private message content or prompt payloads
            Log.w(TAG, "Smart reply request rejected (status=${httpResponse.statusCode}, code=$code)")
            throw IllegalStateException(message)
        }

        val arr = json.optJSONArray("suggestions") ?: JSONArray()
        val parsed = buildList {
            for (i in 0 until arr.length()) {
                val text = arr.optString(i, "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(MAX_SUGGESTION_CHARS)
                if (text.isNotBlank()) {
                    add(text)
                }
            }
        }.distinct().take(request.maxSuggestions.coerceIn(1, 3))

        if (parsed.isEmpty()) {
            throw IllegalStateException("No smart reply suggestions returned.")
        }

        SmartReplyResponse(
            suggestions = parsed,
            model = json.optString("model", ""),
            provider = json.optString("provider", providerId),
            generatedAt = json.optLong("generatedAt", System.currentTimeMillis())
        )
    }
}
