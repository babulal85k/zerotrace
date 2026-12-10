package com.connect.chat

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.firebase.BotAdminBackendClient
import com.connect.chat.data.local.models.BotActionType
import com.connect.chat.data.local.models.BotStatus
import com.connect.chat.data.local.models.BotTriggerType
import com.connect.chat.data.local.models.BotType
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.monetization.MonetizationBackendClient
import com.connect.chat.ui.chat.MessageBubbleItem
import com.connect.chat.ui.components.ZeroTraceBottomNav
import com.connect.chat.ui.theme.ConnectTheme
import com.connect.chat.ui.theme.ThemeDefaults
import com.connect.chat.ui.theme.ZeroTraceThemeId
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GroupAndBotUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun sixTabBottomNav_rendersAllTabsBadgesAndHandlesSelection() {
        var selectedIdx = 0
        composeRule.setContent {
            ConnectTheme(themeConfig = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO))) {
                ZeroTraceBottomNav(
                    selectedIndex = selectedIdx,
                    unreadChatsCount = 4,
                    unreadGroupsCount = 7,
                    unviewedStatusCount = 2,
                    missedCallsCount = 1,
                    onSelectTab = { selectedIdx = it }
                )
            }
        }

        composeRule.onNodeWithText("Chats").assertIsDisplayed()
        composeRule.onNodeWithText("Groups").assertIsDisplayed()
        composeRule.onNodeWithText("Status").assertIsDisplayed()
        composeRule.onNodeWithText("Calls").assertIsDisplayed()
        composeRule.onNodeWithText("Vault").assertIsDisplayed()
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("7").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Groups, 7 unread group messages").performClick()
        composeRule.waitForIdle()
        assertEquals(1, selectedIdx)
    }

    @Test
    fun groupBotAnnouncementBubble_displaysSenderHeaderBotBadgeAndAckAction() {
        var ackClicks = 0
        val announcementMsg = Message(
            id = "msg_ann_1",
            conversationId = "group_grp_1",
            senderId = "bot_alert",
            receiverId = "grp_1",
            content = "Maintenance window tonight at 23:00 UTC.",
            type = MessageType.ANNOUNCEMENT,
            status = MessageStatus.DELIVERED,
            timestamp = System.currentTimeMillis(),
            senderType = "BOT",
            botId = "bot_alert",
            botOwnerAdminId = "adm_1",
            senderDisplayName = "Alert Bot",
            isAnnouncement = true,
            acknowledgedByCount = 3,
            hasAcknowledged = false,
            groupId = "grp_1"
        )

        composeRule.setContent {
            ConnectTheme(themeConfig = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.AMOLED))) {
                MessageBubbleItem(
                    message = announcementMsg,
                    isOutgoing = false,
                    outgoingBg = Color(0xFF0A4B78),
                    incomingBg = Color(0xFF142438),
                    showSenderHeader = true,
                    onAcknowledgeAnnouncement = { ackClicks++ }
                )
            }
        }

        composeRule.onNodeWithText("Alert Bot").assertIsDisplayed()
        composeRule.onNodeWithText("BOT").assertIsDisplayed()
        composeRule.onNodeWithText("ANNOUNCEMENT").assertIsDisplayed()
        composeRule.onNodeWithText("Maintenance window tonight at 23:00 UTC.").assertIsDisplayed()
        composeRule.onNodeWithText("Acknowledge (3)").performClick()
        composeRule.waitForIdle()
        assertEquals(1, ackClicks)
    }

    @Test
    fun botAdminBackendClient_parsesBotConfigGroupAndMessageJson() {
        val client = BotAdminBackendClient(MonetizationBackendClient())

        val botJson = JSONObject().apply {
            put("botId", "bot_42")
            put("ownerAdminId", "adm_9")
            put("displayName", "Concierge Bot")
            put("username", "concierge_bot")
            put("botType", "AUTOMATIC")
            put("status", "ACTIVE")
            put("configurationVersion", 2)
            put("groupIds", JSONArray(listOf("grp_alpha", "grp_beta")))
        }
        val parsedBot = client.parseBot(botJson)
        assertEquals("bot_42", parsedBot.botId)
        assertEquals(BotType.AUTOMATIC, parsedBot.botType)
        assertEquals(BotStatus.ACTIVE, parsedBot.status)
        assertEquals(listOf("grp_alpha", "grp_beta"), parsedBot.groupIds)

        val cfg = client.parseConfiguration(
            client.configurationToJson(
                com.connect.chat.data.local.models.BotConfiguration(
                    enabled = true,
                    enabledTriggers = listOf(BotTriggerType.KEYWORD_MATCH, BotTriggerType.BOT_MENTIONED),
                    enabledActions = listOf(BotActionType.SEND_CONFIGURED_RESPONSE),
                    welcomeMessage = "Hello!",
                    cooldownSeconds = 15,
                    maximumResponsesPerWindow = 10
                )
            )
        )
        assertTrue(cfg.enabled)
        assertEquals(listOf(BotTriggerType.KEYWORD_MATCH, BotTriggerType.BOT_MENTIONED), cfg.enabledTriggers)
        assertEquals(15, cfg.cooldownSeconds)

        val grpJson = JSONObject().apply {
            put("groupId", "grp_alpha")
            put("name", "Alpha Room")
            put("memberCount", 8)
            put("botCount", 1)
            put("myRole", "ADMIN")
            put("notificationPref", "MENTIONS_ONLY")
        }
        val parsedGroup = client.parseGroupInfo(grpJson)
        assertEquals("Alpha Room", parsedGroup.name)
        assertEquals(8, parsedGroup.memberCount)
        assertEquals(1, parsedGroup.botCount)

        val msgJson = JSONObject().apply {
            put("id", "gm_1")
            put("groupId", "grp_alpha")
            put("senderId", "bot_42")
            put("senderType", "BOT")
            put("botId", "bot_42")
            put("senderDisplayName", "Concierge Bot")
            put("type", "ANNOUNCEMENT")
            put("content", "Welcome aboard")
            put("isAnnouncement", true)
            put("acknowledgedBy", JSONArray(listOf("u1", "u2")))
        }
        val parsedMsg = client.parseGroupMessage(msgJson)
        assertEquals("BOT", parsedMsg.senderType)
        assertEquals("bot_42", parsedMsg.botId)
        assertTrue(parsedMsg.isAnnouncement)
        assertEquals(2, parsedMsg.acknowledgedByCount)
    }
}
