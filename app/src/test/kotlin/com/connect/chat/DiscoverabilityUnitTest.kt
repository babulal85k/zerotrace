package com.connect.chat

import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.DiscoverabilityVisibility
import com.connect.chat.data.local.models.DiscoverySearchChannel
import com.connect.chat.data.local.models.ProfilePhotoVisibility
import com.connect.chat.data.local.models.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverabilityUnitTest {

    @Test
    fun newAccountDefaultsToNobody() {
        val defaultSettings = DiscoverabilitySettings()
        val user = User(
            id = "u_new",
            name = "New Account",
            phoneOrHandle = "new@zerotrace.app"
        )
        assertEquals(DiscoverabilityVisibility.NOBODY, defaultSettings.visibility)
        assertEquals(DiscoverabilityVisibility.NOBODY, user.discoverability.visibility)
        assertFalse(defaultSettings.searchableByEmail)
        assertFalse(defaultSettings.searchableByPhone)
        assertFalse(defaultSettings.contactDiscoveryEnabled)
    }

    @Test
    fun profilePhotoVisibilityExposesAllThreeExpectedModesWithContactsDefault() {
        assertEquals(
            listOf(
                ProfilePhotoVisibility.EVERYONE,
                ProfilePhotoVisibility.CONTACTS,
                ProfilePhotoVisibility.NOBODY
            ),
            ProfilePhotoVisibility.entries
        )
        assertEquals("Everyone", ProfilePhotoVisibility.EVERYONE.label)
        assertEquals("My Contacts", ProfilePhotoVisibility.CONTACTS.label)
        assertEquals("Nobody", ProfilePhotoVisibility.NOBODY.label)
        assertTrue(ProfilePhotoVisibility.CONTACTS.summary.contains("approved contacts"))
        assertTrue(ProfilePhotoVisibility.NOBODY.summary.contains("never shared"))
    }

    @Test
    fun nobodyOverridesAllIndividualSearchControls() {
        val hiddenWithAllTogglesOn = DiscoverabilitySettings(
            visibility = DiscoverabilityVisibility.NOBODY,
            searchableByUsername = true,
            searchableByEmail = true,
            searchableByPhone = true,
            contactDiscoveryEnabled = true
        )

        DiscoverySearchChannel.entries.forEach { channel ->
            assertFalse(
                "NOBODY must block channel $channel even when enabled",
                hiddenWithAllTogglesOn.allowsChannel(channel)
            )
        }
    }

    @Test
    fun individualControlsFurtherRestrictEveryoneAndContacts() {
        val usernameOnlyEveryone = DiscoverabilitySettings(
            visibility = DiscoverabilityVisibility.EVERYONE,
            searchableByUsername = true,
            searchableByEmail = false,
            searchableByPhone = false,
            contactDiscoveryEnabled = false
        )
        assertTrue(usernameOnlyEveryone.allowsChannel(DiscoverySearchChannel.USERNAME))
        assertFalse(usernameOnlyEveryone.allowsChannel(DiscoverySearchChannel.EMAIL))
        assertFalse(usernameOnlyEveryone.allowsChannel(DiscoverySearchChannel.PHONE))
        assertFalse(usernameOnlyEveryone.allowsChannel(DiscoverySearchChannel.CONTACT_DISCOVERY))

        val emailAndPhoneContacts = DiscoverabilitySettings(
            visibility = DiscoverabilityVisibility.CONTACTS,
            searchableByUsername = false,
            searchableByEmail = true,
            searchableByPhone = true,
            contactDiscoveryEnabled = false
        )
        assertFalse(emailAndPhoneContacts.allowsChannel(DiscoverySearchChannel.USERNAME))
        assertTrue(emailAndPhoneContacts.allowsChannel(DiscoverySearchChannel.EMAIL))
        assertTrue(emailAndPhoneContacts.allowsChannel(DiscoverySearchChannel.PHONE))
        assertFalse(emailAndPhoneContacts.allowsChannel(DiscoverySearchChannel.CONTACT_DISCOVERY))
    }
}
