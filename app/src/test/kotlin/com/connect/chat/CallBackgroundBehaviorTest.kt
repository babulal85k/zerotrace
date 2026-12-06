package com.connect.chat

import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.webrtc.CallSession
import com.connect.chat.data.webrtc.CallState
import com.connect.chat.service.ConnectNotificationManager
import com.connect.chat.ui.call.formatCallDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CallBackgroundBehaviorTest {

    @Test
    fun formatCallDurationFormatsEveryCallStateAccurately() {
        val base = CallSession(
            callId = "call_1",
            contactId = "u_alice",
            contactName = "Alice",
            callType = CallType.VIDEO,
            isIncoming = false
        )

        assertEquals("Calling...", formatCallDuration(base.copy(callState = CallState.DIALING)))
        assertEquals("Ringing...", formatCallDuration(base.copy(callState = CallState.RINGING)))
        assertEquals("Connecting...", formatCallDuration(base.copy(callState = CallState.IDLE)))
        assertEquals("Ended", formatCallDuration(base.copy(callState = CallState.ENDED)))
        assertEquals(
            "02:05",
            formatCallDuration(base.copy(callState = CallState.CONNECTED, durationSeconds = 125))
        )
        assertEquals(
            "00:09",
            formatCallDuration(base.copy(callState = CallState.CONNECTED, durationSeconds = 9))
        )
    }

    @Test
    fun callNotificationActionsAreDistinct() {
        val actions = setOf(
            ConnectNotificationManager.ACTION_ANSWER_CALL,
            ConnectNotificationManager.ACTION_DECLINE_CALL,
            ConnectNotificationManager.ACTION_HANGUP_CALL,
            ConnectNotificationManager.ACTION_TOGGLE_MUTE_CALL,
            ConnectNotificationManager.ACTION_OPEN_ACTIVE_CALL
        )
        assertEquals(5, actions.size)
        assertNotEquals(
            ConnectNotificationManager.ACTION_HANGUP_CALL,
            ConnectNotificationManager.ACTION_TOGGLE_MUTE_CALL
        )
    }
}
