package com.connect.chat

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.ui.contacts.SavedContactsContent
import com.connect.chat.ui.theme.ConnectTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SavedContactsUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun savedContacts_displaysFavoritesRecentAndAlphabetical_excludingBlockedAndUnsaved() {
        val now = System.currentTimeMillis()
        val contacts = listOf(
            Contact(id = "c_alice", name = "Alice Star", phoneOrHandle = "@alice", isSaved = true, isFavorite = true),
            Contact(id = "c_alice", name = "Alice Star Duplicate", phoneOrHandle = "@alice", isSaved = true, isFavorite = true),
            Contact(id = "c_zack", name = "Zack Zero", phoneOrHandle = "@zack", isSaved = true, isFavorite = false),
            Contact(id = "c_blocked", name = "Blocked Bob", phoneOrHandle = "@bob", isSaved = true, isBlocked = true),
            Contact(id = "c_unsaved", name = "Unsaved Eve", phoneOrHandle = "@eve", isSaved = false, isBlocked = false)
        )
        val convs = listOf(
            Conversation(
                id = "conv_c_zack",
                contactId = "c_zack",
                contactName = "Zack Zero",
                contactPhoneOrHandle = "@zack",
                contactAvatarSeed = "c_zack",
                lastMessage = "Hey",
                lastMessageTimestamp = now
            )
        )

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                SavedContactsContent(
                    contacts = contacts,
                    conversations = convs
                )
            }
        }

        composeRule.onNodeWithText("Saved Contacts").assertIsDisplayed()
        composeRule.onNodeWithText("FAVORITES").assertIsDisplayed()
        composeRule.onNodeWithText("RECENTLY CONTACTED").assertIsDisplayed()
        composeRule.onAllNodesWithText("Zack Zero").assertCountEquals(2)
        composeRule.onNodeWithText("Blocked Bob").assertDoesNotExist()
        composeRule.onNodeWithText("Unsaved Eve").assertDoesNotExist()
        composeRule.onNodeWithText("Alice Star Duplicate").assertDoesNotExist()
    }

    @Test
    fun savedContacts_searchFiltersContactsAndFavoriteToggleWorks() {
        val alice = Contact(id = "c_alice", name = "Alice Star", phoneOrHandle = "@alice", isSaved = true, isFavorite = false)
        val zack = Contact(id = "c_zack", name = "Zack Zero", phoneOrHandle = "@zack", isSaved = true, isFavorite = false)
        var toggledFavoriteId: String? = null

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                SavedContactsContent(
                    contacts = listOf(alice, zack),
                    onToggleFavorite = { toggledFavoriteId = it.id }
                )
            }
        }

        composeRule.onNodeWithText("Search saved contacts...").performTextInput("zack")
        composeRule.onNodeWithText("Zack Zero").assertIsDisplayed()
        composeRule.onNodeWithText("Alice Star").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("Favorite Zack Zero").performClick()
        assertEquals("c_zack", toggledFavoriteId)
    }

    @Test
    fun savedContacts_tapOpensProfilePreviewSheet() {
        val alice = Contact(
            id = "c_alice",
            name = "Alice Star",
            phoneOrHandle = "@alice",
            statusMessage = "ZeroTrace local encryption",
            isSaved = true
        )
        var openedChatId: String? = null

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                SavedContactsContent(
                    contacts = listOf(alice),
                    onOpenChat = { openedChatId = it.id }
                )
            }
        }

        composeRule.onNodeWithText("Alice Star").performClick()
        composeRule.onNodeWithText("ZeroTrace local encryption").assertIsDisplayed()
        composeRule.onNodeWithText("Message").performClick()
        assertEquals("c_alice", openedChatId)
    }

    @Test
    fun savedContacts_emptyAndErrorStatesRenderCleanly() {
        var retried = false

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                SavedContactsContent(
                    contacts = emptyList(),
                    errorMessage = "Network error",
                    onRetry = { retried = true }
                )
            }
        }

        composeRule.onNodeWithText("Network error").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        assertEquals(true, retried)
    }
}
