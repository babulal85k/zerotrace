package com.connect.chat

import android.app.Notification
import android.content.Intent
import com.connect.chat.data.firebase.GroupCallBackendApi
import com.connect.chat.data.groupcall.EngineAudioDeviceState
import com.connect.chat.data.groupcall.EngineParticipantSnapshot
import com.connect.chat.data.groupcall.GroupCallEngine
import com.connect.chat.data.groupcall.GroupCallEngineEvent
import com.connect.chat.data.groupcall.GroupCallManager
import com.connect.chat.data.local.ChatRepository
import com.connect.chat.data.local.ReactionMutationResult
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.GroupCallActionResponse
import com.connect.chat.data.local.models.GroupCallAudioRoute
import com.connect.chat.data.local.models.GroupCallControlSettings
import com.connect.chat.data.local.models.GroupCallInfo
import com.connect.chat.data.local.models.GroupCallLayoutMode
import com.connect.chat.data.local.models.GroupCallParticipantRecord
import com.connect.chat.data.local.models.GroupCallPermissionsUpdate
import com.connect.chat.data.local.models.GroupCallRole
import com.connect.chat.data.local.models.GroupCallStatus
import com.connect.chat.data.local.models.GroupCallTokenBundle
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.data.local.models.GroupCallVideoQuality
import com.connect.chat.data.local.models.GroupParticipantCallState
import com.connect.chat.data.local.models.MAX_GROUP_CALL_PARTICIPANTS
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusItem
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.data.local.models.User
import com.connect.chat.monetization.BackendHttpException
import com.connect.chat.ui.groupcall.computeGroupCallGridSpec
import com.connect.chat.ui.groupcall.formatGroupCallDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GroupCallManagerUnitTest {

    @Test
    fun `computeGroupCallGridSpec adapts cleanly for 1 to 10 participants`() {
        assertEquals(1 to 1, computeGroupCallGridSpec(1, 390f, false).let { it.columns to it.rows })
        assertEquals(1 to 2, computeGroupCallGridSpec(2, 390f, false).let { it.columns to it.rows })
        assertEquals(2 to 1, computeGroupCallGridSpec(2, 840f, false).let { it.columns to it.rows })
        assertEquals(2 to 2, computeGroupCallGridSpec(4, 390f, false).let { it.columns to it.rows })
        assertEquals(2 to 3, computeGroupCallGridSpec(6, 390f, false).let { it.columns to it.rows })
        assertEquals(3 to 2, computeGroupCallGridSpec(6, 390f, true).let { it.columns to it.rows })
        assertEquals(3 to 3, computeGroupCallGridSpec(9, 390f, false).let { it.columns to it.rows })
        assertEquals(2 to 5, computeGroupCallGridSpec(10, 390f, false).let { it.columns to it.rows })
        assertEquals(5 to 2, computeGroupCallGridSpec(10, 900f, true).let { it.columns to it.rows })
        assertEquals(2 to 5, computeGroupCallGridSpec(25, 390f, false).let { it.columns to it.rows })
    }

    @Test
    fun `formatGroupCallDuration formats minutes and hours properly`() {
        assertEquals("00:00", formatGroupCallDuration(-5))
        assertEquals("00:09", formatGroupCallDuration(9))
        assertEquals("01:05", formatGroupCallDuration(65))
        assertEquals("1:01:01", formatGroupCallDuration(3661))
    }

    @Test
    fun `startGroupCall connects to SFU with encryption notice and leaves cleanly recording SQLCipher history`() = runTest {
        val backend = FakeGroupCallBackendApi()
        val engine = FakeGroupCallEngine(localUid = "u_host")
        val repo = FakeChatRepository(currentUid = "u_host")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        val manager = GroupCallManager(
            backendClient = backend,
            engine = engine,
            repository = repo,
            currentUidProvider = { "u_host" },
            scope = scope
        )

        val result = manager.startGroupCall(
            groupId = "grp_1",
            groupName = "Alpha Ops",
            callType = GroupCallType.VIDEO
        )
        assertTrue(result.isSuccess)
        val state = manager.uiState.value
        assertTrue(state.isConnected)
        assertEquals("grp_1", state.callInfo?.groupId)
        assertEquals("Media protected in transit with DTLS-SRTP and WSS", state.statusBanner)
        assertFalse(state.isLocalMuted)
        assertTrue(state.isLocalCameraEnabled)
        assertEquals(1, engine.connectCount)

        manager.leaveCall()
        assertFalse(manager.uiState.value.hasActiveCall)
        assertFalse(manager.uiState.value.isConnected)
        assertEquals(1, engine.disconnectCount)
        assertEquals(1, repo.recordedGroupCalls.size)
        assertEquals("grp_1", repo.recordedGroupCalls.first().groupId)
        assertEquals("ENDED", repo.recordedGroupCalls.first().callStatus)
    }

    @Test
    fun `ten participant cap is enforced across start, join, and invite`() = runTest {
        val backend = FakeGroupCallBackendApi()
        val engine = FakeGroupCallEngine(localUid = "u_host")
        val repo = FakeChatRepository(currentUid = "u_host")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        val manager = GroupCallManager(
            backendClient = backend,
            engine = engine,
            repository = repo,
            currentUidProvider = { "u_host" },
            scope = scope
        )

        // 10 invited + 1 caller = 11 > MAX_GROUP_CALL_PARTICIPANTS (10)
        val tooManyInvites = (1..10).map { "u_inv_$it" }
        val rejectedStart = manager.startGroupCall(
            groupId = "grp_cap",
            groupName = "Cap Test",
            callType = GroupCallType.AUDIO,
            inviteMemberUids = tooManyInvites
        )
        assertTrue(rejectedStart.isFailure)
        assertEquals(0, backend.createCallsCount)

        // Start valid call, then simulate room reaching 10/10
        val okStart = manager.startGroupCall(
            groupId = "grp_cap",
            groupName = "Cap Test",
            callType = GroupCallType.AUDIO
        )
        assertTrue(okStart.isSuccess)
        backend.nextStateOverride = okStart.getOrThrow().copy(activeParticipantCount = MAX_GROUP_CALL_PARTICIPANTS)
        manager.refreshCallState()

        val inviteOverCap = manager.inviteParticipant("u_extra")
        assertTrue(inviteOverCap.isFailure)
        assertTrue(inviteOverCap.exceptionOrNull()?.message?.contains("10") == true)

        manager.leaveCall()

        // Join call returning 11 > 10 fails gracefully
        backend.nextJoinResponse = GroupCallActionResponse(
            call = GroupCallInfo(
                callId = "call_full",
                groupId = "grp_full",
                groupName = "Full Group",
                maxParticipants = MAX_GROUP_CALL_PARTICIPANTS,
                activeParticipantCount = 11
            ),
            livekit = GroupCallTokenBundle(
                token = "jwt_dummy",
                serverUrl = "wss://livekit.local",
                roomName = "room_full"
            )
        )
        val rejectedJoin = manager.joinGroupCall(
            callId = "call_full",
            groupId = "grp_full",
            groupName = "Full Group",
            callType = GroupCallType.AUDIO
        )
        assertTrue(rejectedJoin.isFailure)
        assertNull(manager.uiState.value.callInfo)
    }

    @Test
    fun `one to one active call blocks starting and joining a group call`() = runTest {
        val backend = FakeGroupCallBackendApi()
        val engine = FakeGroupCallEngine(localUid = "u_1")
        val repo = FakeChatRepository(currentUid = "u_1")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        val manager = GroupCallManager(
            backendClient = backend,
            engine = engine,
            repository = repo,
            currentUidProvider = { "u_1" },
            isOneToOneCallActiveProvider = { true },
            scope = scope
        )

        val startRes = manager.startGroupCall("grp_1", "Alpha", GroupCallType.AUDIO)
        assertTrue(startRes.isFailure)
        assertEquals(0, backend.createCallsCount)
        assertTrue(manager.uiState.value.errorMessage?.contains("1:1") == true)

        val joinRes = manager.joinGroupCall("call_1", "grp_1", "Alpha", GroupCallType.AUDIO)
        assertTrue(joinRes.isFailure)
        assertEquals(0, engine.connectCount)
        assertTrue(manager.uiState.value.errorMessage?.contains("1:1") == true)
    }

    @Test
    fun `proactive token refresh delivers refreshed JWT to engine and handles transient retry recovery`() = runTest {
        val backend = FakeGroupCallBackendApi()
        val engine = FakeGroupCallEngine(localUid = "u_host")
        val repo = FakeChatRepository(currentUid = "u_host")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        backend.tokenRefreshQueue.addAll(
            listOf(
                Result.failure(IllegalStateException("Temporary timeout")),
                Result.success(
                    GroupCallTokenBundle(
                        token = "jwt_refreshed_v2",
                        serverUrl = "wss://livekit.local",
                        roomName = "zt_call_grp_1_call_1",
                        ttlSeconds = 60,
                        tokenVersion = 2
                    )
                )
            )
        )

        val manager = GroupCallManager(
            backendClient = backend,
            engine = engine,
            repository = repo,
            currentUidProvider = { "u_host" },
            scope = scope
        )

        val start = manager.startGroupCall("grp_1", "Alpha Ops", GroupCallType.AUDIO)
        assertTrue(start.isSuccess)
        assertEquals("jwt_host_token", manager.uiState.value.activeTokenBundle?.token)

        // First scheduled refresh runs at 60 * 700ms = 42_000ms -> transient failure
        advanceTimeBy(420_001L)
        runCurrent()
        assertEquals(1, backend.issueTokenCalls)
        assertTrue(manager.uiState.value.hasActiveCall)
        assertEquals(0, engine.updatedTokens.size)

        // Retry #1 runs after 10_000ms -> succeeds and delivers refreshed JWT to engine
        advanceTimeBy(10_001L)
        runCurrent()
        assertEquals(2, backend.issueTokenCalls)
        assertEquals(listOf("jwt_refreshed_v2"), engine.updatedTokens)
        assertEquals("jwt_refreshed_v2", manager.uiState.value.activeTokenBundle?.token)
        assertEquals(2, manager.uiState.value.activeTokenBundle?.tokenVersion)

        manager.leaveCall()
    }

    @Test
    fun `revoked credentials during token refresh immediately terminate call and clear token`() = runTest {
        val backend = FakeGroupCallBackendApi()
        val engine = FakeGroupCallEngine(localUid = "u_host")
        val repo = FakeChatRepository(currentUid = "u_host")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        backend.tokenRefreshQueue.add(
            Result.failure(
                BackendHttpException(
                    statusCode = 403,
                    errorCode = "TOKEN_REVOKED",
                    message = "Call access revoked"
                )
            )
        )

        val manager = GroupCallManager(
            backendClient = backend,
            engine = engine,
            repository = repo,
            currentUidProvider = { "u_host" },
            scope = scope
        )

        manager.startGroupCall("grp_1", "Alpha Ops", GroupCallType.AUDIO)
        advanceTimeBy(420_001L)
        runCurrent()

        assertEquals(1, backend.issueTokenCalls)
        assertEquals(0, engine.updatedTokens.size)
        assertFalse(manager.uiState.value.hasActiveCall)
        assertNull(manager.uiState.value.activeTokenBundle)
        assertEquals(1, engine.disconnectCount)
        assertEquals("Call access revoked", manager.uiState.value.lastEndedReason)
        assertEquals(1, repo.recordedGroupCalls.size)
    }

    @Test
    fun `unexpected disconnect reconnects only when authorized and terminates when participant removed`() = runTest {
        val backend = FakeGroupCallBackendApi()
        val engine = FakeGroupCallEngine(localUid = "u_host")
        val repo = FakeChatRepository(currentUid = "u_host")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        val manager = GroupCallManager(
            backendClient = backend,
            engine = engine,
            repository = repo,
            currentUidProvider = { "u_host" },
            scope = scope
        )

        manager.startGroupCall("grp_1", "Alpha Ops", GroupCallType.AUDIO)
        backend.tokenRefreshQueue.add(
            Result.success(
                GroupCallTokenBundle(
                    token = "jwt_reconnect_v2",
                    serverUrl = "wss://livekit.local",
                    roomName = "zt_call_grp_1_call_1",
                    ttlSeconds = 60,
                    tokenVersion = 2
                )
            )
        )

        // Unexpected disconnect while still authorized -> fetches fresh token and delivers to engine
        engine.emitEvent(GroupCallEngineEvent.Disconnected(reason = "NETWORK_DROP"))
        runCurrent()
        assertEquals(listOf("jwt_reconnect_v2"), engine.updatedTokens)
        assertTrue(manager.uiState.value.hasActiveCall)
        assertTrue(manager.uiState.value.isConnected)
        assertEquals("jwt_reconnect_v2", manager.uiState.value.activeTokenBundle?.token)

        // Now server marks local participant REMOVED; next disconnect must not restore access
        backend.nextParticipantOverride = GroupCallParticipantRecord(
            uid = "u_host",
            displayName = "Host",
            callRole = GroupCallRole.HOST,
            state = GroupParticipantCallState.REMOVED
        )
        engine.emitEvent(GroupCallEngineEvent.Disconnected(reason = "NETWORK_DROP"))
        runCurrent()

        assertEquals(1, engine.updatedTokens.size)
        assertFalse(manager.uiState.value.hasActiveCall)
        assertNull(manager.uiState.value.activeTokenBundle)
        assertEquals("Removed from call by moderator", manager.uiState.value.lastEndedReason)
    }

    @Test
    fun `token refresh terminates safely after exhausting transient retry limit`() = runTest {
        val backend = FakeGroupCallBackendApi()
        val engine = FakeGroupCallEngine(localUid = "u_host")
        val repo = FakeChatRepository(currentUid = "u_host")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        repeat(4) {
            backend.tokenRefreshQueue.add(Result.failure(IllegalStateException("Network unavailable")))
        }

        val manager = GroupCallManager(
            backendClient = backend,
            engine = engine,
            repository = repo,
            currentUidProvider = { "u_host" },
            scope = scope
        )

        manager.startGroupCall("grp_1", "Alpha Ops", GroupCallType.AUDIO)
        advanceTimeBy(420_001L)
        runCurrent()
        // Retry 1 (10s), Retry 2 (20s), Retry 3 (30s) -> fails at retryAttempt == 3
        advanceTimeBy(10_001L)
        runCurrent()
        advanceTimeBy(20_001L)
        runCurrent()
        advanceTimeBy(30_001L)
        runCurrent()

        assertEquals(4, backend.issueTokenCalls)
        assertFalse(manager.uiState.value.hasActiveCall)
        assertNull(manager.uiState.value.activeTokenBundle)
        assertEquals("Unable to refresh call credentials", manager.uiState.value.lastEndedReason)
        assertEquals(1, engine.disconnectCount)
    }

    @Test
    fun `screen share single publisher lock, conflict handling, and stop cleanup`() = runTest {
        val backend = FakeGroupCallBackendApi()
        val engine = FakeGroupCallEngine(localUid = "u_1")
        val repo = FakeChatRepository(currentUid = "u_1")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        val manager = GroupCallManager(
            backendClient = backend,
            engine = engine,
            repository = repo,
            currentUidProvider = { "u_1" },
            scope = scope
        )

        manager.startGroupCall("grp_ss", "Screen Room", GroupCallType.VIDEO)

        // When backend rejects lock (409 conflict), engine does not start screen share
        backend.permissionsFailure = IllegalStateException("Another participant is already sharing")
        val lockedResult = manager.startScreenShare(Intent(), captureDeviceAudio = true)
        assertTrue(lockedResult.isFailure)
        assertFalse(manager.uiState.value.isLocalScreenSharing)
        assertEquals(0, engine.startScreenShareCount)

        // Clear failure and start screen share with audio capture requested
        backend.permissionsFailure = null
        val okResult = manager.startScreenShare(Intent(), captureDeviceAudio = true)
        assertTrue(okResult.isSuccess)
        assertTrue(okResult.getOrThrow())
        assertTrue(manager.uiState.value.isLocalScreenSharing)
        assertEquals(GroupCallLayoutMode.SCREEN_SHARE, manager.uiState.value.layoutMode)
        assertEquals(1, engine.startScreenShareCount)
        assertTrue(engine.lastCaptureDeviceAudio)

        // Stop screen share reverts layout and unlocks server state
        manager.stopScreenShare()
        assertFalse(manager.uiState.value.isLocalScreenSharing)
        assertEquals(GroupCallLayoutMode.GRID, manager.uiState.value.layoutMode)
        assertEquals(false, backend.lastPermissionsUpdate?.requestScreenShare)
        manager.leaveCall()
    }

    @Test
    fun `moderation rules enforce hostSpeakingOnly, raiseHand signals, removal, and poor network auto video off`() = runTest {
        val backend = FakeGroupCallBackendApi()
        val engine = FakeGroupCallEngine(localUid = "u_member")
        val repo = FakeChatRepository(currentUid = "u_member")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        // Configure join response as regular PARTICIPANT with hostSpeakingOnly = true
        backend.nextJoinResponse = GroupCallActionResponse(
            call = GroupCallInfo(
                callId = "call_mod",
                groupId = "grp_mod",
                groupName = "Town Hall",
                callType = GroupCallType.VIDEO,
                status = GroupCallStatus.ACTIVE,
                hostUid = "u_host",
                hostSpeakingOnly = true
            ),
            participant = GroupCallParticipantRecord(
                uid = "u_member",
                displayName = "Member One",
                callRole = GroupCallRole.PARTICIPANT,
                canPublishAudio = true,
                canPublishVideo = true,
                canPublishScreen = false
            ),
            participants = listOf(
                GroupCallParticipantRecord(uid = "u_host", displayName = "Host", callRole = GroupCallRole.HOST),
                GroupCallParticipantRecord(uid = "u_member", displayName = "Member One", callRole = GroupCallRole.PARTICIPANT)
            ),
            livekit = GroupCallTokenBundle(token = "jwt_m", serverUrl = "wss://lk.local", roomName = "rm_mod")
        )

        val manager = GroupCallManager(
            backendClient = backend,
            engine = engine,
            repository = repo,
            currentUidProvider = { "u_member" },
            scope = scope
        )

        manager.joinGroupCall("call_mod", "grp_mod", "Town Hall", GroupCallType.VIDEO)
        assertTrue(manager.uiState.value.isLocalMuted)
        assertTrue(manager.uiState.value.isLocalCameraEnabled)
        assertFalse(manager.uiState.value.canPublishScreen)

        // Attempting to unmute while hostSpeakingOnly == true fails
        val unmuteAttempt = manager.toggleMute()
        assertTrue(unmuteAttempt.isFailure)

        // Raising & lowering hand sends ephemeral signals
        manager.toggleRaiseHand()
        assertTrue(manager.uiState.value.isLocalHandRaised)
        assertEquals("RAISE_HAND", engine.sentSignals.last())
        manager.toggleRaiseHand()
        assertFalse(manager.uiState.value.isLocalHandRaised)
        assertEquals("LOWER_HAND", engine.sentSignals.last())

        // Simulate poor network (score = 1) -> auto disables local camera
        engine.updateLocalNetworkQuality(1)
        assertFalse(manager.uiState.value.isLocalCameraEnabled)
        assertTrue(manager.uiState.value.statusBanner?.contains("Weak connection") == true)

        // Simulate kicked / removed event from SFU -> records call history & cleans up
        engine.emitEvent(GroupCallEngineEvent.Disconnected(reason = "PARTICIPANT_REMOVED", wasKicked = true))
        assertFalse(manager.uiState.value.hasActiveCall)
        assertEquals("Removed from call by moderator", manager.uiState.value.lastEndedReason)
        assertEquals(1, repo.recordedGroupCalls.size)
    }

    @Test
    fun `discussion unread badge tracks incoming messages until sheet is opened`() = runTest {
        val backend = FakeGroupCallBackendApi()
        val engine = FakeGroupCallEngine(localUid = "u_host")
        val repo = FakeChatRepository(currentUid = "u_host")
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        val manager = GroupCallManager(
            backendClient = backend,
            engine = engine,
            repository = repo,
            currentUidProvider = { "u_host" },
            scope = scope
        )

        // Seed 1 historical message before call starts
        repo.emitMessages(
            "grp_disc",
            listOf(
                Message(
                    id = "m_old",
                    conversationId = "grp_disc",
                    senderId = "u_2",
                    receiverId = "grp_disc",
                    content = "Older note",
                    timestamp = 100L
                )
            )
        )

        manager.startGroupCall("grp_disc", "Discussion Group", GroupCallType.AUDIO)
        assertEquals(0, manager.uiState.value.unreadDiscussionCount)

        // Two new discussion messages arrive while sheet is closed
        repo.emitMessages(
            "grp_disc",
            listOf(
                Message(id = "m_old", conversationId = "grp_disc", senderId = "u_2", receiverId = "grp_disc", content = "Older note", timestamp = 100L),
                Message(id = "m_new_1", conversationId = "grp_disc", senderId = "u_2", receiverId = "grp_disc", content = "Slide 3 link", timestamp = 200L),
                Message(id = "m_new_2", conversationId = "grp_disc", senderId = "u_3", receiverId = "grp_disc", content = "Got it!", timestamp = 300L)
            )
        )
        assertEquals(2, manager.uiState.value.unreadDiscussionCount)

        manager.setDiscussionSheetOpen(true)
        assertEquals(0, manager.uiState.value.unreadDiscussionCount)
        assertEquals(3, manager.discussionMessages.value.size)

        manager.leaveCall()
    }

    private class FakeGroupCallBackendApi : GroupCallBackendApi {
        var createCallsCount = 0
        var issueTokenCalls = 0
        var nextStateOverride: GroupCallInfo? = null
        var nextParticipantOverride: GroupCallParticipantRecord? = null
        var nextJoinResponse: GroupCallActionResponse? = null
        var permissionsFailure: Throwable? = null
        var lastPermissionsUpdate: GroupCallPermissionsUpdate? = null
        val tokenRefreshQueue = ArrayDeque<Result<GroupCallTokenBundle>>()

        private var currentCall = GroupCallInfo(
            callId = "call_1",
            groupId = "grp_1",
            groupName = "Alpha Ops",
            roomName = "zt_call_grp_1_call_1",
            callType = GroupCallType.VIDEO,
            status = GroupCallStatus.ACTIVE,
            hostUid = "u_host",
            hostName = "Host",
            activeParticipantCount = 1
        )

        override suspend fun createGroupCall(
            groupId: String,
            callType: GroupCallType,
            inviteMemberUids: List<String>,
            idempotencyKey: String
        ): Result<GroupCallActionResponse> {
            createCallsCount++
            currentCall = currentCall.copy(
                groupId = groupId,
                callType = callType,
                status = GroupCallStatus.ACTIVE,
                activeParticipantCount = 1 + inviteMemberUids.size
            )
            return Result.success(
                GroupCallActionResponse(
                    call = currentCall,
                    participant = GroupCallParticipantRecord(
                        uid = "u_host",
                        displayName = "Host",
                        callRole = GroupCallRole.HOST
                    ),
                    participants = listOf(
                        GroupCallParticipantRecord(
                            uid = "u_host",
                            displayName = "Host",
                            callRole = GroupCallRole.HOST
                        )
                    ),
                    livekit = GroupCallTokenBundle(
                        token = "jwt_host_token",
                        serverUrl = "wss://livekit.local",
                        roomName = currentCall.roomName
                    )
                )
            )
        }

        override suspend fun inviteGroupCallParticipant(callId: String, targetUid: String): Result<GroupCallActionResponse> {
            currentCall = currentCall.copy(activeParticipantCount = currentCall.activeParticipantCount + 1)
            return Result.success(GroupCallActionResponse(call = currentCall))
        }

        override suspend fun joinGroupCall(callId: String, ttlSeconds: Int): Result<GroupCallActionResponse> {
            return Result.success(
                nextJoinResponse ?: GroupCallActionResponse(
                    call = currentCall.copy(callId = callId),
                    livekit = GroupCallTokenBundle(token = "jwt_join", serverUrl = "wss://lk.local", roomName = "rm")
                )
            )
        }

        override suspend fun issueLiveKitToken(
            callId: String,
            ttlSeconds: Int,
            expectedTokenVersion: Int?
        ): Result<GroupCallTokenBundle> {
            issueTokenCalls++
            if (tokenRefreshQueue.isNotEmpty()) {
                return tokenRefreshQueue.removeFirst()
            }
            return Result.success(
                GroupCallTokenBundle(
                    token = "jwt_refreshed",
                    serverUrl = "wss://lk.local",
                    roomName = currentCall.roomName,
                    ttlSeconds = 60
                )
            )
        }

        override suspend fun leaveGroupCall(callId: String, decline: Boolean): Result<GroupCallInfo?> =
            Result.success(currentCall)

        override suspend fun endGroupCall(callId: String): Result<GroupCallInfo?> =
            Result.success(currentCall.copy(status = GroupCallStatus.ENDED))

        override suspend fun removeCallParticipant(callId: String, targetUid: String): Result<GroupCallActionResponse> =
            Result.success(GroupCallActionResponse(call = currentCall))

        override suspend fun updateCallPermissions(
            callId: String,
            update: GroupCallPermissionsUpdate
        ): Result<GroupCallActionResponse> {
            lastPermissionsUpdate = update
            permissionsFailure?.let { return Result.failure(it) }
            val updated = when (update.requestScreenShare) {
                true -> currentCall.copy(activeScreenShareUid = "u_1")
                false -> currentCall.copy(activeScreenShareUid = "")
                null -> currentCall
            }
            currentCall = updated
            return Result.success(GroupCallActionResponse(call = updated))
        }

        override suspend fun getGroupCallState(callId: String): Result<GroupCallActionResponse> =
            Result.success(
                GroupCallActionResponse(
                    call = nextStateOverride ?: currentCall,
                    participant = nextParticipantOverride
                )
            )

        override suspend fun listGroupCallHistory(groupId: String, limit: Int): Result<List<GroupCallInfo>> =
            Result.success(listOf(currentCall))
    }

    private class FakeGroupCallEngine(private val localUid: String) : GroupCallEngine {
        override val isConnected = MutableStateFlow(false)
        override val isReconnecting = MutableStateFlow(false)
        override val participants = MutableStateFlow<Map<String, EngineParticipantSnapshot>>(emptyMap())
        override val activeSpeakerUids = MutableStateFlow<List<String>>(emptyList())
        override val audioDeviceState = MutableStateFlow(EngineAudioDeviceState())
        private val _events = MutableSharedFlow<GroupCallEngineEvent>(extraBufferCapacity = 16)
        override val events: Flow<GroupCallEngineEvent> = _events

        var connectCount = 0
        var disconnectCount = 0
        var startScreenShareCount = 0
        var lastCaptureDeviceAudio = false
        val sentSignals = mutableListOf<String>()
        val updatedTokens = mutableListOf<String>()
        var updateTokenFailure: Throwable? = null

        override suspend fun updateAuthToken(serverUrl: String, token: String): Result<Unit> {
            updateTokenFailure?.let { return Result.failure(it) }
            updatedTokens.add(token)
            isConnected.value = true
            isReconnecting.value = false
            return Result.success(Unit)
        }

        override suspend fun connect(
            serverUrl: String,
            token: String,
            enableMicOnJoin: Boolean,
            enableCameraOnJoin: Boolean,
            settings: GroupCallControlSettings
        ): Result<Unit> {
            connectCount++
            isConnected.value = true
            participants.value = mapOf(
                localUid to EngineParticipantSnapshot(
                    uid = localUid,
                    displayName = "Local User",
                    isLocal = true,
                    isMuted = !enableMicOnJoin,
                    isCameraEnabled = enableCameraOnJoin
                )
            )
            _events.tryEmit(GroupCallEngineEvent.Connected)
            return Result.success(Unit)
        }

        override suspend fun setMicrophoneEnabled(enabled: Boolean): Result<Boolean> {
            val cur = participants.value[localUid]
            if (cur != null) {
                participants.value = participants.value + (localUid to cur.copy(isMuted = !enabled))
            }
            return Result.success(enabled)
        }

        override suspend fun setCameraEnabled(enabled: Boolean): Result<Boolean> {
            val cur = participants.value[localUid]
            if (cur != null) {
                participants.value = participants.value + (localUid to cur.copy(isCameraEnabled = enabled))
            }
            return Result.success(enabled)
        }

        override suspend fun switchCamera(): Result<Boolean> = Result.success(false)

        override suspend fun startScreenShare(
            mediaProjectionResultData: Intent,
            captureDeviceAudio: Boolean,
            notificationId: Int?,
            notification: Notification?
        ): Result<Boolean> {
            startScreenShareCount++
            lastCaptureDeviceAudio = captureDeviceAudio
            val cur = participants.value[localUid]
            if (cur != null) {
                participants.value = participants.value + (localUid to cur.copy(isScreenSharing = true))
            }
            return Result.success(true)
        }

        override suspend fun stopScreenShare(): Result<Unit> {
            val cur = participants.value[localUid]
            if (cur != null) {
                participants.value = participants.value + (localUid to cur.copy(isScreenSharing = false))
            }
            return Result.success(Unit)
        }

        override suspend fun setAudioRoute(route: GroupCallAudioRoute): Result<Unit> {
            audioDeviceState.value = audioDeviceState.value.copy(activeRoute = route)
            return Result.success(Unit)
        }

        override suspend fun applySettings(settings: GroupCallControlSettings): Result<Unit> = Result.success(Unit)
        override suspend fun setVideoQuality(quality: GroupCallVideoQuality): Result<Unit> = Result.success(Unit)

        override suspend fun sendEphemeralSignal(type: String, payload: String): Result<Unit> {
            sentSignals.add(type)
            return Result.success(Unit)
        }

        fun updateLocalNetworkQuality(score: Int) {
            val cur = participants.value[localUid] ?: return
            participants.value = participants.value + (localUid to cur.copy(networkQualityScore = score))
        }

        fun emitEvent(event: GroupCallEngineEvent) {
            _events.tryEmit(event)
        }

        override suspend fun disconnect() {
            disconnectCount++
            isConnected.value = false
            participants.value = emptyMap()
        }

        override fun release() {}
    }

    private data class RecordedGroupCall(
        val callId: String,
        val groupId: String,
        val groupName: String,
        val participantCount: Int,
        val callStatus: String
    )

    private class FakeChatRepository(private val currentUid: String) : ChatRepository {
        private val messagesByConv = mutableMapOf<String, MutableStateFlow<List<Message>>>()
        private val reactionsByConv = mutableMapOf<String, MutableStateFlow<Map<String, List<MessageReaction>>>>()
        val recordedGroupCalls = mutableListOf<RecordedGroupCall>()

        fun emitMessages(conversationId: String, list: List<Message>) {
            messagesByConv.getOrPut(conversationId) { MutableStateFlow(emptyList()) }.value = list
        }

        override fun getConversationsFlow(): Flow<List<Conversation>> = MutableStateFlow(emptyList())
        override fun getMessagesFlow(conversationId: String): Flow<List<Message>> =
            messagesByConv.getOrPut(conversationId) { MutableStateFlow(emptyList()) }

        override fun getReactionsFlow(conversationId: String): Flow<Map<String, List<MessageReaction>>> =
            reactionsByConv.getOrPut(conversationId) { MutableStateFlow(emptyMap()) }

        override fun getCallRecordsFlow(): Flow<List<CallRecord>> = MutableStateFlow(emptyList())
        override fun getContactsFlow(): Flow<List<Contact>> = MutableStateFlow(emptyList())
        override fun getStatusesFlow(): Flow<List<StatusItem>> = MutableStateFlow(emptyList())
        override fun getStorageStatsFlow(): Flow<StorageStats> = MutableStateFlow(StorageStats(0, 0, 0, 0))

        override suspend fun getCurrentUser(): User = User(
            id = currentUid,
            name = "Test User",
            phoneOrHandle = "@test"
        )

        override suspend fun updateUser(user: User) {}
        override suspend fun syncSignedInUser(
            uid: String,
            name: String,
            phoneOrHandle: String,
            email: String,
            phoneNumber: String,
            statusMessage: String,
            avatarSeed: String,
            discoverability: DiscoverabilitySettings
        ): User = getCurrentUser()

        override suspend fun updateDiscoverability(settings: DiscoverabilitySettings) {}
        override suspend fun getBlockedContactIds(): Set<String> = emptySet()
        override suspend fun getContact(contactId: String): Contact? = null
        override suspend fun saveContact(contact: Contact) {}
        override suspend fun markContactSaved(contactId: String) {}
        override suspend fun deleteContact(contactId: String) {}
        override suspend fun addContact(
            name: String,
            phoneOrHandle: String,
            customUid: String?,
            email: String,
            phoneNumber: String,
            isSaved: Boolean
        ): Contact = Contact(id = "c1", name = name, phoneOrHandle = phoneOrHandle)

        override suspend fun sendMessage(
            conversationId: String,
            recipientId: String,
            content: String,
            type: MessageType,
            mediaDurationSeconds: Int?,
            mediaLocalPath: String?,
            mediaFileName: String?,
            mediaMimeType: String?,
            mediaSizeBytes: Long?,
            replyToMessageId: String?,
            replySenderName: String?,
            replyPreview: String?,
            replyType: MessageType?,
            isForwarded: Boolean,
            forwardedFromName: String?
        ): Message = Message(
            id = "m",
            conversationId = conversationId,
            senderId = currentUid,
            receiverId = recipientId,
            content = content,
            timestamp = 1L
        )

        override suspend fun receiveIncomingMessage(message: Message, senderName: String?, senderHandle: String?) {}
        override suspend fun updateMessagesStatus(messageIds: List<String>, status: MessageStatus) {}
        override suspend fun markIncomingMessagesReadAndGetIds(conversationId: String, senderId: String): List<String> = emptyList()
        override suspend fun deleteMessageForMe(messageId: String, conversationId: String) {}
        override suspend fun deleteMessageByRemoteRevoke(targetMessageId: String, senderId: String) {}
        override suspend fun ensureIncomingCallerContact(callerId: String, callerName: String, callerHandle: String, markSaved: Boolean) {}
        override suspend fun markConversationRead(conversationId: String) {}
        override suspend fun setConversationArchived(conversationId: String, archived: Boolean) {}
        override suspend fun setConversationLocked(conversationId: String, locked: Boolean) {}
        override suspend fun setConversationPinned(conversationId: String, pinned: Boolean) {}
        override suspend fun setConversationMuted(conversationId: String, muted: Boolean) {}
        override suspend fun setContactBlocked(contactId: String, blocked: Boolean) {}
        override suspend fun deleteConversation(conversationId: String) {}
        override suspend fun startOrGetConversation(contact: Contact): String = "conv_${contact.id}"
        override suspend fun recordCall(
            contactId: String,
            contactName: String,
            contactAvatarSeed: String,
            callType: CallType,
            direction: CallDirection,
            durationSeconds: Int
        ) {}

        override suspend fun recordGroupCall(
            callId: String,
            groupId: String,
            groupName: String,
            callType: CallType,
            direction: CallDirection,
            durationSeconds: Int,
            participantCount: Int,
            callStatus: String
        ) {
            recordedGroupCalls.add(
                RecordedGroupCall(callId, groupId, groupName, participantCount, callStatus)
            )
        }

        override suspend fun deleteCallRecord(callId: String) {}
        override suspend fun deleteCallRecords(callIds: Collection<String>) {}
        override suspend fun clearAllCallRecords() {}
        override suspend fun toggleOrSetOwnReaction(messageId: String, conversationId: String, emoji: String): ReactionMutationResult =
            ReactionMutationResult(null, null, false)

        override suspend fun saveLocalGroupMessage(groupId: String, message: Message) {}
        override suspend fun receiveIncomingGroupMessage(message: Message, groupId: String, groupName: String?) {}
        override suspend fun getSavedContacts(): List<Contact> = emptyList()
        override suspend fun createMyStatus(
            mediaType: StatusMediaType,
            textContent: String,
            caption: String,
            backgroundColorHex: String,
            mediaLocalPath: String?,
            mediaMimeType: String?,
            mediaSizeBytes: Long?,
            mediaDurationSeconds: Int?
        ): StatusItem = StatusItem(id = "s", ownerId = currentUid, ownerName = "Test", ownerAvatarSeed = currentUid, timestamp = 1L, expiresAt = 2L)

        override suspend fun receiveIncomingStatus(status: StatusItem, senderName: String?, senderHandle: String?): Boolean = false
        override suspend fun markStatusViewed(statusId: String) {}
        override suspend fun deleteMyStatus(statusId: String) {}
        override suspend fun deleteRemoteStatus(statusId: String, ownerId: String) {}
        override suspend fun clearDeviceData() {}
        override suspend fun clearAccountData() {}
        override suspend fun seedSampleData() {}
    }
}
