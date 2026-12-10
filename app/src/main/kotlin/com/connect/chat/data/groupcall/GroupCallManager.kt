package com.connect.chat.data.groupcall

import android.app.Notification
import android.content.Intent
import com.connect.chat.data.firebase.BotAdminBackendClient
import com.connect.chat.data.firebase.GroupCallBackendApi
import com.connect.chat.data.local.ChatRepository
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.GroupCallActionResponse
import com.connect.chat.data.local.models.GroupCallAudioRoute
import com.connect.chat.data.local.models.GroupCallControlSettings
import com.connect.chat.data.local.models.GroupCallInfo
import com.connect.chat.data.local.models.GroupCallLayoutMode
import com.connect.chat.data.local.models.GroupCallParticipantRecord
import com.connect.chat.data.local.models.GroupCallParticipantState
import com.connect.chat.data.local.models.GroupCallPermissionsUpdate
import com.connect.chat.data.local.models.GroupCallRole
import com.connect.chat.data.local.models.GroupCallStatus
import com.connect.chat.data.local.models.GroupCallTokenBundle
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.data.local.models.GroupParticipantCallState
import com.connect.chat.data.local.models.MAX_GROUP_CALL_PARTICIPANTS
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.monetization.BackendHttpException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class GroupCallUiState(
    val callInfo: GroupCallInfo? = null,
    val participants: List<GroupCallParticipantState> = emptyList(),
    val activeSpeakerUid: String? = null,
    val layoutMode: GroupCallLayoutMode = GroupCallLayoutMode.GRID,
    val isJoining: Boolean = false,
    val isConnected: Boolean = false,
    val isReconnecting: Boolean = false,
    val isLocalMuted: Boolean = true,
    val isLocalCameraEnabled: Boolean = false,
    val isLocalFrontCamera: Boolean = true,
    val isLocalScreenSharing: Boolean = false,
    val isLocalHandRaised: Boolean = false,
    val durationSeconds: Int = 0,
    val audioRoute: GroupCallAudioRoute = GroupCallAudioRoute.SPEAKER,
    val availableAudioRoutes: Set<GroupCallAudioRoute> = setOf(
        GroupCallAudioRoute.EARPIECE,
        GroupCallAudioRoute.SPEAKER
    ),
    val settings: GroupCallControlSettings = GroupCallControlSettings(),
    val activeTokenBundle: GroupCallTokenBundle? = null,
    val myUid: String = "",
    val myRole: GroupCallRole = GroupCallRole.PARTICIPANT,
    val canPublishAudio: Boolean = true,
    val canPublishVideo: Boolean = true,
    val canPublishScreen: Boolean = true,
    val screenAudioActive: Boolean = false,
    val isDiscussionSheetOpen: Boolean = false,
    val unreadDiscussionCount: Int = 0,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val lastEndedReason: String? = null
) {
    val activeScreenSharer: GroupCallParticipantState?
        get() = participants.firstOrNull { it.isScreenSharing }

    val isModeratorOrHost: Boolean
        get() = myRole.isModeratorOrHost()

    val hasActiveCall: Boolean
        get() = callInfo != null && !callInfo.status.isTerminal()
}

/**
 * Coordinates authenticated Firebase Cloud Functions call control, [GroupCallEngine] SFU media,
 * foreground service lifecycle callbacks, SQLCipher call history, and encrypted group live discussion.
 */
class GroupCallManager(
    private val backendClient: GroupCallBackendApi,
    val engine: GroupCallEngine,
    private val repository: ChatRepository,
    private val botAdminBackendClient: BotAdminBackendClient? = null,
    private val currentUidProvider: () -> String = { "" },
    private val isOneToOneCallActiveProvider: () -> Boolean = { false },
    private val screenShareNotificationProvider: ((GroupCallInfo, Boolean) -> Pair<Int, Notification>?)? = null,
    private val onCallLifecycleChanged: ((GroupCallUiState) -> Unit)? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {

    private val _uiState = MutableStateFlow(GroupCallUiState())
    val uiState: StateFlow<GroupCallUiState> = _uiState.asStateFlow()

    private val _discussionMessages = MutableStateFlow<List<Message>>(emptyList())
    val discussionMessages: StateFlow<List<Message>> = _discussionMessages.asStateFlow()

    private val _discussionReactions = MutableStateFlow<Map<String, List<MessageReaction>>>(emptyMap())
    val discussionReactions: StateFlow<Map<String, List<MessageReaction>>> = _discussionReactions.asStateFlow()

    private val raisedHandUids = LinkedHashSet<String>()
    private var serverParticipantsByUid: Map<String, GroupCallParticipantRecord> = emptyMap()
    private var timerJob: Job? = null
    private var pollJob: Job? = null
    private var tokenRefreshJob: Job? = null
    private var discussionLocalJob: Job? = null
    private var discussionRemotePollJob: Job? = null
    private var currentDirection: CallDirection = CallDirection.OUTGOING
    private var hasRecordedCurrentCall = false
    private var baselineDiscussionIds: Set<String> = emptySet()
    private var poorNetworkAutoDisabledVideo = false
    private var isIntentionalDisconnect = false
    private var isAttemptingTokenReconnect = false

    init {
        scope.launch {
            engine.participants.collect {
                recomputeParticipantsAndState()
            }
        }
        scope.launch {
            engine.activeSpeakerUids.collect { speakers ->
                val primary = speakers.firstOrNull()
                _uiState.update { it.copy(activeSpeakerUid = primary) }
                recomputeParticipantsAndState()
            }
        }
        scope.launch {
            engine.audioDeviceState.collect { audio ->
                _uiState.update {
                    it.copy(
                        audioRoute = audio.activeRoute,
                        availableAudioRoutes = audio.availableRoutes
                    )
                }
            }
        }
        scope.launch {
            engine.events.collect { event ->
                handleEngineEvent(event)
            }
        }
    }

    suspend fun startGroupCall(
        groupId: String,
        groupName: String,
        callType: GroupCallType,
        inviteMemberUids: List<String> = emptyList(),
        enableMicOnJoin: Boolean = true,
        enableCameraOnJoin: Boolean = (callType == GroupCallType.VIDEO)
    ): Result<GroupCallInfo> {
        if (isOneToOneCallActiveProvider()) {
            val err = IllegalStateException("End your current 1:1 call before starting a group call.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        val activeCall = _uiState.value.callInfo
        if (activeCall != null && !activeCall.status.isTerminal()) {
            if (activeCall.groupId == groupId) {
                return Result.success(activeCall)
            }
            val err = IllegalStateException("Leave your current group call before starting another.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }

        if (inviteMemberUids.size + 1 > MAX_GROUP_CALL_PARTICIPANTS) {
            val err = IllegalArgumentException("Maximum $MAX_GROUP_CALL_PARTICIPANTS participants allowed per group call.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }

        currentDirection = CallDirection.OUTGOING
        hasRecordedCurrentCall = false
        _uiState.update {
            it.copy(
                isJoining = true,
                errorMessage = null,
                lastEndedReason = null,
                callInfo = GroupCallInfo(
                    callId = "",
                    groupId = groupId,
                    groupName = groupName,
                    callType = callType,
                    status = GroupCallStatus.RINGING
                )
            )
        }

        val res = backendClient.createGroupCall(
            groupId = groupId,
            callType = callType,
            inviteMemberUids = inviteMemberUids,
            idempotencyKey = UUID.randomUUID().toString()
        )
        return res.fold(
            onSuccess = { response ->
                connectWithActionResponse(
                    response = response,
                    enableMicOnJoin = enableMicOnJoin,
                    enableCameraOnJoin = enableCameraOnJoin
                ).map { response.call }
            },
            onFailure = { err ->
                _uiState.update {
                    it.copy(
                        isJoining = false,
                        callInfo = null,
                        errorMessage = err.message ?: "Unable to start group call."
                    )
                }
                Result.failure(err)
            }
        )
    }

    suspend fun joinGroupCall(
        callId: String,
        groupId: String,
        groupName: String,
        callType: GroupCallType,
        enableMicOnJoin: Boolean = true,
        enableCameraOnJoin: Boolean = (callType == GroupCallType.VIDEO)
    ): Result<GroupCallInfo> {
        if (isOneToOneCallActiveProvider()) {
            val err = IllegalStateException("End your current 1:1 call before joining a group call.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        val activeCall = _uiState.value.callInfo
        if (activeCall != null && !activeCall.status.isTerminal()) {
            if (activeCall.callId == callId) {
                return Result.success(activeCall)
            }
            val err = IllegalStateException("Leave your current group call before joining another.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }

        currentDirection = CallDirection.INCOMING
        hasRecordedCurrentCall = false
        _uiState.update {
            it.copy(
                isJoining = true,
                errorMessage = null,
                lastEndedReason = null,
                callInfo = GroupCallInfo(
                    callId = callId,
                    groupId = groupId,
                    groupName = groupName,
                    callType = callType,
                    status = GroupCallStatus.ACTIVE
                )
            )
        }

        val res = backendClient.joinGroupCall(callId = callId)
        return res.fold(
            onSuccess = { response ->
                if (response.call.activeParticipantCount > response.call.maxParticipants) {
                    val err = IllegalStateException(
                        "Group call limit of ${response.call.maxParticipants} participants reached."
                    )
                    _uiState.update { it.copy(isJoining = false, callInfo = null, errorMessage = err.message) }
                    return Result.failure(err)
                }
                connectWithActionResponse(
                    response = response,
                    enableMicOnJoin = enableMicOnJoin,
                    enableCameraOnJoin = enableCameraOnJoin
                ).map { response.call }
            },
            onFailure = { err ->
                _uiState.update {
                    it.copy(
                        isJoining = false,
                        callInfo = null,
                        errorMessage = err.message ?: "Unable to join group call."
                    )
                }
                Result.failure(err)
            }
        )
    }

    private suspend fun connectWithActionResponse(
        response: GroupCallActionResponse,
        enableMicOnJoin: Boolean,
        enableCameraOnJoin: Boolean
    ): Result<Unit> {
        val tokenBundle = response.livekit
        if (tokenBundle == null || tokenBundle.token.isBlank() || tokenBundle.serverUrl.isBlank()) {
            val err = IllegalStateException("Call server configuration is unavailable.")
            _uiState.update { it.copy(isJoining = false, callInfo = null, errorMessage = err.message) }
            return Result.failure(err)
        }

        isIntentionalDisconnect = false
        isAttemptingTokenReconnect = false
        val myUid = resolveCurrentUid()
        val myParticipant = response.participant ?: response.participants.firstOrNull { it.uid == myUid }
        val allowMic = enableMicOnJoin && (myParticipant?.canPublishAudio ?: true) && !response.call.hostSpeakingOnly
        val allowCam = enableCameraOnJoin &&
            response.call.callType == GroupCallType.VIDEO &&
            (myParticipant?.canPublishVideo ?: true)

        updateServerParticipants(response.participants.ifEmpty { listOfNotNull(myParticipant) })

        _uiState.update { state ->
            state.copy(
                callInfo = response.call,
                activeTokenBundle = tokenBundle,
                myUid = myUid,
                myRole = myParticipant?.callRole ?: GroupCallRole.PARTICIPANT,
                canPublishAudio = myParticipant?.canPublishAudio ?: true,
                canPublishVideo = myParticipant?.canPublishVideo ?: true,
                canPublishScreen = myParticipant?.canPublishScreen ?: true,
                layoutMode = if (response.call.callType == GroupCallType.VIDEO) {
                    GroupCallLayoutMode.GRID
                } else {
                    GroupCallLayoutMode.GRID
                },
                statusBanner = tokenBundle.encryptionNotice
            )
        }

        val connectResult = engine.connect(
            serverUrl = tokenBundle.serverUrl,
            token = tokenBundle.token,
            enableMicOnJoin = allowMic,
            enableCameraOnJoin = allowCam,
            settings = _uiState.value.settings
        )

        return connectResult.fold(
            onSuccess = {
                _uiState.update {
                    it.copy(
                        isJoining = false,
                        isConnected = true,
                        isReconnecting = false,
                        isLocalMuted = !allowMic,
                        isLocalCameraEnabled = allowCam
                    )
                }
                startCallLoops(response.call.groupId, response.call.callId, tokenBundle)
                onCallLifecycleChanged?.invoke(_uiState.value)
                Result.success(Unit)
            },
            onFailure = { err ->
                runCatching { backendClient.leaveGroupCall(response.call.callId) }
                cleanupSessionState(endedReason = null)
                _uiState.update {
                    it.copy(
                        errorMessage = err.message ?: "Failed to connect to call media server."
                    )
                }
                Result.failure(err)
            }
        )
    }

    suspend fun declineIncomingCall(callId: String) {
        if (callId.isBlank()) return
        runCatching {
            backendClient.leaveGroupCall(callId = callId, decline = true)
        }
    }

    suspend fun leaveCall() {
        val activeCall = _uiState.value.callInfo ?: return
        isIntentionalDisconnect = true
        recordHistoryIfNeeded(activeCall, GroupCallStatus.ENDED.name)
        runCatching { backendClient.leaveGroupCall(activeCall.callId, decline = false) }
        engine.disconnect()
        cleanupSessionState(endedReason = "You left the call")
    }

    suspend fun endCall(): Result<Unit> {
        val activeCall = _uiState.value.callInfo
            ?: return Result.failure(IllegalStateException("No active call."))
        isIntentionalDisconnect = true
        recordHistoryIfNeeded(activeCall, GroupCallStatus.ENDED.name)
        val res = backendClient.endGroupCall(activeCall.callId)
        engine.disconnect()
        cleanupSessionState(endedReason = "Call ended")
        return res.map { Unit }
    }

    suspend fun inviteParticipant(targetUid: String): Result<GroupCallActionResponse> {
        val activeCall = _uiState.value.callInfo
            ?: return Result.failure(IllegalStateException("No active group call."))
        if (activeCall.activeParticipantCount >= activeCall.maxParticipants) {
            val err = IllegalStateException(
                "Group call limit of ${activeCall.maxParticipants} participants reached."
            )
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        return backendClient.inviteGroupCallParticipant(activeCall.callId, targetUid).onSuccess { res ->
            applyServerSnapshot(res)
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.message) }
        }
    }

    suspend fun removeParticipant(targetUid: String): Result<Unit> {
        val activeCall = _uiState.value.callInfo
            ?: return Result.failure(IllegalStateException("No active call."))
        return backendClient.removeCallParticipant(activeCall.callId, targetUid).map { res ->
            applyServerSnapshot(res)
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.message) }
        }
    }

    suspend fun toggleParticipantAudioPermission(targetUid: String, allowAudio: Boolean): Result<Unit> =
        applyPermissionsUpdate(GroupCallPermissionsUpdate(targetUid = targetUid, canPublishAudio = allowAudio))

    suspend fun toggleParticipantVideoPermission(targetUid: String, allowVideo: Boolean): Result<Unit> =
        applyPermissionsUpdate(GroupCallPermissionsUpdate(targetUid = targetUid, canPublishVideo = allowVideo))

    suspend fun toggleParticipantScreenPermission(targetUid: String, allowScreen: Boolean): Result<Unit> =
        applyPermissionsUpdate(GroupCallPermissionsUpdate(targetUid = targetUid, canPublishScreen = allowScreen))

    suspend fun promoteOrDemoteModerator(targetUid: String, makeModerator: Boolean): Result<Unit> =
        applyPermissionsUpdate(
            GroupCallPermissionsUpdate(
                targetUid = targetUid,
                callRole = if (makeModerator) GroupCallRole.MODERATOR else GroupCallRole.PARTICIPANT
            )
        )

    suspend fun muteAllParticipants(): Result<Unit> =
        applyPermissionsUpdate(GroupCallPermissionsUpdate(muteAllParticipants = true))

    suspend fun setHostSpeakingOnly(enabled: Boolean): Result<Unit> =
        applyPermissionsUpdate(GroupCallPermissionsUpdate(hostSpeakingOnly = enabled))

    suspend fun setLockScreenShareToModerators(locked: Boolean): Result<Unit> =
        applyPermissionsUpdate(GroupCallPermissionsUpdate(lockScreenShareToModerators = locked))

    private suspend fun applyPermissionsUpdate(update: GroupCallPermissionsUpdate): Result<Unit> {
        val activeCall = _uiState.value.callInfo
            ?: return Result.failure(IllegalStateException("No active call."))
        return backendClient.updateCallPermissions(activeCall.callId, update).map { res ->
            applyServerSnapshot(res)
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.message) }
        }
    }

    suspend fun toggleMute(): Result<Boolean> {
        val state = _uiState.value
        val nextEnabled = state.isLocalMuted
        if (nextEnabled && (!state.canPublishAudio || (state.callInfo?.hostSpeakingOnly == true && !state.isModeratorOrHost))) {
            val err = IllegalStateException("Microphone is locked by the call host.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        return engine.setMicrophoneEnabled(nextEnabled).onSuccess { enabled ->
            _uiState.update { it.copy(isLocalMuted = !enabled) }
            onCallLifecycleChanged?.invoke(_uiState.value)
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.message) }
        }
    }

    suspend fun toggleCamera(): Result<Boolean> {
        val state = _uiState.value
        val nextEnabled = !state.isLocalCameraEnabled
        if (nextEnabled && !state.canPublishVideo) {
            val err = IllegalStateException("Camera publishing is disabled by a moderator.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        return engine.setCameraEnabled(nextEnabled).onSuccess { enabled ->
            poorNetworkAutoDisabledVideo = false
            _uiState.update { it.copy(isLocalCameraEnabled = enabled) }
            onCallLifecycleChanged?.invoke(_uiState.value)
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.message) }
        }
    }

    suspend fun switchCamera() {
        engine.switchCamera().onSuccess { front ->
            _uiState.update { it.copy(isLocalFrontCamera = front) }
        }
    }

    suspend fun startScreenShare(
        mediaProjectionData: Intent,
        captureDeviceAudio: Boolean = _uiState.value.settings.shareScreenAudio
    ): Result<Boolean> {
        val state = _uiState.value
        val callInfo = state.callInfo
            ?: return Result.failure(IllegalStateException("No active group call."))
        if (!state.canPublishScreen) {
            val err = IllegalStateException("Screen sharing is restricted by a call moderator.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        if (callInfo.activeScreenShareUid.isNotBlank() && callInfo.activeScreenShareUid != state.myUid) {
            val err = IllegalStateException("Another participant is already sharing their screen.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }

        // 1. Acquire authoritative server lock before publishing screen track
        val lockResult = backendClient.updateCallPermissions(
            callId = callInfo.callId,
            update = GroupCallPermissionsUpdate(requestScreenShare = true)
        )
        if (lockResult.isFailure) {
            val err = lockResult.exceptionOrNull() ?: IllegalStateException("Screen share unavailable.")
            _uiState.update { it.copy(errorMessage = err.message) }
            return Result.failure(err)
        }
        lockResult.getOrNull()?.let(::applyServerSnapshot)

        // 2. Start MediaProjection screen track (+ optional Android 10+ AudioPlaybackCapture)
        val notifPair = screenShareNotificationProvider?.invoke(callInfo, true)
        val startResult = engine.startScreenShare(
            mediaProjectionResultData = mediaProjectionData,
            captureDeviceAudio = captureDeviceAudio,
            notificationId = notifPair?.first,
            notification = notifPair?.second
        )
        return startResult.fold(
            onSuccess = { started ->
                if (!started) {
                    runCatching {
                        backendClient.updateCallPermissions(
                            callInfo.callId,
                            GroupCallPermissionsUpdate(requestScreenShare = false)
                        )
                    }
                    Result.success(false)
                } else {
                    _uiState.update {
                        it.copy(
                            isLocalScreenSharing = true,
                            layoutMode = GroupCallLayoutMode.SCREEN_SHARE
                        )
                    }
                    onCallLifecycleChanged?.invoke(_uiState.value)
                    Result.success(true)
                }
            },
            onFailure = { err ->
                runCatching {
                    backendClient.updateCallPermissions(
                        callInfo.callId,
                        GroupCallPermissionsUpdate(requestScreenShare = false)
                    )
                }
                _uiState.update { it.copy(errorMessage = err.message ?: "Screen share failed.") }
                Result.failure(err)
            }
        )
    }

    suspend fun stopScreenShare() {
        val callId = _uiState.value.callInfo?.callId.orEmpty()
        engine.stopScreenShare()
        _uiState.update {
            it.copy(
                isLocalScreenSharing = false,
                screenAudioActive = false,
                layoutMode = if (it.activeScreenSharer != null) {
                    GroupCallLayoutMode.SCREEN_SHARE
                } else {
                    GroupCallLayoutMode.GRID
                }
            )
        }
        if (callId.isNotBlank()) {
            runCatching {
                backendClient.updateCallPermissions(
                    callId = callId,
                    update = GroupCallPermissionsUpdate(requestScreenShare = false)
                )
            }.onSuccess { result ->
                result.getOrNull()?.let(::applyServerSnapshot)
            }
        }
        onCallLifecycleChanged?.invoke(_uiState.value)
    }

    suspend fun toggleRaiseHand() {
        val next = !_uiState.value.isLocalHandRaised
        val myUid = resolveCurrentUid()
        if (next) raisedHandUids.add(myUid) else raisedHandUids.remove(myUid)
        _uiState.update { it.copy(isLocalHandRaised = next) }
        recomputeParticipantsAndState()
        engine.sendEphemeralSignal(if (next) "RAISE_HAND" else "LOWER_HAND")
    }

    suspend fun selectAudioRoute(route: GroupCallAudioRoute) {
        engine.setAudioRoute(route)
        _uiState.update {
            it.copy(
                audioRoute = route,
                settings = it.settings.copy(audioRoute = route)
            )
        }
    }

    fun setLayoutMode(mode: GroupCallLayoutMode) {
        _uiState.update { it.copy(layoutMode = mode) }
    }

    suspend fun updateSettings(settings: GroupCallControlSettings) {
        _uiState.update { it.copy(settings = settings) }
        engine.applySettings(settings)
        engine.setAudioRoute(settings.audioRoute)
    }

    fun setDiscussionSheetOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isDiscussionSheetOpen = open,
                unreadDiscussionCount = if (open) 0 else it.unreadDiscussionCount
            )
        }
    }

    suspend fun sendDiscussionMessage(
        text: String,
        replyTo: Message? = null,
        isAnnouncement: Boolean = false
    ): Result<Message> {
        val groupId = _uiState.value.callInfo?.groupId
            ?: return Result.failure(IllegalStateException("No active group call."))
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }
        val client = botAdminBackendClient
            ?: return Result.failure(IllegalStateException("Messaging backend unavailable."))
        val convId = groupConvId(groupId)
        val me = runCatching { repository.getCurrentUser() }.getOrNull()
        val myUid = me?.id?.takeIf { it.isNotBlank() } ?: resolveCurrentUid()
        val localMsg = Message(
            id = UUID.randomUUID().toString(),
            conversationId = convId,
            senderId = myUid,
            receiverId = groupId,
            content = trimmed,
            type = if (isAnnouncement) MessageType.ANNOUNCEMENT else MessageType.TEXT,
            status = MessageStatus.SENDING,
            timestamp = System.currentTimeMillis(),
            replyToMessageId = replyTo?.id,
            replySenderName = replyTo?.senderDisplayName ?: replyTo?.senderId,
            replyPreview = replyTo?.content?.take(120),
            replyType = replyTo?.type,
            senderType = "HUMAN",
            senderDisplayName = me?.name?.takeIf { it.isNotBlank() },
            isAnnouncement = isAnnouncement,
            groupId = groupId
        )
        runCatching { repository.saveLocalGroupMessage(groupId, localMsg) }
        return client.sendGroupMessage(
            groupId = groupId,
            message = localMsg
        ).onSuccess { sent ->
            runCatching {
                repository.saveLocalGroupMessage(groupId, sent.copy(status = MessageStatus.SENT))
            }
        }
    }

    suspend fun toggleDiscussionReaction(messageId: String, emoji: String) {
        val groupId = _uiState.value.callInfo?.groupId ?: return
        val convId = groupConvId(groupId)
        val outcome = repository.toggleOrSetOwnReaction(messageId, convId, emoji)
        val client = botAdminBackendClient ?: return
        if (outcome.wasRemoved) {
            client.removeGroupReaction(groupId, messageId)
        } else {
            client.addGroupReaction(groupId, messageId, emoji)
        }
    }

    suspend fun refreshCallState() {
        val callId = _uiState.value.callInfo?.callId ?: return
        backendClient.getGroupCallState(callId).onSuccess { snapshot ->
            applyServerSnapshot(snapshot)
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun dismissLastEndedNotice() {
        _uiState.update { it.copy(lastEndedReason = null) }
    }

    private fun startCallLoops(groupId: String, callId: String, tokenBundle: GroupCallTokenBundle) {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                val state = _uiState.value
                if (state.isConnected && !state.isReconnecting) {
                    _uiState.update { it.copy(durationSeconds = it.durationSeconds + 1) }
                    onCallLifecycleChanged?.invoke(_uiState.value)
                }
            }
        }

        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                delay(8_000L)
                refreshCallState()
            }
        }

        scheduleTokenRefresh(callId, tokenBundle, retryAttempt = 0)
        startDiscussionObservers(groupId)
    }

    private fun scheduleTokenRefresh(
        callId: String,
        tokenBundle: GroupCallTokenBundle,
        retryAttempt: Int = 0
    ) {
        tokenRefreshJob?.cancel()
        val refreshAfterMs = if (retryAttempt == 0) {
            (tokenBundle.ttlSeconds.coerceAtLeast(60) * 700L)
        } else {
            (retryAttempt * 10_000L).coerceAtMost(30_000L)
        }
        tokenRefreshJob = scope.launch {
            delay(refreshAfterMs)
            val state = _uiState.value
            val currentCall = state.callInfo
            if (currentCall?.callId != callId || currentCall.status.isTerminal() || isIntentionalDisconnect) {
                return@launch
            }
            val tokenRes = backendClient.issueLiveKitToken(
                callId = callId,
                ttlSeconds = tokenBundle.ttlSeconds,
                expectedTokenVersion = state.activeTokenBundle?.tokenVersion
            )
            tokenRes.onSuccess { refreshed ->
                if (refreshed.token.isBlank() || refreshed.serverUrl.isBlank()) {
                    terminateUnauthorizedOrEndedCall(currentCall, "Invalid refreshed call credentials")
                    return@launch
                }
                val applied = engine.updateAuthToken(refreshed.serverUrl, refreshed.token)
                if (applied.isSuccess) {
                    _uiState.update { it.copy(activeTokenBundle = refreshed) }
                    scheduleTokenRefresh(callId, refreshed, retryAttempt = 0)
                } else if (retryAttempt < MAX_TOKEN_REFRESH_RETRIES && !isPermanentCredentialError(applied.exceptionOrNull())) {
                    scheduleTokenRefresh(callId, tokenBundle, retryAttempt = retryAttempt + 1)
                } else {
                    terminateUnauthorizedOrEndedCall(
                        currentCall,
                        applied.exceptionOrNull()?.message ?: "Unable to apply refreshed call credentials"
                    )
                }
            }.onFailure { err ->
                if (isPermanentCredentialError(err) || retryAttempt >= MAX_TOKEN_REFRESH_RETRIES) {
                    val reason = if (isPermanentCredentialError(err)) {
                        err.message ?: "Call credentials revoked"
                    } else {
                        "Unable to refresh call credentials"
                    }
                    terminateUnauthorizedOrEndedCall(currentCall, reason)
                } else {
                    scheduleTokenRefresh(callId, tokenBundle, retryAttempt = retryAttempt + 1)
                }
            }
        }
    }

    private suspend fun terminateUnauthorizedOrEndedCall(activeCall: GroupCallInfo, reason: String) {
        isIntentionalDisconnect = true
        isAttemptingTokenReconnect = false
        _uiState.update { it.copy(activeTokenBundle = null) }
        recordHistoryIfNeeded(activeCall, GroupCallStatus.ENDED.name)
        engine.disconnect()
        cleanupSessionState(endedReason = reason)
    }

    private fun isPermanentCredentialError(err: Throwable?): Boolean {
        if (err == null) return false
        if (err is BackendHttpException) {
            if (err.statusCode in setOf(401, 403, 404, 410)) return true
            if (err.errorCode in PERMANENT_CREDENTIAL_ERROR_CODES) return true
        }
        val msg = err.message.orEmpty().lowercase()
        return msg.contains("revoked") ||
            msg.contains("removed") ||
            msg.contains("ended") ||
            msg.contains("expired") ||
            msg.contains("token_revoked") ||
            msg.contains("participant_removed") ||
            msg.contains("call_already_ended") ||
            msg.contains("not_in_call") ||
            msg.contains("not_group_member")
    }

    private fun startDiscussionObservers(groupId: String) {
        val convId = groupConvId(groupId)
        baselineDiscussionIds = emptySet()

        discussionLocalJob?.cancel()
        discussionLocalJob = scope.launch {
            repository.getMessagesFlow(convId).collect { msgs ->
                if (baselineDiscussionIds.isEmpty() && msgs.isNotEmpty()) {
                    baselineDiscussionIds = msgs.mapTo(HashSet()) { it.id }
                } else if (!_uiState.value.isDiscussionSheetOpen && msgs.isNotEmpty()) {
                    val newCount = msgs.count { it.id !in baselineDiscussionIds }
                    _uiState.update { it.copy(unreadDiscussionCount = newCount) }
                } else if (_uiState.value.isDiscussionSheetOpen) {
                    baselineDiscussionIds = msgs.mapTo(HashSet()) { it.id }
                    _uiState.update { it.copy(unreadDiscussionCount = 0) }
                }
                _discussionMessages.value = msgs
            }
        }

        scope.launch {
            repository.getReactionsFlow(convId).collect { rx ->
                _discussionReactions.value = rx
            }
        }

        discussionRemotePollJob?.cancel()
        discussionRemotePollJob = scope.launch {
            while (isActive) {
                val groupName = _uiState.value.callInfo?.groupName
                botAdminBackendClient?.listGroupMessages(groupId, limit = 40)?.onSuccess { remoteMsgs ->
                    remoteMsgs.forEach { msg ->
                        runCatching { repository.receiveIncomingGroupMessage(msg, groupId, groupName) }
                    }
                }
                delay(4_500L)
            }
        }
    }

    private fun applyServerSnapshot(response: GroupCallActionResponse) {
        val call = response.call
        if (call.status.isTerminal()) {
            isIntentionalDisconnect = true
            scope.launch {
                recordHistoryIfNeeded(call, call.status.name)
                engine.disconnect()
                cleanupSessionState(
                    endedReason = if (call.status == GroupCallStatus.EXPIRED) {
                        "Group call expired"
                    } else {
                        "Call ended by host"
                    }
                )
            }
            return
        }

        val myUid = resolveCurrentUid()
        if (response.participants.isNotEmpty()) {
            updateServerParticipants(response.participants)
        } else if (response.participant != null) {
            serverParticipantsByUid = serverParticipantsByUid + (response.participant.uid to response.participant)
        }

        val myRecord = response.participant ?: serverParticipantsByUid[myUid]
        if (myRecord?.state == GroupParticipantCallState.REMOVED) {
            isIntentionalDisconnect = true
            scope.launch {
                recordHistoryIfNeeded(call, GroupCallStatus.ENDED.name)
                engine.disconnect()
                cleanupSessionState(endedReason = "Removed from call by moderator")
            }
            return
        }

        val role = myRecord?.callRole ?: _uiState.value.myRole
        val canAudio = (myRecord?.canPublishAudio ?: true) && (!call.hostSpeakingOnly || role.isModeratorOrHost())
        val canVideo = myRecord?.canPublishVideo ?: true
        val canScreen = (myRecord?.canPublishScreen ?: true) &&
            (!call.lockScreenShareToModerators || role.isModeratorOrHost())

        if (!canAudio && !_uiState.value.isLocalMuted) {
            scope.launch { engine.setMicrophoneEnabled(false) }
        }
        if (!canVideo && _uiState.value.isLocalCameraEnabled) {
            scope.launch { engine.setCameraEnabled(false) }
        }
        if (!canScreen && _uiState.value.isLocalScreenSharing) {
            scope.launch { stopScreenShare() }
        }

        _uiState.update { state ->
            state.copy(
                callInfo = call,
                myRole = role,
                canPublishAudio = canAudio,
                canPublishVideo = canVideo,
                canPublishScreen = canScreen,
                isLocalMuted = if (!canAudio) true else state.isLocalMuted,
                isLocalCameraEnabled = if (!canVideo) false else state.isLocalCameraEnabled
            )
        }
        recomputeParticipantsAndState()
    }

    private fun updateServerParticipants(records: List<GroupCallParticipantRecord>) {
        val map = LinkedHashMap<String, GroupCallParticipantRecord>()
        records.forEach { rec ->
            if (rec.state == GroupParticipantCallState.JOINED || rec.state == GroupParticipantCallState.INVITED) {
                map[rec.uid] = rec
            }
        }
        serverParticipantsByUid = map
    }

    private fun handleEngineEvent(event: GroupCallEngineEvent) {
        when (event) {
            is GroupCallEngineEvent.Connected -> {
                _uiState.update { it.copy(isConnected = true, isReconnecting = false, isJoining = false) }
                onCallLifecycleChanged?.invoke(_uiState.value)
            }
            is GroupCallEngineEvent.Reconnecting -> {
                _uiState.update {
                    it.copy(
                        isReconnecting = true,
                        statusBanner = "Reconnecting to group call..."
                    )
                }
                onCallLifecycleChanged?.invoke(_uiState.value)
            }
            is GroupCallEngineEvent.Reconnected -> {
                _uiState.update {
                    it.copy(
                        isReconnecting = false,
                        isConnected = true,
                        statusBanner = it.activeTokenBundle?.encryptionNotice
                    )
                }
                scope.launch { refreshCallState() }
                onCallLifecycleChanged?.invoke(_uiState.value)
            }
            is GroupCallEngineEvent.Disconnected -> {
                val activeCall = _uiState.value.callInfo ?: return
                if (isIntentionalDisconnect || event.wasKicked || event.roomDeleted || activeCall.status.isTerminal()) {
                    val reasonText = when {
                        event.wasKicked -> "Removed from call by moderator"
                        event.roomDeleted -> "Call ended by host"
                        else -> "Disconnected (${event.reason})"
                    }
                    scope.launch {
                        recordHistoryIfNeeded(activeCall, GroupCallStatus.ENDED.name)
                        cleanupSessionState(endedReason = reasonText)
                    }
                    return
                }
                val currentBundle = _uiState.value.activeTokenBundle
                if (isAttemptingTokenReconnect || currentBundle == null) {
                    scope.launch {
                        recordHistoryIfNeeded(activeCall, GroupCallStatus.ENDED.name)
                        cleanupSessionState(endedReason = "Disconnected (${event.reason})")
                    }
                    return
                }
                isAttemptingTokenReconnect = true
                scope.launch {
                    _uiState.update {
                        it.copy(
                            isReconnecting = true,
                            isConnected = false,
                            statusBanner = "Reconnecting to group call..."
                        )
                    }
                    val stateCheck = backendClient.getGroupCallState(activeCall.callId)
                    val snapshot = stateCheck.getOrNull()
                    if (snapshot != null) {
                        if (snapshot.call.status.isTerminal()) {
                            terminateUnauthorizedOrEndedCall(
                                snapshot.call,
                                if (snapshot.call.status == GroupCallStatus.EXPIRED) {
                                    "Group call expired"
                                } else {
                                    "Call ended by host"
                                }
                            )
                            return@launch
                        }
                        val myUid = resolveCurrentUid()
                        val myRecord = snapshot.participant ?: snapshot.participants.firstOrNull { it.uid == myUid }
                        if (myRecord?.state == GroupParticipantCallState.REMOVED) {
                            terminateUnauthorizedOrEndedCall(snapshot.call, "Removed from call by moderator")
                            return@launch
                        }
                    } else if (isPermanentCredentialError(stateCheck.exceptionOrNull())) {
                        terminateUnauthorizedOrEndedCall(
                            activeCall,
                            stateCheck.exceptionOrNull()?.message ?: "Call session is no longer authorized"
                        )
                        return@launch
                    }

                    val tokenRes = backendClient.issueLiveKitToken(
                        callId = activeCall.callId,
                        ttlSeconds = currentBundle.ttlSeconds,
                        expectedTokenVersion = currentBundle.tokenVersion
                    )
                    tokenRes.fold(
                        onSuccess = { refreshed ->
                            val reconnectRes = engine.updateAuthToken(refreshed.serverUrl, refreshed.token)
                            if (reconnectRes.isSuccess) {
                                isAttemptingTokenReconnect = false
                                _uiState.update {
                                    it.copy(
                                        activeTokenBundle = refreshed,
                                        isReconnecting = false,
                                        isConnected = true,
                                        statusBanner = refreshed.encryptionNotice
                                    )
                                }
                                scheduleTokenRefresh(activeCall.callId, refreshed, retryAttempt = 0)
                                refreshCallState()
                            } else {
                                terminateUnauthorizedOrEndedCall(
                                    activeCall,
                                    reconnectRes.exceptionOrNull()?.message ?: "Disconnected (${event.reason})"
                                )
                            }
                        },
                        onFailure = { err ->
                            val reason = if (isPermanentCredentialError(err)) {
                                err.message ?: "Call credentials revoked"
                            } else {
                                "Disconnected (${event.reason})"
                            }
                            terminateUnauthorizedOrEndedCall(activeCall, reason)
                        }
                    )
                }
            }
            is GroupCallEngineEvent.EphemeralSignal -> {
                when (event.type) {
                    "RAISE_HAND" -> {
                        raisedHandUids.add(event.senderUid)
                        recomputeParticipantsAndState()
                    }
                    "LOWER_HAND" -> {
                        raisedHandUids.remove(event.senderUid)
                        recomputeParticipantsAndState()
                    }
                }
            }
            is GroupCallEngineEvent.ScreenShareAudioStatus -> {
                _uiState.update {
                    it.copy(
                        screenAudioActive = event.enabled,
                        statusBanner = event.message.ifBlank { it.statusBanner }
                    )
                }
            }
            is GroupCallEngineEvent.ScreenShareStopped -> {
                if (_uiState.value.isLocalScreenSharing) {
                    scope.launch { stopScreenShare() }
                }
            }
            is GroupCallEngineEvent.EngineError -> {
                _uiState.update { it.copy(errorMessage = event.message) }
            }
        }
    }

    private fun recomputeParticipantsAndState() {
        val engineMap = engine.participants.value
        val myUid = resolveCurrentUid()
        val combinedUids = linkedSetOf<String>()
        combinedUids.addAll(serverParticipantsByUid.keys)
        combinedUids.addAll(engineMap.keys)

        val activeSpeaker = _uiState.value.activeSpeakerUid
        val list = combinedUids.mapNotNull { uid ->
            val server = serverParticipantsByUid[uid]
            val media = engineMap[uid]
            if (server == null && media == null) return@mapNotNull null
            GroupCallParticipantState(
                uid = uid,
                displayName = server?.displayName?.ifBlank { media?.displayName.orEmpty() }
                    ?: media?.displayName.orEmpty().ifBlank { "Member" },
                username = server?.username.orEmpty(),
                avatarSeed = server?.avatarSeed.orEmpty().ifBlank { uid },
                callRole = server?.callRole ?: GroupCallRole.PARTICIPANT,
                connectionState = server?.state ?: GroupParticipantCallState.JOINED,
                isLocal = media?.isLocal ?: (uid == myUid),
                isMuted = media?.isMuted ?: true,
                isCameraEnabled = media?.isCameraEnabled ?: false,
                isScreenSharing = media?.isScreenSharing ?: false,
                isSpeaking = media?.isSpeaking == true || uid == activeSpeaker,
                isHandRaised = uid in raisedHandUids,
                isReconnecting = false,
                audioLevel = media?.audioLevel ?: 0f,
                networkQualityScore = media?.networkQualityScore ?: 3,
                canPublishAudio = server?.canPublishAudio ?: true,
                canPublishVideo = server?.canPublishVideo ?: true,
                canPublishScreen = server?.canPublishScreen ?: true,
                joinedAt = server?.joinedAt ?: 0L,
                cameraTrackHandle = media?.cameraTrackHandle,
                screenTrackHandle = media?.screenTrackHandle
            )
        }.sortedWith(
            compareByDescending<GroupCallParticipantState> { it.isScreenSharing }
                .thenByDescending { it.isSpeaking }
                .thenByDescending { it.callRole == GroupCallRole.HOST }
                .thenByDescending { it.isLocal }
                .thenBy { it.joinedAt }
        )

        val localSnapshot = list.firstOrNull { it.isLocal }
        val hasScreenShare = list.any { it.isScreenSharing }
        val settings = _uiState.value.settings
        if (localSnapshot != null &&
            localSnapshot.isCameraEnabled &&
            localSnapshot.networkQualityScore == 1 &&
            settings.autoVideoOffOnPoorNetwork &&
            !poorNetworkAutoDisabledVideo
        ) {
            poorNetworkAutoDisabledVideo = true
            scope.launch {
                engine.setCameraEnabled(false)
                _uiState.update {
                    it.copy(
                        isLocalCameraEnabled = false,
                        statusBanner = "Weak connection — paused camera to protect audio quality"
                    )
                }
            }
        }

        _uiState.update { state ->
            val nextLayout = when {
                hasScreenShare -> GroupCallLayoutMode.SCREEN_SHARE
                state.layoutMode == GroupCallLayoutMode.SCREEN_SHARE -> GroupCallLayoutMode.GRID
                else -> state.layoutMode
            }
            state.copy(
                participants = list,
                isLocalMuted = localSnapshot?.isMuted ?: state.isLocalMuted,
                isLocalCameraEnabled = localSnapshot?.isCameraEnabled ?: state.isLocalCameraEnabled,
                isLocalScreenSharing = localSnapshot?.isScreenSharing ?: state.isLocalScreenSharing,
                layoutMode = nextLayout
            )
        }
    }

    private suspend fun recordHistoryIfNeeded(call: GroupCallInfo, finalStatus: String) {
        if (hasRecordedCurrentCall || call.callId.isBlank()) return
        hasRecordedCurrentCall = true
        val state = _uiState.value
        val count = maxOf(call.activeParticipantCount, state.participants.size, 1)
        runCatching {
            repository.recordGroupCall(
                callId = call.callId,
                groupId = call.groupId,
                groupName = call.groupName,
                callType = call.callType.toLegacyCallType(),
                direction = currentDirection,
                durationSeconds = state.durationSeconds,
                participantCount = count,
                callStatus = finalStatus
            )
        }
    }

    private fun cleanupSessionState(endedReason: String?) {
        timerJob?.cancel()
        timerJob = null
        pollJob?.cancel()
        pollJob = null
        tokenRefreshJob?.cancel()
        tokenRefreshJob = null
        discussionLocalJob?.cancel()
        discussionLocalJob = null
        discussionRemotePollJob?.cancel()
        discussionRemotePollJob = null
        raisedHandUids.clear()
        serverParticipantsByUid = emptyMap()
        baselineDiscussionIds = emptySet()
        poorNetworkAutoDisabledVideo = false
        isIntentionalDisconnect = false
        isAttemptingTokenReconnect = false
        _discussionMessages.value = emptyList()
        _discussionReactions.value = emptyMap()

        _uiState.update {
            GroupCallUiState(
                settings = it.settings,
                lastEndedReason = endedReason
            )
        }
        onCallLifecycleChanged?.invoke(_uiState.value)
    }

    private fun resolveCurrentUid(): String {
        val provided = currentUidProvider()
        if (provided.isNotBlank()) return provided
        return _uiState.value.myUid
    }

    private fun groupConvId(groupId: String): String =
        if (groupId.startsWith("grp_")) groupId else "grp_$groupId"

    companion object {
        private const val MAX_TOKEN_REFRESH_RETRIES = 3
        private val PERMANENT_CREDENTIAL_ERROR_CODES = setOf(
            "TOKEN_REVOKED",
            "PARTICIPANT_REMOVED",
            "CALL_ALREADY_ENDED",
            "CALL_NOT_FOUND",
            "NOT_IN_CALL",
            "NOT_GROUP_MEMBER",
            "ACCOUNT_SUSPENDED",
            "CALLING_RESTRICTED"
        )
    }
}
