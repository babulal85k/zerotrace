package com.connect.chat

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object Main : NavKey

@Serializable
data class ChatDetail(
    val conversationId: String,
    val contactId: String,
    val contactName: String
) : NavKey

@Serializable
data class VideoCall(
    val contactId: String,
    val contactName: String
) : NavKey

@Serializable
data class AudioCall(
    val contactId: String,
    val contactName: String
) : NavKey

@Serializable
data object DevicePrivacyInfo : NavKey

@Serializable
data object GlobalSearch : NavKey

@Serializable
data object Profile : NavKey

@Serializable
data object BlockedContacts : NavKey

@Serializable
data object StorageManagement : NavKey

@Serializable
data object EncryptionInfo : NavKey

@Serializable
data object InviteFriends : NavKey

@Serializable
data class InviteQr(
    val inviteId: String
) : NavKey

@Serializable
data object InviteStatusRoute : NavKey

@Serializable
data object InviteQrScanner : NavKey

@Serializable
data object SubscriptionPlans : NavKey

@Serializable
data object SubscriptionStatus : NavKey

@Serializable
data object BusinessAccount : NavKey

@Serializable
data object BusinessDiscovery : NavKey
