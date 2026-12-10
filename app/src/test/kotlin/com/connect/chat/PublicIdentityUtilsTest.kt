package com.connect.chat

import com.connect.chat.data.local.PublicIdentityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicIdentityUtilsTest {

    private val sampleFirebaseUid = "AbCdEf1234567890GhIjKlMnOpQr"

    @Test
    fun isInternalUidLike_detectsRawUidPrefixesAndLegacyPlaceholders() {
        assertTrue(PublicIdentityUtils.isInternalUidLike(sampleFirebaseUid, sampleFirebaseUid))
        assertTrue(PublicIdentityUtils.isInternalUidLike(sampleFirebaseUid.take(8), sampleFirebaseUid))
        assertTrue(PublicIdentityUtils.isInternalUidLike(sampleFirebaseUid.take(10), sampleFirebaseUid))
        assertTrue(PublicIdentityUtils.isInternalUidLike("ZeroTrace ID • ${sampleFirebaseUid.take(8)}", sampleFirebaseUid))
        assertTrue(PublicIdentityUtils.isInternalUidLike("Member ${sampleFirebaseUid.take(10)}", sampleFirebaseUid))
        assertTrue(PublicIdentityUtils.isInternalUidLike("XyZ9876543210AbCdEfGhIjKlMnO"))

        assertFalse(PublicIdentityUtils.isInternalUidLike("Alice Vance", sampleFirebaseUid))
        assertFalse(PublicIdentityUtils.isInternalUidLike("@alice.vance", sampleFirebaseUid))
        assertFalse(PublicIdentityUtils.isInternalUidLike("alice@zerotrace.app", sampleFirebaseUid))
        assertFalse(PublicIdentityUtils.isInternalUidLike("+15551234567", sampleFirebaseUid))
    }

    @Test
    fun resolvePublicDisplayName_neverFallsBackToUid() {
        assertEquals(
            "Alice Vance",
            PublicIdentityUtils.resolvePublicDisplayName("Alice Vance", internalUid = sampleFirebaseUid)
        )
        assertEquals(
            PublicIdentityUtils.DEFAULT_PUBLIC_DISPLAY_NAME,
            PublicIdentityUtils.resolvePublicDisplayName(sampleFirebaseUid, internalUid = sampleFirebaseUid)
        )
        assertEquals(
            PublicIdentityUtils.DEFAULT_PUBLIC_DISPLAY_NAME,
            PublicIdentityUtils.resolvePublicDisplayName("ZeroTrace ID • ${sampleFirebaseUid.take(8)}", internalUid = sampleFirebaseUid)
        )
        assertEquals(
            PublicIdentityUtils.DEFAULT_PUBLIC_DISPLAY_NAME,
            PublicIdentityUtils.resolvePublicDisplayName("   ", internalUid = sampleFirebaseUid)
        )
    }

    @Test
    fun resolvePublicHandleAndSlug_rejectUidAndProduceSafeFallback() {
        assertEquals(
            "alice@example.com",
            PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = sampleFirebaseUid,
                email = "alice@example.com",
                internalUid = sampleFirebaseUid
            )
        )
        assertEquals(
            "",
            PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = sampleFirebaseUid,
                internalUid = sampleFirebaseUid
            )
        )
        assertEquals(
            "",
            PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = "ZeroTrace ID • ${sampleFirebaseUid.take(8)}",
                internalUid = sampleFirebaseUid
            )
        )

        assertEquals(
            "@alice.v",
            PublicIdentityUtils.resolvePublicUsernameSlug(username = "Alice.V", internalUid = sampleFirebaseUid)
        )
        assertEquals(
            "@zerotrace.user",
            PublicIdentityUtils.resolvePublicUsernameSlug(
                username = sampleFirebaseUid,
                email = null,
                displayName = sampleFirebaseUid,
                internalUid = sampleFirebaseUid
            )
        )
    }

    @Test
    fun formatContactSubtitle_andOpaqueAvatarSeed_hideInternalUid() {
        assertEquals(
            "alice@example.com • +15551234567",
            PublicIdentityUtils.formatContactSubtitle(
                phoneOrHandle = sampleFirebaseUid,
                email = "alice@example.com",
                phoneNumber = "+15551234567",
                internalUid = sampleFirebaseUid
            )
        )
        assertEquals(
            PublicIdentityUtils.DEFAULT_PUBLIC_DISPLAY_NAME,
            PublicIdentityUtils.formatContactSubtitle(
                phoneOrHandle = sampleFirebaseUid,
                internalUid = sampleFirebaseUid
            )
        )

        val seed1 = PublicIdentityUtils.opaqueAvatarSeed(sampleFirebaseUid)
        val seed2 = PublicIdentityUtils.opaqueAvatarSeed(sampleFirebaseUid, sampleFirebaseUid)
        assertTrue(seed1.startsWith("zt_"))
        assertEquals(seed1, seed2)
        assertNotEquals(sampleFirebaseUid, seed1)
        assertFalse(seed1.contains(sampleFirebaseUid.take(8)))
        assertEquals("blue_0", PublicIdentityUtils.opaqueAvatarSeed(sampleFirebaseUid, "blue_0"))
    }
}
