package com.connect.chat

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.firebase.GroupCallBackendClient
import com.connect.chat.data.groupcall.GroupCallUiState
import com.connect.chat.data.webrtc.WebRtcCallManager
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.GroupCallInfo
import com.connect.chat.data.local.models.GroupCallLayoutMode
import com.connect.chat.data.local.models.GroupCallParticipantState
import com.connect.chat.data.local.models.GroupCallRole
import com.connect.chat.data.local.models.GroupCallStatus
import com.connect.chat.data.local.models.GroupCallTokenBundle
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.data.local.models.GroupMember
import com.connect.chat.data.local.models.GroupRole
import com.connect.chat.data.local.models.MAX_GROUP_CALL_PARTICIPANTS
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.monetization.BackendHttpTransport
import com.connect.chat.monetization.HttpBackendResponse
import com.connect.chat.monetization.MonetizationBackendClient
import com.connect.chat.ui.calls.CallsTabContent
import com.connect.chat.ui.groupcall.GroupCallDiscussionSheet
import com.connect.chat.ui.groupcall.GroupCallModerationSheet
import com.connect.chat.ui.groupcall.GroupCallScreenContent
import com.connect.chat.ui.theme.ConnectTheme
import com.connect.chat.ui.theme.ThemeDefaults
import com.connect.chat.ui.theme.ZeroTraceThemeId
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GroupCallUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun groupCallScreen_rendersTenParticipantGridAndControlDeck() {
        val participants = (1..MAX_GROUP_CALL_PARTICIPANTS).map { i ->
            GroupCallParticipantState(
                uid = "u_$i",
                displayName = "Member $i",
                callRole = if (i == 1) GroupCallRole.HOST else GroupCallRole.PARTICIPANT,
                isLocal = (i == 1),
                isMuted = (i % 2 == 0),
                isSpeaking = (i == 2)
            )
        }
        val state = GroupCallUiState(
            callInfo = GroupCallInfo(
                callId = "call_10",
                groupId = "grp_10",
                groupName = "ZeroTrace Core",
                callType = GroupCallType.VIDEO,
                status = GroupCallStatus.ACTIVE,
                hostUid = "u_1",
                activeParticipantCount = 10
            ),
            participants = participants,
            isConnected = true,
            isLocalMuted = false,
            durationSeconds = 125,
            myUid = "u_1",
            myRole = GroupCallRole.HOST,
            activeTokenBundle = GroupCallTokenBundle(
                token = "tok",
                serverUrl = "wss://lk.local",
                roomName = "rm",
                encryptionNotice = "Media protected in transit with DTLS-SRTP and WSS"
            ),
            statusBanner = "Media protected in transit with DTLS-SRTP and WSS"
        )

        var muteClicks = 0
        composeRule.setContent {
            ConnectTheme(themeConfig = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO))) {
                GroupCallScreenContent(
                    state = state,
                    fallbackGroupName = "ZeroTrace Core",
                    roomHandle = null,
                    groupMembers = emptyList(),
                    discussionMessages = emptyList(),
                    discussionReactions = emptyMap(),
                    isVideoCallsEnabled = true,
                    canSendDiscussionMessages = true,
                    canSendDiscussionAnnouncements = true,
                    onMinimize = {},
                    onToggleMute = { muteClicks++ },
                    onToggleCamera = {},
                    onSwitchCamera = {},
                    onRequestScreenShare = {},
                    onStopScreenShare = {},
                    onToggleRaiseHand = {},
                    onSelectAudioRoute = {},
                    onSetLayoutMode = {},
                    onUpdateSettings = {},
                    onSetDiscussionOpen = {},
                    onSendDiscussionMessage = { _, _, _ -> },
                    onToggleDiscussionReaction = { _, _ -> },
                    onOpenFullGroupChat = {},
                    onInviteMember = {},
                    onMuteAll = {},
                    onToggleHostSpeakingOnly = {},
                    onToggleLockScreenShare = {},
                    onToggleAudioPermission = { _, _ -> },
                    onToggleVideoPermission = { _, _ -> },
                    onToggleScreenPermission = { _, _ -> },
                    onToggleModerator = { _, _ -> },
                    onRemoveParticipant = {},
                    onLeaveCall = {},
                    onEndCallForAll = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNodeWithTag("group_call_screen").assertIsDisplayed()
        composeRule.onNodeWithText("ZeroTrace Core").assertIsDisplayed()
        composeRule.onNodeWithText("10/10").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_group_call_mute").performClick()
        composeRule.waitForIdle()
        assertEquals(1, muteClicks)
    }

    @Test
    fun groupCallScreen_displaysLocalScreenShareStageAndStopAction() {
        val localSharer = GroupCallParticipantState(
            uid = "u_1",
            displayName = "Alice",
            callRole = GroupCallRole.HOST,
            isLocal = true,
            isScreenSharing = true
        )
        val state = GroupCallUiState(
            callInfo = GroupCallInfo(
                callId = "call_ss",
                groupId = "grp_ss",
                groupName = "Demo Call",
                callType = GroupCallType.VIDEO,
                status = GroupCallStatus.ACTIVE,
                hostUid = "u_1",
                activeParticipantCount = 1,
                activeScreenShareUid = "u_1"
            ),
            participants = listOf(localSharer),
            layoutMode = GroupCallLayoutMode.SCREEN_SHARE,
            isConnected = true,
            isLocalScreenSharing = true,
            screenAudioActive = true,
            myUid = "u_1",
            myRole = GroupCallRole.HOST
        )

        var stopClicks = 0
        composeRule.setContent {
            ConnectTheme(themeConfig = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.MIDNIGHT))) {
                GroupCallScreenContent(
                    state = state,
                    fallbackGroupName = "Demo Call",
                    roomHandle = null,
                    groupMembers = emptyList(),
                    discussionMessages = emptyList(),
                    discussionReactions = emptyMap(),
                    isVideoCallsEnabled = true,
                    canSendDiscussionMessages = true,
                    canSendDiscussionAnnouncements = true,
                    onMinimize = {},
                    onToggleMute = {},
                    onToggleCamera = {},
                    onSwitchCamera = {},
                    onRequestScreenShare = {},
                    onStopScreenShare = { stopClicks++ },
                    onToggleRaiseHand = {},
                    onSelectAudioRoute = {},
                    onSetLayoutMode = {},
                    onUpdateSettings = {},
                    onSetDiscussionOpen = {},
                    onSendDiscussionMessage = { _, _, _ -> },
                    onToggleDiscussionReaction = { _, _ -> },
                    onOpenFullGroupChat = {},
                    onInviteMember = {},
                    onMuteAll = {},
                    onToggleHostSpeakingOnly = {},
                    onToggleLockScreenShare = {},
                    onToggleAudioPermission = { _, _ -> },
                    onToggleVideoPermission = { _, _ -> },
                    onToggleScreenPermission = { _, _ -> },
                    onToggleModerator = { _, _ -> },
                    onRemoveParticipant = {},
                    onLeaveCall = {},
                    onEndCallForAll = {},
                    onDismissError = {}
                )
            }
        }

        composeRule.onNodeWithTag("group_call_screen_share_stage").assertIsDisplayed()
        composeRule.onNodeWithText("You are sharing your screen").assertIsDisplayed()
        composeRule.onNodeWithText("Screen video + device audio active").assertIsDisplayed()
        composeRule.onNodeWithText("Stop Sharing").performClick()
        composeRule.waitForIdle()
        assertEquals(1, stopClicks)
    }

    @Test
    fun groupCallModerationSheet_enforcesTenParticipantCapAndHostControls() {
        val participants = (1..MAX_GROUP_CALL_PARTICIPANTS).map { i ->
            GroupCallParticipantState(
                uid = "u_$i",
                displayName = "Participant $i",
                callRole = if (i == 1) GroupCallRole.HOST else GroupCallRole.PARTICIPANT,
                isLocal = (i == 1)
            )
        }
        val extraMember = GroupMember(uid = "u_11", displayName = "Waiting Member", role = GroupRole.MEMBER)
        val state = GroupCallUiState(
            callInfo = GroupCallInfo(
                callId = "call_mod",
                groupId = "grp_mod",
                groupName = "Board Room",
                hostUid = "u_1",
                activeParticipantCount = 10
            ),
            participants = participants,
            myUid = "u_1",
            myRole = GroupCallRole.HOST
        )

        var muteAllClicks = 0
        var hostSpeakingToggled: Boolean? = null
        var lockScreenShareToggled: Boolean? = null
        composeRule.setContent {
            ConnectTheme(themeConfig = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.AMOLED))) {
                GroupCallModerationSheet(
                    state = state,
                    groupMembers = listOf(extraMember),
                    onInviteMember = {},
                    onMuteAll = { muteAllClicks++ },
                    onToggleHostSpeakingOnly = { hostSpeakingToggled = it },
                    onToggleLockScreenShare = { lockScreenShareToggled = it },
                    onToggleAudioPermission = { _, _ -> },
                    onToggleVideoPermission = { _, _ -> },
                    onToggleScreenPermission = { _, _ -> },
                    onToggleModerator = { _, _ -> },
                    onRemoveParticipant = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Participants (10/10)").assertIsDisplayed()
        composeRule.onNodeWithText("Maximum 10-participant room limit reached").assertIsDisplayed()
        composeRule.onNodeWithText("Host & Moderators Only Speak").assertIsDisplayed()
        composeRule.onNodeWithText("Lock Screen Share to Moderators").assertIsDisplayed()
        composeRule.onNodeWithTag("switch_host_speaking_only").performClick()
        composeRule.onNodeWithTag("switch_lock_screen_share").performClick()
        composeRule.onNodeWithText("Mute All").performClick()
        composeRule.onNodeWithTag("group_call_moderation_list").performScrollToNode(hasText("Full"))
        composeRule.onNodeWithText("Room Full (10/10)").assertIsDisplayed()
        composeRule.onNodeWithText("Full").assertIsDisplayed().assertIsNotEnabled()
        composeRule.waitForIdle()
        assertEquals(1, muteAllClicks)
        assertEquals(true, hostSpeakingToggled)
        assertEquals(true, lockScreenShareToggled)
    }

    @Test
    fun groupCallDiscussionSheet_displaysMessagesAndSendsReply() {
        val existingMsg = Message(
            id = "dm_1",
            conversationId = "grp_1",
            senderId = "u_2",
            receiverId = "grp_1",
            content = "Check the architecture diagram",
            type = MessageType.TEXT,
            status = MessageStatus.DELIVERED,
            timestamp = System.currentTimeMillis(),
            senderDisplayName = "Bob"
        )
        val rx = mapOf(
            "dm_1" to listOf(
                MessageReaction(messageId = "dm_1", conversationId = "grp_1", reactorId = "u_2", reactorName = "Bob", emoji = "👍", timestamp = 1L)
            )
        )
        var sentText = ""

        composeRule.setContent {
            ConnectTheme(themeConfig = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.CLASSIC_BLUE))) {
                GroupCallDiscussionSheet(
                    groupName = "Engineering",
                    myUid = "u_1",
                    messages = listOf(existingMsg),
                    reactionsByMessageId = rx,
                    canSendMessages = true,
                    canSendAnnouncements = false,
                    onSendMessage = { text, _, _ -> sentText = text },
                    onToggleReaction = { _, _ -> },
                    onOpenFullGroupChat = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Live Discussion").assertIsDisplayed()
        composeRule.onNodeWithText("Check the architecture diagram").assertIsDisplayed()
        composeRule.onNodeWithText("👍 1").assertIsDisplayed()

        composeRule.onNodeWithText("Message group during call...").performTextInput("On it now")
        composeRule.onNodeWithContentDescription("Send discussion message").performClick()
        composeRule.waitForIdle()
        assertEquals("On it now", sentText)
    }

    @Test
    fun callsTabContent_displaysGroupCallBadgeAndHandlesGroupCallback() {
        val groupCallRecord = CallRecord(
            id = "gc_rec_1",
            contactId = "group_grp_1",
            contactName = "Security Guild",
            contactAvatarSeed = "group_grp_1",
            callType = CallType.VIDEO,
            direction = CallDirection.OUTGOING,
            timestamp = System.currentTimeMillis(),
            durationSeconds = 320,
            isGroup = true,
            groupId = "grp_1",
            participantCount = 6,
            callStatus = "ENDED"
        )
        var callbackGroupId = ""

        composeRule.setContent {
            ConnectTheme(themeConfig = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO))) {
                CallsTabContent(
                    calls = listOf(groupCallRecord),
                    isFeatureEnabled = true,
                    isVideoCallsEnabled = true,
                    onCallBack = { _, _ -> },
                    onGroupCallBack = { rec, _ -> callbackGroupId = rec.groupId.orEmpty() },
                    onNewCall = {}
                )
            }
        }

        composeRule.onNodeWithText("Security Guild").assertIsDisplayed()
        composeRule.onNodeWithText("GROUP VIDEO (6)").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Voice callback Security Guild").performClick()
        composeRule.waitForIdle()
        assertEquals("grp_1", callbackGroupId)
    }

    @Test
    fun groupCallBackendClient_parsesServerPayloadsAndSendsAuthenticatedRequest() = runBlocking {
        var capturedUrl = ""
        var capturedBearer = ""
        val transport = object : BackendHttpTransport {
            override suspend fun postJson(
                url: String,
                bodyJson: String,
                bearerToken: String,
                appCheckToken: String?
            ): HttpBackendResponse {
                capturedUrl = url
                capturedBearer = bearerToken
                val payload = JSONObject().apply {
                    put(
                        "call",
                        JSONObject().apply {
                            put("callId", "call_99")
                            put("groupId", "grp_alpha")
                            put("groupName", "Alpha Team")
                            put("roomName", "zt_call_grp_alpha_call_99")
                            put("callType", "VIDEO")
                            put("status", "ACTIVE")
                            put("hostUid", "u_host")
                            put("maxParticipants", 10)
                            put("activeParticipantCount", 2)
                        }
                    )
                    put(
                        "participants",
                        JSONArray().put(
                            JSONObject().apply {
                                put("uid", "u_host")
                                put("displayName", "Alice")
                                put("callRole", "HOST")
                                put("state", "JOINED")
                                put("canPublishAudio", true)
                                put("canPublishVideo", true)
                                put("canPublishScreen", true)
                            }
                        )
                    )
                    put(
                        "livekit",
                        JSONObject().apply {
                            put("token", "lk_jwt_sample")
                            put("serverUrl", "wss://livekit.zerotrace.local")
                            put("roomName", "zt_call_grp_alpha_call_99")
                            put("ttlSeconds", 600)
                            put("isE2eeEnabled", false)
                            put("encryptionNotice", "Media protected in transit with DTLS-SRTP and WSS")
                        }
                    )
                }
                return HttpBackendResponse(200, payload.toString())
            }
        }

        val client = GroupCallBackendClient(
            MonetizationBackendClient(
                functionsBaseUrl = "https://asia-southeast1-connect-cd680.cloudfunctions.net",
                appCheckTokenProvider = { null },
                transport = transport,
                idTokenProvider = { "firebase_id_token_abc" }
            )
        )

        val result = client.createGroupCall("grp_alpha", GroupCallType.VIDEO, listOf("u_2"), "idem_1")
        assertTrue(result.isSuccess)
        val data = result.getOrThrow()
        assertTrue(capturedUrl.endsWith("/createGroupCall"))
        assertEquals("firebase_id_token_abc", capturedBearer)
        assertEquals("call_99", data.call.callId)
        assertEquals(GroupCallType.VIDEO, data.call.callType)
        assertEquals(10, data.call.maxParticipants)
        assertEquals(1, data.participants.size)
        assertEquals(GroupCallRole.HOST, data.participants.first().callRole)
        assertEquals("lk_jwt_sample", data.livekit?.token)
        assertEquals("Media protected in transit with DTLS-SRTP and WSS", data.livekit?.encryptionNotice)
    }

    @Test
    fun webRtcCallManager_blocksStartAndAcceptWhenGroupCallActive() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<ConnectApp>()
        val manager = WebRtcCallManager(
            context = app,
            repository = app.repository,
            relayManager = app.firebaseRelay,
            isGroupCallActiveProvider = { true }
        )

        val started = manager.startCall(
            contactId = "u_peer",
            contactName = "Peer",
            contactAvatarSeed = "seed_peer",
            callType = CallType.AUDIO
        )
        val accepted = manager.acceptIncomingCall(
            callId = "call_123",
            callerId = "u_peer",
            callerName = "Peer",
            callType = CallType.VIDEO
        )

        assertFalse(started)
        assertFalse(accepted)
        assertNull(manager.currentCall.value)
        assertFalse(manager.isCallActive())
    }
}
