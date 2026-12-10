package com.connect.chat

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.firebase.FirebaseConnectionStatus
import com.connect.chat.data.local.AppLockManager
import com.connect.chat.data.local.ChatPreferences
import com.connect.chat.data.local.ConnectDatabase
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.settings.SettingsTabContent
import com.connect.chat.ui.theme.ConnectTheme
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
class AccountDeletionAndIdentityAuditTest {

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

    @Test
    fun settingsAccountDeletionDialog_usesApprovedAccountCopyAndHidesFirebaseUid() {
        val rawUid = "AuditFirebaseUid9876543210XyZ"
        val appLockManager = AppLockManager(context)
        val chatPrefs = ChatPreferences(context)
        var deleteInvokedCount = 0

        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                SettingsTabContent(
                    firebaseStatus = FirebaseConnectionStatus.CONNECTED,
                    authState = AuthState.Authenticated(
                        uid = rawUid,
                        displayName = "ZeroTrace Tester",
                        phoneNumber = null,
                        email = "tester@zerotrace.app",
                        avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(rawUid)
                    ),
                    appLockManager = appLockManager,
                    chatPreferences = chatPrefs,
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
                    onDeleteAccount = { deleteInvokedCount++ },
                    isDeletingAccount = false
                )
            }
        }

        // Raw Firebase UID must never appear anywhere in Settings
        assertTrue(
            composeTestRule.onAllNodesWithText(rawUid, substring = true).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("User ID", substring = true).fetchSemanticsNodes().isEmpty()
        )

        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Delete My ZeroTrace Account"))
        composeTestRule.onNodeWithText("Delete My ZeroTrace Account").performClick()

        composeTestRule.onNodeWithText("Delete Your ZeroTrace Account?").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "This permanently deletes your ZeroTrace account, directory listing, and all local chats, call logs, and encrypted Vault files on this device."
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()
        composeTestRule.onNodeWithText("Delete Permanently").assertIsDisplayed()

        // Cancel does not invoke deletion
        composeTestRule.onNodeWithText("Cancel").performClick()
        assertEquals(0, deleteInvokedCount)

        // Confirm invokes deletion
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Delete My ZeroTrace Account"))
        composeTestRule.onNodeWithText("Delete My ZeroTrace Account").performClick()
        composeTestRule.onNodeWithText("Delete Permanently").performClick()
        assertEquals(1, deleteInvokedCount)
    }

    @Test
    fun settingsDeleteAccountButton_showsLoadingAndDisablesWhileDeleting() {
        val rawUid = "AuditLoadingUid1234567890AbCd"
        val appLockManager = AppLockManager(context)
        val chatPrefs = ChatPreferences(context)

        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                SettingsTabContent(
                    firebaseStatus = FirebaseConnectionStatus.CONNECTED,
                    authState = AuthState.Authenticated(
                        uid = rawUid,
                        displayName = "ZeroTrace Tester",
                        phoneNumber = null,
                        email = "tester@zerotrace.app"
                    ),
                    appLockManager = appLockManager,
                    chatPreferences = chatPrefs,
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
                    isDeletingAccount = true
                )
            }
        }

        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Deleting Account..."))
        composeTestRule.onNodeWithText("Deleting Account...")
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun clearAccountData_deletesUsersContactsConversationsAndMessagesCompletely() = runBlocking {
        val dbName = "test_account_wipe_${UUID.randomUUID().toString().take(8)}.db".also {
            createdDbNames.add(it)
        }
        val db = ConnectDatabase(context, dbName = dbName)
        try {
            val repo = LocalChatRepository(db)
            val alice = Contact(
                id = "uid_alice",
                name = "Alice",
                phoneOrHandle = "@alice",
                isSaved = true,
                avatarSeed = PublicIdentityUtils.opaqueAvatarSeed("uid_alice")
            )
            val convId = repo.startOrGetConversation(alice)
            repo.sendMessage(
                conversationId = convId,
                recipientId = "uid_alice",
                content = "Secret",
                type = MessageType.TEXT
            )

            assertFalse(db.getAllContacts().isEmpty())
            assertFalse(db.getAllConversations().isEmpty())
            assertFalse(db.getMessagesForConversation(convId).isEmpty())

            repo.clearAccountData()

            assertTrue(db.getAllContacts().isEmpty())
            assertTrue(db.getAllConversations().isEmpty())
            assertTrue(db.getMessagesForConversation(convId).isEmpty())
        } finally {
            db.close()
        }
    }
}
