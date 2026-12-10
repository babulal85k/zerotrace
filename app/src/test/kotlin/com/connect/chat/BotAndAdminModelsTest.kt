package com.connect.chat

import com.connect.chat.data.local.models.AdminQuotaOverride
import com.connect.chat.data.local.models.AdminRecord
import com.connect.chat.data.local.models.AdminStatus
import com.connect.chat.data.local.models.BotActionType
import com.connect.chat.data.local.models.BotConfiguration
import com.connect.chat.data.local.models.BotDeletionJob
import com.connect.chat.data.local.models.BotDeletionJobStatus
import com.connect.chat.data.local.models.BotKeywordRule
import com.connect.chat.data.local.models.BotProfile
import com.connect.chat.data.local.models.BotQuietHours
import com.connect.chat.data.local.models.BotStatus
import com.connect.chat.data.local.models.BotTriggerType
import com.connect.chat.data.local.models.BotType
import com.connect.chat.data.local.models.GlobalBotPolicy
import com.connect.chat.data.local.models.GroupInfo
import com.connect.chat.data.local.models.GroupNotificationPref
import com.connect.chat.data.local.models.GroupPermissionLevel
import com.connect.chat.data.local.models.GroupRole
import com.connect.chat.data.local.models.GroupSettings
import com.connect.chat.data.local.models.KeywordMatchMode
import com.connect.chat.data.local.models.MentionBehavior
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.ui.chat.ChatTimelineItem
import com.connect.chat.ui.chat.buildChatTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotAndAdminModelsTest {

    @Test
    fun botProfileAndConfigurationDefaultsAndCopiesPreserveFields() {
        val config = BotConfiguration(
            enabled = true,
            enabledTriggers = listOf(
                BotTriggerType.KEYWORD_MATCH,
                BotTriggerType.BOT_MENTIONED,
                BotTriggerType.NEW_MEMBER_JOINED
            ),
            enabledActions = listOf(
                BotActionType.SEND_TEXT,
                BotActionType.SEND_WELCOME_MESSAGE,
                BotActionType.SEND_CONFIGURED_RESPONSE
            ),
            keywordRules = listOf(
                BotKeywordRule(
                    ruleId = "r1",
                    keyword = "status",
                    matchMode = KeywordMatchMode.CONTAINS,
                    response = "All relays operational",
                    enabled = true
                )
            ),
            responseTemplates = mapOf("help" to "Use @helper status"),
            welcomeMessage = "Welcome!",
            mentionBehavior = MentionBehavior.REPLY_WITH_TEMPLATE,
            allowedGroupIds = listOf("grp_1", "grp_2"),
            quietHours = BotQuietHours(enabled = true, startHourUtc = 23, endHourUtc = 7),
            cooldownSeconds = 10,
            maximumResponsesPerWindow = 15,
            allowBotMessages = false,
            botLoopMaxHops = 2,
            configurationVersion = 3
        )
        val profile = BotProfile(
            botId = "bot_1",
            ownerAdminId = "adm_1",
            displayName = "Helper Bot",
            username = "helper_bot",
            description = "Automates welcome & status replies",
            botType = BotType.AUTOMATIC,
            status = BotStatus.ACTIVE,
            configurationVersion = 3,
            groupIds = listOf("grp_1")
        )

        val paused = profile.copy(status = BotStatus.PAUSED)
        assertEquals(BotType.AUTOMATIC, profile.botType)
        assertEquals(BotStatus.PAUSED, paused.status)
        assertEquals(1, config.keywordRules.size)
        assertTrue(config.quietHours.enabled)
        assertFalse(config.allowBotMessages)
    }

    @Test
    fun groupInfoAndDeletionJobAndAdminRecordInvariants() {
        val admin = AdminRecord(
            uid = "adm_1",
            email = "admin@zerotrace.chat",
            displayName = "Ops Admin",
            status = AdminStatus.ACTIVE,
            botCount = 4,
            quotaOverride = AdminQuotaOverride(maxBotsPerAdmin = 50, maxActiveBots = 25)
        )
        val group = GroupInfo(
            groupId = "grp_ops",
            name = "ZeroTrace Ops",
            description = "Incident response room",
            category = "SECURITY",
            ownerUid = "adm_1",
            memberCount = 12,
            botCount = 2,
            settings = GroupSettings(
                whoCanSendMessages = GroupPermissionLevel.ALL_MEMBERS,
                whoCanAddMembers = GroupPermissionLevel.ADMINS_ONLY,
                whoCanPinAnnouncements = GroupPermissionLevel.OWNER_ONLY,
                botsEnabled = true,
                requireJoinApproval = true
            ),
            myRole = GroupRole.OWNER,
            notificationPref = GroupNotificationPref.MENTIONS_ONLY
        )
        val job = BotDeletionJob(
            jobId = "job_99",
            ownerAdminId = "adm_1",
            status = BotDeletionJobStatus.RUNNING,
            totalBots = 40,
            processedCount = 25,
            failedCount = 0
        )
        val policy = GlobalBotPolicy(
            botCreationEnabled = true,
            maxBotsPerAdminDefault = 500,
            maxActiveBotsDefault = 200,
            maxBotLoopHops = 2
        )

        assertEquals(AdminStatus.ACTIVE, admin.status)
        assertEquals(50, admin.quotaOverride?.maxBotsPerAdmin)
        assertEquals(GroupRole.OWNER, group.myRole)
        assertEquals(GroupNotificationPref.MENTIONS_ONLY, group.notificationPref)
        assertEquals(BotDeletionJobStatus.RUNNING, job.status)
        assertEquals(500, policy.maxBotsPerAdminDefault)
    }

    @Test
    fun buildChatTimelineGroupModeSplitsBotAndHumanClustersCorrectly() {
        val base = 1_780_000_000_000L
        val mHuman = Message(
            id = "m_h1",
            conversationId = "grp_1",
            senderId = "user_a",
            receiverId = "grp_1",
            content = "@opsbot status",
            type = MessageType.TEXT,
            status = MessageStatus.DELIVERED,
            timestamp = base,
            senderType = "HUMAN",
            senderDisplayName = "Alice",
            groupId = "grp_1"
        )
        val mBot1 = Message(
            id = "m_b1",
            conversationId = "grp_1",
            senderId = "bot_ops",
            receiverId = "grp_1",
            content = "All systems green",
            type = MessageType.TEXT,
            status = MessageStatus.DELIVERED,
            timestamp = base + 5_000L,
            senderType = "BOT",
            botId = "bot_ops",
            botOwnerAdminId = "adm_1",
            senderDisplayName = "Ops Bot",
            groupId = "grp_1"
        )
        val mBot2 = Message(
            id = "m_b2",
            conversationId = "grp_1",
            senderId = "bot_ops",
            receiverId = "grp_1",
            content = "Pinned health report",
            type = MessageType.ANNOUNCEMENT,
            status = MessageStatus.DELIVERED,
            timestamp = base + 10_000L,
            senderType = "BOT",
            botId = "bot_ops",
            botOwnerAdminId = "adm_1",
            senderDisplayName = "Ops Bot",
            isAnnouncement = true,
            groupId = "grp_1"
        )

        assertEquals("BOT", mBot1.senderType)
        assertEquals("HUMAN", mHuman.senderType)

        val timeline = buildChatTimeline(
            messages = listOf(mHuman, mBot1, mBot2),
            contactId = "grp_1",
            currentUserId = "me",
            reactionsByMessageId = emptyMap(),
            isGroupMode = true,
            nowMillis = base + 20_000L
        )
        val items = timeline.filterIsInstance<ChatTimelineItem.MessageItem>()
        assertEquals(3, items.size)
        // Human message stands alone
        assertTrue(items[0].isFirstInGroup)
        assertTrue(items[0].isLastInGroup)
        // Two consecutive bot messages from same botId cluster together
        assertTrue(items[1].isFirstInGroup)
        assertFalse(items[1].isLastInGroup)
        assertFalse(items[2].isFirstInGroup)
        assertTrue(items[2].isLastInGroup)
    }
}
