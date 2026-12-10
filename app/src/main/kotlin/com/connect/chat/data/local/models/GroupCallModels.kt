package com.connect.chat.data.local.models

import kotlinx.serialization.Serializable

const val MAX_GROUP_CALL_PARTICIPANTS = 10

@Serializable
enum class GroupCallType {
    AUDIO,
    VIDEO;

    fun toLegacyCallType(): CallType = if (this == VIDEO) CallType.VIDEO else CallType.AUDIO
}

@Serializable
enum class GroupCallStatus {
    RINGING,
    ACTIVE,
    RECONNECTING,
    ENDED,
    EXPIRED;

    fun isTerminal(): Boolean = this == ENDED || this == EXPIRED
}

@Serializable
enum class GroupCallRole {
    HOST,
    MODERATOR,
    PARTICIPANT;

    fun isModeratorOrHost(): Boolean = this == HOST || this == MODERATOR
}

@Serializable
enum class GroupParticipantCallState {
    INVITED,
    JOINED,
    LEFT,
    REMOVED,
    DECLINED
}

@Serializable
enum class GroupCallAudioRoute(val label: String) {
    EARPIECE("Phone Earpiece"),
    SPEAKER("Speaker"),
    BLUETOOTH("Bluetooth"),
    WIRED_HEADSET("Wired Headset")
}

@Serializable
enum class GroupCallLayoutMode {
    GRID,
    ACTIVE_SPEAKER,
    SCREEN_SHARE
}

@Serializable
enum class GroupCallVideoQuality(val label: String) {
    AUTO("Auto (Adaptive)"),
    LOW("Low (Data Saver)"),
    MEDIUM("Standard (540p)"),
    HIGH("High (720p)")
}

@Serializable
data class GroupCallInfo(
    val callId: String,
    val groupId: String,
    val groupName: String,
    val roomName: String = "",
    val callType: GroupCallType = GroupCallType.AUDIO,
    val status: GroupCallStatus = GroupCallStatus.RINGING,
    val hostUid: String = "",
    val hostName: String = "",
    val maxParticipants: Int = MAX_GROUP_CALL_PARTICIPANTS,
    val activeParticipantCount: Int = 0,
    val activeScreenShareUid: String = "",
    val lockScreenShareToModerators: Boolean = false,
    val hostSpeakingOnly: Boolean = false,
    val autoVideoOffOnPoorNetwork: Boolean = true,
    val tokenVersion: Int = 1,
    val createdAt: Long = 0L,
    val startedAt: Long = 0L,
    val endedAt: Long = 0L,
    val expiresAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Serializable
data class GroupCallTokenBundle(
    val token: String,
    val serverUrl: String,
    val roomName: String,
    val ttlSeconds: Int = 600,
    val issuedAt: Long = 0L,
    val expiresAt: Long = 0L,
    val tokenVersion: Int = 1,
    val isE2eeEnabled: Boolean = false,
    val encryptionNotice: String = "Media protected in transit with DTLS-SRTP and WSS"
)

@Serializable
data class GroupCallParticipantRecord(
    val uid: String,
    val displayName: String,
    val username: String = "",
    val avatarSeed: String = "",
    val callRole: GroupCallRole = GroupCallRole.PARTICIPANT,
    val state: GroupParticipantCallState = GroupParticipantCallState.JOINED,
    val canPublishAudio: Boolean = true,
    val canPublishVideo: Boolean = true,
    val canPublishScreen: Boolean = true,
    val joinedAt: Long = 0L,
    val tokenVersion: Int = 1
)

/**
 * UI & live media participant representation combining server state and SFU live track state.
 */
data class GroupCallParticipantState(
    val uid: String,
    val displayName: String,
    val username: String = "",
    val avatarSeed: String = "",
    val callRole: GroupCallRole = GroupCallRole.PARTICIPANT,
    val connectionState: GroupParticipantCallState = GroupParticipantCallState.JOINED,
    val isLocal: Boolean = false,
    val isMuted: Boolean = true,
    val isCameraEnabled: Boolean = false,
    val isScreenSharing: Boolean = false,
    val isSpeaking: Boolean = false,
    val isHandRaised: Boolean = false,
    val isReconnecting: Boolean = false,
    val audioLevel: Float = 0f,
    val networkQualityScore: Int = 3, // 0=unknown, 1=poor, 2=good, 3=excellent
    val canPublishAudio: Boolean = true,
    val canPublishVideo: Boolean = true,
    val canPublishScreen: Boolean = true,
    val joinedAt: Long = 0L,
    val cameraTrackHandle: Any? = null,
    val screenTrackHandle: Any? = null
)

@Serializable
data class GroupCallBannerInfo(
    val callId: String,
    val groupId: String,
    val groupName: String,
    val callType: GroupCallType = GroupCallType.AUDIO,
    val status: GroupCallStatus = GroupCallStatus.ACTIVE,
    val hostUid: String = "",
    val hostName: String = "",
    val activeParticipantCount: Int = 0,
    val maxParticipants: Int = MAX_GROUP_CALL_PARTICIPANTS,
    val activeScreenShareUid: String = "",
    val startedAt: Long = 0L,
    val expiresAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Serializable
data class GroupCallSignalEvent(
    val callId: String,
    val groupId: String,
    val groupName: String,
    val callType: GroupCallType = GroupCallType.AUDIO,
    val inviterUid: String = "",
    val inviterName: String = "",
    val status: GroupCallStatus = GroupCallStatus.RINGING,
    val createdAt: Long = 0L,
    val expiresAt: Long = 0L
)

data class GroupCallPermissionsUpdate(
    val targetUid: String = "",
    val callRole: GroupCallRole? = null,
    val canPublishAudio: Boolean? = null,
    val canPublishVideo: Boolean? = null,
    val canPublishScreen: Boolean? = null,
    val muteAllParticipants: Boolean? = null,
    val lockScreenShareToModerators: Boolean? = null,
    val hostSpeakingOnly: Boolean? = null,
    val requestScreenShare: Boolean? = null
)

@Serializable
data class GroupCallControlSettings(
    val audioRoute: GroupCallAudioRoute = GroupCallAudioRoute.SPEAKER,
    val noiseSuppression: Boolean = true,
    val echoCancellation: Boolean = true,
    val videoQuality: GroupCallVideoQuality = GroupCallVideoQuality.AUTO,
    val mirrorFrontCamera: Boolean = true,
    val lowDataMode: Boolean = false,
    val shareScreenAudio: Boolean = false,
    val autoVideoOffOnPoorNetwork: Boolean = true
)

data class GroupCallActionResponse(
    val call: GroupCallInfo,
    val participant: GroupCallParticipantRecord? = null,
    val participants: List<GroupCallParticipantRecord> = emptyList(),
    val livekit: GroupCallTokenBundle? = null
)
