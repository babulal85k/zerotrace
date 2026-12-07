package com.connect.chat.data.invite

import com.connect.chat.data.local.models.InviteStatus
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class ParsedInviteInput(
    val token: String = "",
    val referralCode: String = ""
) {
    val isValid: Boolean
        get() = token.isNotBlank() || referralCode.isNotBlank()
}

object InviteTokenUtils {
    const val INVITE_WEB_HOST = "zerotrace.chat"
    const val INVITE_FIREBASE_HOST = "connect-cd680.web.app"
    const val PLAY_STORE_PACKAGE = "com.zerotrace.chat"
    private const val REFERRAL_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val secureRandom = SecureRandom()

    fun generateSecureToken(): String {
        val bytes = ByteArray(18) // 144 bits -> 24 URL-safe Base64 chars
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun generateReferralCode(): String {
        val chars = CharArray(8) {
            REFERRAL_ALPHABET[secureRandom.nextInt(REFERRAL_ALPHABET.length)]
        }
        val raw = String(chars)
        return "ZT-${raw.substring(0, 4)}-${raw.substring(4, 8)}"
    }

    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun hashToken(token: String): String = sha256Hex(token.trim())

    fun hashReferralCode(normalizedCode: String): String = sha256Hex("ref:$normalizedCode")

    fun hashContactRecipient(identifier: String): String {
        val clean = identifier.trim()
        val normalized = if (clean.contains("@")) {
            "email:${clean.lowercase()}"
        } else {
            val digits = clean.filter { it.isDigit() }
            val key = if (digits.length >= 10) digits.takeLast(10) else digits
            "phone:$key"
        }
        return sha256Hex("contact:$normalized")
    }

    fun normalizeToken(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length !in 16..128) return null
        if (!trimmed.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return null
        return trimmed
    }

    fun normalizeReferralCode(raw: String?): String? {
        val cleaned = raw?.trim()
            ?.uppercase()
            ?.replace(Regex("[^A-Z0-9]"), "")
            .orEmpty()
        val body = if (cleaned.startsWith("ZT") && cleaned.length == 10) {
            cleaned.substring(2)
        } else {
            cleaned
        }
        if (body.length != 8 || !body.all { it in 'A'..'Z' || it in '0'..'9' }) return null
        return "ZT-${body.substring(0, 4)}-${body.substring(4, 8)}"
    }

    /**
     * Builds the invitation URL containing ONLY the unguessable token.
     * Never includes phone numbers, email addresses, or user PII.
     */
    fun buildInviteUrl(token: String): String {
        val safeToken = normalizeToken(token) ?: token.trim()
        return "https://$INVITE_WEB_HOST/invite/$safeToken"
    }

    fun buildCustomSchemeInviteUrl(token: String): String {
        val safeToken = normalizeToken(token) ?: token.trim()
        return "zerotrace://invite?token=$safeToken"
    }

    fun buildPlayStoreInstallUrl(token: String, referralCode: String? = null): String {
        val referrerParts = buildList {
            normalizeToken(token)?.let { add("invite_token=$it") }
            normalizeReferralCode(referralCode)?.let { add("ref=$it") }
        }.joinToString("&")
        return if (referrerParts.isNotBlank()) {
            val encoded = URLEncoder.encode(referrerParts, "UTF-8")
            "https://play.google.com/store/apps/details?id=$PLAY_STORE_PACKAGE&referrer=$encoded"
        } else {
            "https://play.google.com/store/apps/details?id=$PLAY_STORE_PACKAGE"
        }
    }

    fun parsePlayInstallReferrer(referrerUrl: String?): ParsedInviteInput? {
        val raw = referrerUrl?.trim().orEmpty()
        if (raw.isBlank()) return null
        val params = parseQueryParams(raw)
        val token = normalizeToken(params["invite_token"] ?: params["token"]).orEmpty()
        val ref = normalizeReferralCode(params["ref"] ?: params["referral_code"] ?: params["code"]).orEmpty()
        val parsed = ParsedInviteInput(token = token, referralCode = ref)
        return if (parsed.isValid) parsed else null
    }

    fun parseInviteInput(rawInput: String?): ParsedInviteInput? {
        val raw = rawInput?.trim().orEmpty()
        if (raw.isBlank()) return null

        // 1. Check if input contains a URL (https://zerotrace.chat/invite/..., zerotrace://invite?..., play.google.com/...)
        val uriCandidate = extractFirstUriString(raw)
        if (uriCandidate != null) {
            runCatching { URI(uriCandidate) }.getOrNull()?.let { uri ->
                val scheme = uri.scheme?.lowercase().orEmpty()
                val host = uri.host?.lowercase().orEmpty()
                val queryParams = parseQueryParams(uri.rawQuery.orEmpty())

                if (scheme == "zerotrace" && host == "invite") {
                    val qToken = normalizeToken(queryParams["token"] ?: queryParams["t"]).orEmpty()
                    val pathToken = normalizeToken(uri.path?.trim('/')?.substringAfterLast('/')).orEmpty()
                    val qCode = normalizeReferralCode(queryParams["code"] ?: queryParams["ref"]).orEmpty()
                    val res = ParsedInviteInput(token = qToken.ifBlank { pathToken }, referralCode = qCode)
                    if (res.isValid) return res
                }

                if ((scheme == "https" || scheme == "http") &&
                    (host == INVITE_WEB_HOST || host == "www.$INVITE_WEB_HOST" || host == INVITE_FIREBASE_HOST)
                ) {
                    val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
                    val pathToken = when {
                        segments.size >= 2 && (segments[0] == "invite" || segments[0] == "i") ->
                            normalizeToken(segments[1]).orEmpty()
                        else -> ""
                    }
                    val qToken = normalizeToken(queryParams["token"] ?: queryParams["t"]).orEmpty()
                    val qCode = normalizeReferralCode(queryParams["code"] ?: queryParams["ref"]).orEmpty()
                    val res = ParsedInviteInput(token = qToken.ifBlank { pathToken }, referralCode = qCode)
                    if (res.isValid) return res
                }

                if (host.contains("play.google.com")) {
                    val refRaw = queryParams["referrer"]
                    parsePlayInstallReferrer(refRaw)?.let { return it }
                }
            }
        }

        // 2. Direct referral code (e.g. ZT-7K9M-4P2X or ZT7K9M4P2X)
        normalizeReferralCode(raw)?.let { code ->
            return ParsedInviteInput(referralCode = code)
        }

        // 3. Direct token
        normalizeToken(raw)?.let { tok ->
            return ParsedInviteInput(token = tok)
        }

        return null
    }

    fun resolveStatus(
        status: InviteStatus,
        revokedAt: Long?,
        expiresAt: Long,
        usedCount: Int,
        maxUses: Int,
        now: Long = System.currentTimeMillis()
    ): InviteStatus {
        return when {
            status == InviteStatus.REVOKED || (revokedAt != null && revokedAt > 0L) -> InviteStatus.REVOKED
            expiresAt <= now -> InviteStatus.EXPIRED
            usedCount >= maxUses -> InviteStatus.USED
            else -> InviteStatus.ACTIVE
        }
    }

    private fun extractFirstUriString(raw: String): String? {
        if (raw.startsWith("https://", ignoreCase = true) ||
            raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("zerotrace://", ignoreCase = true)
        ) {
            return raw.substringBefore(' ').substringBefore('\n').trim()
        }
        val match = Regex("""(https?://\S+|zerotrace://\S+)""", RegexOption.IGNORE_CASE).find(raw)
        return match?.value?.trimEnd('.', ',', ')', ']')
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val out = linkedMapOf<String, String>()
        rawQuery.split('&').forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val key = runCatching { URLDecoder.decode(part.substring(0, idx), "UTF-8") }.getOrDefault(part.substring(0, idx))
                val value = runCatching { URLDecoder.decode(part.substring(idx + 1), "UTF-8") }.getOrDefault(part.substring(idx + 1))
                out[key] = value
            }
        }
        return out
    }
}
