package com.connect.chat.data.firebase

import com.connect.chat.data.local.models.AdminQuotaOverride
import com.connect.chat.data.local.models.AdminRecord
import com.connect.chat.data.local.models.AdminStatus
import com.connect.chat.data.local.models.BotActionType
import com.connect.chat.data.local.models.BotAuditEntry
import com.connect.chat.data.local.models.BotConfiguration
import com.connect.chat.data.local.models.BotDeletionJob
import com.connect.chat.data.local.models.BotDeletionJobStatus
import com.connect.chat.data.local.models.BotKeywordRule
import com.connect.chat.data.local.models.BotOverviewStats
import com.connect.chat.data.local.models.BotProfile
import com.connect.chat.data.local.models.BotQuietHours
import com.connect.chat.data.local.models.BotStatus
import com.connect.chat.data.local.models.BotTriggerType
import com.connect.chat.data.local.models.BotType
import com.connect.chat.data.local.models.BotUsageDaily
import com.connect.chat.data.local.models.GlobalBotPolicy
import com.connect.chat.data.local.models.GroupBotMember
import com.connect.chat.data.local.models.GroupDetailsPayload
import com.connect.chat.data.local.models.GroupInfo
import com.connect.chat.data.local.models.GroupInvitation
import com.connect.chat.data.local.models.GroupJoinRequest
import com.connect.chat.data.local.models.GroupMember
import com.connect.chat.data.local.models.GroupNotificationPref
import com.connect.chat.data.local.models.GroupPermissionLevel
import com.connect.chat.data.local.models.GroupPinnedMessage
import com.connect.chat.data.local.models.GroupRole
import com.connect.chat.data.local.models.GroupSettings
import com.connect.chat.data.local.models.KeywordMatchMode
import com.connect.chat.data.local.models.MentionBehavior
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.monetization.MonetizationBackendClient
import org.json.JSONArray
import org.json.JSONObject

class BotAdminBackendClient(
    private val backendClient: MonetizationBackendClient
) {
    // =====================================================================
    // SUPER ADMIN: ADMIN HIERARCHY & BOT GOVERNANCE
    // =====================================================================

    suspend fun adminCreateBotAdmin(
        targetUid: String = "",
        email: String = "",
        displayName: String = ""
    ): Result<AdminRecord> {
        val body = JSONObject().apply {
            if (targetUid.isNotBlank()) put("targetUid", targetUid.trim())
            if (email.isNotBlank()) put("email", email.trim())
            if (displayName.isNotBlank()) put("displayName", displayName.trim())
        }
        return backendClient.post("adminCreateBotAdmin", body).map { parseAdmin(it.getJSONObject("admin")) }
    }

    suspend fun adminSuspendBotAdmin(targetUid: String, reason: String = ""): Result<AdminRecord> {
        val body = JSONObject().put("targetUid", targetUid).put("reason", reason)
        return backendClient.post("adminSuspendBotAdmin", body).map { parseAdmin(it.getJSONObject("admin")) }
    }

    suspend fun adminReactivateBotAdmin(targetUid: String): Result<AdminRecord> {
        val body = JSONObject().put("targetUid", targetUid)
        return backendClient.post("adminReactivateBotAdmin", body).map { parseAdmin(it.getJSONObject("admin")) }
    }

    suspend fun adminRemoveBotAdmin(targetUid: String, reason: String = ""): Result<Unit> {
        val body = JSONObject().put("targetUid", targetUid).put("reason", reason)
        return backendClient.post("adminRemoveBotAdmin", body).map { Unit }
    }

    suspend fun adminListBotAdmins(): Result<List<AdminRecord>> {
        return backendClient.post("adminListBotAdmins").map { res ->
            val arr = res.optJSONArray("admins") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseAdmin) }
        }
    }

    suspend fun adminListAllBots(
        ownerAdminId: String = "",
        status: String = "",
        query: String = ""
    ): Result<List<BotProfile>> {
        val body = JSONObject().apply {
            if (ownerAdminId.isNotBlank()) put("ownerAdminId", ownerAdminId)
            if (status.isNotBlank()) put("status", status)
            if (query.isNotBlank()) put("query", query)
            put("pageSize", 100)
        }
        return backendClient.post("adminListAllBots", body).map { res ->
            val arr = res.optJSONArray("bots") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseBot) }
        }
    }

    suspend fun adminSuspendBot(botId: String, reason: String = ""): Result<BotProfile> {
        return backendClient.post("adminSuspendBot", JSONObject().put("botId", botId).put("reason", reason))
            .map { parseBot(it.getJSONObject("bot")) }
    }

    suspend fun adminUnsuspendBot(botId: String): Result<BotProfile> {
        return backendClient.post("adminUnsuspendBot", JSONObject().put("botId", botId))
            .map { parseBot(it.getJSONObject("bot")) }
    }

    suspend fun adminDeleteBot(botId: String): Result<Unit> {
        return backendClient.post("adminDeleteBot", JSONObject().put("botId", botId)).map { Unit }
    }

    suspend fun adminTransferBotOwnership(botId: String, newOwnerAdminId: String): Result<BotProfile> {
        val body = JSONObject().put("botId", botId).put("newOwnerAdminId", newOwnerAdminId)
        return backendClient.post("adminTransferBotOwnership", body).map { parseBot(it.getJSONObject("bot")) }
    }

    suspend fun getGlobalBotPolicy(): Result<GlobalBotPolicy> {
        return backendClient.post("adminGetGlobalBotPolicy").map { parseGlobalPolicy(it.getJSONObject("policy")) }
    }

    suspend fun adminUpdateGlobalBotPolicy(policy: GlobalBotPolicy): Result<GlobalBotPolicy> {
        val p = JSONObject().apply {
            put("botCreationEnabled", policy.botCreationEnabled)
            put("maxBotsPerAdminDefault", policy.maxBotsPerAdminDefault)
            put("maxActiveBotsDefault", policy.maxActiveBotsDefault)
            put("maxMessagesPerMinutePerBot", policy.maxMessagesPerMinutePerBot)
            put("maxMessagesPerHourPerBot", policy.maxMessagesPerHourPerBot)
            put("maxGroupsPerBot", policy.maxGroupsPerBot)
            put("defaultCooldownSeconds", policy.defaultCooldownSeconds)
            put("allowBotToBotDefault", policy.allowBotToBotDefault)
            put("maxBotLoopHops", policy.maxBotLoopHops)
            put("scheduledTriggersEnabled", policy.scheduledTriggersEnabled)
            put("deletionBatchSize", policy.deletionBatchSize)
            put("maxGroupMembersDefault", policy.maxGroupMembersDefault)
        }
        return backendClient.post("adminUpdateGlobalBotPolicy", JSONObject().put("policy", p))
            .map { parseGlobalPolicy(it.getJSONObject("policy")) }
    }

    suspend fun adminSetAdminBotQuota(
        targetAdminUid: String,
        maxBotsPerAdmin: Int?,
        maxActiveBots: Int?
    ): Result<AdminRecord> {
        val body = JSONObject().put("targetAdminUid", targetAdminUid).apply {
            if (maxBotsPerAdmin != null) put("maxBotsPerAdmin", maxBotsPerAdmin)
            if (maxActiveBots != null) put("maxActiveBots", maxActiveBots)
        }
        return backendClient.post("adminSetAdminBotQuota", body).map { parseAdmin(it.getJSONObject("admin")) }
    }

    suspend fun adminViewBotAuditLogs(botId: String = "", limit: Int = 80): Result<List<BotAuditEntry>> {
        val body = JSONObject().apply {
            if (botId.isNotBlank()) put("botId", botId)
            put("limit", limit)
        }
        return backendClient.post("adminViewBotAuditLogs", body).map { res ->
            val arr = res.optJSONArray("logs") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseAuditEntry) }
        }
    }

    suspend fun adminListBotDeletionJobs(): Result<List<BotDeletionJob>> {
        return backendClient.post("adminListBotDeletionJobs").map { res ->
            val arr = res.optJSONArray("jobs") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseJob) }
        }
    }

    suspend fun adminCancelBotDeletionJob(jobId: String): Result<BotDeletionJob> {
        return backendClient.post("adminCancelBotDeletionJob", JSONObject().put("jobId", jobId))
            .map { parseJob(it.getJSONObject("job")) }
    }

    // =====================================================================
    // ADMIN: BOT MANAGEMENT, CONFIG, EXECUTION & BULK DELETE
    // =====================================================================

    suspend fun createBot(
        displayName: String,
        username: String,
        description: String,
        botType: BotType,
        initialStatus: BotStatus = BotStatus.ACTIVE,
        configuration: BotConfiguration? = null,
        idempotencyKey: String = ""
    ): Result<Pair<BotProfile, BotConfiguration>> {
        val body = JSONObject().apply {
            put("displayName", displayName)
            put("username", username)
            put("description", description)
            put("botType", botType.name)
            put("status", initialStatus.name)
            if (idempotencyKey.isNotBlank()) put("idempotencyKey", idempotencyKey)
            if (configuration != null) put("configuration", configurationToJson(configuration))
        }
        return backendClient.post("createBot", body).map { res ->
            parseBot(res.getJSONObject("bot")) to parseConfiguration(res.getJSONObject("configuration"))
        }
    }

    data class OwnedBotsResult(
        val bots: List<BotProfile>,
        val stats: BotOverviewStats,
        val totalMatched: Int,
        val nextOffset: Int?
    )

    suspend fun getOwnedBots(
        query: String = "",
        status: BotStatus? = null,
        botType: BotType? = null,
        sortBy: String = "updatedAt",
        pageSize: Int = 50,
        offset: Int = 0
    ): Result<OwnedBotsResult> {
        val body = JSONObject().apply {
            if (query.isNotBlank()) put("query", query)
            if (status != null) put("status", status.name)
            if (botType != null) put("botType", botType.name)
            put("sortBy", sortBy)
            put("pageSize", pageSize)
            put("offset", offset)
        }
        return backendClient.post("getOwnedBots", body).map { res ->
            val arr = res.optJSONArray("bots") ?: JSONArray()
            val s = res.optJSONObject("stats") ?: JSONObject()
            OwnedBotsResult(
                bots = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseBot) },
                stats = BotOverviewStats(
                    total = s.optInt("total", 0),
                    active = s.optInt("active", 0),
                    paused = s.optInt("paused", 0),
                    suspended = s.optInt("suspended", 0),
                    deletionPending = s.optInt("deletionPending", 0),
                    manual = s.optInt("manual", 0),
                    automatic = s.optInt("automatic", 0)
                ),
                totalMatched = res.optInt("totalMatched", 0),
                nextOffset = if (res.isNull("nextOffset")) null else res.optInt("nextOffset")
            )
        }
    }

    data class BotDetailsResult(
        val bot: BotProfile,
        val configuration: BotConfiguration,
        val assignedGroups: List<Pair<String, String>>,
        val todayUsage: BotUsageDaily
    )

    suspend fun getBotDetails(botId: String): Result<BotDetailsResult> {
        return backendClient.post("getBotDetails", JSONObject().put("botId", botId)).map { res ->
            val bot = parseBot(res.getJSONObject("bot"))
            val cfg = parseConfiguration(res.getJSONObject("configuration"))
            val gArr = res.optJSONArray("assignedGroups") ?: JSONArray()
            val groups = (0 until gArr.length()).mapNotNull { i ->
                gArr.optJSONObject(i)?.let { g ->
                    g.optString("groupId") to g.optString("groupName", g.optString("groupId"))
                }
            }
            val u = res.optJSONObject("todayUsage") ?: JSONObject()
            BotDetailsResult(
                bot = bot,
                configuration = cfg,
                assignedGroups = groups,
                todayUsage = BotUsageDaily(
                    botId = botId,
                    date = u.optString("date"),
                    messageCount = u.optInt("messageCount", 0),
                    triggerCount = u.optInt("triggerCount", 0),
                    responseCount = u.optInt("responseCount", 0),
                    failureCount = u.optInt("failureCount", 0),
                    rateLimitCount = u.optInt("rateLimitCount", 0)
                )
            )
        }
    }

    suspend fun updateBotProfile(
        botId: String,
        displayName: String? = null,
        username: String? = null,
        description: String? = null,
        botType: BotType? = null
    ): Result<BotProfile> {
        val updates = JSONObject().apply {
            if (displayName != null) put("displayName", displayName)
            if (username != null) put("username", username)
            if (description != null) put("description", description)
            if (botType != null) put("botType", botType.name)
        }
        return backendClient.post("updateBotProfile", JSONObject().put("botId", botId).put("updates", updates))
            .map { parseBot(it.getJSONObject("bot")) }
    }

    suspend fun updateBotConfiguration(botId: String, config: BotConfiguration): Result<BotConfiguration> {
        val body = JSONObject().put("botId", botId).put("configuration", configurationToJson(config))
        return backendClient.post("updateBotConfiguration", body).map { parseConfiguration(it.getJSONObject("configuration")) }
    }

    suspend fun pauseBot(botId: String): Result<BotProfile> =
        backendClient.post("pauseBot", JSONObject().put("botId", botId)).map { parseBot(it.getJSONObject("bot")) }

    suspend fun resumeBot(botId: String): Result<BotProfile> =
        backendClient.post("resumeBot", JSONObject().put("botId", botId)).map { parseBot(it.getJSONObject("bot")) }

    suspend fun deleteBot(botId: String): Result<Unit> =
        backendClient.post("deleteBot", JSONObject().put("botId", botId)).map { Unit }

    suspend fun requestDeleteAllOwnedBots(confirmPhrase: String): Result<BotDeletionJob> {
        val body = JSONObject().put("confirmPhrase", confirmPhrase)
        return backendClient.post("requestDeleteAllOwnedBots", body).map { parseJob(it.getJSONObject("job")) }
    }

    suspend fun processBotDeletionJob(jobId: String): Result<BotDeletionJob> {
        return backendClient.post("processBotDeletionJob", JSONObject().put("jobId", jobId))
            .map { parseJob(it.getJSONObject("job")) }
    }

    suspend fun getBotDeletionJobStatus(jobId: String): Result<BotDeletionJob> {
        return backendClient.post("getBotDeletionJobStatus", JSONObject().put("jobId", jobId))
            .map { parseJob(it.getJSONObject("job")) }
    }

    suspend fun listPermittedGroups(): Result<List<GroupInfo>> {
        return backendClient.post("listPermittedGroups").map { res ->
            val arr = res.optJSONArray("groups") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseGroupInfo) }
        }
    }

    suspend fun addBotToGroup(groupId: String, botId: String): Result<Unit> {
        return backendClient.post("addBotToGroup", JSONObject().put("groupId", groupId).put("botId", botId))
            .map { Unit }
    }

    suspend fun removeBotFromGroup(groupId: String, botId: String): Result<Unit> {
        return backendClient.post("removeBotFromGroup", JSONObject().put("groupId", groupId).put("botId", botId))
            .map { Unit }
    }

    suspend fun sendManualBotMessage(
        botId: String,
        groupId: String,
        text: String,
        actionType: BotActionType = BotActionType.SEND_TEXT,
        templateKey: String = ""
    ): Result<Message> {
        val body = JSONObject().apply {
            put("botId", botId)
            put("groupId", groupId)
            put("text", text)
            put("actionType", actionType.name)
            if (templateKey.isNotBlank()) put("templateKey", templateKey)
            put("idempotencyKey", "manual_${botId}_${groupId}_${System.currentTimeMillis() / 2000L}")
        }
        return backendClient.post("sendManualBotMessage", body).map { parseGroupMessage(it.getJSONObject("message")) }
    }

    suspend fun getBotActivity(botId: String, limit: Int = 50): Result<List<BotAuditEntry>> {
        return backendClient.post("getBotActivity", JSONObject().put("botId", botId).put("limit", limit)).map { res ->
            val arr = res.optJSONArray("logs") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseAuditEntry) }
        }
    }

    // =====================================================================
    // GROUPS, MEMBERS, INVITATIONS & GROUP MESSAGING
    // =====================================================================

    suspend fun createGroup(
        name: String,
        description: String,
        category: String = "GENERAL",
        memberUids: List<String>,
        botIds: List<String> = emptyList(),
        settings: GroupSettings = GroupSettings()
    ): Result<GroupInfo> {
        val body = JSONObject().apply {
            put("name", name)
            put("description", description)
            put("category", category)
            put("memberUids", JSONArray(memberUids))
            if (botIds.isNotEmpty()) put("botIds", JSONArray(botIds))
            put("settings", groupSettingsToJson(settings))
        }
        return backendClient.post("createGroup", body).map { parseGroupInfo(it.getJSONObject("group")) }
    }

    suspend fun listMyGroups(): Result<List<GroupInfo>> {
        return backendClient.post("listMyGroups").map { res ->
            val arr = res.optJSONArray("groups") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseGroupInfo) }
        }
    }

    suspend fun getGroupDetails(groupId: String): Result<GroupDetailsPayload> {
        return backendClient.post("getGroupDetails", JSONObject().put("groupId", groupId)).map { res ->
            val group = parseGroupInfo(res.getJSONObject("group"))
            val myRole = runCatching { GroupRole.valueOf(res.optString("myRole", "MEMBER")) }.getOrDefault(GroupRole.MEMBER)
            val pref = runCatching { GroupNotificationPref.valueOf(res.optString("notificationPref", "ALL")) }.getOrDefault(GroupNotificationPref.ALL)
            val mArr = res.optJSONArray("members") ?: JSONArray()
            val members = (0 until mArr.length()).mapNotNull { i -> mArr.optJSONObject(i)?.let(::parseGroupMember) }
            val bArr = res.optJSONArray("bots") ?: JSONArray()
            val bots = (0 until bArr.length()).mapNotNull { i -> bArr.optJSONObject(i)?.let(::parseGroupBot) }
            val pArr = res.optJSONArray("pinnedMessages") ?: JSONArray()
            val pinned = (0 until pArr.length()).mapNotNull { i -> pArr.optJSONObject(i)?.let(::parsePinnedMessage) }
            GroupDetailsPayload(group, myRole, pref, members, bots, pinned)
        }
    }

    suspend fun updateGroup(groupId: String, name: String? = null, description: String? = null, category: String? = null): Result<GroupInfo> {
        val updates = JSONObject().apply {
            if (name != null) put("name", name)
            if (description != null) put("description", description)
            if (category != null) put("category", category)
        }
        return backendClient.post("updateGroup", JSONObject().put("groupId", groupId).put("updates", updates))
            .map { parseGroupInfo(it.getJSONObject("group")) }
    }

    suspend fun updateGroupPermissions(groupId: String, settings: GroupSettings): Result<GroupInfo> {
        return backendClient.post("updateGroupPermissions", JSONObject().put("groupId", groupId).put("settings", groupSettingsToJson(settings)))
            .map { parseGroupInfo(it.getJSONObject("group")) }
    }

    suspend fun addGroupMembers(groupId: String, memberUids: List<String>): Result<GroupInfo> {
        return backendClient.post("addGroupMembers", JSONObject().put("groupId", groupId).put("memberUids", JSONArray(memberUids)))
            .map { parseGroupInfo(it.getJSONObject("group")) }
    }

    suspend fun removeGroupMember(groupId: String, targetUid: String): Result<Unit> =
        backendClient.post("removeGroupMember", JSONObject().put("groupId", groupId).put("targetUid", targetUid)).map { Unit }

    suspend fun promoteGroupAdmin(groupId: String, targetUid: String): Result<Unit> =
        backendClient.post("promoteGroupAdmin", JSONObject().put("groupId", groupId).put("targetUid", targetUid)).map { Unit }

    suspend fun demoteGroupAdmin(groupId: String, targetUid: String): Result<Unit> =
        backendClient.post("demoteGroupAdmin", JSONObject().put("groupId", groupId).put("targetUid", targetUid)).map { Unit }

    suspend fun transferGroupOwnership(groupId: String, newOwnerUid: String): Result<GroupInfo> =
        backendClient.post("transferGroupOwnership", JSONObject().put("groupId", groupId).put("newOwnerUid", newOwnerUid))
            .map { parseGroupInfo(it.getJSONObject("group")) }

    suspend fun leaveGroup(groupId: String): Result<Unit> =
        backendClient.post("leaveGroup", JSONObject().put("groupId", groupId)).map { Unit }

    suspend fun deleteGroup(groupId: String): Result<Unit> =
        backendClient.post("deleteGroup", JSONObject().put("groupId", groupId)).map { Unit }

    suspend fun createGroupInvitation(groupId: String, maxUses: Int = 25, approvalRequired: Boolean? = null): Result<GroupInvitation> {
        val body = JSONObject().put("groupId", groupId).put("maxUses", maxUses).apply {
            if (approvalRequired != null) put("approvalRequired", approvalRequired)
        }
        return backendClient.post("createGroupInvitation", body).map { res ->
            val obj = res.getJSONObject("invitation")
            GroupInvitation(
                inviteId = obj.optString("inviteId"),
                groupId = obj.optString("groupId"),
                groupName = obj.optString("groupName"),
                inviteUrl = obj.optString("inviteUrl"),
                rawToken = obj.optString("rawToken"),
                maxUses = obj.optInt("maxUses", 25),
                usedCount = obj.optInt("usedCount", 0),
                approvalRequired = obj.optBoolean("approvalRequired", false),
                expiresAt = obj.optLong("expiresAt", 0L),
                status = obj.optString("status", "ACTIVE")
            )
        }
    }

    suspend fun revokeGroupInvitation(groupId: String, inviteId: String): Result<Unit> =
        backendClient.post("revokeGroupInvitation", JSONObject().put("groupId", groupId).put("inviteId", inviteId)).map { Unit }

    data class GroupInvitePreview(
        val groupId: String,
        val groupName: String,
        val description: String,
        val memberCount: Int,
        val approvalRequired: Boolean
    )

    suspend fun previewGroupInvitation(token: String): Result<GroupInvitePreview> {
        return backendClient.post("previewGroupInvitation", JSONObject().put("token", token)).map { res ->
            GroupInvitePreview(
                groupId = res.optString("groupId"),
                groupName = res.optString("groupName"),
                description = res.optString("description"),
                memberCount = res.optInt("memberCount", 1),
                approvalRequired = res.optBoolean("approvalRequired", false)
            )
        }
    }

    suspend fun joinGroup(token: String): Result<String> {
        return backendClient.post("joinGroup", JSONObject().put("token", token)).map { it.optString("status", "JOINED") }
    }

    suspend fun listGroupJoinRequests(groupId: String): Result<List<GroupJoinRequest>> {
        return backendClient.post("listGroupJoinRequests", JSONObject().put("groupId", groupId)).map { res ->
            val arr = res.optJSONArray("requests") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { r ->
                    GroupJoinRequest(
                        uid = r.optString("uid"),
                        groupId = r.optString("groupId", groupId),
                        displayName = r.optString("displayName", "User"),
                        username = r.optString("username"),
                        note = r.optString("note"),
                        createdAt = r.optLong("createdAt", 0L)
                    )
                }
            }
        }
    }

    suspend fun approveGroupJoin(groupId: String, targetUid: String): Result<Unit> =
        backendClient.post("approveGroupJoin", JSONObject().put("groupId", groupId).put("targetUid", targetUid)).map { Unit }

    suspend fun rejectGroupJoin(groupId: String, targetUid: String): Result<Unit> =
        backendClient.post("rejectGroupJoin", JSONObject().put("groupId", groupId).put("targetUid", targetUid)).map { Unit }

    suspend fun sendGroupMessage(
        groupId: String,
        message: Message,
        mediaBase64: String? = null,
        mediaGzipped: Boolean = false
    ): Result<Message> {
        val body = JSONObject().apply {
            put("id", message.id)
            put("groupId", groupId)
            put("type", message.type.name)
            put("content", message.content)
            put("isAnnouncement", message.isAnnouncement)
            message.replyToMessageId?.let { put("replyToMessageId", it) }
            message.replySenderName?.let { put("replySenderName", it) }
            message.replyPreview?.let { put("replyPreview", it) }
            message.replyType?.let { put("replyType", it.name) }
            if (message.isForwarded) {
                put("isForwarded", true)
                message.forwardedFromName?.let { put("forwardedFromName", it) }
            }
            message.mediaDurationSeconds?.let { put("mediaDurationSeconds", it) }
            message.mediaFileName?.let { put("mediaFileName", it) }
            message.mediaMimeType?.let { put("mediaMimeType", it) }
            message.mediaSizeBytes?.let { put("mediaSizeBytes", it) }
            if (!mediaBase64.isNullOrBlank()) {
                put("mediaBase64", mediaBase64)
                put("mediaGzipped", mediaGzipped)
            }
        }
        return backendClient.post("sendGroupMessage", body).map { parseGroupMessage(it.getJSONObject("message")) }
    }

    suspend fun listGroupMessages(groupId: String, beforeTimestamp: Long? = null, limit: Int = 40): Result<List<Message>> {
        val body = JSONObject().put("groupId", groupId).put("limit", limit).apply {
            if (beforeTimestamp != null) put("beforeTimestamp", beforeTimestamp)
        }
        return backendClient.post("listGroupMessages", body).map { res ->
            val arr = res.optJSONArray("messages") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseGroupMessage) }
        }
    }

    suspend fun editGroupMessage(groupId: String, messageId: String, newContent: String): Result<Unit> =
        backendClient.post("editGroupMessage", JSONObject().put("groupId", groupId).put("messageId", messageId).put("newContent", newContent)).map { Unit }

    suspend fun deleteGroupMessage(groupId: String, messageId: String): Result<Unit> =
        backendClient.post("deleteGroupMessage", JSONObject().put("groupId", groupId).put("messageId", messageId).put("deleteForEveryone", true)).map { Unit }

    suspend fun pinGroupMessage(groupId: String, messageId: String): Result<Unit> =
        backendClient.post("pinGroupMessage", JSONObject().put("groupId", groupId).put("messageId", messageId)).map { Unit }

    suspend fun unpinGroupMessage(groupId: String, messageId: String): Result<Unit> =
        backendClient.post("unpinGroupMessage", JSONObject().put("groupId", groupId).put("messageId", messageId)).map { Unit }

    suspend fun addGroupReaction(groupId: String, messageId: String, emoji: String): Result<Unit> =
        backendClient.post("addGroupReaction", JSONObject().put("groupId", groupId).put("messageId", messageId).put("emoji", emoji)).map { Unit }

    suspend fun removeGroupReaction(groupId: String, messageId: String): Result<Unit> =
        backendClient.post("removeGroupReaction", JSONObject().put("groupId", groupId).put("messageId", messageId)).map { Unit }

    suspend fun acknowledgeAnnouncement(groupId: String, messageId: String): Result<Int> =
        backendClient.post("acknowledgeAnnouncement", JSONObject().put("groupId", groupId).put("messageId", messageId))
            .map { it.optInt("acknowledgedCount", 1) }

    suspend fun updateGroupNotificationPreference(groupId: String, pref: GroupNotificationPref): Result<Unit> =
        backendClient.post("updateGroupNotificationPreference", JSONObject().put("groupId", groupId).put("preference", pref.name)).map { Unit }

    suspend fun reportGroupContent(groupId: String, messageId: String = "", reason: String, details: String = ""): Result<Unit> =
        backendClient.post("reportGroupContent", JSONObject().apply {
            put("groupId", groupId)
            if (messageId.isNotBlank()) put("messageId", messageId)
            put("reason", reason)
            put("details", details)
        }).map { Unit }

    // =====================================================================
    // JSON PARSING & SERIALIZATION HELPERS
    // =====================================================================

    private fun parseAdmin(obj: JSONObject): AdminRecord {
        val q = obj.optJSONObject("quotaOverride")
        return AdminRecord(
            uid = obj.optString("uid"),
            email = obj.optString("email"),
            displayName = obj.optString("displayName", "ZeroTrace Admin"),
            role = obj.optString("role", "admin"),
            status = runCatching { AdminStatus.valueOf(obj.optString("status", "ACTIVE")) }.getOrDefault(AdminStatus.ACTIVE),
            botCount = obj.optInt("botCount", 0),
            quotaOverride = q?.let {
                AdminQuotaOverride(
                    maxBotsPerAdmin = if (it.has("maxBotsPerAdmin")) it.optInt("maxBotsPerAdmin") else null,
                    maxActiveBots = if (it.has("maxActiveBots")) it.optInt("maxActiveBots") else null
                )
            },
            permissionsVersion = obj.optInt("permissionsVersion", 1),
            createdAt = obj.optLong("createdAt", 0L),
            updatedAt = obj.optLong("updatedAt", 0L),
            suspensionReason = obj.optString("suspensionReason")
        )
    }

    internal fun parseBot(obj: JSONObject): BotProfile {
        val gArr = obj.optJSONArray("groupIds") ?: JSONArray()
        return BotProfile(
            botId = obj.optString("botId"),
            ownerAdminId = obj.optString("ownerAdminId"),
            displayName = obj.optString("displayName"),
            username = obj.optString("username"),
            description = obj.optString("description"),
            avatarUrl = obj.optString("avatarUrl"),
            botType = runCatching { BotType.valueOf(obj.optString("botType", "MANUAL")) }.getOrDefault(BotType.MANUAL),
            status = runCatching { BotStatus.valueOf(obj.optString("status", "ACTIVE")) }.getOrDefault(BotStatus.ACTIVE),
            configurationVersion = obj.optInt("configurationVersion", 1),
            createdAt = obj.optLong("createdAt", 0L),
            updatedAt = obj.optLong("updatedAt", 0L),
            suspensionReason = obj.optString("suspensionReason"),
            groupIds = (0 until gArr.length()).mapNotNull { i -> gArr.optString(i).takeIf { it.isNotBlank() } }
        )
    }

    internal fun parseConfiguration(obj: JSONObject): BotConfiguration {
        val tArr = obj.optJSONArray("enabledTriggers") ?: JSONArray()
        val aArr = obj.optJSONArray("enabledActions") ?: JSONArray()
        val kArr = obj.optJSONArray("keywordRules") ?: JSONArray()
        val gArr = obj.optJSONArray("allowedGroupIds") ?: JSONArray()
        val tplObj = obj.optJSONObject("responseTemplates") ?: JSONObject()
        val templates = buildMap {
            tplObj.keys().forEach { key -> put(key, tplObj.optString(key)) }
        }
        val qh = obj.optJSONObject("quietHours") ?: JSONObject()
        return BotConfiguration(
            enabled = obj.optBoolean("enabled", true),
            enabledTriggers = (0 until tArr.length()).mapNotNull { i ->
                runCatching { BotTriggerType.valueOf(tArr.optString(i)) }.getOrNull()
            },
            enabledActions = (0 until aArr.length()).mapNotNull { i ->
                runCatching { BotActionType.valueOf(aArr.optString(i)) }.getOrNull()
            },
            keywordRules = (0 until kArr.length()).mapNotNull { i ->
                kArr.optJSONObject(i)?.let { r ->
                    BotKeywordRule(
                        ruleId = r.optString("ruleId"),
                        keyword = r.optString("keyword"),
                        matchMode = runCatching { KeywordMatchMode.valueOf(r.optString("matchMode", "CONTAINS")) }.getOrDefault(KeywordMatchMode.CONTAINS),
                        response = r.optString("response"),
                        enabled = r.optBoolean("enabled", true)
                    )
                }
            },
            responseTemplates = templates,
            welcomeMessage = obj.optString("welcomeMessage"),
            mentionBehavior = runCatching { MentionBehavior.valueOf(obj.optString("mentionBehavior", "REPLY_WITH_TEMPLATE")) }.getOrDefault(MentionBehavior.REPLY_WITH_TEMPLATE),
            allowedGroupIds = (0 until gArr.length()).mapNotNull { i -> gArr.optString(i).takeIf { it.isNotBlank() } },
            quietHours = BotQuietHours(
                enabled = qh.optBoolean("enabled", false),
                startHourUtc = qh.optInt("startHourUtc", 22),
                endHourUtc = qh.optInt("endHourUtc", 6)
            ),
            cooldownSeconds = obj.optInt("cooldownSeconds", 5),
            maximumResponsesPerWindow = obj.optInt("maximumResponsesPerWindow", 20),
            allowBotMessages = obj.optBoolean("allowBotMessages", false),
            botLoopMaxHops = obj.optInt("botLoopMaxHops", 2),
            configurationVersion = obj.optInt("configurationVersion", 1),
            updatedAt = obj.optLong("updatedAt", 0L)
        )
    }

    internal fun configurationToJson(config: BotConfiguration): JSONObject = JSONObject().apply {
        put("enabled", config.enabled)
        put("enabledTriggers", JSONArray(config.enabledTriggers.map { it.name }))
        put("enabledActions", JSONArray(config.enabledActions.map { it.name }))
        put("keywordRules", JSONArray().apply {
            config.keywordRules.forEach { r ->
                put(JSONObject().apply {
                    if (r.ruleId.isNotBlank()) put("ruleId", r.ruleId)
                    put("keyword", r.keyword)
                    put("matchMode", r.matchMode.name)
                    put("response", r.response)
                    put("enabled", r.enabled)
                })
            }
        })
        put("responseTemplates", JSONObject().apply {
            config.responseTemplates.forEach { (k, v) -> put(k, v) }
        })
        put("welcomeMessage", config.welcomeMessage)
        put("mentionBehavior", config.mentionBehavior.name)
        put("allowedGroupIds", JSONArray(config.allowedGroupIds))
        put("quietHours", JSONObject().apply {
            put("enabled", config.quietHours.enabled)
            put("startHourUtc", config.quietHours.startHourUtc)
            put("endHourUtc", config.quietHours.endHourUtc)
        })
        put("cooldownSeconds", config.cooldownSeconds)
        put("maximumResponsesPerWindow", config.maximumResponsesPerWindow)
        put("allowBotMessages", config.allowBotMessages)
        put("botLoopMaxHops", config.botLoopMaxHops)
    }

    private fun parseJob(obj: JSONObject): BotDeletionJob = BotDeletionJob(
        jobId = obj.optString("jobId"),
        ownerAdminId = obj.optString("ownerAdminId"),
        status = runCatching { BotDeletionJobStatus.valueOf(obj.optString("status", "PENDING")) }.getOrDefault(BotDeletionJobStatus.PENDING),
        totalBots = obj.optInt("totalBots", 0),
        processedCount = obj.optInt("processedCount", 0),
        failedCount = obj.optInt("failedCount", 0),
        createdAt = obj.optLong("createdAt", 0L),
        updatedAt = obj.optLong("updatedAt", 0L),
        completedAt = obj.optLong("completedAt", 0L),
        errorSummary = obj.optString("errorSummary")
    )

    private fun parseGlobalPolicy(obj: JSONObject): GlobalBotPolicy = GlobalBotPolicy(
        botCreationEnabled = obj.optBoolean("botCreationEnabled", true),
        maxBotsPerAdminDefault = obj.optInt("maxBotsPerAdminDefault", 500),
        maxActiveBotsDefault = obj.optInt("maxActiveBotsDefault", 200),
        maxMessagesPerMinutePerBot = obj.optInt("maxMessagesPerMinutePerBot", 30),
        maxMessagesPerHourPerBot = obj.optInt("maxMessagesPerHourPerBot", 500),
        maxGroupsPerBot = obj.optInt("maxGroupsPerBot", 100),
        defaultCooldownSeconds = obj.optInt("defaultCooldownSeconds", 5),
        allowBotToBotDefault = obj.optBoolean("allowBotToBotDefault", false),
        maxBotLoopHops = obj.optInt("maxBotLoopHops", 2),
        scheduledTriggersEnabled = obj.optBoolean("scheduledTriggersEnabled", false),
        deletionBatchSize = obj.optInt("deletionBatchSize", 25),
        maxGroupMembersDefault = obj.optInt("maxGroupMembersDefault", 256)
    )

    private fun parseAuditEntry(obj: JSONObject): BotAuditEntry {
        val mObj = obj.optJSONObject("metadata") ?: JSONObject()
        val meta = buildMap { mObj.keys().forEach { k -> put(k, mObj.opt(k)?.toString().orEmpty()) } }
        return BotAuditEntry(
            logId = obj.optString("logId"),
            actorUid = obj.optString("actorUid"),
            actorRole = obj.optString("actorRole"),
            action = obj.optString("action"),
            botId = obj.optString("botId"),
            ownerAdminId = obj.optString("ownerAdminId"),
            groupId = obj.optString("groupId"),
            jobId = obj.optString("jobId"),
            outcome = obj.optString("outcome", "SUCCESS"),
            timestamp = obj.optLong("timestamp", 0L),
            metadata = meta
        )
    }

    private fun parseGroupSettings(obj: JSONObject?): GroupSettings {
        if (obj == null) return GroupSettings()
        fun perm(key: String, fallback: GroupPermissionLevel) =
            runCatching { GroupPermissionLevel.valueOf(obj.optString(key, fallback.name)) }.getOrDefault(fallback)
        return GroupSettings(
            whoCanSendMessages = perm("whoCanSendMessages", GroupPermissionLevel.ALL_MEMBERS),
            whoCanAddMembers = perm("whoCanAddMembers", GroupPermissionLevel.ADMINS_ONLY),
            whoCanEditInfo = perm("whoCanEditInfo", GroupPermissionLevel.ADMINS_ONLY),
            whoCanInvite = perm("whoCanInvite", GroupPermissionLevel.ADMINS_ONLY),
            whoCanPinAnnouncements = perm("whoCanPinAnnouncements", GroupPermissionLevel.ADMINS_ONLY),
            botsEnabled = obj.optBoolean("botsEnabled", true),
            requireJoinApproval = obj.optBoolean("requireJoinApproval", false)
        )
    }

    private fun groupSettingsToJson(s: GroupSettings): JSONObject = JSONObject().apply {
        put("whoCanSendMessages", s.whoCanSendMessages.name)
        put("whoCanAddMembers", s.whoCanAddMembers.name)
        put("whoCanEditInfo", s.whoCanEditInfo.name)
        put("whoCanInvite", s.whoCanInvite.name)
        put("whoCanPinAnnouncements", s.whoCanPinAnnouncements.name)
        put("botsEnabled", s.botsEnabled)
        put("requireJoinApproval", s.requireJoinApproval)
    }

    internal fun parseGroupInfo(obj: JSONObject): GroupInfo = GroupInfo(
        groupId = obj.optString("groupId"),
        name = obj.optString("name", "ZeroTrace Group"),
        description = obj.optString("description"),
        category = obj.optString("category", "GENERAL"),
        avatarUrl = obj.optString("avatarUrl"),
        ownerUid = obj.optString("ownerUid"),
        memberCount = obj.optInt("memberCount", 1),
        botCount = obj.optInt("botCount", 0),
        settings = parseGroupSettings(obj.optJSONObject("settings")),
        myRole = runCatching { GroupRole.valueOf(obj.optString("myRole", "MEMBER")) }.getOrDefault(GroupRole.MEMBER),
        notificationPref = runCatching { GroupNotificationPref.valueOf(obj.optString("notificationPref", "ALL")) }.getOrDefault(GroupNotificationPref.ALL),
        lastMessageText = obj.optString("lastMessageText"),
        lastMessageAt = obj.optLong("lastMessageAt", 0L),
        pinnedMessageId = obj.optString("pinnedMessageId"),
        createdAt = obj.optLong("createdAt", 0L),
        updatedAt = obj.optLong("updatedAt", 0L)
    )

    private fun parseGroupMember(obj: JSONObject): GroupMember = GroupMember(
        uid = obj.optString("uid"),
        displayName = obj.optString("displayName", "Member"),
        username = obj.optString("username"),
        avatarSeed = obj.optString("avatarSeed", obj.optString("uid")),
        role = runCatching { GroupRole.valueOf(obj.optString("role", "MEMBER")) }.getOrDefault(GroupRole.MEMBER),
        joinedAt = obj.optLong("joinedAt", 0L)
    )

    private fun parseGroupBot(obj: JSONObject): GroupBotMember = GroupBotMember(
        botId = obj.optString("botId"),
        displayName = obj.optString("displayName", "Bot"),
        username = obj.optString("username"),
        botType = runCatching { BotType.valueOf(obj.optString("botType", "MANUAL")) }.getOrDefault(BotType.MANUAL),
        ownerAdminId = obj.optString("ownerAdminId"),
        addedAt = obj.optLong("addedAt", 0L)
    )

    private fun parsePinnedMessage(obj: JSONObject): GroupPinnedMessage = GroupPinnedMessage(
        messageId = obj.optString("messageId"),
        groupId = obj.optString("groupId"),
        pinnedBy = obj.optString("pinnedBy"),
        pinnedByName = obj.optString("pinnedByName"),
        senderName = obj.optString("senderName"),
        previewText = obj.optString("previewText"),
        pinnedAt = obj.optLong("pinnedAt", 0L)
    )

    internal fun parseGroupMessage(obj: JSONObject): Message {
        val ackArr = obj.optJSONArray("acknowledgedBy")
        val typeStr = obj.optString("type", "TEXT")
        val resolvedType = runCatching { MessageType.valueOf(typeStr) }.getOrDefault(MessageType.TEXT)
        return Message(
            id = obj.optString("id"),
            conversationId = obj.optString("groupId", obj.optString("conversationId")),
            senderId = obj.optString("senderId"),
            receiverId = obj.optString("groupId"),
            content = obj.optString("content"),
            type = resolvedType,
            status = MessageStatus.DELIVERED,
            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
            mediaDurationSeconds = if (obj.has("mediaDurationSeconds") && obj.optInt("mediaDurationSeconds") > 0) obj.optInt("mediaDurationSeconds") else null,
            mediaFileName = obj.optString("mediaFileName").takeIf { it.isNotBlank() },
            mediaMimeType = obj.optString("mediaMimeType").takeIf { it.isNotBlank() },
            mediaSizeBytes = if (obj.has("mediaSizeBytes") && obj.optLong("mediaSizeBytes") > 0L) obj.optLong("mediaSizeBytes") else null,
            replyToMessageId = obj.optString("replyToMessageId").takeIf { it.isNotBlank() },
            replySenderName = obj.optString("replySenderName").takeIf { it.isNotBlank() },
            replyPreview = obj.optString("replyPreview").takeIf { it.isNotBlank() },
            replyType = obj.optString("replyType").takeIf { it.isNotBlank() }?.let { runCatching { MessageType.valueOf(it) }.getOrNull() },
            editedAt = obj.optLong("editedAt", 0L).takeIf { it > 0L },
            isForwarded = obj.optBoolean("isForwarded", false),
            forwardedFromName = obj.optString("forwardedFromName").takeIf { it.isNotBlank() },
            senderType = obj.optString("senderType", "HUMAN"),
            botId = obj.optString("botId").takeIf { it.isNotBlank() },
            botOwnerAdminId = obj.optString("botOwnerAdminId").takeIf { it.isNotBlank() },
            senderDisplayName = obj.optString("senderDisplayName", obj.optString("senderName")).takeIf { it.isNotBlank() },
            isAnnouncement = obj.optBoolean("isAnnouncement", resolvedType == MessageType.ANNOUNCEMENT),
            acknowledgedByCount = ackArr?.length() ?: 0,
            groupId = obj.optString("groupId").takeIf { it.isNotBlank() }
        )
    }
}
