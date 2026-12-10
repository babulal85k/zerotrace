package com.connect.chat.ui.groupcall

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.connect.chat.ConnectApp
import com.connect.chat.data.groupcall.GroupCallManager
import com.connect.chat.data.groupcall.GroupCallUiState
import com.connect.chat.data.local.models.GroupInfo
import com.connect.chat.data.local.models.GroupMember
import com.connect.chat.data.local.models.MAX_GROUP_CALL_PARTICIPANTS
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

data class GroupCallGridSpec(
    val columns: Int,
    val rows: Int
)

/**
 * Computes deterministic, readable responsive grid columns & rows for 1..10 participants.
 */
fun computeGroupCallGridSpec(
    participantCount: Int,
    maxWidthDp: Float,
    isLandscape: Boolean
): GroupCallGridSpec {
    val count = participantCount.coerceIn(1, MAX_GROUP_CALL_PARTICIPANTS)
    val isWide = isLandscape || maxWidthDp >= 600f
    return when {
        count == 1 -> GroupCallGridSpec(1, 1)
        count == 2 -> if (isWide) GroupCallGridSpec(2, 1) else GroupCallGridSpec(1, 2)
        count <= 4 -> GroupCallGridSpec(2, 2)
        count <= 6 -> if (isWide) GroupCallGridSpec(3, 2) else GroupCallGridSpec(2, 3)
        count <= 9 -> if (isWide) GroupCallGridSpec(3, 3) else GroupCallGridSpec(3, 3)
        else -> if (isWide) GroupCallGridSpec(5, 2) else GroupCallGridSpec(2, 5)
    }
}

fun formatGroupCallDuration(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return if (hrs > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
    }
}

class GroupCallViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ConnectApp

    val manager: GroupCallManager
        get() = app.groupCallManager

    val uiState: StateFlow<GroupCallUiState>
        get() = app.groupCallManager.uiState

    val discussionMessages: StateFlow<List<Message>>
        get() = app.groupCallManager.discussionMessages

    val discussionReactions: StateFlow<Map<String, List<MessageReaction>>>
        get() = app.groupCallManager.discussionReactions

    fun groupMembersFlow(groupId: String): Flow<List<GroupMember>> =
        app.repository.getGroupMembersFlow(groupId)

    fun groupsFlow(): Flow<List<GroupInfo>> =
        app.repository.getGroupsFlow()
}
