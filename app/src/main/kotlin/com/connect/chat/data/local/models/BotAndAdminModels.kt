package com.connect.chat.data.local.models

import kotlinx.serialization.Serializable

@Serializable
enum class AdminStatus { ACTIVE, SUSPENDED, REMOVED }

@Serializable
enum class BotType(val label: String) {
    MANUAL("Manual"),
    AUTOMATIC("Automatic")
}

@Serializable
enum class BotStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    SUSPENDED("Suspended"),
    DELETION_PENDING("Deletion Pending"),
    DELETED("Deleted")
}

@Serializable
enum class BotTriggerType(val label: String) {
    MESSAGE_RECEIVED("Any Message"),
    KEYWORD_MATCH("Keyword Match"),
    BOT_MENTIONED("Bot Mentioned"),
    NEW_MEMBER_JOINED("New Member Joined"),
    ADMIN_COMMAND("Admin Command"),
    SCHEDULED_EVENT("Scheduled Event")
}

@Serializable
enum class BotActionType(val label: String) {
    SEND_TEXT("Send Text"),
    SEND_WELCOME_MESSAGE("Send Welcome Message"),
    SEND_CONFIGURED_RESPONSE("Send Configured Response"),
    SEND_GROUP_INFORMATION("Send Group Info"),
    ADMIN_APPROVED_CUSTOM_ACTION("Approved Template Action")
}

@Serializable
enum class KeywordMatchMode(val label: String) {
    CONTAINS("Contains"),
    EXACT("Exact"),
    PREFIX("Starts With")
}

@Serializable
enum class MentionBehavior(val label: String) {
    REPLY_WITH_TEMPLATE("Reply with Template"),
    SEND_GROUP_INFO("Send Group Info"),
    IGNORE("Ignore")
}

@Serializable
enum class GroupRole(val label: String) {
    OWNER("Owner"),
    ADMIN("Admin"),
    MEMBER("Member")
}

@Serializable
enum class GroupPermissionLevel(val label: String) {
    OWNER_ONLY("Owner Only"),
    ADMINS_ONLY("Admins & Owner"),
    ALL_MEMBERS("All Members")
}

@Serializable
enum class GroupNotificationPref(val label: String) {
    ALL("All Messages"),
    MENTIONS_ONLY("Mentions Only"),
    MUTED("Muted")
}

@Serializable
enum class BotDeletionJobStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Running"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELED("Canceled")
}

@Serializable
data class AdminQuotaOverride(
    val maxBotsPerAdmin: Int? = null,
    val maxActiveBots: Int? = null
)

@Serializable
data class AdminRecord(
    val uid: String,
    val email: String = "",
    val displayName: String = "ZeroTrace Admin",
    val role: String = "admin",
    val status: AdminStatus = AdminStatus.ACTIVE,
    val botCount: Int = 0,
    val quotaOverride: AdminQuotaOverride? = null,
    val permissionsVersion: Int = 1,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val suspensionReason: String = ""
)

@Serializable
data class BotKeywordRule(
    val ruleId: String = "",
    val keyword: String,
    val matchMode: KeywordMatchMode = KeywordMatchMode.CONTAINS,
    val response: String,
    val enabled: Boolean = true
)

@Serializable
data class BotQuietHours(
    val enabled: Boolean = false,
    val startHourUtc: Int = 22,
    val endHourUtc: Int = 6
)

@Serializable
data class BotConfiguration(
    val enabled: Boolean = true,
    val enabledTriggers: List<BotTriggerType> = emptyList(),
    val enabledActions: List<BotActionType> = listOf(BotActionType.SEND_TEXT),
    val keywordRules: List<BotKeywordRule> = emptyList(),
    val responseTemplates: Map<String, String> = emptyMap(),
    val welcomeMessage: String = "",
    val mentionBehavior: MentionBehavior = MentionBehavior.REPLY_WITH_TEMPLATE,
    val allowedGroupIds: List<String> = emptyList(),
    val quietHours: BotQuietHours = BotQuietHours(),
    val cooldownSeconds: Int = 5,
    val maximumResponsesPerWindow: Int = 20,
    val allowBotMessages: Boolean = false,
    val botLoopMaxHops: Int = 2,
    val configurationVersion: Int = 1,
    val updatedAt: Long = 0L
)

@Serializable
data class BotProfile(
    val botId: String,
    val ownerAdminId: String,
    val displayName: String,
    val username: String,
    val description: String = "",
    val avatarUrl: String = "",
    val botType: BotType = BotType.MANUAL,
    val status: BotStatus = BotStatus.ACTIVE,
    val configurationVersion: Int = 1,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val suspensionReason: String = "",
    val groupIds: List<String> = emptyList()
)

@Serializable
data class BotOverviewStats(
    val total: Int = 0,
    val active: Int = 0,
    val paused: Int = 0,
    val suspended: Int = 0,
    val deletionPending: Int = 0,
    val manual: Int = 0,
    val automatic: Int = 0
)

@Serializable
data class BotUsageDaily(
    val botId: String,
    val ownerAdminId: String = "",
    val date: String = "",
    val messageCount: Int = 0,
    val triggerCount: Int = 0,
    val responseCount: Int = 0,
    val failureCount: Int = 0,
    val rateLimitCount: Int = 0
)

@Serializable
data class BotAuditEntry(
    val logId: String,
    val actorUid: String = "",
    val actorRole: String = "",
    val action: String,
    val botId: String = "",
    val ownerAdminId: String = "",
    val groupId: String = "",
    val jobId: String = "",
    val outcome: String = "SUCCESS",
    val timestamp: Long = 0L,
    val metadata: Map<String, String> = emptyMap()
)

@Serializable
data class BotDeletionJob(
    val jobId: String,
    val ownerAdminId: String,
    val status: BotDeletionJobStatus = BotDeletionJobStatus.PENDING,
    val totalBots: Int = 0,
    val processedCount: Int = 0,
    val failedCount: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val completedAt: Long = 0L,
    val errorSummary: String = ""
)

@Serializable
data class GlobalBotPolicy(
    val botCreationEnabled: Boolean = true,
    val maxBotsPerAdminDefault: Int = 500,
    val maxActiveBotsDefault: Int = 200,
    val maxMessagesPerMinutePerBot: Int = 30,
    val maxMessagesPerHourPerBot: Int = 500,
    val maxGroupsPerBot: Int = 100,
    val defaultCooldownSeconds: Int = 5,
    val allowBotToBotDefault: Boolean = false,
    val maxBotLoopHops: Int = 2,
    val scheduledTriggersEnabled: Boolean = false,
    val deletionBatchSize: Int = 25,
    val maxGroupMembersDefault: Int = 256
)

@Serializable
data class GroupSettings(
    val whoCanSendMessages: GroupPermissionLevel = GroupPermissionLevel.ALL_MEMBERS,
    val whoCanAddMembers: GroupPermissionLevel = GroupPermissionLevel.ADMINS_ONLY,
    val whoCanEditInfo: GroupPermissionLevel = GroupPermissionLevel.ADMINS_ONLY,
    val whoCanInvite: GroupPermissionLevel = GroupPermissionLevel.ADMINS_ONLY,
    val whoCanPinAnnouncements: GroupPermissionLevel = GroupPermissionLevel.ADMINS_ONLY,
    val botsEnabled: Boolean = true,
    val requireJoinApproval: Boolean = false
)

@Serializable
data class GroupInfo(
    val groupId: String,
    val name: String,
    val description: String = "",
    val category: String = "GENERAL",
    val avatarUrl: String = "",
    val ownerUid: String = "",
    val memberCount: Int = 1,
    val botCount: Int = 0,
    val settings: GroupSettings = GroupSettings(),
    val myRole: GroupRole = GroupRole.MEMBER,
    val notificationPref: GroupNotificationPref = GroupNotificationPref.ALL,
    val lastMessageText: String = "",
    val lastMessageAt: Long = 0L,
    val pinnedMessageId: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Serializable
data class GroupMember(
    val uid: String,
    val displayName: String,
    val username: String = "",
    val avatarSeed: String = uid,
    val role: GroupRole = GroupRole.MEMBER,
    val joinedAt: Long = 0L
)

@Serializable
data class GroupBotMember(
    val botId: String,
    val displayName: String,
    val username: String,
    val botType: BotType = BotType.MANUAL,
    val ownerAdminId: String = "",
    val addedAt: Long = 0L
)

@Serializable
data class GroupInvitation(
    val inviteId: String,
    val groupId: String,
    val groupName: String = "",
    val inviteUrl: String = "",
    val rawToken: String = "",
    val maxUses: Int = 25,
    val usedCount: Int = 0,
    val approvalRequired: Boolean = false,
    val expiresAt: Long = 0L,
    val status: String = "ACTIVE"
)

@Serializable
data class GroupJoinRequest(
    val uid: String,
    val groupId: String,
    val displayName: String,
    val username: String = "",
    val note: String = "",
    val createdAt: Long = 0L
)

@Serializable
data class GroupPinnedMessage(
    val messageId: String,
    val groupId: String,
    val pinnedBy: String = "",
    val pinnedByName: String = "",
    val senderName: String = "",
    val previewText: String = "",
    val pinnedAt: Long = 0L
)

data class GroupDetailsPayload(
    val group: GroupInfo,
    val myRole: GroupRole,
    val notificationPref: GroupNotificationPref,
    val members: List<GroupMember>,
    val bots: List<GroupBotMember>,
    val pinnedMessages: List<GroupPinnedMessage>
)
