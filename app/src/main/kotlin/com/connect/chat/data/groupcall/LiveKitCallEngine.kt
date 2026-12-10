package com.connect.chat.data.groupcall

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.connect.chat.data.local.models.GroupCallAudioRoute
import com.connect.chat.data.local.models.GroupCallControlSettings
import com.connect.chat.data.local.models.GroupCallVideoQuality
import io.livekit.android.AudioOptions
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.LiveKitOverrides
import io.livekit.android.RoomOptions
import io.livekit.android.audio.ScreenAudioCapturer
import io.livekit.android.events.DisconnectReason
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.participant.ConnectionQuality
import io.livekit.android.room.participant.Participant
import io.livekit.android.room.participant.VideoTrackPublishDefaults
import io.livekit.android.room.track.CameraPosition
import io.livekit.android.room.track.DataPublishReliability
import io.livekit.android.room.track.LocalAudioTrack
import io.livekit.android.room.track.LocalAudioTrackOptions
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.LocalVideoTrackOptions
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoPreset169
import io.livekit.android.room.track.VideoTrack
import io.livekit.android.room.track.screencapture.ScreenCaptureParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Concrete LiveKit SFU engine implementing [GroupCallEngine].
 * Configured with Simulcast + Dynacast + AdaptiveStream and optional Android 10+ screen audio capture.
 */
class LiveKitCallEngine(
    context: Context
) : GroupCallEngine {

    private val tag = "LiveKitCallEngine"
    private val appContext = context.applicationContext
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioHandler = ZeroTraceGroupAudioHandler(appContext)

    private var room: Room? = null
    private var eventCollectorJob: Job? = null
    private var screenAudioCapturer: Any? = null
    private var currentCameraPosition: CameraPosition = CameraPosition.FRONT
    private var currentSettings: GroupCallControlSettings = GroupCallControlSettings()
    private var latestServerUrl: String = ""
    private var latestToken: String = ""
    private var hasRefreshedTokenPending: Boolean = false
    private var lastDesiredMicEnabled: Boolean = false
    private var lastDesiredCameraEnabled: Boolean = false

    @Volatile
    private var suppressNextDisconnectEvent: Boolean = false

    private val _isConnected = MutableStateFlow(false)
    override val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _isReconnecting = MutableStateFlow(false)
    override val isReconnecting: StateFlow<Boolean> = _isReconnecting.asStateFlow()

    private val _participants = MutableStateFlow<Map<String, EngineParticipantSnapshot>>(emptyMap())
    override val participants: StateFlow<Map<String, EngineParticipantSnapshot>> = _participants.asStateFlow()

    private val _activeSpeakerUids = MutableStateFlow<List<String>>(emptyList())
    override val activeSpeakerUids: StateFlow<List<String>> = _activeSpeakerUids.asStateFlow()

    override val audioDeviceState: StateFlow<EngineAudioDeviceState> = audioHandler.deviceState

    private val _events = MutableSharedFlow<GroupCallEngineEvent>(extraBufferCapacity = 32)
    override val events: Flow<GroupCallEngineEvent> = _events.asSharedFlow()

    override fun currentMediaRoom(): Room? = room

    override suspend fun connect(
        serverUrl: String,
        token: String,
        enableMicOnJoin: Boolean,
        enableCameraOnJoin: Boolean,
        settings: GroupCallControlSettings
    ): Result<Unit> = runCatching {
        disconnect()
        currentSettings = settings
        latestServerUrl = serverUrl
        latestToken = token
        hasRefreshedTokenPending = false
        lastDesiredMicEnabled = enableMicOnJoin
        lastDesiredCameraEnabled = enableCameraOnJoin

        val preset = presetForQuality(settings.videoQuality, settings.lowDataMode)
        val roomOptions = RoomOptions(
            adaptiveStream = true,
            dynacast = true,
            audioTrackCaptureDefaults = LocalAudioTrackOptions(
                noiseSuppression = settings.noiseSuppression,
                echoCancellation = settings.echoCancellation,
                autoGainControl = true,
                highPassFilter = true
            ),
            videoTrackCaptureDefaults = LocalVideoTrackOptions(
                position = currentCameraPosition,
                captureParams = preset.capture
            ),
            videoTrackPublishDefaults = VideoTrackPublishDefaults(
                videoEncoding = preset.encoding,
                simulcast = !settings.lowDataMode
            ),
            screenShareTrackCaptureDefaults = LocalVideoTrackOptions(
                isScreencast = true,
                captureParams = VideoPreset169.H720.capture
            )
        )

        val newRoom = LiveKit.create(
            appContext = appContext,
            options = roomOptions,
            overrides = LiveKitOverrides(
                audioOptions = AudioOptions(
                    audioHandler = audioHandler
                )
            )
        )
        room = newRoom

        eventCollectorJob?.cancel()
        eventCollectorJob = engineScope.launch {
            newRoom.events.collect { event ->
                handleRoomEvent(newRoom, event)
            }
        }

        newRoom.connect(
            url = serverUrl,
            token = token,
            options = ConnectOptions(autoSubscribe = true)
        )

        _isConnected.value = true
        _isReconnecting.value = false
        audioHandler.selectRoute(settings.audioRoute)

        if (enableMicOnJoin && hasMicPermission()) {
            runCatching { newRoom.localParticipant.setMicrophoneEnabled(true) }
        }
        if (enableCameraOnJoin && hasCameraPermission()) {
            runCatching { newRoom.localParticipant.setCameraEnabled(true) }
        }

        refreshParticipantsSnapshot(newRoom)
        _events.tryEmit(GroupCallEngineEvent.Connected)
        Unit
    }.onFailure { err ->
        Log.w(tag, "LiveKit connect failed: ${err.message}")
        _isConnected.value = false
        _isReconnecting.value = false
    }

    override suspend fun updateAuthToken(serverUrl: String, token: String): Result<Unit> {
        if (serverUrl.isBlank() || token.isBlank()) {
            return Result.failure(IllegalArgumentException("LiveKit server URL and token are required."))
        }
        latestServerUrl = serverUrl
        latestToken = token
        hasRefreshedTokenPending = true

        val activeRoom = room
        if (activeRoom != null && activeRoom.state == Room.State.CONNECTED) {
            // Room is actively connected; keep live media uninterrupted and arm the fresh JWT for any reconnect.
            return Result.success(Unit)
        }

        return reconnectWithLatestToken()
    }

    private suspend fun reconnectWithLatestToken(): Result<Unit> {
        val url = latestServerUrl
        val token = latestToken
        if (url.isBlank() || token.isBlank()) {
            return Result.failure(IllegalStateException("No refreshed LiveKit credentials available."))
        }
        suppressNextDisconnectEvent = true
        return try {
            val result = connect(
                serverUrl = url,
                token = token,
                enableMicOnJoin = lastDesiredMicEnabled,
                enableCameraOnJoin = lastDesiredCameraEnabled,
                settings = currentSettings
            )
            hasRefreshedTokenPending = false
            result
        } finally {
            suppressNextDisconnectEvent = false
        }
    }

    override suspend fun setMicrophoneEnabled(enabled: Boolean): Result<Boolean> = runCatching {
        val activeRoom = room ?: throw IllegalStateException("Not connected to call room.")
        if (enabled && !hasMicPermission()) {
            throw SecurityException("Microphone permission is required.")
        }
        val result = activeRoom.localParticipant.setMicrophoneEnabled(enabled)
        lastDesiredMicEnabled = result
        refreshParticipantsSnapshot(activeRoom)
        result
    }

    override suspend fun setCameraEnabled(enabled: Boolean): Result<Boolean> = runCatching {
        val activeRoom = room ?: throw IllegalStateException("Not connected to call room.")
        if (enabled && !hasCameraPermission()) {
            throw SecurityException("Camera permission is required.")
        }
        val result = activeRoom.localParticipant.setCameraEnabled(enabled)
        lastDesiredCameraEnabled = result
        refreshParticipantsSnapshot(activeRoom)
        result
    }

    override suspend fun switchCamera(): Result<Boolean> = runCatching {
        val activeRoom = room ?: throw IllegalStateException("Not connected to call room.")
        val localTrack = activeRoom.localParticipant
            .getTrackPublication(Track.Source.CAMERA)?.track as? LocalVideoTrack
            ?: return@runCatching false
        currentCameraPosition = if (currentCameraPosition == CameraPosition.FRONT) {
            CameraPosition.BACK
        } else {
            CameraPosition.FRONT
        }
        localTrack.switchCamera(position = currentCameraPosition)
        refreshParticipantsSnapshot(activeRoom)
        currentCameraPosition == CameraPosition.FRONT
    }

    @SuppressLint("MissingPermission")
    override suspend fun startScreenShare(
        mediaProjectionResultData: Intent,
        captureDeviceAudio: Boolean,
        notificationId: Int?,
        notification: Notification?
    ): Result<Boolean> = runCatching {
        val activeRoom = room ?: throw IllegalStateException("Not connected to call room.")
        val params = ScreenCaptureParams(
            mediaProjectionPermissionResultData = mediaProjectionResultData,
            notificationId = notificationId,
            notification = notification,
            onStop = {
                engineScope.launch {
                    releaseScreenAudioCapturer()
                    refreshParticipantsSnapshot(activeRoom)
                    _events.tryEmit(GroupCallEngineEvent.ScreenShareStopped("SYSTEM_STOPPED"))
                }
            }
        )
        val started = activeRoom.localParticipant.setScreenShareEnabled(true, params)
        if (!started) {
            return@runCatching false
        }

        if (captureDeviceAudio) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasMicPermission()) {
                attachScreenAudioCapturerQ(activeRoom)
            } else {
                _events.tryEmit(
                    GroupCallEngineEvent.ScreenShareAudioStatus(
                        enabled = false,
                        message = "Screen audio requires Android 10+ and microphone permission; sharing video only"
                    )
                )
            }
        }
        refreshParticipantsSnapshot(activeRoom)
        true
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private suspend fun attachScreenAudioCapturerQ(activeRoom: Room) {
        val screenTrack = activeRoom.localParticipant
            .getTrackPublication(Track.Source.SCREEN_SHARE)?.track as? LocalVideoTrack
        var micTrack = activeRoom.localParticipant
            .getTrackPublication(Track.Source.MICROPHONE)?.track as? LocalAudioTrack
        if (micTrack == null) {
            runCatching { activeRoom.localParticipant.setMicrophoneEnabled(true) }
            micTrack = activeRoom.localParticipant
                .getTrackPublication(Track.Source.MICROPHONE)?.track as? LocalAudioTrack
        }
        val capturer = if (screenTrack != null) {
            runCatching { ScreenAudioCapturer.createFromScreenShareTrack(screenTrack) }.getOrNull()
        } else {
            null
        }
        if (capturer != null && micTrack != null) {
            capturer.gain = 0.25f
            micTrack.setAudioBufferCallback(capturer)
            screenAudioCapturer = capturer
            _events.tryEmit(
                GroupCallEngineEvent.ScreenShareAudioStatus(
                    enabled = true,
                    message = "Sharing screen with device audio"
                )
            )
        } else {
            _events.tryEmit(
                GroupCallEngineEvent.ScreenShareAudioStatus(
                    enabled = false,
                    message = "Device audio capture unavailable; sharing video only"
                )
            )
        }
    }

    override suspend fun stopScreenShare(): Result<Unit> = runCatching {
        releaseScreenAudioCapturer()
        val activeRoom = room ?: return@runCatching
        activeRoom.localParticipant.setScreenShareEnabled(false)
        refreshParticipantsSnapshot(activeRoom)
    }

    override suspend fun setAudioRoute(route: GroupCallAudioRoute): Result<Unit> = runCatching {
        audioHandler.selectRoute(route)
    }

    override suspend fun applySettings(settings: GroupCallControlSettings): Result<Unit> = runCatching {
        currentSettings = settings
        val activeRoom = room ?: return@runCatching
        activeRoom.localParticipant.audioTrackCaptureDefaults = LocalAudioTrackOptions(
            noiseSuppression = settings.noiseSuppression,
            echoCancellation = settings.echoCancellation,
            autoGainControl = true,
            highPassFilter = true
        )
        setVideoQuality(settings.videoQuality)
    }

    override suspend fun setVideoQuality(quality: GroupCallVideoQuality): Result<Unit> = runCatching {
        val activeRoom = room ?: return@runCatching
        val preset = presetForQuality(quality, currentSettings.lowDataMode)
        activeRoom.localParticipant.videoTrackCaptureDefaults =
            activeRoom.localParticipant.videoTrackCaptureDefaults.copy(captureParams = preset.capture)
        activeRoom.localParticipant.videoTrackPublishDefaults =
            activeRoom.localParticipant.videoTrackPublishDefaults.copy(
                videoEncoding = preset.encoding,
                simulcast = !currentSettings.lowDataMode
            )
    }

    override suspend fun sendEphemeralSignal(type: String, payload: String): Result<Unit> = runCatching {
        val activeRoom = room ?: throw IllegalStateException("Not connected to call room.")
        val json = JSONObject().apply {
            put("type", type)
            put("payload", payload)
            put("ts", System.currentTimeMillis())
        }.toString()
        activeRoom.localParticipant.publishData(
            data = json.toByteArray(Charsets.UTF_8),
            reliability = DataPublishReliability.RELIABLE,
            topic = "zerotrace_call_signal"
        ).getOrThrow()
    }

    override suspend fun disconnect() {
        releaseScreenAudioCapturer()
        eventCollectorJob?.cancel()
        eventCollectorJob = null
        val activeRoom = room
        room = null
        if (!suppressNextDisconnectEvent) {
            latestServerUrl = ""
            latestToken = ""
            hasRefreshedTokenPending = false
        }
        if (activeRoom != null) {
            runCatching { activeRoom.disconnect() }
            runCatching { activeRoom.release() }
        }
        runCatching { audioHandler.stop() }
        _isConnected.value = false
        _isReconnecting.value = false
        _participants.value = emptyMap()
        _activeSpeakerUids.value = emptyList()
    }

    override fun release() {
        engineScope.launch {
            suppressNextDisconnectEvent = false
            disconnect()
            engineScope.cancel()
        }
    }

    private fun releaseScreenAudioCapturer() {
        val activeRoom = room
        val micTrack = activeRoom?.localParticipant
            ?.getTrackPublication(Track.Source.MICROPHONE)?.track as? LocalAudioTrack
        runCatching { micTrack?.setAudioBufferCallback(null) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (screenAudioCapturer as? ScreenAudioCapturer)?.let { capturer ->
                runCatching { capturer.releaseAudioResources() }
            }
        }
        screenAudioCapturer = null
    }

    private fun handleRoomEvent(activeRoom: Room, event: RoomEvent) {
        when (event) {
            is RoomEvent.Connected -> {
                _isConnected.value = true
                _isReconnecting.value = false
                refreshParticipantsSnapshot(activeRoom)
                _events.tryEmit(GroupCallEngineEvent.Connected)
            }
            is RoomEvent.Reconnecting -> {
                _isReconnecting.value = true
                _events.tryEmit(GroupCallEngineEvent.Reconnecting)
            }
            is RoomEvent.Reconnected -> {
                _isReconnecting.value = false
                _isConnected.value = true
                refreshParticipantsSnapshot(activeRoom)
                _events.tryEmit(GroupCallEngineEvent.Reconnected)
            }
            is RoomEvent.Disconnected -> {
                if (suppressNextDisconnectEvent) {
                    return
                }
                _isConnected.value = false
                _isReconnecting.value = false
                val kicked = event.reason == DisconnectReason.PARTICIPANT_REMOVED
                val deleted = event.reason == DisconnectReason.ROOM_DELETED
                if (!kicked && !deleted && hasRefreshedTokenPending && latestServerUrl.isNotBlank() && latestToken.isNotBlank()) {
                    _isReconnecting.value = true
                    _events.tryEmit(GroupCallEngineEvent.Reconnecting)
                    engineScope.launch {
                        val reconnectResult = reconnectWithLatestToken()
                        if (reconnectResult.isFailure) {
                            _isReconnecting.value = false
                            _events.tryEmit(
                                GroupCallEngineEvent.Disconnected(
                                    reason = event.reason.name,
                                    wasKicked = false,
                                    roomDeleted = false
                                )
                            )
                        }
                    }
                    return
                }
                _events.tryEmit(
                    GroupCallEngineEvent.Disconnected(
                        reason = event.reason.name,
                        wasKicked = kicked,
                        roomDeleted = deleted
                    )
                )
            }
            is RoomEvent.ActiveSpeakersChanged -> {
                _activeSpeakerUids.value = event.speakers.mapNotNull { it.identity?.value }
                refreshParticipantsSnapshot(activeRoom)
            }
            is RoomEvent.DataReceived -> {
                if (event.topic == "zerotrace_call_signal") {
                    runCatching {
                        val json = JSONObject(String(event.data, Charsets.UTF_8))
                        val sender = event.participant?.identity?.value ?: event.participantIdentity
                        _events.tryEmit(
                            GroupCallEngineEvent.EphemeralSignal(
                                senderUid = sender,
                                type = json.optString("type"),
                                payload = json.optString("payload")
                            )
                        )
                    }
                }
            }
            is RoomEvent.FailedToConnect -> {
                _isConnected.value = false
                _events.tryEmit(
                    GroupCallEngineEvent.EngineError(
                        event.error.message ?: "Unable to connect to call server."
                    )
                )
            }
            is RoomEvent.ParticipantConnected,
            is RoomEvent.ParticipantDisconnected,
            is RoomEvent.TrackSubscribed,
            is RoomEvent.TrackUnsubscribed,
            is RoomEvent.TrackPublished,
            is RoomEvent.TrackUnpublished,
            is RoomEvent.TrackMuted,
            is RoomEvent.TrackUnmuted,
            is RoomEvent.ConnectionQualityChanged,
            is RoomEvent.ParticipantPermissionsChanged -> {
                refreshParticipantsSnapshot(activeRoom)
            }
            else -> Unit
        }
    }

    private fun refreshParticipantsSnapshot(activeRoom: Room) {
        val map = LinkedHashMap<String, EngineParticipantSnapshot>()
        val local = activeRoom.localParticipant
        val localUid = local.identity?.value.orEmpty()
        if (localUid.isNotBlank()) {
            map[localUid] = snapshotForParticipant(local, isLocal = true)
        }
        activeRoom.remoteParticipants.values.forEach { remote ->
            val uid = remote.identity?.value.orEmpty()
            if (uid.isNotBlank()) {
                map[uid] = snapshotForParticipant(remote, isLocal = false)
            }
        }
        _participants.value = map
    }

    private fun snapshotForParticipant(participant: Participant, isLocal: Boolean): EngineParticipantSnapshot {
        val micPub = participant.getTrackPublication(Track.Source.MICROPHONE)
        val camPub = participant.getTrackPublication(Track.Source.CAMERA)
        val screenPub = participant.getTrackPublication(Track.Source.SCREEN_SHARE)

        val camTrack = camPub?.track as? VideoTrack
        val screenTrack = screenPub?.track as? VideoTrack

        val isMicMuted = micPub == null || micPub.muted
        val isCameraEnabled = camPub != null && !camPub.muted && camTrack != null
        val isScreenSharing = screenPub != null && !screenPub.muted && screenTrack != null

        val qualityScore = when (participant.connectionQuality) {
            ConnectionQuality.EXCELLENT -> 3
            ConnectionQuality.GOOD -> 2
            ConnectionQuality.POOR -> 1
            else -> 0
        }

        return EngineParticipantSnapshot(
            uid = participant.identity?.value.orEmpty(),
            displayName = participant.name.orEmpty(),
            isLocal = isLocal,
            isMuted = isMicMuted,
            isCameraEnabled = isCameraEnabled,
            isScreenSharing = isScreenSharing,
            isSpeaking = participant.isSpeaking,
            audioLevel = participant.audioLevel,
            networkQualityScore = qualityScore,
            cameraTrackHandle = if (isCameraEnabled) camTrack else null,
            screenTrackHandle = if (isScreenSharing) screenTrack else null
        )
    }

    private fun presetForQuality(
        quality: GroupCallVideoQuality,
        lowDataMode: Boolean
    ): VideoPreset169 {
        if (lowDataMode) return VideoPreset169.H180
        return when (quality) {
            GroupCallVideoQuality.LOW -> VideoPreset169.H180
            GroupCallVideoQuality.MEDIUM -> VideoPreset169.H540
            GroupCallVideoQuality.HIGH -> VideoPreset169.H720
            GroupCallVideoQuality.AUTO -> VideoPreset169.H540
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    /** Exposed strictly for Compose video track rendering interop. */
    fun currentRoomOrNull(): Room? = room
}
