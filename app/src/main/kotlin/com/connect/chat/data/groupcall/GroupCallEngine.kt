package com.connect.chat.data.groupcall

import android.app.Notification
import android.content.Intent
import com.connect.chat.data.local.models.GroupCallAudioRoute
import com.connect.chat.data.local.models.GroupCallControlSettings
import com.connect.chat.data.local.models.GroupCallVideoQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class EngineParticipantSnapshot(
    val uid: String,
    val displayName: String = "",
    val isLocal: Boolean = false,
    val isMuted: Boolean = true,
    val isCameraEnabled: Boolean = false,
    val isScreenSharing: Boolean = false,
    val isSpeaking: Boolean = false,
    val audioLevel: Float = 0f,
    val networkQualityScore: Int = 3,
    val cameraTrackHandle: Any? = null,
    val screenTrackHandle: Any? = null
)

data class EngineAudioDeviceState(
    val activeRoute: GroupCallAudioRoute = GroupCallAudioRoute.SPEAKER,
    val availableRoutes: Set<GroupCallAudioRoute> = setOf(
        GroupCallAudioRoute.EARPIECE,
        GroupCallAudioRoute.SPEAKER
    )
)

sealed class GroupCallEngineEvent {
    data object Connected : GroupCallEngineEvent()
    data object Reconnecting : GroupCallEngineEvent()
    data object Reconnected : GroupCallEngineEvent()
    data class Disconnected(
        val reason: String,
        val wasKicked: Boolean = false,
        val roomDeleted: Boolean = false
    ) : GroupCallEngineEvent()
    data class EphemeralSignal(
        val senderUid: String,
        val type: String,
        val payload: String = ""
    ) : GroupCallEngineEvent()
    data class ScreenShareAudioStatus(
        val enabled: Boolean,
        val message: String = ""
    ) : GroupCallEngineEvent()
    data class ScreenShareStopped(val reason: String = "") : GroupCallEngineEvent()
    data class EngineError(val message: String) : GroupCallEngineEvent()
}

/**
 * SFU-agnostic media engine abstraction for ZeroTrace group voice, video, and screen sharing.
 * UI, moderation, and repository state remain decoupled from the underlying SFU SDK.
 */
interface GroupCallEngine {
    val isConnected: StateFlow<Boolean>
    val isReconnecting: StateFlow<Boolean>
    val participants: StateFlow<Map<String, EngineParticipantSnapshot>>
    val activeSpeakerUids: StateFlow<List<String>>
    val audioDeviceState: StateFlow<EngineAudioDeviceState>
    val events: Flow<GroupCallEngineEvent>

    suspend fun connect(
        serverUrl: String,
        token: String,
        enableMicOnJoin: Boolean,
        enableCameraOnJoin: Boolean,
        settings: GroupCallControlSettings
    ): Result<Unit>

    suspend fun updateAuthToken(
        serverUrl: String,
        token: String
    ): Result<Unit>

    suspend fun setMicrophoneEnabled(enabled: Boolean): Result<Boolean>
    suspend fun setCameraEnabled(enabled: Boolean): Result<Boolean>
    suspend fun switchCamera(): Result<Boolean>
    suspend fun startScreenShare(
        mediaProjectionResultData: Intent,
        captureDeviceAudio: Boolean,
        notificationId: Int?,
        notification: Notification?
    ): Result<Boolean>
    suspend fun stopScreenShare(): Result<Unit>
    suspend fun setAudioRoute(route: GroupCallAudioRoute): Result<Unit>
    suspend fun applySettings(settings: GroupCallControlSettings): Result<Unit>
    suspend fun setVideoQuality(quality: GroupCallVideoQuality): Result<Unit>
    suspend fun sendEphemeralSignal(type: String, payload: String = ""): Result<Unit>
    fun currentMediaRoom(): Any? = null
    suspend fun disconnect()
    fun release()
}
