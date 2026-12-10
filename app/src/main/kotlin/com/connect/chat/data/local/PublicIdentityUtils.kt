package com.connect.chat.data.local

import java.security.MessageDigest

/**
 * Central public-identity helper ensuring internal Firebase Authentication UIDs
 * are NEVER displayed, copied, shared, embedded in QR codes, or used as UI fallbacks.
 */
object PublicIdentityUtils {

    const val DEFAULT_PUBLIC_DISPLAY_NAME = "ZeroTrace User"
    const val DEFAULT_PUBLIC_USERNAME_SLUG = "@zerotrace.user"

    private val rawUidPattern = Regex("^[A-Za-z0-9]{24,36}$")

    /**
     * Returns true when [value] matches a known internal UID (full or truncated prefix),
     * a legacy `"ZeroTrace ID • <prefix>"` / `"Member <prefix>"` placeholder, or looks like
     * a raw auto-generated Firebase Auth UID (24–36 mixed-case alphanumeric characters with digits).
     */
    fun isInternalUidLike(value: String?, knownUid: String? = null): Boolean {
        val v = value?.trim().orEmpty()
        if (v.isEmpty()) return false

        val cleanKnown = knownUid?.trim().orEmpty()
        if (cleanKnown.isNotEmpty()) {
            if (v == cleanKnown) return true
            if (cleanKnown.length >= 8 && (v == cleanKnown.take(8) || v == cleanKnown.take(10))) {
                return true
            }
            if (v.startsWith("ZeroTrace ID • ") && v.removePrefix("ZeroTrace ID • ").trim() == cleanKnown.take(8)) {
                return true
            }
            if (v.startsWith("Member ") && v.removePrefix("Member ").trim() == cleanKnown.take(10)) {
                return true
            }
        }

        if (v.startsWith("ZeroTrace ID • ") || v.startsWith("Member ")) {
            val suffix = v.substringAfterLast(' ').trim()
            if (suffix.length in 6..16 && suffix.all { it.isLetterOrDigit() }) return true
        }

        if (rawUidPattern.matches(v) &&
            v.any { it.isDigit() } &&
            v.any { it.isUpperCase() } &&
            v.any { it.isLowerCase() }
        ) {
            return true
        }

        return false
    }

    fun resolvePublicDisplayName(
        name: String?,
        fallback: String = DEFAULT_PUBLIC_DISPLAY_NAME,
        internalUid: String? = null
    ): String {
        val clean = name?.trim().orEmpty()
        return if (clean.isBlank() || isInternalUidLike(clean, internalUid)) fallback else clean
    }

    /**
     * Resolves a user-safe public handle (email, phone, or `@username`), returning `""`
     * if only an internal UID (or legacy UID-derived placeholder) is present.
     */
    fun resolvePublicHandle(
        phoneOrHandle: String?,
        email: String? = null,
        phoneNumber: String? = null,
        username: String? = null,
        internalUid: String? = null
    ): String {
        val cleanHandle = phoneOrHandle?.trim().orEmpty()
        if (cleanHandle.isNotBlank() && !isInternalUidLike(cleanHandle, internalUid)) {
            return cleanHandle
        }

        val cleanEmail = email?.trim().orEmpty()
        if (cleanEmail.isNotBlank() && !isInternalUidLike(cleanEmail, internalUid)) {
            return cleanEmail
        }

        val cleanPhone = phoneNumber?.trim().orEmpty()
        if (cleanPhone.isNotBlank() && !isInternalUidLike(cleanPhone, internalUid)) {
            return cleanPhone
        }

        val cleanUsername = username?.trim()?.removePrefix("@").orEmpty()
        if (cleanUsername.isNotBlank() && !isInternalUidLike(cleanUsername, internalUid)) {
            return "@$cleanUsername"
        }

        return ""
    }

    /**
     * Builds a safe `@username` handle for profile display without ever falling back to UID slices.
     */
    fun resolvePublicUsernameSlug(
        username: String? = null,
        email: String? = null,
        displayName: String? = null,
        internalUid: String? = null
    ): String {
        val rawExplicit = username?.trim()?.removePrefix("@").orEmpty()
        if (rawExplicit.isNotBlank() && !isInternalUidLike(rawExplicit, internalUid)) {
            val explicit = rawExplicit
                .lowercase()
                .replace(Regex("[^a-z0-9._-]"), "")
                .take(24)
            if (explicit.isNotBlank() && !isInternalUidLike(explicit, internalUid)) {
                return "@$explicit"
            }
        }

        val rawEmailPrefix = email?.trim()?.substringBefore("@").orEmpty()
        if (rawEmailPrefix.isNotBlank() && !isInternalUidLike(rawEmailPrefix, internalUid)) {
            val emailPrefix = rawEmailPrefix
                .lowercase()
                .replace(Regex("[^a-z0-9._-]"), "")
                .take(24)
            if (emailPrefix.isNotBlank() && !isInternalUidLike(emailPrefix, internalUid)) {
                return "@$emailPrefix"
            }
        }

        val nameBase = resolvePublicDisplayName(displayName, fallback = "", internalUid = internalUid)
            .lowercase()
            .replace(Regex("[^a-z0-9._-]"), "")
            .take(24)
        if (nameBase.isNotBlank() && !isInternalUidLike(nameBase, internalUid)) {
            return "@$nameBase"
        }

        return DEFAULT_PUBLIC_USERNAME_SLUG
    }

    fun formatContactSubtitle(
        phoneOrHandle: String?,
        email: String? = null,
        phoneNumber: String? = null,
        username: String? = null,
        internalUid: String? = null,
        fallback: String = DEFAULT_PUBLIC_DISPLAY_NAME
    ): String {
        val cleanEmail = email?.trim().orEmpty().takeUnless { isInternalUidLike(it, internalUid) }
        val cleanPhone = phoneNumber?.trim().orEmpty().takeUnless { isInternalUidLike(it, internalUid) }
        val explicitJoin = listOfNotNull(
            cleanEmail?.takeIf { it.isNotBlank() },
            cleanPhone?.takeIf { it.isNotBlank() }
        ).distinct().joinToString(" • ")

        if (explicitJoin.isNotBlank()) return explicitJoin

        val handle = resolvePublicHandle(
            phoneOrHandle = phoneOrHandle,
            email = email,
            phoneNumber = phoneNumber,
            username = username,
            internalUid = internalUid
        )
        return handle.ifBlank { fallback }
    }

    /**
     * Produces a deterministic, non-reversible avatar color seed so the raw Firebase UID
     * is never persisted in public directory/invite documents or passed into UI avatar seeds.
     */
    fun opaqueAvatarSeed(uid: String, existingSeed: String? = null): String {
        val cleanExisting = existingSeed?.trim().orEmpty()
        if (cleanExisting.isNotBlank() && !isInternalUidLike(cleanExisting, uid)) {
            return cleanExisting
        }
        val cleanUid = uid.trim().ifBlank { "local" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("zt_avatar_seed:$cleanUid".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "zt_${hex.take(12)}"
    }
}
