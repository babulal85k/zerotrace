package com.connect.chat

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.local.models.Contact
import com.connect.chat.ui.common.NewChatSheetMode
import com.connect.chat.ui.common.NewConversationBottomSheet
import com.connect.chat.ui.theme.ConnectTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class PrivateDiscoveryStabilityTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun privateDiscoverySheet_upwardScrollAndOverscroll_keepsHeaderTabsAndSearchStationary() {
        val contacts = (1..16).map { idx ->
            Contact(
                id = "uid_stability_$idx",
                name = "Discovery User ${idx.toString().padStart(2, '0')}",
                phoneOrHandle = "@user$idx",
                isSaved = true
            )
        }
        var dismissed = false

        composeTestRule.setContent {
            ConnectTheme(darkTheme = true) {
                NewConversationBottomSheet(
                    contacts = contacts,
                    initialMode = NewChatSheetMode.FIND_PEOPLE,
                    onSearchRemoteUsers = { _, _ -> emptyList() },
                    onDismiss = { dismissed = true },
                    onSaveContact = {},
                    onSelectContact = {}
                )
            }
        }

        composeTestRule.waitForIdle()

        val searchPlaceholder = "Exact Email ID, Username, or Mobile No."
        val initialHeaderBounds = composeTestRule.onNodeWithText("Private Discovery").getUnclippedBoundsInRoot()
        val initialTabBounds = composeTestRule.onNodeWithText("Find people").getUnclippedBoundsInRoot()
        val initialSearchBounds = composeTestRule
            .onNodeWithText(searchPlaceholder)
            .getUnclippedBoundsInRoot()

        // 1) Upward swipe inside the contacts LazyColumn (including hitting the bottom overscroll boundary)
        val contactsList = composeTestRule.onNode(hasScrollToIndexAction())
        repeat(4) {
            contactsList.performTouchInput {
                swipeUp()
            }
            composeTestRule.waitForIdle()
        }

        // Verify contacts list actually scrolled upward
        composeTestRule.onNodeWithText("Discovery User 15").assertIsDisplayed()

        // 2) Upward swipe directly on the pinned header / tabs (must NOT bounce or jump sheet)
        composeTestRule.onNodeWithText("Private Discovery").performTouchInput {
            swipeUp()
        }
        composeTestRule.waitForIdle()

        val afterHeaderBounds = composeTestRule.onNodeWithText("Private Discovery").getUnclippedBoundsInRoot()
        val afterTabBounds = composeTestRule.onNodeWithText("Find people").getUnclippedBoundsInRoot()
        val afterSearchBounds = composeTestRule
            .onNodeWithText(searchPlaceholder)
            .getUnclippedBoundsInRoot()

        assertTrue(
            "Header jumped vertically: before=${initialHeaderBounds.top}, after=${afterHeaderBounds.top}",
            abs(initialHeaderBounds.top.value - afterHeaderBounds.top.value) < 0.5f
        )
        assertTrue(
            "Tabs jumped vertically: before=${initialTabBounds.top}, after=${afterTabBounds.top}",
            abs(initialTabBounds.top.value - afterTabBounds.top.value) < 0.5f
        )
        assertTrue(
            "Search field jumped vertically: before=${initialSearchBounds.top}, after=${afterSearchBounds.top}",
            abs(initialSearchBounds.top.value - afterSearchBounds.top.value) < 0.5f
        )
        assertEquals(false, dismissed)

        // 3) Close button still dismisses cleanly
        composeTestRule.onNodeWithContentDescription("Close").performClick()
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }
}
