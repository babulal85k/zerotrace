package com.connect.chat

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.local.ConnectDatabase
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.local.models.Contact
import com.connect.chat.ui.common.NewChatSheetMode
import com.connect.chat.ui.common.NewConversationBottomSheet
import com.connect.chat.ui.theme.ConnectTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SavedContactsPersistenceTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private val createdDbNames = mutableListOf<String>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        createdDbNames.forEach { context.deleteDatabase(it) }
    }

    private fun newDbName(): String =
        "test_saved_contacts_${UUID.randomUUID().toString().substring(0, 8)}.db".also {
            createdDbNames.add(it)
        }

    @Test
    fun searchedAndSavedContact_persistsAcrossDbReopenAndClearDeviceData() = runBlocking {
        val dbName = newDbName()
        val searchedContact = Contact(
            id = "uid_searched_alice",
            name = "Alice Vance",
            phoneOrHandle = "@alice.vance",
            email = "",
            phoneNumber = "",
            statusMessage = "Matched by username",
            avatarSeed = "seed_alice",
            isSaved = false,
            isBlocked = false
        )

        val db1 = ConnectDatabase(context, dbName = dbName)
        try {
            val repo = LocalChatRepository(db1)
            val convId = repo.startOrGetConversation(searchedContact.copy(isSaved = true))
            assertTrue(convId.isNotBlank())

            // Re-opening conversation with partial metadata must NOT wipe saved flag or handle
            repo.startOrGetConversation(
                Contact(
                    id = "uid_searched_alice",
                    name = "Alice Vance",
                    phoneOrHandle = "uid_searched_alice",
                    statusMessage = "Save ID to chat & call",
                    isSaved = false
                )
            )

            // Clearing chat/device cache must still keep saved contacts
            repo.clearDeviceData()

            val afterClear = repo.getSavedContacts()
            assertTrue(afterClear.any { it.id == "uid_searched_alice" && it.isSaved })
        } finally {
            db1.close()
        }

        val db2 = ConnectDatabase(context, dbName = dbName)
        try {
            val repo2 = LocalChatRepository(db2)
            val persisted = repo2.getContact("uid_searched_alice")
            assertNotNull(persisted)
            assertTrue(persisted!!.isSaved)
            assertEquals("Alice Vance", persisted.name)
            assertEquals("@alice.vance", persisted.phoneOrHandle)
            assertEquals("seed_alice", persisted.avatarSeed)
        } finally {
            db2.close()
        }
    }

    @Test
    fun mergeRemoteSavedContacts_restoresCloudSavedContactsWithoutOverwritingLocal() = runBlocking {
        val db = ConnectDatabase(context, dbName = newDbName())
        try {
            val repo = LocalChatRepository(db)
            // Existing local contact with richer email & custom status
            repo.saveContact(
                Contact(
                    id = "uid_local_bob",
                    name = "Bob Stone",
                    phoneOrHandle = "bob@zerotrace.app",
                    email = "bob@zerotrace.app",
                    statusMessage = "Verified Hardware Key",
                    avatarSeed = "bob_seed",
                    isSaved = true
                )
            )

            val cloudContacts = listOf(
                Contact(
                    id = "uid_local_bob",
                    name = "Bob Stone",
                    phoneOrHandle = "@bob",
                    statusMessage = "Saved ZeroTrace Contact",
                    avatarSeed = "bob_seed",
                    isSaved = true
                ),
                Contact(
                    id = "uid_cloud_carol",
                    name = "Carol Lin",
                    phoneOrHandle = "@carol",
                    statusMessage = "Saved ZeroTrace Contact",
                    avatarSeed = "carol_seed",
                    isSaved = true
                ),
                Contact(
                    id = "uid_blocked_eve",
                    name = "Eve",
                    phoneOrHandle = "@eve",
                    isSaved = true
                )
            )

            repo.mergeRemoteSavedContacts(
                remoteSaved = cloudContacts,
                remoteBlockedIds = setOf("uid_blocked_eve")
            )

            val saved = repo.getSavedContacts()
            val bob = saved.find { it.id == "uid_local_bob" }
            val carol = saved.find { it.id == "uid_cloud_carol" }
            val eve = saved.find { it.id == "uid_blocked_eve" }

            assertNotNull(bob)
            assertEquals("bob@zerotrace.app", bob?.email)
            assertEquals("Verified Hardware Key", bob?.statusMessage)

            assertNotNull(carol)
            assertTrue(carol!!.isSaved)
            assertEquals("@carol", carol.phoneOrHandle)

            assertEquals(null, eve)
            assertFalse(repo.getContactsFlow().first().any { it.id == "uid_blocked_eve" && it.isSaved })
        } finally {
            db.close()
        }
    }

    @Test
    fun newConversationSheet_showsAllSavedContactsBeyondEightLimit() {
        val tenContacts = (1..10).map { idx ->
            Contact(
                id = "uid_saved_$idx",
                name = "Saved Person ${idx.toString().padStart(2, '0')}",
                phoneOrHandle = "@person$idx",
                isSaved = true
            )
        }

        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                NewConversationBottomSheet(
                    contacts = tenContacts,
                    initialMode = NewChatSheetMode.FIND_PEOPLE,
                    onSearchRemoteUsers = { _, _ -> emptyList() },
                    onDismiss = {},
                    onSaveContact = {},
                    onSelectContact = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Saved Contacts", ignoreCase = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("10").assertIsDisplayed()
    }
}
