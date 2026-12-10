package com.connect.chat.data.firebase

import com.connect.chat.data.local.models.GroupCallActionResponse
import com.connect.chat.data.local.models.GroupCallInfo
import com.connect.chat.data.local.models.GroupCallParticipantRecord
import com.connect.chat.data.local.models.GroupCallPermissionsUpdate
import com.connect.chat.data.local.models.GroupCallRole
import com.connect.chat.data.local.models.GroupCallStatus
import com.connect.chat.data.local.models.GroupCallTokenBundle
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.data.local.models.GroupParticipantCallState
import com.connect.chat.data.local.models.MAX_GROUP_CALL_PARTICIPANTS
import com.connect.chat.monetization.MonetizationBackendClient
import org.json.JSONArray
import org.json.JSONObject

interface GroupCallBackendApi {
    suspend fun createGroupCall(
        groupId: String,
        callType: GroupCallType,
        inviteMemberUids: List<String> = emptyList(),
        idempotencyKey: String = ""
    ): Result<GroupCallActionResponse>

    suspend fun inviteGroupCallParticipant(
        callId: String,
        targetUid: String
    ): Result<GroupCallActionResponse>

    suspend fun joinGroupCall(
        callId: String,
        ttlSeconds: Int = 600
    ): Result<GroupCallActionResponse>

    suspend fun issueLiveKitToken(
        callId: String,
        ttlSeconds: Int = 600,
        expectedTokenVersion: Int? = null
    ): Result<GroupCallTokenBundle>

    suspend fun leaveGroupCall(
        callId: String,
        decline: Boolean = false
    ): Result<GroupCallInfo?>

    suspend fun endGroupCall(callId: String): Result<GroupCallInfo?>

    suspend fun removeCallParticipant(
        callId: String,
        targetUid: String
    ): Result<GroupCallActionResponse>

    suspend fun updateCallPermissions(
        callId: String,
        update: GroupCallPermissionsUpdate
    ): Result<GroupCallActionResponse>

    suspend fun getGroupCallState(callId: String): Result<GroupCallActionResponse>

    suspend fun listGroupCallHistory(
        groupId: String = "",
        limit: Int = 30
    ): Result<List<GroupCallInfo>>
}

/**
 * Authenticated HTTP v2 client for ZeroTrace Group Voice, Video & Screen Sharing endpoints.
 * Keeps LiveKit API keys & secrets strictly on the Firebase Cloud Functions backend.
 */
class GroupCallBackendClient(
    private val backendClient: MonetizationBackendClient
) : GroupCallBackendApi {

    override suspend fun createGroupCall(
        groupId: String,
        callType: GroupCallType,
        inviteMemberUids: List<String>,
        idempotencyKey: String
    ): Result<GroupCallActionResponse> {
        val body = JSONObject().apply {
            put("groupId", groupId)
            put("callType", callType.name)
            if (inviteMemberUids.isNotEmpty()) {
                put("inviteMemberUids", JSONArray(inviteMemberUids))
            }
            if (idempotencyKey.isNotBlank()) {
                put("idempotencyKey", idempotencyKey)
            }
        }
        return backendClient.post("createGroupCall", body).map(::parseActionResponse)
    }

    override suspend fun inviteGroupCallParticipant(
        callId: String,
        targetUid: String
    ): Result<GroupCallActionResponse> {
        val body = JSONObject().apply {
            put("callId", callId)
            put("targetUid", targetUid)
        }
        return backendClient.post("inviteGroupCallParticipant", body).map(::parseActionResponse)
    }

    override suspend fun joinGroupCall(
        callId: String,
        ttlSeconds: Int
    ): Result<GroupCallActionResponse> {
        val body = JSONObject().apply {
            put("callId", callId)
            put("ttlSeconds", ttlSeconds)
        }
        return backendClient.post("joinGroupCall", body).map(::parseActionResponse)
    }

    override suspend fun issueLiveKitToken(
        callId: String,
        ttlSeconds: Int,
        expectedTokenVersion: Int?
    ): Result<GroupCallTokenBundle> {
        val body = JSONObject().apply {
            put("callId", callId)
            put("ttlSeconds", ttlSeconds)
            if (expectedTokenVersion != null) {
                put("expectedTokenVersion", expectedTokenVersion)
            }
        }
        return backendClient.post("issueLiveKitToken", body).map { res ->
            parseTokenBundle(res.getJSONObject("livekit"))
        }
    }

    override suspend fun leaveGroupCall(
        callId: String,
        decline: Boolean
    ): Result<GroupCallInfo?> {
        val body = JSONObject().apply {
            put("callId", callId)
            put("decline", decline)
        }
        return backendClient.post("leaveGroupCall", body).map { res ->
            res.optJSONObject("call")?.let(::parseCallInfo)
        }
    }

    override suspend fun endGroupCall(callId: String): Result<GroupCallInfo?> {
        val body = JSONObject().put("callId", callId)
        return backendClient.post("endGroupCall", body).map { res ->
            res.optJSONObject("call")?.let(::parseCallInfo)
        }
    }

    override suspend fun removeCallParticipant(
        callId: String,
        targetUid: String
    ): Result<GroupCallActionResponse> {
        val body = JSONObject().apply {
            put("callId", callId)
            put("targetUid", targetUid)
        }
        return backendClient.post("removeCallParticipant", body).map(::parseActionResponse)
    }

    override suspend fun updateCallPermissions(
        callId: String,
        update: GroupCallPermissionsUpdate
    ): Result<GroupCallActionResponse> {
        val body = JSONObject().apply {
            put("callId", callId)
            if (update.targetUid.isNotBlank()) put("targetUid", update.targetUid)
            update.callRole?.let { put("callRole", it.name) }
            update.canPublishAudio?.let { put("canPublishAudio", it) }
            update.canPublishVideo?.let { put("canPublishVideo", it) }
            update.canPublishScreen?.let { put("canPublishScreen", it) }
            update.muteAllParticipants?.let { put("muteAllParticipants", it) }
            update.lockScreenShareToModerators?.let { put("lockScreenShareToModerators", it) }
            update.hostSpeakingOnly?.let { put("hostSpeakingOnly", it) }
            update.requestScreenShare?.let { put("requestScreenShare", it) }
        }
        return backendClient.post("updateCallPermissions", body).map(::parseActionResponse)
    }

    override suspend fun getGroupCallState(callId: String): Result<GroupCallActionResponse> {
        val body = JSONObject().put("callId", callId)
        return backendClient.post("getGroupCallState", body).map(::parseActionResponse)
    }

    override suspend fun listGroupCallHistory(
        groupId: String,
        limit: Int
    ): Result<List<GroupCallInfo>> {
        val body = JSONObject().apply {
            if (groupId.isNotBlank()) put("groupId", groupId)
            put("limit", limit)
        }
        return backendClient.post("listGroupCallHistory", body).map { res ->
            val arr = res.optJSONArray("calls") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseCallInfo) }
        }
    }

    private fun parseActionResponse(res: JSONObject): GroupCallActionResponse {
        val callJson = res.getJSONObject("call")
        val participantJson = res.optJSONObject("participant")
        val participantsArr = res.optJSONArray("participants")
        val participants = if (participantsArr != null) {
            (0 until participantsArr.length()).mapNotNull { i ->
                participantsArr.optJSONObject(i)?.let(::parseParticipantRecord)
            }
        } else {
            emptyList()
        }
        val livekitJson = res.optJSONObject("livekit")
        return GroupCallActionResponse(
            call = parseCallInfo(callJson),
            participant = participantJson?.let(::parseParticipantRecord),
            participants = participants,
            livekit = livekitJson?.let(::parseTokenBundle)
        )
    }

    private fun parseCallInfo(json: JSONObject): GroupCallInfo {
        val callType = runCatching {
            GroupCallType.valueOf(json.optString("callType", "AUDIO").uppercase())
        }.getOrDefault(GroupCallType.AUDIO)
        val status = runCatching {
            GroupCallStatus.valueOf(json.optString("status", "ACTIVE").uppercase())
        }.getOrDefault(GroupCallStatus.ACTIVE)

        return GroupCallInfo(
            callId = json.optString("callId"),
            groupId = json.optString("groupId"),
            groupName = json.optString("groupName", "ZeroTrace Group"),
            roomName = json.optString("roomName"),
            callType = callType,
            status = status,
            hostUid = json.optString("hostUid"),
            hostName = json.optString("hostName", "Member"),
            maxParticipants = json.optInt("maxParticipants", MAX_GROUP_CALL_PARTICIPANTS),
            activeParticipantCount = json.optInt("activeParticipantCount", 0),
            activeScreenShareUid = json.optString("activeScreenShareUid", ""),
            lockScreenShareToModerators = json.optBoolean("lockScreenShareToModerators", false),
            hostSpeakingOnly = json.optBoolean("hostSpeakingOnly", false),
            autoVideoOffOnPoorNetwork = json.optBoolean("autoVideoOffOnPoorNetwork", true),
            tokenVersion = json.optInt("tokenVersion", 1),
            createdAt = json.optLong("createdAt", 0L),
            startedAt = json.optLong("startedAt", 0L),
            endedAt = json.optLong("endedAt", 0L),
            expiresAt = json.optLong("expiresAt", 0L),
            updatedAt = json.optLong("updatedAt", 0L)
        )
    }

    private fun parseParticipantRecord(json: JSONObject): GroupCallParticipantRecord {
        val role = runCatching {
            GroupCallRole.valueOf(json.optString("callRole", "PARTICIPANT").uppercase())
        }.getOrDefault(GroupCallRole.PARTICIPANT)
        val state = runCatching {
            GroupParticipantCallState.valueOf(json.optString("state", "JOINED").uppercase())
        }.getOrDefault(GroupParticipantCallState.JOINED)

        return GroupCallParticipantRecord(
            uid = json.optString("uid"),
            displayName = json.optString("displayName", "Member"),
            username = json.optString("username", ""),
            avatarSeed = json.optString("avatarSeed", ""),
            callRole = role,
            state = state,
            canPublishAudio = json.optBoolean("canPublishAudio", true),
            canPublishVideo = json.optBoolean("canPublishVideo", true),
            canPublishScreen = json.optBoolean("canPublishScreen", true),
            joinedAt = json.optLong("joinedAt", 0L),
            tokenVersion = json.optInt("tokenVersion", 1)
        )
    }

    private fun parseTokenBundle(json: JSONObject): GroupCallTokenBundle {
        return GroupCallTokenBundle(
            token = json.optString("token"),
            serverUrl = json.optString("serverUrl"),
            roomName = json.optString("roomName"),
            ttlSeconds = json.optInt("ttlSeconds", 600),
            issuedAt = json.optLong("issuedAt", 0L),
            expiresAt = json.optLong("expiresAt", 0L),
            tokenVersion = json.optInt("tokenVersion", 1),
            isE2eeEnabled = json.optBoolean("isE2eeEnabled", false),
            encryptionNotice = json.optString(
                "encryptionNotice",
                "Media protected in transit with DTLS-SRTP and WSS"
            )
        )
    }
}
