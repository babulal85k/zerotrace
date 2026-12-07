package com.connect.chat

import com.connect.chat.data.invite.InviteTokenUtils
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.DiscoverabilityVisibility
import com.connect.chat.data.local.models.DiscoverySearchChannel
import com.connect.chat.data.local.models.InvitationPreview
import com.connect.chat.data.local.models.InvitationRecord
import com.connect.chat.data.local.models.InviteExpiryOption
import com.connect.chat.data.local.models.InviteMethod
import com.connect.chat.data.local.models.InviteStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteSystemUnitTest {

    @Test
    fun generatedTokensAreHighEntropyUniqueAndUrlSafe() {
        val tokens = (1..200).map { InviteTokenUtils.generateSecureToken() }.toSet()
        assertEquals(200, tokens.size)
        tokens.forEach { tok ->
            assertTrue(tok.length >= 24)
            assertNotNull(InviteTokenUtils.normalizeToken(tok))
        }
    }

    @Test
    fun generatedReferralCodesNormalizeConsistently() {
        val codes = (1..100).map { InviteTokenUtils.generateReferralCode() }.toSet()
        assertEquals(100, codes.size)
        val sample = codes.first()
        assertTrue(sample.matches(Regex("^ZT-[A-Z0-9]{4}-[A-Z0-9]{4}$")))
        val compact = sample.replace("-", "").lowercase()
        assertEquals(sample, InviteTokenUtils.normalizeReferralCode(compact))
        assertEquals(sample, InviteTokenUtils.normalizeReferralCode(" $sample "))
        assertNull(InviteTokenUtils.normalizeReferralCode("123"))
    }

    @Test
    fun inviteUrlsAndPlayInstallLinksNeverExposeEmailOrPhonePii() {
        val token = InviteTokenUtils.generateSecureToken()
        val referralCode = InviteTokenUtils.generateReferralCode()
        val url = InviteTokenUtils.buildInviteUrl(token)
        val customUrl = InviteTokenUtils.buildCustomSchemeInviteUrl(token)
        val playUrl = InviteTokenUtils.buildPlayStoreInstallUrl(token, referralCode)

        assertTrue(url.startsWith("https://zerotrace.chat/invite/"))
        assertFalse(url.contains("@"))
        assertFalse(url.contains("phone", ignoreCase = true))
        assertFalse(url.contains("email", ignoreCase = true))

        assertEquals(token, InviteTokenUtils.parseInviteInput(url)?.token)
        assertEquals(token, InviteTokenUtils.parseInviteInput(customUrl)?.token)

        val playParsed = InviteTokenUtils.parseInviteInput(playUrl)
        assertNotNull(playParsed)
        assertEquals(token, playParsed?.token)
        assertEquals(referralCode, playParsed?.referralCode)
    }

    @Test
    fun linkSharingMessageAndQrPayloadParsingWorkAcrossFormats() {
        val token = InviteTokenUtils.generateSecureToken()
        val code = InviteTokenUtils.generateReferralCode()

        // Web App Link inside shared chat text
        val sharedMessage = "Alice invited you!\nhttps://zerotrace.chat/invite/$token\nCode: $code"
        val parsedFromShare = InviteTokenUtils.parseInviteInput(sharedMessage)
        assertEquals(token, parsedFromShare?.token)

        // Firebase Hosting App Link fallback
        val fbLink = "https://connect-cd680.web.app/invite/$token"
        assertEquals(token, InviteTokenUtils.parseInviteInput(fbLink)?.token)

        // Direct referral code entry
        val parsedCode = InviteTokenUtils.parseInviteInput(code)
        assertEquals(code, parsedCode?.referralCode)
        assertEquals("", parsedCode?.token)

        // Deferred Play Install Referrer raw query string
        val referrerRaw = "invite_token=$token&ref=$code"
        val parsedRef = InviteTokenUtils.parsePlayInstallReferrer(referrerRaw)
        assertEquals(token, parsedRef?.token)
        assertEquals(code, parsedRef?.referralCode)
    }

    @Test
    fun expirationRevocationAndUsageLimitTransitionsAreDeterministic() {
        val now = 1_700_000_000_000L
        val active = InvitationRecord(
            id = "inv_1",
            token = InviteTokenUtils.generateSecureToken(),
            tokenHash = "h1",
            referralCode = "ZT-ABCD-EF23",
            referralCodeHash = "rh1",
            inviteUrl = "https://zerotrace.chat/invite/abc",
            inviterUid = "uid_inviter",
            inviterName = "Alice",
            inviterAvatarSeed = "uid_inviter",
            method = InviteMethod.LINK,
            maxUses = 2,
            usedCount = 1,
            createdAt = now - 10_000L,
            expiresAt = now + InviteExpiryOption.DAYS_7.durationMs,
            status = InviteStatus.ACTIVE
        )
        assertEquals(InviteStatus.ACTIVE, active.effectiveStatus(now))
        assertEquals(1, active.remainingUses())

        // Usage limit reached -> USED
        val exhausted = active.copy(usedCount = 2)
        assertEquals(InviteStatus.USED, exhausted.effectiveStatus(now))
        assertEquals(0, exhausted.remainingUses())

        // Past expiry -> EXPIRED
        assertEquals(InviteStatus.EXPIRED, active.effectiveStatus(active.expiresAt + 1L))

        // Revoked overrides ACTIVE even before expiry
        val revoked = active.copy(status = InviteStatus.REVOKED, revokedAt = now)
        assertEquals(InviteStatus.REVOKED, revoked.effectiveStatus(now))
    }

    @Test
    fun recipientDedupeHashNormalizesPhoneAndEmailWithoutPlaintext() {
        val h1 = InviteTokenUtils.hashContactRecipient("+1 (555) 123-4567")
        val h2 = InviteTokenUtils.hashContactRecipient("5551234567")
        assertEquals(h1, h2)
        assertFalse(h1.contains("555"))

        val e1 = InviteTokenUtils.hashContactRecipient("Alice@Example.com")
        val e2 = InviteTokenUtils.hashContactRecipient(" alice@example.com ")
        assertEquals(e1, e2)
        assertFalse(e1.contains("alice"))
        assertNotEquals(h1, e1)
    }

    @Test
    fun hiddenDiscoverabilityNobodyRemainsCompatibleWithConsentPreviews() {
        val hiddenUser = DiscoverabilitySettings(
            visibility = DiscoverabilityVisibility.NOBODY,
            searchableByUsername = false,
            searchableByEmail = false,
            searchableByPhone = false,
            contactDiscoveryEnabled = false
        )
        DiscoverySearchChannel.entries.forEach { channel ->
            assertFalse(hiddenUser.allowsChannel(channel))
        }

        // InvitationPreview operates independently of directory search & requires consent
        val preview = InvitationPreview(
            inviteId = "inv_hidden",
            token = InviteTokenUtils.generateSecureToken(),
            inviterUid = "uid_hidden",
            inviterName = "Stealth Alice",
            inviterUsername = "",
            status = InviteStatus.ACTIVE,
            expiresAt = System.currentTimeMillis() + 60_000L,
            remainingUses = 1,
            maxUses = 1,
            alreadyConnected = false,
            alreadyAcceptedByMe = false,
            isSelfInvite = false
        )
        assertEquals(InviteStatus.ACTIVE, preview.status)
        assertFalse(preview.alreadyConnected)
        assertFalse(preview.isSelfInvite)
    }
}
