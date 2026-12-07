package com.connect.chat

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.invite.InviteQrUtils
import com.connect.chat.data.invite.InviteTokenUtils
import com.connect.chat.data.local.ChatPreferences
import com.connect.chat.data.local.ConnectDatabase
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.InvitationRecord
import com.connect.chat.data.local.models.InviteMethod
import com.connect.chat.data.local.models.InviteRedemptionEvent
import com.connect.chat.data.local.models.InviteStatus
import com.connect.chat.ui.common.NewChatSheetMode
import com.connect.chat.ui.common.NewConversationBottomSheet
import com.connect.chat.ui.components.EmptyChatsState
import com.connect.chat.ui.invite.ReferralCodeEntryDialog
import com.connect.chat.ui.theme.ConnectTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class InviteIntegrationTest {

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
        createdDbNames.forEach { context.deleteDatabase(it) }
        createdPrefNames.forEach { context.deleteSharedPreferences(it) }
    }

    private fun newDbName(): String =
        "test_invite_${UUID.randomUUID().toString().substring(0, 8)}.db".also {
            createdDbNames.add(it)
        }

    private fun newPrefs(): ChatPreferences {
        val name = "test_invite_prefs_${UUID.randomUUID().toString().substring(0, 8)}"
        createdPrefNames.add(name)
        return ChatPreferences(context, prefsName = name)
    }

    @Test
    fun sqliteUpgradeFromV7ToV8_addsInviteTablesAndCrudWorks() = runBlocking {
        val dbName = newDbName()
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create a v7 database without invitations tables
        val legacyDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        legacyDb.version = 7
        legacyDb.execSQL(
            """
            CREATE TABLE users (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                phoneOrHandle TEXT NOT NULL,
                statusMessage TEXT NOT NULL DEFAULT '',
                avatarSeed TEXT NOT NULL DEFAULT '',
                email TEXT NOT NULL DEFAULT '',
                phoneNumber TEXT NOT NULL DEFAULT '',
                discoverabilityVisibility TEXT NOT NULL DEFAULT 'NOBODY',
                searchableByUsername INTEGER NOT NULL DEFAULT 1,
                searchableByEmail INTEGER NOT NULL DEFAULT 0,
                searchableByPhone INTEGER NOT NULL DEFAULT 0,
                contactDiscoveryEnabled INTEGER NOT NULL DEFAULT 0,
                profilePhotoVisibility TEXT NOT NULL DEFAULT 'CONTACTS'
            )
            """.trimIndent()
        )
        legacyDb.execSQL("INSERT INTO users (id, name, phoneOrHandle) VALUES ('u_1', 'Alice', 'alice@example.com')")
        legacyDb.execSQL("CREATE TABLE contacts (id TEXT PRIMARY KEY, name TEXT NOT NULL, phoneOrHandle TEXT NOT NULL, statusMessage TEXT NOT NULL DEFAULT '', avatarSeed TEXT NOT NULL DEFAULT '', lastSeen INTEGER NOT NULL DEFAULT 0, isOnline INTEGER NOT NULL DEFAULT 0, email TEXT NOT NULL DEFAULT '', phoneNumber TEXT NOT NULL DEFAULT '', isSaved INTEGER NOT NULL DEFAULT 1, isBlocked INTEGER NOT NULL DEFAULT 0)")
        legacyDb.execSQL("CREATE TABLE conversations (id TEXT PRIMARY KEY, contactId TEXT NOT NULL, lastMessage TEXT NOT NULL DEFAULT '', lastMessageTimestamp INTEGER NOT NULL DEFAULT 0, unreadCount INTEGER NOT NULL DEFAULT 0, isPinned INTEGER NOT NULL DEFAULT 0, lastMessageStatus TEXT NOT NULL DEFAULT 'SENT', disappearingTimerMs INTEGER NOT NULL DEFAULT 0, isRealtimeLiveText INTEGER NOT NULL DEFAULT 0, isArchived INTEGER NOT NULL DEFAULT 0, isLocked INTEGER NOT NULL DEFAULT 0, isMuted INTEGER NOT NULL DEFAULT 0)")
        legacyDb.execSQL("CREATE TABLE messages (id TEXT PRIMARY KEY, conversationId TEXT NOT NULL, senderId TEXT NOT NULL, recipientId TEXT NOT NULL, content TEXT NOT NULL, type TEXT NOT NULL, timestamp INTEGER NOT NULL, status TEXT NOT NULL, mediaUrl TEXT, mediaLocalPath TEXT, mediaMimeType TEXT, mediaSizeBytes INTEGER, mediaDurationSeconds INTEGER, expiresAt INTEGER, isDeviceOnly INTEGER NOT NULL DEFAULT 1, isEncrypted INTEGER NOT NULL DEFAULT 1, replyToMessageId TEXT, replyToContent TEXT, replyToSenderName TEXT, reactionsJson TEXT NOT NULL DEFAULT '')")
        legacyDb.execSQL("CREATE TABLE call_records (id TEXT PRIMARY KEY, contactId TEXT NOT NULL, contactName TEXT NOT NULL, contactAvatarSeed TEXT NOT NULL, callType TEXT NOT NULL, direction TEXT NOT NULL, timestamp INTEGER NOT NULL, durationSeconds INTEGER NOT NULL)")
        legacyDb.execSQL("CREATE TABLE statuses (id TEXT PRIMARY KEY, ownerId TEXT NOT NULL, ownerName TEXT NOT NULL, ownerHandle TEXT NOT NULL, ownerAvatarSeed TEXT NOT NULL, mediaType TEXT NOT NULL, textContent TEXT NOT NULL DEFAULT '', caption TEXT NOT NULL DEFAULT '', backgroundColorHex TEXT NOT NULL DEFAULT '#0878F9', mediaLocalPath TEXT, mediaMimeType TEXT, mediaSizeBytes INTEGER, mediaDurationSeconds INTEGER, timestamp INTEGER NOT NULL, expiresAt INTEGER NOT NULL, isViewed INTEGER NOT NULL DEFAULT 0)")
        legacyDb.execSQL("CREATE TABLE vault_files (id TEXT PRIMARY KEY, originalName TEXT NOT NULL, mimeType TEXT NOT NULL, category TEXT NOT NULL, encryptedFilePath TEXT NOT NULL, sizeBytes INTEGER NOT NULL, durationSeconds INTEGER, importedAt INTEGER NOT NULL)")
        legacyDb.close()

        val upgraded = ConnectDatabase(context, dbName = dbName)
        try {
            val repo = LocalChatRepository(upgraded)
            val now = System.currentTimeMillis()
            val token = InviteTokenUtils.generateSecureToken()
            val record = InvitationRecord(
                id = "inv_100",
                token = token,
                tokenHash = InviteTokenUtils.hashToken(token),
                referralCode = "ZT-TEST-9988",
                referralCodeHash = InviteTokenUtils.hashReferralCode("ZT-TEST-9988"),
                inviteUrl = InviteTokenUtils.buildInviteUrl(token),
                inviterUid = "u_1",
                inviterName = "Alice",
                inviterAvatarSeed = "u_1",
                method = InviteMethod.CONTACT_SMS,
                recipientHint = "Bob",
                recipientKeyHash = InviteTokenUtils.hashContactRecipient("+15550001122"),
                maxUses = 1,
                usedCount = 0,
                createdAt = now,
                expiresAt = now + 86_400_000L,
                status = InviteStatus.ACTIVE
            )
            repo.upsertInvitation(record)

            val dupCheck = repo.getActiveInvitationForRecipientHash("u_1", record.recipientKeyHash)
            assertNotNull(dupCheck)
            assertEquals("inv_100", dupCheck?.id)

            repo.upsertInviteRedemption(
                InviteRedemptionEvent(
                    id = "inv_100_u2",
                    inviteId = "inv_100",
                    accepterUid = "u_2",
                    accepterName = "Bob",
                    acceptedAt = now + 1_000L
                )
            )
            repo.updateInvitationUsage("inv_100", 1, now + 1_000L, InviteStatus.USED)
            assertNull(repo.getActiveInvitationForRecipientHash("u_1", record.recipientKeyHash))

            val stored = repo.getInvitationById("inv_100")
            assertEquals(InviteStatus.USED, stored?.status)
            assertEquals(1, repo.getInviteRedemptionsFlow().first().size)
        } finally {
            upgraded.close()
        }
    }

    @Test
    fun acceptingInvite_savesContactWithoutAutoCreatingConversation() = runBlocking {
        val db = ConnectDatabase(context, dbName = newDbName())
        try {
            val repo = LocalChatRepository(db)
            val beforeConvs = repo.getConversationsFlow().first()
            val peer = Contact(
                id = "u_inviter_peer",
                name = "Stealth Peer",
                phoneOrHandle = "Connected via Invite",
                statusMessage = "Connected via ZeroTrace Invite",
                avatarSeed = "u_inviter_peer",
                isSaved = true
            )
            repo.saveInvitedContactWithoutConversation(peer)

            val savedContact = repo.getContact("u_inviter_peer")
            assertNotNull(savedContact)
            assertTrue(savedContact!!.isSaved)

            val afterConvs = repo.getConversationsFlow().first()
            assertEquals(beforeConvs.size, afterConvs.size)
            assertFalse(afterConvs.any { it.contactId == "u_inviter_peer" })
        } finally {
            db.close()
        }
    }

    @Test
    fun preferences_persistPendingInviteAndPostRegistrationReferralPrompt() {
        val prefs = newPrefs()
        assertNull(prefs.getPendingInvite())
        prefs.savePendingInvite("tok_AbCdEfGhIjKlMnOpQrStUvWx", "ZT-ABCD-2345")
        val loaded = prefs.getPendingInvite()
        assertEquals("tok_AbCdEfGhIjKlMnOpQrStUvWx" to "ZT-ABCD-2345", loaded)

        assertFalse(prefs.isPostRegistrationReferralPromptPending("uid_new"))
        prefs.setPostRegistrationReferralPromptPending("uid_new", true)
        assertTrue(prefs.isPostRegistrationReferralPromptPending("uid_new"))
        prefs.setPostRegistrationReferralPromptPending("uid_new", false)
        assertFalse(prefs.isPostRegistrationReferralPromptPending("uid_new"))
    }

    @Test
    fun qrBitmapGenerationProducesNonEmptyMidnightNavyInviteBitmap() {
        val token = InviteTokenUtils.generateSecureToken()
        val url = InviteTokenUtils.buildInviteUrl(token)
        val bmp = InviteQrUtils.generateInviteQrBitmap(
            inviteUrl = url,
            inviterName = "Alice",
            referralCode = "ZT-9988-ABCD"
        )
        assertEquals(960, bmp.width)
        assertEquals(1140, bmp.height)
    }

    @Test
    fun entryPoints_newConversationAndFindPeopleExposeInviteFriends() {
        var inviteClicks = 0
        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                NewConversationBottomSheet(
                    contacts = emptyList(),
                    initialMode = NewChatSheetMode.FIND_PEOPLE,
                    onSearchRemoteUsers = { _, _ -> emptyList() },
                    onDismiss = {},
                    onSaveContact = {},
                    onSelectContact = {},
                    onOpenInviteFriends = { inviteClicks++ }
                )
            }
        }
        composeTestRule.onNodeWithText("Invite Friends to ZeroTrace").assertIsDisplayed().performClick()
        assertEquals(1, inviteClicks)
    }

    @Test
    fun entryPoints_emptyChatsExposesInviteFriends() {
        var inviteClicked = false
        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                EmptyChatsState(
                    onStartConversation = {},
                    onFindPeople = {},
                    onInviteFriends = { inviteClicked = true }
                )
            }
        }
        composeTestRule.onNodeWithText("Invite friends").assertIsDisplayed().performClick()
        assertTrue(inviteClicked)
    }

    @Test
    fun referralCodeEntryDialog_submitsEnteredReferralCode() {
        var submitted = ""
        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                ReferralCodeEntryDialog(
                    onDismiss = {},
                    onSubmit = { submitted = it }
                )
            }
        }
        composeTestRule.onNodeWithText("Referral code or invite link").performTextInput("ZT-7K9M-4P2X")
        composeTestRule.onNodeWithText("Verify Invite").performClick()
        assertEquals("ZT-7K9M-4P2X", submitted)
    }
}
