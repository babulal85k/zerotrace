package com.connect.chat

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.firebase.FirebaseConnectionStatus
import com.connect.chat.data.local.AppLockManager
import com.connect.chat.data.local.ChatPreferences
import com.connect.chat.data.local.ConnectDatabase
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.DiscoverabilityVisibility
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.ProfilePhotoVisibility
import com.connect.chat.ui.settings.SettingsTabContent
import com.connect.chat.ui.theme.ConnectTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DiscoverabilityIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private val createdDbNames = mutableListOf<String>()
    private val createdPrefNames = mutableListOf<String>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        createdDbNames.forEach { dbName ->
            context.deleteDatabase(dbName)
        }
        createdPrefNames.forEach { prefName ->
            context.deleteSharedPreferences(prefName)
        }
    }

    private fun newTestDbName(): String =
        "test_disc_${UUID.randomUUID().toString().substring(0, 8)}.db".also {
            createdDbNames.add(it)
        }

    private fun newTestPrefs(): ChatPreferences {
        val prefName = "test_prefs_${UUID.randomUUID().toString().substring(0, 8)}"
        createdPrefNames.add(prefName)
        return ChatPreferences(context, prefsName = prefName)
    }

    @Test
    fun database_defaultsToNobody_andPersistsUpdatedSettings() = runBlocking {
        val dbName = newTestDbName()
        val db = ConnectDatabase(context, dbName = dbName)
        try {
            val initialUser = db.getCurrentUser()
            assertEquals(DiscoverabilityVisibility.NOBODY, initialUser.discoverability.visibility)
            assertTrue(initialUser.discoverability.searchableByUsername)
            assertFalse(initialUser.discoverability.searchableByEmail)
            assertFalse(initialUser.discoverability.searchableByPhone)
            assertFalse(initialUser.discoverability.contactDiscoveryEnabled)

            val repo = LocalChatRepository(db)
            val updated = DiscoverabilitySettings(
                visibility = DiscoverabilityVisibility.CONTACTS,
                searchableByUsername = true,
                searchableByEmail = true,
                searchableByPhone = false,
                contactDiscoveryEnabled = true
            )
            repo.updateDiscoverability(updated)
        } finally {
            db.close()
        }

        val reopened = ConnectDatabase(context, dbName = dbName)
        try {
            val persistedUser = reopened.getCurrentUser()
            assertEquals(DiscoverabilityVisibility.CONTACTS, persistedUser.discoverability.visibility)
            assertTrue(persistedUser.discoverability.searchableByUsername)
            assertTrue(persistedUser.discoverability.searchableByEmail)
            assertFalse(persistedUser.discoverability.searchableByPhone)
            assertTrue(persistedUser.discoverability.contactDiscoveryEnabled)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun database_upgradeFromV6_migratesExistingUserToNobodyDefault() = runBlocking {
        val dbName = newTestDbName()
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create a v6-shaped database without the v7 discoverability columns
        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            legacyDb.execSQL(
                """
                CREATE TABLE users (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    phoneOrHandle TEXT NOT NULL,
                    email TEXT NOT NULL DEFAULT '',
                    phoneNumber TEXT NOT NULL DEFAULT '',
                    statusMessage TEXT NOT NULL,
                    avatarSeed TEXT NOT NULL,
                    isOnline INTEGER NOT NULL DEFAULT 1
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                CREATE TABLE contacts (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    phoneOrHandle TEXT NOT NULL,
                    email TEXT NOT NULL DEFAULT '',
                    phoneNumber TEXT NOT NULL DEFAULT '',
                    statusMessage TEXT NOT NULL,
                    avatarSeed TEXT NOT NULL,
                    lastSeen INTEGER NOT NULL,
                    isOnline INTEGER NOT NULL DEFAULT 0,
                    isSaved INTEGER NOT NULL DEFAULT 1,
                    isBlocked INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                CREATE TABLE conversations (
                    id TEXT PRIMARY KEY,
                    contactId TEXT NOT NULL,
                    lastMessage TEXT NOT NULL,
                    lastMessageTimestamp INTEGER NOT NULL,
                    unreadCount INTEGER NOT NULL DEFAULT 0,
                    isPinned INTEGER NOT NULL DEFAULT 0,
                    isArchived INTEGER NOT NULL DEFAULT 0,
                    isLocked INTEGER NOT NULL DEFAULT 0,
                    isMuted INTEGER NOT NULL DEFAULT 0,
                    lastMessageStatus TEXT NOT NULL DEFAULT 'READ'
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                CREATE TABLE messages (
                    id TEXT PRIMARY KEY,
                    conversationId TEXT NOT NULL,
                    senderId TEXT NOT NULL,
                    receiverId TEXT NOT NULL,
                    content TEXT NOT NULL,
                    type TEXT NOT NULL DEFAULT 'TEXT',
                    status TEXT NOT NULL DEFAULT 'SENT',
                    timestamp INTEGER NOT NULL,
                    mediaDurationSeconds INTEGER,
                    mediaLocalPath TEXT,
                    mediaFileName TEXT,
                    mediaMimeType TEXT,
                    mediaSizeBytes INTEGER,
                    isDeviceOnly INTEGER NOT NULL DEFAULT 1
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                CREATE TABLE call_records (
                    id TEXT PRIMARY KEY,
                    contactId TEXT NOT NULL,
                    contactName TEXT NOT NULL,
                    contactAvatarSeed TEXT NOT NULL,
                    callType TEXT NOT NULL,
                    direction TEXT NOT NULL,
                    timestamp INTEGER NOT NULL,
                    durationSeconds INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                CREATE TABLE statuses (
                    id TEXT PRIMARY KEY,
                    ownerId TEXT NOT NULL,
                    ownerName TEXT NOT NULL,
                    ownerHandle TEXT NOT NULL DEFAULT '',
                    ownerAvatarSeed TEXT NOT NULL,
                    mediaType TEXT NOT NULL DEFAULT 'TEXT',
                    textContent TEXT NOT NULL DEFAULT '',
                    caption TEXT NOT NULL DEFAULT '',
                    backgroundColorHex TEXT NOT NULL DEFAULT '#00897B',
                    mediaLocalPath TEXT,
                    mediaMimeType TEXT,
                    mediaSizeBytes INTEGER,
                    mediaDurationSeconds INTEGER,
                    timestamp INTEGER NOT NULL,
                    expiresAt INTEGER NOT NULL,
                    isViewed INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                CREATE TABLE vault_files (
                    id TEXT PRIMARY KEY,
                    originalName TEXT NOT NULL,
                    mimeType TEXT NOT NULL,
                    category TEXT NOT NULL,
                    encryptedPath TEXT NOT NULL,
                    sizeBytes INTEGER NOT NULL,
                    encryptedSizeBytes INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL,
                    keyAlias TEXT NOT NULL
                )
                """.trimIndent()
            )
            legacyDb.execSQL(
                """
                INSERT INTO users (id, name, phoneOrHandle, email, phoneNumber, statusMessage, avatarSeed, isOnline)
                VALUES ('legacy_uid', 'Legacy User', 'legacy@zerotrace.app', 'legacy@zerotrace.app', '', 'Bio', 'seed', 1)
                """.trimIndent()
            )
            legacyDb.version = 6
        } finally {
            legacyDb.close()
        }

        val upgraded = ConnectDatabase(context, dbName = dbName)
        try {
            val user = upgraded.getCurrentUser()
            assertEquals("legacy_uid", user.id)
            assertEquals("Legacy User", user.name)
            assertEquals(DiscoverabilityVisibility.NOBODY, user.discoverability.visibility)
            assertTrue(user.discoverability.searchableByUsername)
            assertFalse(user.discoverability.searchableByEmail)
            assertFalse(user.discoverability.searchableByPhone)
            assertFalse(user.discoverability.contactDiscoveryEnabled)
        } finally {
            upgraded.close()
        }
    }

    @Test
    fun chatPreferences_isolatesDiscoverabilityPerUid_andResetsOnClear() {
        val prefs = newTestPrefs()

        val boundA = prefs.bindDiscoverabilityUser("uid_alpha")
        assertEquals(DiscoverabilityVisibility.NOBODY, boundA.visibility)

        val customA = DiscoverabilitySettings(
            visibility = DiscoverabilityVisibility.EVERYONE,
            searchableByUsername = true,
            searchableByEmail = true,
            searchableByPhone = false,
            contactDiscoveryEnabled = true
        )
        prefs.setDiscoverability("uid_alpha", customA)
        assertEquals(customA, prefs.discoverabilitySettings.value)

        // Switching to another account defaults to NOBODY without leaking uid_alpha's settings
        val boundB = prefs.bindDiscoverabilityUser("uid_beta")
        assertEquals(DiscoverabilityVisibility.NOBODY, boundB.visibility)
        assertEquals(DiscoverabilityVisibility.NOBODY, prefs.discoverabilitySettings.value.visibility)

        // Switching back restores uid_alpha's settings
        assertEquals(customA, prefs.bindDiscoverabilityUser("uid_alpha"))

        prefs.clearAll()
        assertEquals(DiscoverabilityVisibility.NOBODY, prefs.discoverabilitySettings.value.visibility)
    }

    @Test
    fun existingConversationsContinueWorkingWhenNobody_andBlockedDropsIncoming() = runBlocking {
        val dbName = newTestDbName()
        val db = ConnectDatabase(context, dbName = dbName)
        try {
            val repo = LocalChatRepository(db)
            repo.syncSignedInUser(
                uid = "me_hidden",
                name = "Hidden Me",
                phoneOrHandle = "hidden_me",
                discoverability = DiscoverabilitySettings(
                    visibility = DiscoverabilityVisibility.NOBODY,
                    searchableByUsername = false,
                    searchableByEmail = false,
                    searchableByPhone = false,
                    contactDiscoveryEnabled = false
                )
            )

            val peer = Contact(
                id = "peer_alice",
                name = "Alice",
                phoneOrHandle = "alice",
                isSaved = true
            )
            val convId = repo.startOrGetConversation(peer)

            val sent = repo.sendMessage(convId, peer.id, "Still works while hidden")
            assertEquals("Still works while hidden", sent.content)

            repo.receiveIncomingMessage(
                message = Message(
                    id = "msg_in_1",
                    conversationId = convId,
                    senderId = peer.id,
                    receiverId = "me_hidden",
                    content = "Reply received while hidden",
                    type = MessageType.TEXT,
                    status = MessageStatus.SENT,
                    timestamp = System.currentTimeMillis()
                ),
                senderName = "Alice",
                senderHandle = "alice"
            )

            val msgsBeforeBlock = repo.getMessagesFlow(convId).first()
            assertEquals(2, msgsBeforeBlock.size)

            // Blocking peer prevents future incoming messages from being stored
            db.setContactBlocked(peer.id, true)
            repo.receiveIncomingMessage(
                message = Message(
                    id = "msg_in_blocked",
                    conversationId = convId,
                    senderId = peer.id,
                    receiverId = "me_hidden",
                    content = "Should be ignored",
                    type = MessageType.TEXT,
                    status = MessageStatus.SENT,
                    timestamp = System.currentTimeMillis() + 1000L
                ),
                senderName = "Alice",
                senderHandle = "alice"
            )

            val msgsAfterBlock = repo.getMessagesFlow(convId).first()
            assertEquals(2, msgsAfterBlock.size)
            assertTrue(msgsAfterBlock.none { it.id == "msg_in_blocked" })
        } finally {
            db.close()
        }
    }

    @Test
    fun settingsPrivacyUi_showsWhoCanFindMeOptions_andAllFourSearchControls() {
        val prefs = newTestPrefs()
        prefs.bindDiscoverabilityUser("ui_test_uid")
        val lockManager = AppLockManager(context)

        composeTestRule.setContent {
            ConnectTheme {
                SettingsTabContent(
                    firebaseStatus = FirebaseConnectionStatus.CONNECTED,
                    authState = AuthState.Authenticated(
                        uid = "ui_test_uid",
                        displayName = "ZeroTrace Tester",
                        phoneNumber = null,
                        email = "tester@zerotrace.app",
                        statusMessage = "Testing privacy",
                        avatarSeed = "ui_test_uid"
                    ),
                    appLockManager = lockManager,
                    chatPreferences = prefs,
                    isAppLockEnabled = false,
                    hasPinSet = false,
                    defaultRealtimeText = false,
                    onOpenProfile = {},
                    onOpenBlockedContacts = {},
                    onOpenStorageManagement = {},
                    onOpenEncryptionInfo = {},
                    onOpenPrivacyInfo = {},
                    onUpdateProfile = { _, _, _, _, _ -> },
                    onUpdateProfilePhoto = {},
                    onUpdateContactIds = { _, _ -> },
                    onSignOut = {},
                    onDeleteAccount = {},
                    onUpdateDiscoverability = { updated ->
                        prefs.setDiscoverability("ui_test_uid", updated)
                    }
                )
            }
        }

        // Scroll to Privacy Controls card (index 4 in SettingsTabContent LazyColumn)
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToIndex(4)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Who Can Find Me?").assertIsDisplayed()
        composeTestRule.onNodeWithText("NOBODY").assertIsDisplayed()

        // Verify all 4 independent search controls exist
        composeTestRule.onNodeWithText("Search by username").assertExists()
        composeTestRule.onNodeWithText("Search by email").assertExists()
        composeTestRule.onNodeWithText("Search by phone number").assertExists()
        composeTestRule.onNodeWithText("Contact-based discovery").assertExists()

        // Open Who Can Find Me? dialog and verify options & explanations
        composeTestRule.onNodeWithText("Who Can Find Me?").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Everyone").assertIsDisplayed()
        composeTestRule.onNodeWithText("My Contacts").assertIsDisplayed()
        composeTestRule.onNodeWithText("Nobody").assertIsDisplayed()
        composeTestRule.onNodeWithText("DEFAULT").assertIsDisplayed()
        composeTestRule.onNodeWithText(DiscoverabilityVisibility.EVERYONE.summary).assertIsDisplayed()
        composeTestRule.onNodeWithText(DiscoverabilityVisibility.CONTACTS.summary).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(DiscoverabilityVisibility.NOBODY.summary)
            .onLast()
            .assertIsDisplayed()

        // Select Everyone and verify state updates
        composeTestRule.onNodeWithText("Everyone").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            DiscoverabilityVisibility.EVERYONE,
            prefs.discoverabilitySettings.value.visibility
        )
        composeTestRule.onNodeWithText("EVERYONE").assertIsDisplayed()
    }

    @Test
    fun chatPreferences_isolatesProfilePhotoVisibilityPerUid_andResetsOnClear() {
        val prefs = newTestPrefs()

        assertEquals(
            ProfilePhotoVisibility.CONTACTS,
            prefs.bindProfilePhotoVisibilityUser("uid_alpha")
        )
        prefs.setProfilePhotoVisibility("uid_alpha", ProfilePhotoVisibility.EVERYONE)
        assertEquals(ProfilePhotoVisibility.EVERYONE, prefs.profilePhotoVisibility.value)

        // Different account defaults to CONTACTS without leaking uid_alpha's preference
        assertEquals(
            ProfilePhotoVisibility.CONTACTS,
            prefs.bindProfilePhotoVisibilityUser("uid_beta")
        )
        assertEquals(ProfilePhotoVisibility.CONTACTS, prefs.profilePhotoVisibility.value)

        // Switching back restores uid_alpha's preference
        assertEquals(
            ProfilePhotoVisibility.EVERYONE,
            prefs.bindProfilePhotoVisibilityUser("uid_alpha")
        )

        prefs.clearAll()
        assertEquals(ProfilePhotoVisibility.CONTACTS, prefs.profilePhotoVisibility.value)
    }

    @Test
    fun settingsPrivacyUi_showsProfilePhotoVisibilityOptions_andUpdatesSelection() {
        val prefs = newTestPrefs()
        prefs.bindDiscoverabilityUser("ui_test_uid")
        prefs.bindProfilePhotoVisibilityUser("ui_test_uid")
        val lockManager = AppLockManager(context)

        composeTestRule.setContent {
            ConnectTheme {
                SettingsTabContent(
                    firebaseStatus = FirebaseConnectionStatus.CONNECTED,
                    authState = AuthState.Authenticated(
                        uid = "ui_test_uid",
                        displayName = "ZeroTrace Tester",
                        phoneNumber = null,
                        email = "tester@zerotrace.app",
                        statusMessage = "Testing privacy",
                        avatarSeed = "ui_test_uid"
                    ),
                    appLockManager = lockManager,
                    chatPreferences = prefs,
                    isAppLockEnabled = false,
                    hasPinSet = false,
                    defaultRealtimeText = false,
                    onOpenProfile = {},
                    onOpenBlockedContacts = {},
                    onOpenStorageManagement = {},
                    onOpenEncryptionInfo = {},
                    onOpenPrivacyInfo = {},
                    onUpdateProfile = { _, _, _, _, _ -> },
                    onUpdateProfilePhoto = {},
                    onUpdateContactIds = { _, _ -> },
                    onSignOut = {},
                    onDeleteAccount = {},
                    onUpdateProfilePhotoVisibility = { updated ->
                        prefs.setProfilePhotoVisibility("ui_test_uid", updated)
                    }
                )
            }
        }

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToIndex(4)
        composeTestRule.waitForIdle()
        repeat(4) {
            val visible = runCatching {
                composeTestRule.onNodeWithText("Profile Photo Visibility").assertIsDisplayed()
                true
            }.getOrDefault(false)
            if (!visible) {
                composeTestRule.onNode(hasScrollToNodeAction()).performTouchInput {
                    swipeUp(startY = bottom * 0.8f, endY = bottom * 0.25f)
                }
                composeTestRule.waitForIdle()
            }
        }

        composeTestRule.onNodeWithText("Profile Photo Visibility").assertIsDisplayed()
        composeTestRule.onNodeWithText("MY CONTACTS").assertIsDisplayed()

        composeTestRule.onNodeWithText("Profile Photo Visibility").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Everyone").assertIsDisplayed()
        composeTestRule.onNodeWithText("My Contacts").assertIsDisplayed()
        composeTestRule.onNodeWithText("Nobody").assertIsDisplayed()
        composeTestRule.onNodeWithText("DEFAULT").assertIsDisplayed()
        composeTestRule.onNodeWithText(ProfilePhotoVisibility.EVERYONE.summary).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(ProfilePhotoVisibility.CONTACTS.summary)
            .onLast()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(ProfilePhotoVisibility.NOBODY.summary).assertIsDisplayed()

        composeTestRule.onNodeWithText("Nobody").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            ProfilePhotoVisibility.NOBODY,
            prefs.profilePhotoVisibility.value
        )
        composeTestRule.onAllNodesWithText("NOBODY").onLast().assertIsDisplayed()
    }
}
